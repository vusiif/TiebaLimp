package com.huanchengfly.tieba.post.ui.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Compose friendly facade over [WindowInsetsControllerCompat] and [SystemBarsHelper] that
 * replaces the deprecated accompanist `SystemUiController`.
 */
@Stable
class SystemBarsController(
    private val view: View,
    private val window: Window?,
) {
    private val insetsController: WindowInsetsControllerCompat? =
        window?.let { WindowCompat.getInsetsController(it, view) }

    var isStatusBarVisible: Boolean
        get() = ViewCompat.getRootWindowInsets(view)
            ?.isVisible(WindowInsetsCompat.Type.statusBars()) == true
        set(value) {
            if (value) {
                insetsController?.show(WindowInsetsCompat.Type.statusBars())
            } else {
                insetsController?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController?.hide(WindowInsetsCompat.Type.statusBars())
            }
        }

    var isNavigationBarVisible: Boolean
        get() = ViewCompat.getRootWindowInsets(view)
            ?.isVisible(WindowInsetsCompat.Type.navigationBars()) == true
        set(value) {
            if (value) {
                insetsController?.show(WindowInsetsCompat.Type.navigationBars())
            } else {
                insetsController?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController?.hide(WindowInsetsCompat.Type.navigationBars())
            }
        }

    var isSystemBarsVisible: Boolean
        get() = isStatusBarVisible || isNavigationBarVisible
        set(value) {
            if (value) {
                insetsController?.show(WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController?.hide(WindowInsetsCompat.Type.systemBars())
            }
        }

    fun setStatusBarColor(color: Color, darkIcons: Boolean) {
        val window = window ?: return
        SystemBarsHelper.applyStatusBar(window, color.toArgb(), darkIcons)
    }

    fun setNavigationBarColor(
        color: Color,
        darkIcons: Boolean,
        navigationBarContrastEnforced: Boolean = false,
    ) {
        val window = window ?: return
        SystemBarsHelper.applyNavigationBar(
            window = window,
            color = color.toArgb(),
            darkIcons = darkIcons,
            contrastEnforced = navigationBarContrastEnforced
        )
    }

    fun setSystemBarsColor(
        color: Color,
        darkIcons: Boolean,
        navigationBarContrastEnforced: Boolean = false,
    ) {
        setStatusBarColor(color, darkIcons)
        setNavigationBarColor(color, darkIcons, navigationBarContrastEnforced)
    }
}

@Composable
fun rememberSystemBarsController(): SystemBarsController {
    val view = LocalView.current
    val window = findWindow()
    return remember(view, window) { SystemBarsController(view, window) }
}

@Composable
private fun findWindow(): Window? =
    (LocalView.current.parent as? DialogWindowProvider)?.window
        ?: LocalView.current.context.findWindow()

private tailrec fun Context.findWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findWindow()
    else -> null
}
