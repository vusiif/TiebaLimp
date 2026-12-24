package com.huanchengfly.tieba.post.utils

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import androidx.annotation.ColorInt
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.asDrawable
import com.github.panpf.sketch.request.ImageRequest
import com.github.panpf.sketch.request.ImageResult
import com.google.android.material.snackbar.Snackbar
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaException
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.dpToPxFloat
import com.huanchengfly.tieba.post.getBoolean
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.utils.ColorStateListUtils
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.WebViewPageDestination
import com.huanchengfly.tieba.post.ui.page.webview.isInternalHost
import com.huanchengfly.tieba.post.ui.page.webview.isSafeHttpScheme
import com.huanchengfly.tieba.post.ui.page.webview.matchesHostOrSubdomain
import com.huanchengfly.tieba.post.utils.Util.createSnackbar
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import java.net.URI
import java.net.URLDecoder

@JvmOverloads
fun getItemBackgroundDrawable(
    context: Context,
    position: Int,
    itemCount: Int,
    positionOffset: Int = 0,
    radius: Float = 8f.dpToPxFloat(),
    colors: IntArray = intArrayOf(R.color.default_color_card),
    ripple: Boolean = true
): Drawable {
    val realPos = position + positionOffset
    val maxPos = itemCount - 1 + positionOffset
    val shape = GradientDrawable().apply {
        color = ColorStateListUtils.createColorStateList(context, colors[realPos % colors.size])
        if (realPos == 0 && realPos == maxPos) {
            cornerRadius = radius
        } else if (realPos == 0) {
            cornerRadii = floatArrayOf(
                radius,
                radius,
                radius,
                radius,
                0f, 0f, 0f, 0f
            )
        } else if (realPos == maxPos) {
            cornerRadii = floatArrayOf(
                0f, 0f, 0f, 0f,
                radius,
                radius,
                radius,
                radius
            )
        } else {
            cornerRadius = 0f
        }
    }
    return if (ripple) {
        wrapRipple(
            Util.getColorByAttr(context, R.attr.colorControlHighlight, R.color.transparent),
            shape
        )
    } else {
        shape
    }
}

fun getRadiusDrawable(
    topLeftPx: Float = 0f,
    topRightPx: Float = 0f,
    bottomLeftPx: Float = 0f,
    bottomRightPx: Float = 0f,
    ripple: Boolean = false
): Drawable {
    val drawable = GradientDrawable().apply {
        color = ColorStateList.valueOf(Color.WHITE)
        cornerRadii = floatArrayOf(
            topLeftPx, topLeftPx,
            topRightPx, topRightPx,
            bottomRightPx, bottomRightPx,
            bottomLeftPx, bottomLeftPx
        )
    }
    return if (ripple)
        wrapRipple(
            Util.getColorByAttr(
                App.INSTANCE,
                R.attr.colorControlHighlight,
                R.color.transparent
            ), drawable
        )
    else drawable
}

fun getRadiusDrawable(
    radiusPx: Float = 0f,
    ripple: Boolean = false
): Drawable {
    return getRadiusDrawable(radiusPx, radiusPx, radiusPx, radiusPx, ripple)
}

fun wrapRipple(rippleColor: Int, drawable: Drawable): Drawable {
    return RippleDrawable(ColorStateList.valueOf(rippleColor), drawable, drawable)
}


@JvmOverloads
fun getIntermixedColorBackground(
    context: Context,
    position: Int,
    itemCount: Int,
    positionOffset: Int = 0,
    radius: Float = 8f.dpToPxFloat(),
    colors: IntArray = intArrayOf(R.color.default_color_card),
    ripple: Boolean = true
): Drawable {
    return getItemBackgroundDrawable(
        context,
        position,
        itemCount,
        positionOffset,
        radius,
        if (context.appPreferences.listItemsBackgroundIntermixed) {
            colors
        } else {
            intArrayOf(colors[0])
        },
        ripple
    )
}

internal const val MAX_LAUNCH_URL_REDIRECT_DEPTH = 5

internal fun isTrustedCheckUrlHost(host: String?): Boolean {
    return matchesHostOrSubdomain(host, "baidu.com") ||
        matchesHostOrSubdomain(host, "tieba.com")
}

private fun parseQueryParameter(rawQuery: String?, key: String): String? {
    if (rawQuery.isNullOrEmpty()) return null
    for (segment in rawQuery.split('&')) {
        if (segment.isEmpty()) continue
        val eqIdx = segment.indexOf('=')
        val rawName = if (eqIdx >= 0) segment.substring(0, eqIdx) else segment
        val name = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
        if (name == key) {
            if (eqIdx < 0) return ""
            val rawValue = segment.substring(eqIdx + 1)
            return runCatching { URLDecoder.decode(rawValue, "UTF-8") }.getOrDefault(rawValue)
        }
    }
    return null
}

