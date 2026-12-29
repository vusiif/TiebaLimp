package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.components.ClipBoardForumLink
import com.huanchengfly.tieba.post.components.ClipBoardLink
import com.huanchengfly.tieba.post.components.ClipBoardThreadLink
import com.huanchengfly.tieba.post.repository.FrsPageRepository
import com.huanchengfly.tieba.post.repository.PbPageRepository
import com.huanchengfly.tieba.post.ui.page.forum.getSortType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

object QuickPreviewUtil {
    private fun isTiebaUrl(host: String?): Boolean {
        return host != null && (host.equals("wapp.baidu.com", ignoreCase = true) ||
                host.equals("tieba.baidu.com", ignoreCase = true) ||
                host.equals("tiebac.baidu.com", ignoreCase = true))
    }

    @JvmStatic
    fun isForumUrl(uri: Uri?): Boolean {
        if (uri == null || uri.host == null || uri.path == null) {
            return false
        }
        val path = uri.path
        val kw = uri.getQueryParameter("kw")
        val word = uri.getQueryParameter("word")
        return (path.equals("/f", ignoreCase = true) || path.equals(
            "/mo/q/m",
            ignoreCase = true
        )) && (kw != null || word != null)
    }

    @JvmStatic
    fun isThreadUrl(uri: Uri?): Boolean {
        if (uri == null || uri.host == null || uri.path == null) {
            return false
        }
        val path = uri.path
        val kz = uri.getQueryParameter("kz")
        return (path.equals("/f", ignoreCase = true) || path.equals(
            "/mo/q/m",
            ignoreCase = true
        )) &&
                kz != null || path!!.startsWith("/p/")
    }

    @JvmStatic
    fun getForumName(uri: Uri?): String? {
        if (uri == null || uri.host == null || uri.path == null) {
            return null
        }
        val path = uri.path
        val kw = uri.getQueryParameter("kw")
        val word = uri.getQueryParameter("word")
        if (path.equals("/f", ignoreCase = true) || path.equals("/mo/q/m", ignoreCase = true)) {
            if (kw != null) {
                return kw
            } else if (word != null) {
                return word
            }
        }
        return null
    }

    private fun getThreadPreviewInfoFlow(
        context: Context,
        link: ClipBoardThreadLink,
        lifeCycle: Lifecycle? = null,
    ): Flow<PreviewInfo> {
        val threadId = link.threadId.toLongOrNull() ?: return emptyFlow()
        return PbPageRepository
            .pbPage(threadId)
            .map {
                PreviewInfo(
                    clipBoardLink = link,
                    url = link.url,
                    title = it.data_?.thread?.title,
                    subtitle = context.getString(
                        R.string.subtitle_quick_preview_thread,
                        it.data_?.forum?.name,
                        it.data_?.thread?.replyNum?.toString()
                    ),
                    icon = Icon(StringUtil.getAvatarUrl(it.data_?.thread?.author?.portrait))
                )
            }
            .catch { it.printStackTrace() }
            .let { if (lifeCycle != null) it.flowWithLifecycle(lifeCycle) else it }
    }

    private fun getForumPreviewInfoFlow(
        context: Context,
        link: ClipBoardForumLink,
        lifeCycle: Lifecycle? = null,
    ): Flow<PreviewInfo> =
        FrsPageRepository.frsPage(link.forumName, 1, 1, getSortType(context, link.forumName))
            .map {
                PreviewInfo(
                    clipBoardLink = link,
                    url = link.url,
                    title = context.getString(
                        R.string.title_forum,
                        link.forumName
                    ),
                    subtitle = it.data_?.forum?.slogan,
                    icon = Icon(it.data_?.forum?.avatar)
                )
            }
            .catch { it.printStackTrace() }
            .let { if (lifeCycle != null) it.flowWithLifecycle(lifeCycle) else it }

    fun getPreviewInfoFlow(
        context: Context,
        clipBoardLink: ClipBoardLink,
        lifeCycle: Lifecycle? = null,
    ): Flow<PreviewInfo?> {
        val detailFlow = when (clipBoardLink) {
            is ClipBoardForumLink -> getForumPreviewInfoFlow(context, clipBoardLink, lifeCycle)
            is ClipBoardThreadLink -> getThreadPreviewInfoFlow(context, clipBoardLink, lifeCycle)
            else -> null
        }
        val flow = flowOf(
            PreviewInfo(
                clipBoardLink = clipBoardLink,
                url = clipBoardLink.url,
                title = clipBoardLink.url,
                subtitle = context.getString(R.string.subtitle_link),
                icon = Icon(R.drawable.ic_link)
            )
        )
        return listOfNotNull(flow, detailFlow).merge()
            .let { if (lifeCycle != null) it.flowWithLifecycle(lifeCycle) else it }
    }

    @Immutable
    data class PreviewInfo(
        val clipBoardLink: ClipBoardLink,
        val url: String? = null,
        val title: String? = null,
        val subtitle: String? = null,
        val icon: Icon? = null,
    )

    @Immutable
    data class Icon(
        val type: Int,
        val url: String? = null,
        @param:DrawableRes
        val res: Int = 0,
    ) {

        constructor(url: String?) : this(
            type = TYPE_URL,
            url = url
        )

        constructor(@DrawableRes res: Int) : this(
            type = TYPE_DRAWABLE_RES,
            res = res
        )

        companion object {
            const val TYPE_DRAWABLE_RES = 0
            const val TYPE_URL = 1
        }
    }
}