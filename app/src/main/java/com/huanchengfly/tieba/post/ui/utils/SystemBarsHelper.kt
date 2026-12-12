package com.huanchengfly.tieba.post.ui.utils

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.annotation.ColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.huanchengfly.tieba.post.utils.ThemeUtil
import kotlin.math.max
import kotlin.math.pow

/**
 * Native AndroidX replacement for the former accompanist `SystemUiController` and the legacy
 * `ImmersionBar` library. Everything here is built on [WindowCompat] and
 * [WindowInsetsControllerCompat].
 */
object SystemBarsHelper {
    /** Alpha of the black scrim used when a platform cannot render dark system bar icons. */
    const val LIGHT_CONTENT_SCRIM_ALPHA = 0.3f

    private const val LIGHT_COLOR_LUMINANCE_THRESHOLD = 0.5f

    /** Dark status bar icons are available since API 23. */
    val isDarkStatusIconsSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M

    /** Dark navigation bar icons are available since API 26. */
    val isDarkNavigationIconsSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    // region Pure helpers (JVM testable)

    /** WCAG relative luminance of [color] in `0f..1f`, ignoring alpha. */
    fun relativeLuminance(@ColorInt color: Int): Float {
        fun linearize(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }

        val r = linearize((color shr 16) and 0xFF)
        val g = linearize((color shr 8) and 0xFF)
        val b = linearize(color and 0xFF)
        return (0.2126 * r + 0.7152 * g + 0.0722 * b).toFloat()
    }

    /** Whether [color] is light enough to require dark foreground icons. */
    fun isLightColor(@ColorInt color: Int): Boolean =
        relativeLuminance(color) > LIGHT_COLOR_LUMINANCE_THRESHOLD

    /**
     * Returns the color that should actually be applied to a system bar. When dark icons are
     * requested but unsupported by the platform, a black scrim is composited over [color] so the
     * (light) icons stay readable.
     */
    @ColorInt
    fun resolveBarColor(
        @ColorInt color: Int,
        darkIcons: Boolean,
        darkIconsSupported: Boolean,
    ): Int = if (darkIcons && !darkIconsSupported) compositeBlackScrim(color) else color

