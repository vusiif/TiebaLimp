package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.huanchengfly.tieba.post.App

object SharedPreferencesUtil {
    const val SP_APP_DATA = "appData"
    const val SP_PERMISSION = "permission"
    const val SP_WEBVIEW_INFO = "webview_info"

    @JvmStatic
    fun get(name: String): SharedPreferences = get(App.INSTANCE, name)

    @JvmStatic
    fun get(context: Context, name: String): SharedPreferences =
        context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @JvmStatic
    fun put(sharedPreferences: SharedPreferences, key: String, value: String?): Boolean {
        sharedPreferences.edit(commit = true) { putString(key, value) }
        return true
    }

    @JvmStatic
    fun put(sharedPreferences: SharedPreferences, key: String, value: Boolean): Boolean {
        sharedPreferences.edit(commit = true) { putBoolean(key, value) }
        return true
    }

    @JvmStatic
    fun put(sharedPreferences: SharedPreferences, key: String, value: Int): Boolean {
        sharedPreferences.edit(commit = true) { putInt(key, value) }
        return true
    }

    @JvmStatic
    fun put(context: Context, preference: String, key: String, value: String?): Boolean =
        put(get(context, preference), key, value)

    @JvmStatic
    fun put(context: Context, preference: String, key: String, value: Boolean): Boolean =
        put(get(context, preference), key, value)

    @JvmStatic
    fun put(context: Context, preference: String, key: String, value: Int): Boolean =
        put(get(context, preference), key, value)
}
