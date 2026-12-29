package com.huanchengfly.tieba.post.utils

import android.content.Context
import com.huanchengfly.tieba.post.App

fun isNetworkConnected(context: Context = App.INSTANCE): Boolean {
    return NetworkUtil.isNetworkConnected(context)
}
