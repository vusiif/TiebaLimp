package com.huanchengfly.tieba.post.activities

import android.graphics.Color
import androidx.annotation.ColorInt

object TranslucentThemeColorUtil {
    fun argbToHexString(alpha: Int, red: Int, green: Int, blue: Int): String {
        val hr = Integer.toHexString(red)
        val hg = Integer.toHexString(green)
        val hb = Integer.toHexString(blue)
        val ha = Integer.toHexString(alpha)
        return "#" + fixHexString(ha) + fixHexString(hr) + fixHexString(hg) + fixHexString(hb)
    }

    private fun fixHexString(string: String): String {
        var hexStr = string
        if (hexStr.isEmpty()) {
            hexStr = "00"
        }
        if (hexStr.length == 1) {
            hexStr = "0$hexStr"
        }
        if (hexStr.length > 2) {
            hexStr = hexStr.substring(0, 2)
        }
        return hexStr
    }

    fun colorToHexString(@ColorInt color: Int): String {
        return argbToHexString(
            Color.alpha(color),
            Color.red(color),
            Color.green(color),
            Color.blue(color),
        )
    }
}