internal fun unwrapLaunchUrl(
    url: String,
    maxDepth: Int = MAX_LAUNCH_URL_REDIRECT_DEPTH,
): String? {
    var current = url.trim()
    if (current.isEmpty()) return null
    val visited = HashSet<String>()
    var depth = 0
    while (true) {
        val withoutFragment = current.substringBefore('#')
        val basePart = withoutFragment.substringBefore('?')
        val rawQuery = withoutFragment.substringAfter('?', "")
        val parsed = runCatching { URI(basePart) }.getOrNull()
            ?: return if (depth == 0) current else null
        val scheme = parsed.scheme?.lowercase() ?: return null
        val host = parsed.host
        val path = parsed.path

        if (scheme == "tiebaclient") {
            if (host.isNullOrEmpty() || path == null) return null
            val action = parseQueryParameter(rawQuery, "action")
            if (action != "preview_file") {
                return current
            }
            if (depth >= maxDepth || !visited.add(current)) {
                return null
            }
            val realUrl = parseQueryParameter(rawQuery, "url")?.trim()
            if (realUrl.isNullOrEmpty()) return null
            current = realUrl
            depth++
            continue
        }

        if (isSafeHttpScheme(scheme) &&
            path == "/mo/q/checkurl" &&
            isTrustedCheckUrlHost(host)
        ) {
            if (depth >= maxDepth || !visited.add(current)) {
                return null
            }
            val realUrl = parseQueryParameter(rawQuery, "url")
                ?.replace("http://https://", "https://")
                ?.trim()
            if (realUrl.isNullOrEmpty()) return null
            current = realUrl
            depth++
            continue
        }

        return current
    }
}

fun launchUrl(
    context: Context,
    navigator: DestinationsNavigator,
    url: String,
) {
    val resolvedUrl = unwrapLaunchUrl(url) ?: return
    val uri = Uri.parse(resolvedUrl)
    val host = uri.host
    val path = uri.path
    val scheme = uri.scheme
    if (host == null || scheme == null || path == null) {
        return
    }
    if (scheme.equals("tiebaclient", ignoreCase = true)) {
        context.toastShort(R.string.toast_feature_unavailable)
        return
    }
    if (!path.contains("android_asset")) {
        if (!isSafeHttpScheme(scheme)) {
            return
        }
        if (host.equals("tieba.baidu.com", ignoreCase = true) && path.startsWith("/p/")) {
            val threadId = path.substring(3).toLongOrNull()
            if (threadId != null) {
                navigator.navigate(
                    ThreadPageDestination(threadId)
                )
            }
            return
        }
        val isTiebaLink = isInternalHost(host)
        if (isTiebaLink || context.appPreferences.useWebView) {
            navigator.navigate(
                WebViewPageDestination(resolvedUrl)
            )
        } else {
            if (context.appPreferences.useCustomTabs) {
                val intentBuilder = CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .setDefaultColorSchemeParams(
                        CustomTabColorSchemeParams.Builder()
                            .setToolbarColor(
                                ThemeUtils.getColorByAttr(
                                    context,
                                    R.attr.colorToolbar
                                )
                            )
                            .build()
                    )
                try {
                    intentBuilder.build().launchUrl(context, uri)
                } catch (e: ActivityNotFoundException) {
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        }
    }
}

fun showErrorSnackBar(view: View, throwable: Throwable) {
    val code = if (throwable is TiebaException) throwable.code else -1
    createSnackbar(
        view,
        view.context.getString(R.string.snackbar_error, code),
        Snackbar.LENGTH_LONG
    )
        .setAction(R.string.button_detail) {
            val stackTrace = throwable.stackTraceToString()
            DialogUtil.build(view.context)
                .setTitle(R.string.title_dialog_error_detail)
                .setMessage(stackTrace)
                .setPositiveButton(R.string.button_copy_detail) { _, _ ->
                    TiebaUtil.copyText(view.context, stackTrace)
                }
                .setNegativeButton(R.string.btn_close, null)
                .show()
        }
        .show()
}

fun calcStatusBarColorInt(context: Context, @ColorInt originColor: Int): Int {
    var darkerStatusBar = true
    val isToolbarPrimaryColor =
        context.dataStore.getBoolean(ThemeUtil.KEY_CUSTOM_TOOLBAR_PRIMARY_COLOR, false)
    if (!ThemeUtil.isTranslucentTheme() && !ThemeUtil.isNightMode() && !isToolbarPrimaryColor) {
        darkerStatusBar = false
    } else if (!context.dataStore.getBoolean("status_bar_darker", true)) {
        darkerStatusBar = false
    }
    return if (darkerStatusBar) ColorUtils.getDarkerColor(originColor) else originColor
}

val Context.powerManager: PowerManager
    get() = getSystemService(Context.POWER_SERVICE) as PowerManager

@SuppressLint("BatteryLife")
fun Context.requestIgnoreBatteryOptimizations() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            intent.data = Uri.parse("package:${packageName}")
            startActivity(intent)
        }
    }
}

fun Context.isIgnoringBatteryOptimizations(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        powerManager.isIgnoringBatteryOptimizations(packageName)
    } else {
        true
    }

suspend fun requestPinShortcut(
    context: Context,
    shortcutId: String,
    iconImageUri: String,
    label: String,
    shortcutIntent: Intent,
    onSuccess: () -> Unit = {},
    onFailure: (String) -> Unit = {}
) {
    if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        val imageResult = SingletonSketch.get(context).execute(ImageRequest(context, iconImageUri))
        if (imageResult is ImageResult.Success) {
            val bitmap = ImageUtil.drawableToBitmap(imageResult.image.asDrawable(context.resources))
            val shortcutInfo = ShortcutInfoCompat.Builder(context, shortcutId)
                .setIcon(IconCompat.createWithBitmap(bitmap))
                .setIntent(shortcutIntent)
                .setShortLabel(label)
                .build()
            val result = ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
            if (result) onSuccess() else onFailure(context.getString(R.string.launcher_not_support_pin_shortcut))
        } else {
            onFailure(context.getString(R.string.load_shortcut_icon_fail))
        }
    } else {
        onFailure(context.getString(R.string.launcher_not_support_pin_shortcut))
    }
}