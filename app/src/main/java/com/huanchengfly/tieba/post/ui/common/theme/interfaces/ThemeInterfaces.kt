package com.huanchengfly.tieba.post.ui.common.theme.interfaces

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes

interface Tintable {
    fun tint()
}

interface ExtraRefreshable {
    fun refreshGlobal(activity: Activity)
    fun refreshSpecificView(view: View)
}

interface ThemeSwitcher {
    @ColorInt
    fun getColorByAttr(context: Context, @AttrRes attrId: Int): Int

    @ColorInt
    fun getColorById(context: Context, @ColorRes colorId: Int): Int
}
