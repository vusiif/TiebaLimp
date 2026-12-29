package com.huanchengfly.tieba.post.utils

import android.graphics.Color
import androidx.annotation.ColorInt
import androidx.annotation.FloatRange
import kotlin.math.max
import kotlin.math.min

object ColorUtils {
    @JvmStatic
    @JvmOverloads
    fun getDarkerColor(@ColorInt color: Int, i: Float = 0.1f): Int {
        return try {
            val hsv = FloatArray(3)
            Color.colorToHSV(color, hsv)
            hsv[1] = min(1.0f, max(0.0f, hsv[1] + i))
            hsv[2] = min(1.0f, max(0.0f, hsv[2] - i))
            Color.HSVToColor(hsv)
        } catch (_: Throwable) {
            val a = (color ushr 24) and 0xFF
            val r = max(0, (((color ushr 16) and 0xFF) * (1.0f - i)).toInt())
            val g = max(0, (((color ushr 8) and 0xFF) * (1.0f - i)).toInt())
            val b = max(0, ((color and 0xFF) * (1.0f - i)).toInt())
            (a shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    @JvmStatic
    fun greifyColor(@ColorInt color: Int, @FloatRange(from = 0.0, to = 1.0) sat: Float): Int {
        return try {
            val hsv = FloatArray(3)
            Color.colorToHSV(color, hsv)
            hsv[1] -= sat
            hsv[2] -= sat / 3f
            Color.HSVToColor(hsv)
        } catch (_: Throwable) {
            val a = (color ushr 24) and 0xFF
            val gray = ((((color ushr 16) and 0xFF) * 0.299f) +
                (((color ushr 8) and 0xFF) * 0.587f) +
                ((color and 0xFF) * 0.114f)).toInt()
            (a shl 24) or (gray shl 16) or (gray shl 8) or gray
        }
    }
}
