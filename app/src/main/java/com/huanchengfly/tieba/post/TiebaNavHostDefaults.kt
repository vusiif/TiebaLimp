package com.huanchengfly.tieba.post

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.components.ThreadInfoNavType
import com.huanchengfly.tieba.post.components.ThreadPageExtraNavType
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.MonetTestPage
import com.huanchengfly.tieba.post.ui.page.destinations.AboutPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.AccountManagePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.AppThemePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.BlockListPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.BlockSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.CopyTextDialogPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.CustomSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumRuleDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ForumSearchPostPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HabitSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HistoryPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HotPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HotTopicDetailPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.HotTopicListPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.LoginPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.MainPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.MonetTestPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.MoreSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.NotificationsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.OKSignSettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ReplyPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SearchPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SettingsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SubPostsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.SubPostsSheetPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadSnapshotPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadStorePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.WebViewPageDestination
import com.huanchengfly.tieba.post.ui.page.dialogs.CopyTextDialogPage
import com.huanchengfly.tieba.post.ui.page.forum.ForumPage
import com.huanchengfly.tieba.post.ui.page.forum.detail.ForumDetailPage
import com.huanchengfly.tieba.post.ui.page.forum.rule.ForumRuleDetailPage
import com.huanchengfly.tieba.post.ui.page.forum.searchpost.ForumSearchPostPage
import com.huanchengfly.tieba.post.ui.page.history.HistoryPage
import com.huanchengfly.tieba.post.ui.page.hottopic.detail.HotTopicDetailPage
import com.huanchengfly.tieba.post.ui.page.hottopic.list.HotTopicListPage
import com.huanchengfly.tieba.post.ui.page.login.LoginPage
import com.huanchengfly.tieba.post.ui.page.main.MainPage
import com.huanchengfly.tieba.post.ui.page.main.explore.hot.HotPage
import com.huanchengfly.tieba.post.ui.page.main.notifications.NotificationsPage
import com.huanchengfly.tieba.post.ui.page.reply.ReplyPage
import com.huanchengfly.tieba.post.ui.page.search.SearchPage
import com.huanchengfly.tieba.post.ui.page.settings.SettingsPage
import com.huanchengfly.tieba.post.ui.page.settings.about.AboutPage
import com.huanchengfly.tieba.post.ui.page.settings.account.AccountManagePage
import com.huanchengfly.tieba.post.ui.page.settings.block.BlockSettingsPage
import com.huanchengfly.tieba.post.ui.page.settings.block.blocklist.BlockListPage
import com.huanchengfly.tieba.post.ui.page.settings.custom.CustomSettingsPage
import com.huanchengfly.tieba.post.ui.page.settings.habit.HabitSettingsPage
import com.huanchengfly.tieba.post.ui.page.settings.more.MoreSettingsPage
import com.huanchengfly.tieba.post.ui.page.settings.oksign.OKSignSettingsPage
import com.huanchengfly.tieba.post.ui.page.settings.theme.AppThemePage
import com.huanchengfly.tieba.post.ui.page.subposts.SubPostsPage
import com.huanchengfly.tieba.post.ui.page.subposts.SubPostsSheetPage
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPage
import com.huanchengfly.tieba.post.ui.page.thread.ThreadPageExtra
import com.huanchengfly.tieba.post.ui.page.thread.snapshot.ThreadSnapshotPage
import com.huanchengfly.tieba.post.ui.page.threadstore.ThreadStorePage
import com.huanchengfly.tieba.post.ui.page.toAppNavigator
import com.huanchengfly.tieba.post.ui.page.user.UserProfilePage
import com.huanchengfly.tieba.post.ui.page.webview.WebViewPage
import kotlin.reflect.typeOf

@Composable
fun TiebaBottomSheetDialogContainer(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.32f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            color = ExtendedTheme.colors.windowBackground,
            contentColor = ExtendedTheme.colors.text,
            content = content,
        )
    }
}

object TiebaNavHostDefaults {
    private val AnimationSpec = spring(
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntOffset.VisibilityThreshold,
    )

    val BottomSheetDialogProperties = DialogProperties(
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
    )

