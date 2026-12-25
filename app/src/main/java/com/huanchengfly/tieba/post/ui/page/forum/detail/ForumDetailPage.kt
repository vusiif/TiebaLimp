package com.huanchengfly.tieba.post.ui.page.forum.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.protos.BawuRoleDes
import com.huanchengfly.tieba.post.api.models.protos.BawuRoleInfoPub
import com.huanchengfly.tieba.post.api.models.protos.LevelInfo
import com.huanchengfly.tieba.post.api.models.protos.PbContent
import com.huanchengfly.tieba.post.api.models.protos.RecommendForumInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.plainText
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.getOrNull
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.arch.wrapImmutable
import com.huanchengfly.tieba.post.ui.common.theme.compose.BebasFontFamily
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.TiebaLiteTheme
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.Chip
import com.huanchengfly.tieba.post.ui.widgets.compose.Container
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.HorizontalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import com.huanchengfly.tieba.post.utils.StringUtil
import com.huanchengfly.tieba.post.utils.StringUtil.getShortNumString
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private const val DEFAULT_COLLAPSED_LEVEL_COUNT = 6

@Destination<RootGraph>
@Composable
fun ForumDetailPage(
    forumId: Long,
    navigator: DestinationsNavigator,
    viewModel: ForumDetailViewModel = pageViewModel(),
) {
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(ForumDetailUiIntent.Load(forumId))
        viewModel.initialized = true
    }

    val isLoading by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::isLoading,
        initial = true
    )
    val error by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::error,
        initial = null
    )
    val forumInfo by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::forumInfo,
        initial = null
    )
    val levelList by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::levelList,
        initial = persistentListOf()
    )
    val userLevel by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::userLevel,
        initial = 0
    )
    val userLevelName by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::userLevelName,
        initial = ""
    )
    val isLike by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::isLike,
        initial = false
    )
    val bawuGroups by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::bawuGroups,
        initial = persistentListOf()
    )
    val forumGods by viewModel.uiState.collectPartialAsState(
        prop1 = ForumDetailUiState::forumGods,
        initial = persistentListOf()
    )

    val isEmpty by remember {
        derivedStateOf { forumInfo == null }
    }
    val isError by remember {
        derivedStateOf { error != null }
    }

    val onUserClick = remember(navigator) {
        { userId: Long ->
            if (userId > 0L) {
                navigator.navigate(UserProfilePageDestination(userId))
            }
        }
    }

    StateScreen(
        isEmpty = isEmpty,
        isError = isError,
        isLoading = isLoading,
        onReload = {
            viewModel.send(ForumDetailUiIntent.Load(forumId))
        },
        errorScreen = {
            ErrorScreen(error = error.getOrNull())
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        MyScaffold(
            topBar = {
                TitleCentredToolbar(
                    title = {
                        Text(text = stringResource(id = R.string.title_forum_info))
                    },
                    navigationIcon = {
                        BackNavigationIcon {
                            navigator.navigateUp()
                        }
                    }
                )
            }
        ) { paddingValues ->
            Container(modifier = Modifier.padding(paddingValues)) {
                forumInfo?.let {
                    ForumDetailContent(
                        forumInfo = it,
                        bawuGroups = bawuGroups,
                        levelList = levelList,
                        userLevel = userLevel,
                        userLevelName = userLevelName,
                        isLike = isLike,
                        forumGods = forumGods,
                        onUserClick = onUserClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ForumDetailContent(
    forumInfo: ImmutableHolder<RecommendForumInfo>,
    modifier: Modifier = Modifier,
    bawuGroups: ImmutableList<BawuRoleDes> = persistentListOf(),
    levelList: ImmutableList<LevelInfo> = persistentListOf(),
    userLevel: Int = 0,
    userLevelName: String = "",
    isLike: Boolean = false,
    forumGods: ImmutableList<User> = persistentListOf(),
    onUserClick: (Long) -> Unit = {},
) {
    val intro = remember(forumInfo) {
        forumInfo.get { content.plainText }
    }
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(
                data = forumInfo.get { avatar },
                size = Sizes.Medium,
                contentDescription = null,
            )
            Text(
                text = stringResource(id = R.string.title_forum, forumInfo.get { forum_name }),
                style = MaterialTheme.typography.titleLarge
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(color = ExtendedTheme.colors.chip)
                .padding(vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatCardItem(
                statNum = forumInfo.get { member_count },
                statText = stringResource(id = R.string.text_stat_follow)
            )
            HorizontalDivider(color = Color(if (ExtendedTheme.colors.isNightMode) 0xFF808080 else 0xFFDEDEDE))
            StatCardItem(
                statNum = forumInfo.get { thread_count },
                statText = stringResource(id = R.string.text_stat_threads)
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Chip(text = stringResource(id = R.string.title_forum_intro))
            Column {
                val slogan = forumInfo.get { slogan }
                if (slogan.isNotBlank()) {
                    Text(text = slogan, style = MaterialTheme.typography.bodyLarge)
                }
                if (intro.isNotBlank()) {
                    Text(text = intro, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (bawuGroups.isNotEmpty()) {
            BawuTeamSection(
                bawuGroups = bawuGroups,
                onUserClick = onUserClick,
            )
        }
        if (levelList.isNotEmpty()) {
            LevelInfoSection(
                levelList = levelList,
                userLevel = userLevel,
                userLevelName = userLevelName,
                isLike = isLike,
            )
        }
        if (forumGods.isNotEmpty()) {
            ForumGodsSection(
                forumGods = forumGods,
                onUserClick = onUserClick,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun BawuTeamSection(
    bawuGroups: ImmutableList<BawuRoleDes>,
    onUserClick: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Chip(text = stringResource(id = R.string.title_forum_bawu_team))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(color = ExtendedTheme.colors.chip)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            bawuGroups.forEach { group ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (group.role_name.isNotBlank()) {
                        Text(
                            text = group.role_name,
                            style = MaterialTheme.typography.bodySmall,
                            color = ExtendedTheme.colors.textSecondary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    group.role_info.forEach { member ->
                        BawuMemberRow(
                            member = member,
                            onClick = { onUserClick(member.user_id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BawuMemberRow(
    member: BawuRoleInfoPub,
    onClick: () -> Unit,
) {
    val displayName = remember(member.name_show, member.user_name) {
        member.name_show.ifBlank { member.user_name }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = member.user_id > 0L, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Avatar(
            data = StringUtil.getAvatarUrl(member.portrait),
            size = Sizes.Small,
            contentDescription = displayName,
        )
        Text(
            text = displayName,
            style = MaterialTheme.typography.bodyMedium,
            color = ExtendedTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (member.user_level > 0) {
            LevelBadge(level = member.user_level)
        }
    }
}

@Composable
private fun LevelBadge(
    level: Int,
    highlighted: Boolean = false,
) {
    val bgColor = if (highlighted) {
        ExtendedTheme.colors.primary
    } else {
        ExtendedTheme.colors.primary.copy(alpha = 0.14f)
    }
    val contentColor = if (highlighted) {
        ExtendedTheme.colors.onPrimary
    } else {
        ExtendedTheme.colors.primary
    }
    Text(
        text = "Lv.$level",
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = contentColor,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun LevelInfoSection(
    levelList: ImmutableList<LevelInfo>,
    userLevel: Int,
    userLevelName: String,
    isLike: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    val canExpand = levelList.size > DEFAULT_COLLAPSED_LEVEL_COUNT
    val visibleLevels = remember(levelList, expanded) {
        if (expanded || !canExpand) levelList else levelList.take(DEFAULT_COLLAPSED_LEVEL_COUNT)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Chip(text = stringResource(id = R.string.title_forum_level_info))
            if (isLike && userLevel > 0) {
                Text(
                    text = stringResource(
                        id = R.string.text_forum_current_level,
                        userLevel,
                        userLevelName
                    ),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ExtendedTheme.colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(100))
                        .background(ExtendedTheme.colors.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(color = ExtendedTheme.colors.chip)
                .animateContentSize()
                .padding(vertical = 6.dp)
        ) {
            visibleLevels.forEach { level ->
                val isCurrent = isLike && userLevel > 0 && level.id == userLevel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isCurrent) ExtendedTheme.colors.primary.copy(alpha = 0.10f)
                            else Color.Transparent
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LevelBadge(level = level.id, highlighted = isCurrent)
                    Text(
                        text = level.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCurrent) ExtendedTheme.colors.primary else ExtendedTheme.colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(id = R.string.text_forum_level_score, level.score),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCurrent) ExtendedTheme.colors.primary else ExtendedTheme.colors.textSecondary
                    )
                }
            }
            if (canExpand) {
                Text(
                    text = if (expanded) {
                        stringResource(id = R.string.text_forum_level_collapse)
                    } else {
                        stringResource(id = R.string.text_forum_level_expand, levelList.size)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = ExtendedTheme.colors.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun ForumGodsSection(
    forumGods: ImmutableList<User>,
    onUserClick: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Chip(text = stringResource(id = R.string.title_forum_god_list))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = forumGods,
                key = { user -> if (user.id > 0L) user.id else user.portrait.ifBlank { user.hashCode() } },
                contentType = { "ForumGod" }
            ) { user ->
                val displayName = remember(user.nameShow, user.name) {
                    user.nameShow.ifBlank { user.name }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .width(84.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(color = ExtendedTheme.colors.chip)
                        .clickable(enabled = user.id > 0L) { onUserClick(user.id) }
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                ) {
                    Avatar(
                        data = StringUtil.getAvatarUrl(user.portrait),
                        size = Sizes.Medium,
                        contentDescription = displayName,
                    )
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = ExtendedTheme.colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.StatCardItem(
    statNum: Int,
    statText: String,
) {
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = statNum.getShortNumString(),
            fontSize = 20.sp,
            fontFamily = BebasFontFamily,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = statText,
            fontSize = 12.sp,
            color = ExtendedTheme.colors.textSecondary
        )
    }
}

@Preview("ForumDetailPage", backgroundColor = 0xFFFFFFFF, showBackground = true)
@Composable
fun PreviewForumDetailPage() {
    TiebaLiteTheme {
        ForumDetailContent(
            forumInfo = RecommendForumInfo(
                forum_name = "minecraft",
                slogan = "位于百度贴吧的像素点之家",
                content = listOf(
                    PbContent(
                        type = 0,
                        text = "minecraft……",
                    )
                ),
                member_count = 2520287,
                thread_count = 31531580
            ).wrapImmutable(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}