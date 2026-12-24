package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.models.CommonResponse
import com.huanchengfly.tieba.post.api.models.ForumPageBean
import com.huanchengfly.tieba.post.api.models.MessageListBean
import com.huanchengfly.tieba.post.api.models.PicPageBean
import com.huanchengfly.tieba.post.api.models.SearchForumBean
import com.huanchengfly.tieba.post.api.models.SearchUserBean
import com.huanchengfly.tieba.post.api.models.ThreadContentBean
import com.huanchengfly.tieba.post.api.models.UserPostBean
import com.huanchengfly.tieba.post.utils.AppJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonSerializationMigrationTest {
    @Test
    fun commonResponseDecodesAlternateKeysAndObjectErrorMsg() {
        val fromNo = AppJson.decodeFromString<CommonResponse>("""{"no": 220034, "error": "rate limit"}""")
        assertEquals(220034, fromNo.errorCode)
        assertEquals("rate limit", fromNo.errorMsg)

        val fromErrno = AppJson.decodeFromString<CommonResponse>("""{"errno": "110001", "error_msg": {"errmsg": "nested err"}}""")
        assertEquals(110001, fromErrno.errorCode)
        assertEquals("nested err", fromErrno.errorMsg)

        val fromEmptyCode = AppJson.decodeFromString<CommonResponse>("""{"error_code": "", "errmsg": "ok"}""")
        assertEquals(0, fromEmptyCode.errorCode)
        assertEquals("ok", fromEmptyCode.errorMsg)
    }

    @Test
    fun picPageStringToBooleanSerializerRoundTrips() {
        val raw = """
            {
              "error_code": "0",
              "forum": {"name": "android", "id": "1"},
              "pic_amount": "1",
              "pic_list": [{
                "overall_index": "1",
                "is_long_pic": "1",
                "show_original_btn": "0",
                "is_blocked_pic": "1",
                "img": {"original": {"id": "p1", "size": "10", "format": "jpg", "waterurl": "", "big_cdn_src": "", "url": "u", "original_src": "o"}}
              }]
            }
        """.trimIndent()
        val parsed = AppJson.decodeFromString<PicPageBean>(raw)
        assertEquals(1, parsed.picList.size)
        assertTrue(parsed.picList[0].isLongPic)
        assertFalse(parsed.picList[0].showOriginalBtn)
        assertTrue(parsed.picList[0].isBlockedPic)
    }

    @Test
    fun searchForumAndUserSerializersHandleArrayAndMapShapes() {
        val forumJson = """
            {
              "no": 0,
              "error": "",
              "data": {
                "has_more": 1,
                "pn": 1,
                "exactMatch": [],
                "fuzzyMatch": {
                  "0": {"forum_id": 123, "forum_name": "kotlin", "forum_name_show": "kotlin", "avatar": "a", "post_num": "10", "concern_num": "5", "has_concerned": 1}
                }
              }
            }
        """.trimIndent()
        val forum = AppJson.decodeFromString<SearchForumBean>(forumJson)
        assertNull(forum.data?.exactMatch)
        assertEquals(1, forum.data?.fuzzyMatch?.size)
        assertEquals(123L, forum.data?.fuzzyMatch?.first()?.forumId)
        assertEquals("kotlin", forum.data?.fuzzyMatch?.first()?.forumName)

        val userJson = """
            {
              "no": 0,
              "error": "",
              "data": {
                "pn": 1,
                "has_more": 0,
                "exactMatch": [],
                "fuzzyMatch": [
                  {"id": "42", "intro": "hi", "user_nickname": "nick", "show_nickname": "show", "name": "u", "portrait": "p", "fans_num": "9", "has_concerned": 0}
                ]
              }
            }
        """.trimIndent()
        val user = AppJson.decodeFromString<SearchUserBean>(userJson)
        assertNull(user.data?.exactMatch)
        assertEquals(1, user.data?.fuzzyMatch?.size)
        assertEquals("42", user.data?.fuzzyMatch?.first()?.id)
    }

    @Test
    fun messageListMediaSubPostAndUserPostSerializersHandlePolymorphicShapes() {
        val msg = AppJson.decodeFromString<MessageListBean>("""{"error_code":"0","reply_list":"","at_list":[]}""")
        assertEquals(emptyList<MessageListBean.MessageInfoBean>(), msg.replyList)
        assertEquals(emptyList<MessageListBean.MessageInfoBean>(), msg.atList)

        val forumPage = AppJson.decodeFromString<ForumPageBean>(
            """
            {
              "error_code": "0",
              "user": {"id": "1", "nick": "alias_nick"},
              "thread_list": [{
                "id": "10",
                "media": [
                  {"type": "1", "src_pic": "skip"},
                  {"type": "3", "big_pic": "big.jpg", "origin_pic": "orig.jpg", "src_pic": "src.jpg"}
                ]
              }]
            }
            """.trimIndent()
        )
        assertEquals("0", forumPage.errorCode)
        assertEquals("alias_nick", forumPage.user?.nameShow)
        assertEquals(1, forumPage.threadList?.first()?.media?.size)
        assertEquals("big.jpg", forumPage.threadList?.first()?.media?.first()?.bigPic)

        val thread = AppJson.decodeFromString<ThreadContentBean>(
            """
            {
              "error_code": "0",
              "post_list": [{
                "id": "100",
                "content": ["skip_primitive", {"type": "0", "text": "hello"}],
                "sub_post_list": []
              }]
            }
            """.trimIndent()
        )
        assertEquals(1, thread.postList?.first()?.content?.size)
        assertEquals("hello", thread.postList?.first()?.content?.first()?.text)
        assertNotNull(thread.postList?.first()?.subPostList)

        val userPost = AppJson.decodeFromString<UserPostBean>(
            """
            {
              "error_code": "0",
              "post_list": [{
                "post_id": "200",
                "content": [{
                  "create_time": "1700000000",
                  "post_id": "200",
                  "post_content": [{"type": "0", "text": "post body"}]
                }]
              }]
            }
            """.trimIndent()
        )
        assertEquals("post body", userPost.postList?.first()?.content?.first()?.postContent?.first()?.text)
    }
}
