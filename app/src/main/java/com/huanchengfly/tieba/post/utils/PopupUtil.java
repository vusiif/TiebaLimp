package com.huanchengfly.tieba.post.utils;

import android.content.Context;
import android.view.View;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.ListPopupWindow;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;

import com.huanchengfly.tieba.post.R;
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils;

/**
 * Helper for creating themed popup menus and tinting ListPopupWindow backgrounds
 * strictly via public AndroidX APIs (R8 Full Mode safe, zero reflection).
 */
public class PopupUtil {
    private PopupUtil() {
    }

    public static void replaceBackground(Context context, ListPopupWindow listPopupWindow) {
        if (context == null || listPopupWindow == null) {
            return;
        }
        int bgColor;
        String currentTheme = ThemeUtil.INSTANCE.getCurrentTheme();
        if (ThemeUtil.THEME_TRANSLUCENT_LIGHT.equals(currentTheme)) {
            bgColor = ContextCompat.getColor(context, R.color.theme_color_background_light);
        } else if (ThemeUtil.THEME_TRANSLUCENT_DARK.equals(currentTheme)) {
            bgColor = ContextCompat.getColor(context, R.color.theme_color_background_dark);
        } else {
            bgColor = ThemeUtils.getColorByAttr(context, R.attr.colorCard);
        }
        listPopupWindow.setBackgroundDrawable(
                ThemeUtils.tintDrawable(
                        AppCompatResources.getDrawable(context, R.drawable.bg_popup),
                        bgColor
                )
        );
    }

    public static PopupMenu create(View anchor) {
        return new PopupMenu(anchor.getContext(), anchor);
    }
}
