package com.huanchengfly.tieba.post.ui.page.forum.detail

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.protos.BawuRoleDes
import com.huanchengfly.tieba.post.api.models.protos.LevelInfo
import com.huanchengfly.tieba.post.api.models.protos.RecommendForumInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.getBawuInfo.GetBawuInfoResponse
import com.huanchengfly.tieba.post.api.models.protos.getForumDetail.GetForumDetailResponse
import com.huanchengfly.tieba.post.api.models.protos.getLevelInfo.GetLevelInfoResponse
import com.huanchengfly.tieba.post.api.models.protos.getMemberInfo.GetMemberInfoResponse
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.arch.wrapImmutable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

@HiltViewModel
class ForumDetailViewModel @Inject constructor() :
    BaseViewModel<ForumDetailUiIntent, ForumDetailPartialChange, ForumDetailUiState, UiEvent>() {
    override fun createInitialState(): ForumDetailUiState = ForumDetailUiState()

    override fun createPartialChangeProducer(): PartialChangeProducer<ForumDetailUiIntent, ForumDetailPartialChange, ForumDetailUiState> =
        ForumDetailPartialChangeProducer

    private object ForumDetailPartialChangeProducer :
        PartialChangeProducer<ForumDetailUiIntent, ForumDetailPartialChange, ForumDetailUiState> {
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun toPartialChangeFlow(intentFlow: Flow<ForumDetailUiIntent>): Flow<ForumDetailPartialChange> =
            intentFlow.filterIsInstance<ForumDetailUiIntent.Load>()
                .flatMapLatest { intent ->
                    merge(
                        intent.producePrimaryPartialChange(),
                        intent.produceLevelInfoPartialChange(),
                        intent.produceBawuInfoPartialChange(),
                        intent.produceMemberInfoPartialChange(),
                    )
                }

        private fun ForumDetailUiIntent.Load.producePrimaryPartialChange(): Flow<ForumDetailPartialChange> =
            TiebaApi.getInstance()
                .getForumDetailFlow(forumId)
                .map<GetForumDetailResponse, ForumDetailPartialChange> {
                    val forumInfo = it.data_?.forum_info
                    checkNotNull(forumInfo) { "forumInfo is null" }
                    ForumDetailPartialChange.Load.Success(forumInfo)
                }
                .onStart { emit(ForumDetailPartialChange.Load.Start) }
                .catch { emit(ForumDetailPartialChange.Load.Failure(it)) }

        private fun ForumDetailUiIntent.Load.produceLevelInfoPartialChange(): Flow<ForumDetailPartialChange> =
            TiebaApi.getInstance()
                .getLevelInfoFlow(forumId)
                .map<GetLevelInfoResponse, ForumDetailPartialChange> { response ->
                    val data = response.data_
                    ForumDetailPartialChange.LoadLevelInfo.Success(
                        levelList = data?.level_info.orEmpty(),
                        userLevel = data?.user_level ?: 0,
                        userLevelName = data?.level_name.orEmpty(),
                        isLike = data?.is_like == 1,
                    )
                }
                .catch { /* Secondary section failure must not disrupt primary forum detail */ }

        private fun ForumDetailUiIntent.Load.produceBawuInfoPartialChange(): Flow<ForumDetailPartialChange> =
            TiebaApi.getInstance()
                .getBawuInfoFlow(forumId)
                .map<GetBawuInfoResponse, ForumDetailPartialChange> { response ->
                    val groups = response.data_?.bawu_team_info?.bawu_team_list.orEmpty()
                    ForumDetailPartialChange.LoadBawuInfo.Success(bawuGroups = groups)
                }
                .catch { /* Secondary section failure must not disrupt primary forum detail */ }

        private fun ForumDetailUiIntent.Load.produceMemberInfoPartialChange(): Flow<ForumDetailPartialChange> =
            TiebaApi.getInstance()
                .getMemberInfoFlow(forumId)
                .map<GetMemberInfoResponse, ForumDetailPartialChange> { response ->
                    val gods = response.data_?.member_god_info?.forum_god_list.orEmpty()
                    ForumDetailPartialChange.LoadMemberInfo.Success(forumGods = gods)
                }
                .catch { /* Secondary section failure must not disrupt primary forum detail */ }
    }
}

sealed interface ForumDetailUiIntent : UiIntent {
    data class Load(val forumId: Long) : ForumDetailUiIntent
}

sealed interface ForumDetailPartialChange : PartialChange<ForumDetailUiState> {
    sealed class Load : ForumDetailPartialChange {
        override fun reduce(oldState: ForumDetailUiState): ForumDetailUiState = when (this) {
            Start -> oldState.copy(
                isLoading = true,
            )

            is Success -> oldState.copy(
                isLoading = false,
                error = null,
                forumInfo = forumInfo.wrapImmutable()
            )

            is Failure -> oldState.copy(
                isLoading = false,
                error = error.wrapImmutable()
            )
        }

        data object Start : Load()

        data class Success(val forumInfo: RecommendForumInfo) : Load()

        data class Failure(val error: Throwable) : Load()
    }

    sealed class LoadLevelInfo : ForumDetailPartialChange {
        override fun reduce(oldState: ForumDetailUiState): ForumDetailUiState = when (this) {
            is Success -> oldState.copy(
                levelList = levelList.toImmutableList(),
                userLevel = userLevel,
                userLevelName = userLevelName,
                isLike = isLike,
            )
        }

        data class Success(
            val levelList: List<LevelInfo>,
            val userLevel: Int,
            val userLevelName: String,
            val isLike: Boolean,
        ) : LoadLevelInfo()
    }

    sealed class LoadBawuInfo : ForumDetailPartialChange {
        override fun reduce(oldState: ForumDetailUiState): ForumDetailUiState = when (this) {
            is Success -> oldState.copy(
                bawuGroups = bawuGroups
                    .filter { it.role_info.isNotEmpty() }
                    .toImmutableList()
            )
        }

        data class Success(
            val bawuGroups: List<BawuRoleDes>,
        ) : LoadBawuInfo()
    }

    sealed class LoadMemberInfo : ForumDetailPartialChange {
        override fun reduce(oldState: ForumDetailUiState): ForumDetailUiState = when (this) {
            is Success -> oldState.copy(
                forumGods = forumGods.toImmutableList()
            )
        }

        data class Success(
            val forumGods: List<User>,
        ) : LoadMemberInfo()
    }
}

@Immutable
data class ForumDetailUiState(
    val isLoading: Boolean = true,
    val error: ImmutableHolder<Throwable>? = null,

    val forumInfo: ImmutableHolder<RecommendForumInfo>? = null,
    val levelList: ImmutableList<LevelInfo> = persistentListOf(),
    val userLevel: Int = 0,
    val userLevelName: String = "",
    val isLike: Boolean = false,
    val bawuGroups: ImmutableList<BawuRoleDes> = persistentListOf(),
    val forumGods: ImmutableList<User> = persistentListOf(),
) : UiState