package com.huanchengfly.tieba.post.components

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import android.os.Bundle
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.MainActivityV2
import com.huanchengfly.tieba.post.activities.BaseActivity
import com.huanchengfly.tieba.post.arch.collectIn
import com.huanchengfly.tieba.post.utils.QuickPreviewUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.getClipBoardText
import com.huanchengfly.tieba.post.utils.getClipBoardTimestamp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.regex.Pattern

open class ClipBoardLink(
    val url: String,
)

class ClipBoardForumLink(
    url: String,
    val forumName: String,
) : ClipBoardLink(url)

class ClipBoardThreadLink(
    url: String,
    val threadId: String,
) : ClipBoardLink(url)

object ClipBoardLinkDetector : Application.ActivityLifecycleCallbacks {
    private val mutablePreviewInfoStateFlow = MutableStateFlow<QuickPreviewUtil.PreviewInfo?>(null)
    val previewInfoStateFlow
        get() = mutablePreviewInfoStateFlow.asStateFlow()

    private val URL_PATTERN: Pattern = Pattern.compile(
        "((http|https)://)(([a-zA-Z0-9._-]+\\.[a-zA-Z]{2,6})|([0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}))(:[0-9]{1,4})*(/[a-zA-Z0-9&%_./-~-]*)?"
    )

    @Volatile
    private var clipBoardHash: String? = null
    @Volatile
    private var lastTimestamp: Long = 0L
    @Volatile
    private var previewJob: Job? = null

    fun clearPreview() {
        previewJob?.cancel()
        previewJob = null
        mutablePreviewInfoStateFlow.value = null
    }

    private fun getClipBoardHash(): String {
        return "$clipBoardTimestamp"
    }

    private val clipBoard: String?
        get() {
            val timestamp = System.currentTimeMillis()
            return if (timestamp - lastTimestamp >= 10 * 1000L) {
                lastTimestamp = timestamp
                App.INSTANCE.getClipBoardText()
            } else {
                null
            }
        }

    private val clipBoardTimestamp: Long
        get() = App.INSTANCE.getClipBoardTimestamp()

    private fun isTiebaDomain(host: String?): Boolean {
        return host != null && (host.equals("wapp.baidu.com", ignoreCase = true) ||
                host.equals("tieba.baidu.com", ignoreCase = true) ||
                host.equals("tiebac.baidu.com", ignoreCase = true))
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        if (!activity.appPreferences.enableClipboardLinkDetect) {
            clearPreview()
            return
        }
        activity.window.decorView.post { checkClipBoard(activity) }
    }

    private val threadPathRegex = Regex("^/p/(\\d+)(?:/.*)?$")

    internal fun extractThreadIdFromPath(path: String?): String? {
        if (path.isNullOrEmpty()) return null
        val threadId = threadPathRegex.matchEntire(path)?.groupValues?.getOrNull(1) ?: return null
        return threadId.takeIf { it.toLongOrNull() != null }
    }

    internal fun parseLink(url: String): ClipBoardLink? {
        val uri = url.toUri()
        if (!isTiebaDomain(uri.host)) {
            return null
        }
        val path = uri.path
        return when {
            path.isNullOrEmpty() -> null
            path.startsWith("/p/") -> {
                val threadId = extractThreadIdFromPath(path)
                if (threadId != null) ClipBoardThreadLink(url, threadId) else ClipBoardLink(url)
            }
            path.equals("/f", ignoreCase = true) || path.equals("/mo/q/m", ignoreCase = true) -> {
                val kw = uri.getQueryParameter("kw")
                val word = uri.getQueryParameter("word")
                val kz = uri.getQueryParameter("kz")?.takeIf { it.toLongOrNull() != null }
                kw?.let { ClipBoardForumLink(url, it) }
                    ?: (word?.let { ClipBoardForumLink(url, it) }
                        ?: kz?.let { ClipBoardThreadLink(url, it) })
            }

            else -> ClipBoardLink(url)
        }
    }

    override fun onActivityResumed(activity: Activity) {}

    private fun checkClipBoard(activity: Activity) {
        val isEnabled = activity.appPreferences.enableClipboardLinkDetect
        checkClipBoard(
            isEnabled = isEnabled,
            isSupportedActivity = activity is BaseActivity,
            readClipBoardHash = ::getClipBoardHash,
            readClipBoardText = { clipBoard },
            onLinkDetected = { link ->
                if (activity is MainActivityV2) {
                    previewJob?.cancel()
                    previewJob = QuickPreviewUtil.getPreviewInfoFlow(
                        activity,
                        link,
                        activity.lifecycle
                    ).collectIn(activity) {
                        mutablePreviewInfoStateFlow.value = it
                    }
                }
            },
        )
    }

    internal fun checkClipBoard(
        isEnabled: Boolean,
        isSupportedActivity: Boolean,
        readClipBoardHash: () -> String,
        readClipBoardText: () -> String?,
        onLinkDetected: (ClipBoardLink) -> Unit,
    ) {
        if (!isEnabled) {
            clearPreview()
            return
        }
        if (!isSupportedActivity) return
        val currentHash = readClipBoardHash()
        if (clipBoardHash == currentHash) {
            mutablePreviewInfoStateFlow.value = null
            return
        }
        clipBoardHash = currentHash
        val clipBoardText = readClipBoardText()
        if (clipBoardText != null) {
            val matcher = URL_PATTERN.matcher(clipBoardText)
            if (matcher.find()) {
                val url = matcher.group()
                val link = parseLink(url)
                if (link != null) {
                    onLinkDetected(link)
                } else {
                    mutablePreviewInfoStateFlow.value = null
                }
            } else {
                mutablePreviewInfoStateFlow.value = null
            }
        } else {
            mutablePreviewInfoStateFlow.value = null
        }
    }

    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}