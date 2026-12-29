package com.huanchengfly.tieba.post.components.dialogs

import android.annotation.SuppressLint
import android.content.Context
import android.widget.CheckBox
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.dpToPx
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.SharedPreferencesUtil

data class PermissionBean(
    val id: Int,
    val data: String,
    val title: String,
    @param:DrawableRes val icon: Int,
)

class PermissionDialog(
    private val context: Context,
    private val permissionBean: PermissionBean,
) {
    private var onGrantedCallback: ((Boolean) -> Unit)? = null
    private var onDeniedCallback: ((Boolean) -> Unit)? = null

    fun setOnGrantedCallback(callback: (Boolean) -> Unit): PermissionDialog {
        onGrantedCallback = callback
        return this
    }

    fun setOnDeniedCallback(callback: (Boolean) -> Unit): PermissionDialog {
        onDeniedCallback = callback
        return this
    }

    @SuppressLint("ApplySharedPref")
    fun show() {
        val prefs = SharedPreferencesUtil.get(context, SharedPreferencesUtil.SP_PERMISSION)
        val key = "${permissionBean.data}_${permissionBean.id}"
        val state = prefs.getInt(key, STATE_UNSET)
        if (state == STATE_ALLOW) {
            onGrantedCallback?.invoke(true)
            return
        }
        if (state == STATE_DENIED) {
            onDeniedCallback?.invoke(true)
            return
        }

        val checkBox = CheckBox(context).apply {
            text = context.getString(R.string.title_not_ask)
            setTextColor(ThemeUtils.getColorById(context, R.color.default_color_text_secondary))
        }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20f.dpToPx(), 8f.dpToPx(), 20f.dpToPx(), 0)
            addView(checkBox)
        }

        AlertDialog.Builder(context)
            .setIcon(permissionBean.icon)
            .setTitle(permissionBean.title)
            .setView(container)
            .setCancelable(false)
            .setPositiveButton(R.string.button_allow) { _, _ ->
                if (checkBox.isChecked) {
                    prefs.edit(commit = true) { putInt(key, STATE_ALLOW) }
                }
                onGrantedCallback?.invoke(checkBox.isChecked)
            }
            .setNegativeButton(R.string.button_denied) { _, _ ->
                if (checkBox.isChecked) {
                    prefs.edit(commit = true) { putInt(key, STATE_DENIED) }
                }
                onDeniedCallback?.invoke(checkBox.isChecked)
            }
            .show()
    }

    object CustomPermission {
        const val PERMISSION_LOCATION = 0
        const val PERMISSION_START_APP = 1
    }

    companion object {
        const val STATE_UNSET = 0
        const val STATE_ALLOW = 1
        const val STATE_DENIED = 2
    }
}
