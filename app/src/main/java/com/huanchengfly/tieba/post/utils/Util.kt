package com.huanchengfly.tieba.post.utils

import android.content.Context
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.huanchengfly.tieba.post.utils.ColorUtils.greifyColor
import java.util.Calendar

object Util {
    @JvmStatic
    @ColorInt
    fun getIconColorByLevel(levelStr: String?): Int {
        val color = when (levelStr) {
            "1", "2", "3" -> 0xFF2FBEAB.toInt()
            "4", "5", "6", "7", "8", "9" -> 0xFF3AA7E9.toInt()
            "10", "11", "12", "13", "14", "15" -> 0xFFFFA126.toInt()
            "16", "17", "18" -> 0xFFFF9C19.toInt()
            else -> 0xFFB7BCB6.toInt()
        }
        return if (levelStr == null) 0xFFB7BCB6.toInt() else greifyColor(color, 0.2f)
    }

    @JvmStatic
    @ColorInt
    fun getColorByAttr(context: Context, @AttrRes attr: Int, @ColorRes defaultColor: Int): Int {
        val typedArray = context.obtainStyledAttributes(intArrayOf(attr))
        return try {
            typedArray.getColor(0, ContextCompat.getColor(context, defaultColor))
        } finally {
            typedArray.recycle()
        }
    }

    @JvmStatic
    fun getTimeInMillis(timeStr: String): Long = time2Calendar(timeStr).timeInMillis

    @JvmStatic
    fun time2Calendar(timeStr: String): Calendar {
        val parts = timeStr.split(":")
        var hour = 0
        var minute = 0
        var second = 0
        if (parts.size >= 2) {
            hour = parts[0].toInt()
            minute = parts[1].toInt()
            if (parts.size >= 3) {
                second = parts[2].toInt()
            }
        }
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
        }
    }
}
