package com.huanchengfly.tieba.post.ui.common.theme.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.WrapperListAdapter
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.core.graphics.drawable.DrawableCompat
import com.huanchengfly.tieba.post.ui.common.theme.interfaces.ExtraRefreshable
import com.huanchengfly.tieba.post.ui.common.theme.interfaces.ThemeSwitcher
import com.huanchengfly.tieba.post.ui.common.theme.interfaces.Tintable

object ThemeUtils {
    private var themeSwitcher: ThemeSwitcher? = null

    @JvmStatic
    fun tintDrawable(drawable: Drawable?, colorStateList: ColorStateList?): Drawable? {
        if (drawable == null) return null
        val wrapper = DrawableCompat.wrap(drawable.mutate())
        DrawableCompat.setTintList(wrapper, colorStateList)
        DrawableCompat.setTintMode(drawable, PorterDuff.Mode.SRC_IN)
        return drawable
    }

    @JvmStatic
    fun tintDrawable(drawable: Drawable?, @ColorInt color: Int): Drawable? {
        if (drawable == null) return null
        val wrapper = DrawableCompat.wrap(drawable.mutate())
        DrawableCompat.setTint(wrapper, color)
        DrawableCompat.setTintMode(drawable, PorterDuff.Mode.SRC_IN)
        return drawable
    }

    @JvmStatic
    fun init(switcher: ThemeSwitcher) {
        themeSwitcher = switcher
    }

    @JvmStatic
    @ColorInt
    fun getColorByAttr(context: Context, @AttrRes attrId: Int): Int {
        val switcher = checkNotNull(themeSwitcher) { "ThemeSwitcher is uninitialized." }
        return switcher.getColorByAttr(context, attrId)
    }

    @JvmStatic
    @ColorInt
    fun getColorById(context: Context, @ColorRes colorId: Int): Int {
        val switcher = checkNotNull(themeSwitcher) { "ThemeSwitcher is uninitialized." }
        return switcher.getColorById(context, colorId)
    }

    @JvmStatic
    @JvmOverloads
    fun refreshUI(context: Context?, extraRefreshable: ExtraRefreshable? = null) {
        val activity = findActivity(context) ?: return
        extraRefreshable?.refreshGlobal(activity)
        val rootView = activity.window.decorView.findViewById<View>(android.R.id.content)
        refreshView(rootView, extraRefreshable)
    }

    private fun findActivity(context: Context?): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }

    private fun refreshView(view: View?, extraRefreshable: ExtraRefreshable?) {
        if (view == null) return
        if (view is Tintable) {
            view.tint()
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    refreshView(view.getChildAt(i), extraRefreshable)
                }
            }
        } else {
            extraRefreshable?.refreshSpecificView(view)
            if (view is AbsListView) {
                var adapter = view.adapter
                while (adapter is WrapperListAdapter) {
                    adapter = adapter.wrappedAdapter
                }
                if (adapter is BaseAdapter) {
                    adapter.notifyDataSetChanged()
                }
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    refreshView(view.getChildAt(i), extraRefreshable)
                }
            }
        }
    }
}
