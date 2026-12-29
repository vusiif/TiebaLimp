package com.huanchengfly.tieba.post.components.dialogs

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.setPadding
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.dpToPx
import com.huanchengfly.tieba.post.dpToPxFloat
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.PermissionUtils

class RequestPermissionTipDialog(context: Context, permission: PermissionUtils.PermissionData) :
    AlertDialog(context, R.style.Dialog_RequestPermissionTip) {

    init {
        setCancelable(false)
        val permissionName = PermissionUtils.transformText(context, permission.permissions).first()
        val avatarSize = 36f.dpToPx()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16f.dpToPx())
            background = GradientDrawable().apply {
                cornerRadius = 16f.dpToPxFloat()
                setColor(ThemeUtils.getColorById(context, R.color.default_color_background))
            }
        }
        val iconView = ImageView(context).apply {
            setImageResource(R.mipmap.ic_launcher_round)
            layoutParams = LinearLayout.LayoutParams(avatarSize, avatarSize).apply {
                gravity = Gravity.TOP
            }
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = avatarSize
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8f.dpToPx()
            }
        }
        val titleView = TextView(context).apply {
            text = context.getString(R.string.title_request_permission_tip_dialog, permissionName)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ThemeUtils.getColorById(context, R.color.default_color_text))
        }
        val messageView = TextView(context).apply {
            text = context.getString(R.string.message_request_permission_tip_dialog, permission.desc)
            textSize = 12f
            setTextColor(ThemeUtils.getColorById(context, R.color.default_color_text_secondary))
            setPadding(0, 4f.dpToPx(), 0, 0)
        }
        textCol.addView(titleView)
        textCol.addView(messageView)
        root.addView(iconView)
        root.addView(textCol)
        setView(root)
    }

    override fun show() {
        super.show()
        window?.let {
            it.attributes = it.attributes.apply {
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.WRAP_CONTENT
                it.decorView.setPadding(16f.dpToPx())
            }
            it.setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        }
    }
}
