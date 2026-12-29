package com.huanchengfly.tieba.post.utils

import android.content.Context

object MobileInfoUtil {
    const val DEFAULT_IMEI = "000000000000000"

    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun getIMEI(context: Context?): String = DEFAULT_IMEI
}
