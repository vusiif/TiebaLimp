package com.huanchengfly.tieba.post.ui.page.login

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.ui.page.webview.MyWebViewClient
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.AccountUtil.parseCookie
import com.huanchengfly.tieba.post.utils.ClientUtils
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

private val isSavingAccount = AtomicBoolean(false)

fun saveAccountAndFinish(
    context: Context,
    coroutineScope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    navigator: DestinationsNavigator?,
    bduss: String,
    sToken: String,
    cookieStr: String,
    baiduId: String? = null,
    onSuccess: (() -> Unit)? = null,
    onFailure: ((String) -> Unit)? = null,
) {
    if (!isSavingAccount.compareAndSet(false, true)) {
        return
    }
    val job = try {
        coroutineScope.launch {
            if (!baiduId.isNullOrEmpty() && ClientUtils.baiduId.isNullOrEmpty()) {
                ClientUtils.saveBaiduId(context, baiduId)
            }
            val loadingSnackbarJob = launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.text_please_wait),
                    duration = SnackbarDuration.Indefinite
                )
            }

            fun dismissLoadingSnackbar() {
                loadingSnackbarJob.cancel()
                snackbarHostState.currentSnackbarData?.dismiss()
            }

            val defaultFailMsg = context.getString(R.string.text_login_failed_default)
            val errorMsg: String? = try {
                val account = AccountUtil.fetchAccountFlow(
                    bduss = bduss,
                    sToken = sToken,
                    cookie = cookieStr,
                    persist = false
                ).firstOrNull()
                if (account == null) {
                    defaultFailMsg
                } else {
                    val switched = AccountUtil.saveAndSwitchAccount(context, account)
                    if (switched) null else defaultFailMsg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                context.getString(R.string.text_login_failed, e.getErrorMessage())
            } finally {
                dismissLoadingSnackbar()
            }

            if (errorMsg == null) {
                onSuccess?.invoke()
                val successSnackbarJob = launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.text_login_success),
                        duration = SnackbarDuration.Short
                    )
                }
                try {
                    delay(800L)
                } finally {
                    successSnackbarJob.cancel()
                    snackbarHostState.currentSnackbarData?.dismiss()
                }
                navigator?.navigateUp()
            } else {
                onFailure?.invoke(errorMsg)
                snackbarHostState.showSnackbar(errorMsg, duration = SnackbarDuration.Short)
            }
        }
    } catch (t: Throwable) {
        isSavingAccount.set(false)
        throw t
    }
    job.invokeOnCompletion {
        isSavingAccount.set(false)
    }
}

class LoginWebViewClient(
    nativeNavigator: DestinationsNavigator? = null,
    val coroutineScope: CoroutineScope,
    val snackbarHostState: SnackbarHostState,
) : MyWebViewClient(nativeNavigator) {
    private var isLoadingAccount = false

    override fun injectCookies(url: String) {}

    override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        if (url == null || isLoadingAccount) {
            return
        }
        val cookieStr = CookieManager.getInstance().getCookie(url) ?: return
        val cookies = parseCookie(cookieStr).mapKeys { it.key.uppercase() }
        val bduss = cookies["BDUSS"]
        val sToken = cookies["STOKEN"]
        val baiduId = cookies["BAIDUID"]
        if (url.startsWith("https://tieba.baidu.com/index/tbwise/") || url.startsWith("https://tiebac.baidu.com/index/tbwise/")) {
            if (bduss == null || sToken == null) {
                return
            }
            isLoadingAccount = true
            saveAccountAndFinish(
                context = context,
                coroutineScope = coroutineScope,
                snackbarHostState = snackbarHostState,
                navigator = nativeNavigator,
                bduss = bduss,
                sToken = sToken,
                cookieStr = cookieStr,
                baiduId = baiduId,
                onFailure = {
                    navigator.loadUrl(LOGIN_URL)
                    isLoadingAccount = false
                }
            )
        }
    }
}
