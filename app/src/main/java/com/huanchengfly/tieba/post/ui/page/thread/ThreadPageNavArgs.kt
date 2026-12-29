package com.huanchengfly.tieba.post.ui.page.thread

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * Sources for entering ThreadPage.
 */
object ThreadPageFrom {
    const val FROM_FORUM = "forum"
    const val FROM_STORE = "store_thread"
    const val FROM_PERSONALIZED = "personalized"
    const val FROM_HISTORY = "history"
}

/**
 * Extra payload passed to ThreadPage during navigation.
 */
@Immutable
@Serializable
sealed interface ThreadPageExtra

@Immutable
@Serializable
data object ThreadPageNoExtra : ThreadPageExtra

@Immutable
@Serializable
data class ThreadPageFromStoreExtra(
    val maxPid: Long,
    val maxFloor: Int,
) : ThreadPageExtra