    /** Source-over composites a black scrim of [LIGHT_CONTENT_SCRIM_ALPHA] on top of [color]. */
    @ColorInt
    fun compositeBlackScrim(@ColorInt color: Int): Int {
        val scrimAlpha = LIGHT_CONTENT_SCRIM_ALPHA
        val dstAlpha = ((color ushr 24) and 0xFF) / 255f
        val outAlpha = scrimAlpha + dstAlpha * (1f - scrimAlpha)

        fun channel(shift: Int): Int {
            val dst = ((color shr shift) and 0xFF) / 255f
            val out = dst * dstAlpha * (1f - scrimAlpha) / outAlpha
            return (out * 255f + 0.5f).toInt().coerceIn(0, 255)
        }

        val a = (outAlpha * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (a shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    // endregion

    // region Window level helpers

    /** Lays the window out behind the system bars and drops the forced contrast scrims. */
    @Suppress("DEPRECATION")
    fun enableEdgeToEdge(window: Window) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.clearFlags(
            WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
    }

    @Suppress("DEPRECATION")
    fun applyStatusBar(window: Window, @ColorInt color: Int, darkIcons: Boolean) {
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars =
            darkIcons
        window.statusBarColor = resolveBarColor(color, darkIcons, isDarkStatusIconsSupported)
    }

    @Suppress("DEPRECATION")
    fun applyNavigationBar(
        window: Window,
        @ColorInt color: Int,
        darkIcons: Boolean,
        contrastEnforced: Boolean = false,
    ) {
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightNavigationBars =
            darkIcons
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = contrastEnforced
        }
        window.navigationBarColor = resolveBarColor(color, darkIcons, isDarkNavigationIconsSupported)
    }

    /**
     * Fully transparent bars drawn over the content (used by the translucent theme). The default
     * insets handling of the views is restored so layouts can use `fitsSystemWindows` themselves.
     */
    fun applyTransparentBars(
        window: Window,
        darkStatusIcons: Boolean = ThemeUtil.isStatusBarFontDark(),
        darkNavigationIcons: Boolean = ThemeUtil.isNavigationBarFontDark(),
    ) {
        enableEdgeToEdge(window)
        applyStatusBar(window, android.graphics.Color.TRANSPARENT, darkIcons = darkStatusIcons)
        applyNavigationBar(window, android.graphics.Color.TRANSPARENT, darkIcons = darkNavigationIcons)
        val decor = window.decorView
        ViewCompat.setOnApplyWindowInsetsListener(decor, null)
        window.findViewById<View>(android.R.id.content)?.setPadding(0, 0, 0, 0)
        ViewCompat.requestApplyInsets(decor)
    }

    /**
     * Colored bars with the content laid out between them (the classic non edge-to-edge look)
     * for legacy View based activities. The content is padded by the system bar / IME insets and
     * the padding area is painted with the bar colors, so the result is identical on API 35+
     * where `Window.setStatusBarColor` / `setNavigationBarColor` are no longer honored.
     */
    fun applyOpaqueBars(
        window: Window,
        @ColorInt statusBarColor: Int,
        darkStatusIcons: Boolean,
        @ColorInt navigationBarColor: Int,
        darkNavigationIcons: Boolean,
        @ColorInt contentColor: Int,
    ) {
        enableEdgeToEdge(window)
        applyStatusBar(window, statusBarColor, darkStatusIcons)
        applyNavigationBar(window, navigationBarColor, darkNavigationIcons)

        val decor = window.decorView
        val background = SystemBarsBackgroundDrawable(statusBarColor, navigationBarColor, contentColor)
        ViewCompat.setOnApplyWindowInsetsListener(decor) { view, insets ->
            // Keep the platform handling (system bar background views) of the decor view.
            val handled = ViewCompat.onApplyWindowInsets(view, insets)
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottom = max(bars.bottom, ime.bottom)
            window.findViewById<View>(android.R.id.content)?.let { content ->
                content.setPadding(bars.left, bars.top, bars.right, bottom)
                if (content.background !== background) {
                    content.background = background
                }
            }
            background.setInsets(bars.top, bars.bottom)
            handled.inset(
                bars.left.coerceAtLeast(0),
                bars.top.coerceAtLeast(0),
                bars.right.coerceAtLeast(0),
                bottom.coerceAtLeast(0),
            )
        }
        ViewCompat.requestApplyInsets(decor)
    }

    // endregion
}

/**
 * Paints the content color with the status / navigation bar colors in the inset areas that the
 * content view reserves via padding.
 */
private class SystemBarsBackgroundDrawable(
    @ColorInt private val statusBarColor: Int,
    @ColorInt private val navigationBarColor: Int,
    @ColorInt private val contentColor: Int,
) : Drawable() {
    private val paint = Paint()
    private var topInset = 0
    private var bottomInset = 0

    fun setInsets(top: Int, bottom: Int) {
        if (top == topInset && bottom == bottomInset) return
        topInset = top
        bottomInset = bottom
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        paint.color = contentColor
        canvas.drawRect(b, paint)
        if (topInset > 0) {
            paint.color = statusBarColor
            canvas.drawRect(
                b.left.toFloat(),
                b.top.toFloat(),
                b.right.toFloat(),
                (b.top + topInset).toFloat(),
                paint
            )
        }
        if (bottomInset > 0) {
            paint.color = navigationBarColor
            canvas.drawRect(
                b.left.toFloat(),
                (b.bottom - bottomInset).toFloat(),
                b.right.toFloat(),
                b.bottom.toFloat(),
                paint
            )
        }
    }

    override fun setAlpha(alpha: Int) {
        // Bar colors are always applied as-is; drawable level alpha is intentionally unsupported.
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
