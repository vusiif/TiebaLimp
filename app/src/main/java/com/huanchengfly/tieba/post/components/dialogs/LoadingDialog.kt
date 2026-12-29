package com.huanchengfly.tieba.post.components.dialogs

import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.dpToPx
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils

class LoadingDialog(context: Context) : AlertDialog(context) {
    private val tipTextView: TextView

    init {
        setCancelable(false)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16f.dpToPx(), 12f.dpToPx(), 16f.dpToPx(), 12f.dpToPx())
        }
        val progressBar = ProgressBar(context).apply {
            indeterminateTintList = ColorStateList.valueOf(
                ThemeUtils.getColorById(context, R.color.default_color_primary)
            )
        }
        tipTextView = TextView(context).apply {
            text = context.getString(R.string.text_loading)
            textSize = 16f
            setTextColor(ThemeUtils.getColorById(context, R.color.default_color_text))
            setPadding(12f.dpToPx(), 0, 8f.dpToPx(), 0)
        }
        container.addView(progressBar)
        container.addView(tipTextView)
        setView(container)
    }

    fun setTipText(tip: String?) {
        tipTextView.text = tip
    }
}