    val FullScreenDialogProperties = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
    )

    val enterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideIntoContainer(
            AnimatedContentTransitionScope.SlideDirection.Start,
            animationSpec = AnimationSpec,
            initialOffset = { it },
        )
    }

    val exitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutOfContainer(
            AnimatedContentTransitionScope.SlideDirection.End,
            animationSpec = AnimationSpec,
            targetOffset = { -it },
        )
    }

    val popEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideIntoContainer(
            AnimatedContentTransitionScope.SlideDirection.Start,
            animationSpec = AnimationSpec,
            initialOffset = { -it },
        )
    }

    val popExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutOfContainer(
            AnimatedContentTransitionScope.SlideDirection.End,
            animationSpec = AnimationSpec,
            targetOffset = { it },
        )
    }
}

@Composable
fun TiebaNavHost(
    navController: NavHostController,
) {
    val navigator = remember(navController) { navController.toAppNavigator() }
    val threadTypeMap = remember {
        mapOf(
            typeOf<ThreadPageExtra?>() to ThreadPageExtraNavType,
            typeOf<ThreadInfo?>() to ThreadInfoNavType,
        )
    }

    NavHost(
        navController = navController,
        startDestination = MainPageDestination,
        contentAlignment = Alignment.TopStart,
        enterTransition = TiebaNavHostDefaults.enterTransition,
        exitTransition = TiebaNavHostDefaults.exitTransition,
        popEnterTransition = TiebaNavHostDefaults.popEnterTransition,
        popExitTransition = TiebaNavHostDefaults.popExitTransition,
    ) {
        composable<MainPageDestination> {
            MainPage(navigator = navigator)
        }
        composable<MonetTestPageDestination> {
            MonetTestPage()
        }
        dialog<CopyTextDialogPageDestination>(
            dialogProperties = TiebaNavHostDefaults.FullScreenDialogProperties,
        ) { entry ->
            val args = entry.toRoute<CopyTextDialogPageDestination>()
            CopyTextDialogPage(text = args.text, navigator = navigator)
        }
        composable<ForumPageDestination>(
            deepLinks = listOf(navDeepLink { uriPattern = "tblite://forum/{forumName}" }),
        ) { entry ->
            val args = entry.toRoute<ForumPageDestination>()
            ForumPage(forumName = args.forumName, navigator = navigator)
        }
        composable<ForumDetailPageDestination> { entry ->
            val args = entry.toRoute<ForumDetailPageDestination>()
            ForumDetailPage(forumId = args.forumId, navigator = navigator)
        }
        composable<ForumRuleDetailPageDestination> { entry ->
            val args = entry.toRoute<ForumRuleDetailPageDestination>()
            ForumRuleDetailPage(forumId = args.forumId, navigator = navigator)
        }
        composable<ForumSearchPostPageDestination> { entry ->
            val args = entry.toRoute<ForumSearchPostPageDestination>()
            ForumSearchPostPage(
                forumName = args.forumName,
                forumId = args.forumId,
                navigator = navigator,
            )
        }
        composable<HistoryPageDestination>(
            deepLinks = listOf(navDeepLink { uriPattern = "tblite://history" }),
        ) {
            HistoryPage(navigator = navigator)
        }
        composable<HotTopicDetailPageDestination> { entry ->
            val args = entry.toRoute<HotTopicDetailPageDestination>()
            HotTopicDetailPage(
                topicId = args.topicId,
                topicName = args.topicName,
                navigator = navigator,
            )
        }
        composable<HotTopicListPageDestination> {
            HotTopicListPage(navigator = navigator)
        }
        composable<LoginPageDestination> {
            LoginPage(navigator = navigator)
        }
        composable<HotPageDestination> {
            HotPage()
        }
        composable<NotificationsPageDestination>(
            deepLinks = listOf(
                navDeepLink { uriPattern = "tblite://notifications/{initialTab}" },
                navDeepLink { uriPattern = "tblite://notifications" },
            ),
        ) { entry ->
            val args = entry.toRoute<NotificationsPageDestination>()
            NotificationsPage(navigator = navigator, initialTab = args.initialTab)
        }
        dialog<ReplyPageDestination>(
            dialogProperties = TiebaNavHostDefaults.BottomSheetDialogProperties,
        ) { entry ->
            val args = entry.toRoute<ReplyPageDestination>()
            ReplyPage(
                navigator = navigator,
                forumId = args.forumId,
                forumName = args.forumName,
                threadId = args.threadId,
                postId = args.postId,
                subPostId = args.subPostId,
                replyUserId = args.replyUserId,
                replyUserName = args.replyUserName,
                replyUserPortrait = args.replyUserPortrait,
                tbs = args.tbs,
            )
        }
        composable<SearchPageDestination>(
            deepLinks = listOf(navDeepLink { uriPattern = "tblite://search" }),
        ) {
            SearchPage(navigator = navigator)
        }
        composable<SettingsPageDestination> {
            SettingsPage(navigator = navigator)
        }
        composable<AboutPageDestination> {
            AboutPage(navigator = navigator)
        }
        composable<AccountManagePageDestination> {
            AccountManagePage(navigator = navigator)
        }
        composable<BlockSettingsPageDestination> {
            BlockSettingsPage(navigator = navigator)
        }
        composable<BlockListPageDestination> {
            BlockListPage(navigator = navigator)
        }
        composable<CustomSettingsPageDestination> {
            CustomSettingsPage(navigator = navigator)
        }
        composable<HabitSettingsPageDestination> {
            HabitSettingsPage(navigator = navigator)
        }
        composable<MoreSettingsPageDestination> {
            MoreSettingsPage(navigator = navigator)
        }
        composable<OKSignSettingsPageDestination> {
            OKSignSettingsPage(navigator = navigator)
        }
        composable<AppThemePageDestination> {
            AppThemePage(navigator = navigator)
        }
        composable<SubPostsPageDestination> { entry ->
            val args = entry.toRoute<SubPostsPageDestination>()
            SubPostsPage(
                navigator = navigator,
                threadId = args.threadId,
                forumId = args.forumId,
                postId = args.postId,
                subPostId = args.subPostId,
                loadFromSubPost = args.loadFromSubPost,
            )
        }
        dialog<SubPostsSheetPageDestination>(
            dialogProperties = TiebaNavHostDefaults.BottomSheetDialogProperties,
        ) { entry ->
            val args = entry.toRoute<SubPostsSheetPageDestination>()
            SubPostsSheetPage(
                navigator = navigator,
                threadId = args.threadId,
                forumId = args.forumId,
                postId = args.postId,
                subPostId = args.subPostId,
                loadFromSubPost = args.loadFromSubPost,
            )
        }
        composable<ThreadPageDestination>(
            typeMap = threadTypeMap,
            deepLinks = listOf(navDeepLink { uriPattern = "tblite://thread/{threadId}" }),
        ) { entry ->
            val args = entry.toRoute<ThreadPageDestination>()
            ThreadPage(
                threadId = args.threadId,
                navigator = navigator,
                forumId = args.forumId,
                postId = args.postId,
                seeLz = args.seeLz,
                sortType = args.sortType,
                from = args.from,
                extra = args.extra,
                threadInfo = args.threadInfo,
                scrollToReply = args.scrollToReply,
            )
        }
        composable<ThreadSnapshotPageDestination>(
            deepLinks = listOf(navDeepLink { uriPattern = "tblite://thread_snapshot/{threadId}" }),
        ) { entry ->
            val args = entry.toRoute<ThreadSnapshotPageDestination>()
            ThreadSnapshotPage(navigator = navigator, threadId = args.threadId)
        }
        composable<ThreadStorePageDestination>(
            deepLinks = listOf(navDeepLink { uriPattern = "tblite://favorite" }),
        ) {
            ThreadStorePage(navigator = navigator)
        }
        composable<UserProfilePageDestination> { entry ->
            val args = entry.toRoute<UserProfilePageDestination>()
            UserProfilePage(uid = args.uid, navigator = navigator)
        }
        composable<WebViewPageDestination> { entry ->
            val args = entry.toRoute<WebViewPageDestination>()
            WebViewPage(initialUrl = args.initialUrl, navigator = navigator)
        }
    }
}
