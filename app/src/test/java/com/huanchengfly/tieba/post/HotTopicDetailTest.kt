package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.models.MediaBean
import com.huanchengfly.tieba.post.api.models.RelateForumBean
import com.huanchengfly.tieba.post.api.models.ThreadBean
import com.huanchengfly.tieba.post.api.models.ThreadInfoBean
import com.huanchengfly.tieba.post.api.models.TopicDetailBean
import com.huanchengfly.tieba.post.api.models.TopicInfoBean
import com.huanchengfly.tieba.post.ui.page.hottopic.detail.HotTopicDetailPartialChange
import com.huanchengfly.tieba.post.ui.page.hottopic.detail.HotTopicDetailUiState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HotTopicDetailTest {
    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Test
    fun parseLiveLikeJsonWithMissingOptionalFieldsAndRelateForum() {
        val sampleJson = """
            {
              "no": 0,
              "error": "success",
              "data": {
                "topic_info": {
                  "topic_id": "123456",
                  "topic_name": "测试话题",
                  "topic_desc": "这是一个测试话题",
                  "discuss_num": "9876",
                  "topic_image": "https://img.example.com/topic.jpg"
                },
                "user": {
                  "is_login": false,
                  "id": 0,
                  "name": "",
                  "name_show": "",
                  "portrait": ""
                },
                "tbs": "abc123",
                "relate_forum": [
                  {
                    "forum_id": 42,
                    "forum_name": "安卓",
                    "avatar": "https://img.example.com/forum.jpg",
                    "member_num": 1000
                  }
                ],
                "relate_thread": {
                  "thread_list": []
                },
                "has_more": true
              }
            }
        """.trimIndent()

        val bean = json.decodeFromString(TopicDetailBean.serializer(), sampleJson)
        assertEquals(0, bean.errorCode)
        val data = bean.data!!
        assertEquals("123456", data.topicInfo.topicId)
        assertEquals("测试话题", data.topicInfo.topicName)
        assertEquals(0L, data.user!!.uid)
        assertTrue(data.specialTopic.isEmpty())
        assertEquals(1, data.relateForum.size)
        assertEquals("安卓", data.relateForum.first().forumName)
        assertEquals(42L, data.relateForum.first().forumId)
        assertTrue(data.relateThread.threadList.isEmpty())
        assertTrue(data.hasMore)
    }

    @Test
    fun parsePopulatedThreadListAndHandlePartialFields() {
        val sampleJson = """
            {
              "no": 0,
              "error": "success",
              "data": {
                "topic_info": {
                  "topic_id": "99",
                  "topic_name": "热议"
                },
                "relate_forum": [],
                "relate_thread": {
                  "thread_list": [
                    {
                      "feed_id": 5001,
                      "thread_info": {
                        "id": 1001,
                        "tid": 2001,
                        "forum_id": 7,
                        "forum_name": "kotlin",
                        "title": "标题A",
                        "abstract": "摘要A",
                        "media": [
                          {
                            "small_pic": "https://img.example.com/small.jpg"
                          }
                        ],
                        "agree_num": 12,
                        "reply_num": 34
                      }
                    }
                  ]
                },
                "has_more": false
              }
            }
        """.trimIndent()

        val bean = json.decodeFromString(TopicDetailBean.serializer(), sampleJson)
        val data = requireNotNull(bean.data)
        val thread = data.relateThread.threadList.single()
        assertEquals(2001L, thread.effectiveThreadId)
        assertEquals("kotlin", thread.threadInfo.forumName)
        assertEquals("https://img.example.com/small.jpg", thread.threadInfo.media.first().smallPic)
        assertEquals(34L, thread.threadInfo.replyNum)
        assertEquals(12L, thread.threadInfo.agreeNum)
        assertFalse(data.hasMore)
    }

    @Test
    fun reducerHandlesRefreshLoadMoreDedupAndLoadMoreFailure() {
        val t1 = ThreadBean(
            feedId = 1L,
            threadInfo = ThreadInfoBean(id = 10L, threadId = 100L, title = "T1")
        )
        val t2 = ThreadBean(
            feedId = 2L,
            threadInfo = ThreadInfoBean(id = 20L, threadId = 200L, title = "T2")
        )
        val t2Dup = ThreadBean(
            feedId = 3L,
            threadInfo = ThreadInfoBean(id = 20L, threadId = 200L, title = "T2-dup")
        )
        val t3 = ThreadBean(
            feedId = 4L,
            threadInfo = ThreadInfoBean(id = 30L, threadId = 0L, title = "T3-fallback-id")
        )

        val initial = HotTopicDetailUiState()
        val refreshed = HotTopicDetailPartialChange.Refresh.Success(
            topicInfo = TopicInfoBean(topicId = "1", topicName = "Test", discussNum = "100"),
            relateForums = listOf(
                RelateForumBean(forumId = 1L, forumName = "A"),
                RelateForumBean(forumId = 1L, forumName = "A-dup"),
            ),
            threads = listOf(t1, t2),
            hasMore = true,
        ).reduce(initial)

        assertFalse(refreshed.isRefreshing)
        assertNull(refreshed.error)
        assertEquals(1, refreshed.relateForums.size)
        assertEquals(2, refreshed.threads.size)
        assertEquals(1, refreshed.currentPage)

        val loadedMore = HotTopicDetailPartialChange.LoadMore.Success(
            threads = listOf(t2Dup, t3),
            hasMore = false,
            page = 2,
        ).reduce(refreshed)

        assertFalse(loadedMore.isLoadingMore)
        assertFalse(loadedMore.isLoadMoreError)
        assertEquals(listOf(100L, 200L, 30L), loadedMore.threads.map { it.effectiveThreadId })
        assertEquals(2, loadedMore.currentPage)
        assertFalse(loadedMore.hasMore)

        val failedMore = HotTopicDetailPartialChange.LoadMore.Failure(
            RuntimeException("network timeout")
        ).reduce(loadedMore)

        assertFalse(failedMore.isLoadingMore)
        assertTrue(failedMore.isLoadMoreError)
        assertNull(failedMore.error)
        assertEquals(3, failedMore.threads.size)
    }

    @Test
    fun refreshFailureSetsTopLevelError() {
        val failed = HotTopicDetailPartialChange.Refresh.Failure(
            IllegalStateException("boom")
        ).reduce(HotTopicDetailUiState())

        assertFalse(failed.isRefreshing)
        assertEquals("boom", failed.error?.item?.message)
    }
}
