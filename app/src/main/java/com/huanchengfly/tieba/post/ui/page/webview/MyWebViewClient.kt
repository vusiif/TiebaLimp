package com.huanchengfly.tieba.post.ui.page.webview

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.components.dialogs.PermissionDialog
import com.huanchengfly.tieba.post.models.PermissionBean
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.ui.page.destinations.ForumPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.widgets.compose.AccompanistWebViewClient
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.ramcosta.composedestinations.navigation.DestinationsNavigator

open class MyWebViewClient(
    protected val nativeNavigator: DestinationsNavigator? = null,
) : AccompanistWebViewClient() {
    val context: Context
        get() = state.webView?.context ?: App.INSTANCE

    private fun interceptWebViewRequest(
        webView: WebView,
        request: WebResourceRequest,
    ): Boolean {
        val newUri = request.url
        if (newUri.toString().equals("about:blank", ignoreCase = true)) return false
        val scheme = newUri.scheme?.lowercase() ?: return false
        if (scheme == "file" || scheme == "content" || scheme == "javascript" || scheme == "data") {
            return true
        }
        val isHttp = isSafeHttpScheme(scheme)
        if (!isHttp) {
            val currentUri = webView.url?.toUri()
            val currentHost = currentUri?.host
            if (currentHost != null) {
                launchThirdPartyApp(newUri, currentHost)
            }
            return true
        }
        val host = newUri.host?.lowercase() ?: return false
        val path = newUri.path?.lowercase() ?: return false
        val isTieba = isTiebaHost(host)
        val isInternal = isInternalHost(host)
        return when {
            isTieba -> {
                if (path == "/f" || path == "/mo/q/m") {
                    val forumName =
                        newUri.getQueryParameter("kw") ?: newUri.getQueryParameter("word")
                    val threadId = newUri.getQueryParameter("kz")?.toLongOrNull()
                    if (threadId != null) {
                        nativeNavigator?.navigate(
                            ThreadPageDestination(threadId)
                        )
                        true
                    } else if (forumName != null) {
                        nativeNavigator?.navigate(
                            ForumPageDestination(forumName)
                        )
                        true
                    } else false
                } else if (path.startsWith("/p/")) {
                    val threadId = path.substring(3).toLongOrNull()
                    if (threadId != null) {
                        nativeNavigator?.navigate(
                            ThreadPageDestination(threadId)
                        )
                        true
                    } else false
                } else false
            }

            !isInternal -> {
                if (context.appPreferences.useWebView)
                    false
                else {
                    if (context.appPreferences.useCustomTabs) {
                        runCatching {
                            CustomTabsIntent.Builder()
                                .setShowTitle(true)
                                .setDefaultColorSchemeParams(
                                    CustomTabColorSchemeParams.Builder()
                                        .setToolbarColor(
                                            ThemeUtils.getColorByAttr(
                                                context,
                                                R.attr.colorToolbar
                                            )
                                        )
                                        .setNavigationBarColor(
                                            ThemeUtils.getColorByAttr(
                                                context,
                                                R.attr.colorNavBar
                                            )
                                        )
                                        .setNavigationBarDividerColor(
                                            ThemeUtils.getColorByAttr(
                                                context,
                                                R.attr.colorDivider
                                            )
                                        )
                                        .build()
                                    )
                                .build()
                                .launchUrl(context, newUri)
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        newUri
                                    ).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                )
                            }
                        }
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    newUri
                                ).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            )
                        }
                    }
                    true
                }
            }

            else -> false
        }
    }

    private fun launchThirdPartyApp(
        intent: Intent,
        host: String,
    ) {
        if (intent.action != Intent.ACTION_VIEW) return
        val ownPackageName = context.packageName
        if (intent.`package`?.equals(ownPackageName, ignoreCase = true) == true) return
        val resolves = context.packageManager.queryIntentActivities(intent, 0)
        val externalResolves = resolves.filter { resolveInfo ->
            val pkg = resolveInfo.activityInfo?.packageName
            !pkg.isNullOrBlank() && !pkg.equals(ownPackageName, ignoreCase = true)
        }
        if (externalResolves.isEmpty()) return
        val appName = if (externalResolves.size == 1) {
            externalResolves[0].loadLabel(context.packageManager)
        } else {
            context.getString(R.string.name_multi_app)
        }
        val permissionKey = buildExternalLaunchPermissionKey(
            host = host,
            scheme = intent.scheme,
            targetPackage = intent.`package`,
            resolvedPackages = externalResolves.mapNotNull { it.activityInfo?.packageName },
        )
        val launchIntent: Intent = if (externalResolves.size == 1) {
            Intent(intent).setPackage(externalResolves[0].activityInfo.packageName)
        } else {
            val ownComponents = resolves
                .mapNotNull { info ->
                    val ai = info.activityInfo ?: return@mapNotNull null
                    if (ai.packageName.equals(ownPackageName, ignoreCase = true)) {
                        android.content.ComponentName(ai.packageName, ai.name)
                    } else {
                        null
                    }
                }
                .toTypedArray()
            Intent.createChooser(intent, appName).apply {
                if (ownComponents.isNotEmpty()) {
                    putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ownComponents)
                }
            }
        }
        PermissionDialog(
            context,
            PermissionBean(
                PermissionDialog.CustomPermission.PERMISSION_START_APP,
                permissionKey,
                context.getString(R.string.title_start_app_permission, host, appName),
                R.drawable.ic_round_exit_to_app
            )
        )
            .setOnGrantedCallback { runCatching { context.startActivity(launchIntent) } }
            .show()
    }

    private fun launchThirdPartyApp(
        uri: Uri,
        host: String,
    ) {
        if (uri.scheme.equals("intent", ignoreCase = true)) {
            val sanitizedIntent = sanitizeExternalIntent(uri.toString(), context.packageName) ?: return
            launchThirdPartyApp(sanitizedIntent, host)
        } else {
            launchThirdPartyApp(
                Intent(Intent.ACTION_VIEW, uri)
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                host
            )
        }
    }

    open fun injectCookies(url: String) {
        if (!isSafeHttpUrl(url)) return
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        if (!uri.scheme.equals("https", ignoreCase = true)) return
        val host = uri.host?.lowercase() ?: return
        val isTrustedCookieHost = isInternalHost(host) || matchesHostOrSubdomain(host, "passport.baidu.com")
        if (!isTrustedCookieHost) return

        val cookieStr = CookieManager.getInstance().getCookie(url) ?: ""
        val cookies = AccountUtil.parseCookie(cookieStr)
        val BDUSS = cookies["BDUSS"]
        val currentAccountBDUSS = AccountUtil.getBduss()
        if (currentAccountBDUSS != null && BDUSS != currentAccountBDUSS) {
            CookieManager.getInstance()
                .setCookie(url, AccountUtil.getBdussCookie(currentAccountBDUSS))
        }
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        injectCookies(url ?: "")
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest?): Boolean {
        if (request == null) return false
        return interceptWebViewRequest(view, request)
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        if (request != null) {
            val intercepted = WebResourceInterceptor.intercept(request)
            if (intercepted != null) {
                return intercepted
            }
        }
        return super.shouldInterceptRequest(view, request)
    }
}
