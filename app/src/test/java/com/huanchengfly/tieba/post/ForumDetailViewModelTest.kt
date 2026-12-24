package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.models.protos.BawuRoleDes
import com.huanchengfly.tieba.post.api.models.protos.BawuRoleInfoPub
import com.huanchengfly.tieba.post.api.models.protos.LevelInfo
import com.huanchengfly.tieba.post.api.models.protos.RecommendForumInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.ui.page.forum.detail.ForumDetailPartialChange
import com.huanchengfly.tieba.post.ui.page.forum.detail.ForumDetailUiState
import kotlinx.collections.immutable.ImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumDetailViewModelTest {

    @Test
    fun loadSuccess_populatesForumInfoAndPreservesSecondaryState() {
        val level = LevelInfo(id = 5, name = "中级粉丝", score = 200)
        val bawu = BawuRoleDes(
            role_name = "吧主",
            role_info = listOf(BawuRoleInfoPub(user_id = 1001L, user_name = "admin"))
        )
        val god = User(id = 2001L, name = "god_user")
        val initial = ForumDetailPartialChange.LoadMemberInfo.Success(listOf(god)).reduce(
            ForumDetailPartialChange.LoadBawuInfo.Success(listOf(bawu)).reduce(
                ForumDetailPartialChange.LoadLevelInfo.Success(
                    levelList = listOf(level),
                    userLevel = 5,
                    userLevelName = "中级粉丝",
                    isLike = true
                ).reduce(ForumDetailUiState())
            )
        )

        val forumInfo = RecommendForumInfo(forum_id = 42L, forum_name = "kotlin", member_count = 100)
        val updated = ForumDetailPartialChange.Load.Success(forumInfo).reduce(initial)

        assertFalse(updated.isLoading)
        assertNull(updated.error)
        assertNotNull(updated.forumInfo)
        assertEquals("kotlin", updated.forumInfo?.get { forum_name })
        assertEquals(listOf(level), updated.levelList)
        assertEquals(5, updated.userLevel)
        assertEquals("中级粉丝", updated.userLevelName)
        assertTrue(updated.isLike)
        assertEquals(listOf(bawu), updated.bawuGroups)
        assertEquals(listOf(god), updated.forumGods)
    }

    @Test
    fun secondaryPartialChanges_reduceCleanlyIntoImmutableListsAndFilterEmptyBawuGroups() {
        val levels = listOf(
            LevelInfo(id = 1, name = "初级", score = 0),
            LevelInfo(id = 2, name = "进阶", score = 5),
        )
        val nonEmptyGroup = BawuRoleDes(
            role_name = "吧主",
            role_info = listOf(BawuRoleInfoPub(user_id = 1L, name_show = "大吧主", user_level = 12))
        )
        val emptyGroup = BawuRoleDes(
            role_name = "小吧主",
            role_info = emptyList()
        )
        val gods = listOf(
            User(id = 10L, nameShow = "大神A"),
            User(id = 11L, name = "大神B"),
        )

        val afterLevels = ForumDetailPartialChange.LoadLevelInfo.Success(
            levelList = levels,
            userLevel = 2,
            userLevelName = "进阶",
            isLike = true
        ).reduce(ForumDetailUiState())
        val afterBawu = ForumDetailPartialChange.LoadBawuInfo.Success(
            bawuGroups = listOf(emptyGroup, nonEmptyGroup)
        ).reduce(afterLevels)
        val afterGods = ForumDetailPartialChange.LoadMemberInfo.Success(
            forumGods = gods
        ).reduce(afterBawu)

        assertTrue(afterGods.levelList is ImmutableList)
        assertTrue(afterGods.bawuGroups is ImmutableList)
        assertTrue(afterGods.forumGods is ImmutableList)
        assertEquals(levels, afterGods.levelList)
        assertEquals(listOf(nonEmptyGroup), afterGods.bawuGroups)
        assertEquals(gods, afterGods.forumGods)
    }

    @Test
    fun emptySecondaryResponses_preservePrimaryForumInfoAndDoNotSetError() {
        val forumInfo = RecommendForumInfo(forum_id = 99L, forum_name = "android")
        val primaryLoaded = ForumDetailPartialChange.Load.Success(forumInfo).reduce(ForumDetailUiState())

        val afterEmptySecondary = ForumDetailPartialChange.LoadMemberInfo.Success(emptyList()).reduce(
            ForumDetailPartialChange.LoadBawuInfo.Success(listOf(BawuRoleDes(role_name = "空组"))).reduce(
                ForumDetailPartialChange.LoadLevelInfo.Success(
                    levelList = emptyList(),
                    userLevel = 0,
                    userLevelName = "",
                    isLike = false
                ).reduce(primaryLoaded)
            )
        )

        assertFalse(afterEmptySecondary.isLoading)
        assertNull(afterEmptySecondary.error)
        assertEquals("android", afterEmptySecondary.forumInfo?.get { forum_name })
        assertTrue(afterEmptySecondary.levelList.isEmpty())
        assertTrue(afterEmptySecondary.bawuGroups.isEmpty())
        assertTrue(afterEmptySecondary.forumGods.isEmpty())
    }
}
