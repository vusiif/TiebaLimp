package com.huanchengfly.tieba.post.ui.common.theme.utils

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.util.StateSet
import android.util.TypedValue
import android.util.Xml
import androidx.core.graphics.ColorUtils
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

object ColorStateListUtils {
    @JvmStatic
    fun createColorStateList(context: Context, resId: Int): ColorStateList? {
        if (resId <= 0) return null
        val value = TypedValue()
        context.resources.getValue(resId, value, true)
        if (value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) {
            return ColorStateList.valueOf(ThemeUtils.getColorById(context, value.resourceId))
        }
        val file = value.string?.toString().orEmpty()
        if (!file.endsWith("xml")) return null
        return runCatching {
            context.resources.assets.openXmlResourceParser(value.assetCookie, file).use { rp ->
                val attrs = Xml.asAttributeSet(rp)
                var type = rp.next()
                while (type != XmlPullParser.START_TAG && type != XmlPullParser.END_DOCUMENT) {
                    type = rp.next()
                }
                if (type != XmlPullParser.START_TAG) {
                    throw XmlPullParserException("No start tag found")
                }
                if (rp.name != "selector") {
                    throw XmlPullParserException("${rp.positionDescription}: invalid color state list tag ${rp.name}")
                }
                inflateColorStateList(context, rp, attrs)
            }
        }.getOrNull()
    }

    private fun inflateColorStateList(
        context: Context,
        parser: XmlPullParser,
        attrs: AttributeSet,
    ): ColorStateList? {
        val innerDepth = parser.depth + 1
        val stateList = ArrayList<IntArray>()
        val colorList = ArrayList<Int>()

        var type = parser.next()
        while (type != XmlPullParser.END_DOCUMENT && (parser.depth >= innerDepth || type != XmlPullParser.END_TAG)) {
            if (type == XmlPullParser.START_TAG && parser.depth <= innerDepth && parser.name == "item") {
                val a1 = context.obtainStyledAttributes(attrs, intArrayOf(android.R.attr.color))
                val resVal = a1.getResourceId(0, Color.MAGENTA)
                a1.recycle()
                val baseColor = if (resVal == Color.MAGENTA) Color.MAGENTA else ThemeUtils.getColorById(context, resVal)

                val a2 = context.obtainStyledAttributes(attrs, intArrayOf(android.R.attr.alpha))
                val alphaMod = a2.getFloat(0, 1.0f)
                a2.recycle()

                val finalColor = if (alphaMod != 1.0f) {
                    ColorUtils.setAlphaComponent(baseColor, Math.round(Color.alpha(baseColor) * alphaMod))
                } else {
                    baseColor
                }
                colorList.add(finalColor)
                stateList.add(extractStateSet(attrs))
            }
            type = parser.next()
        }

        if (stateList.isEmpty() || stateList.size != colorList.size) return null
        return ColorStateList(stateList.toTypedArray(), colorList.toIntArray())
    }

    private fun extractStateSet(attrs: AttributeSet): IntArray {
        val numAttrs = attrs.attributeCount
        val states = IntArray(numAttrs)
        var j = 0
        for (i in 0 until numAttrs) {
            val stateResId = attrs.getAttributeNameResource(i)
            when (stateResId) {
                0 -> Unit
                android.R.attr.color, android.R.attr.alpha -> continue
                else -> states[j++] = if (attrs.getAttributeBooleanValue(i, false)) stateResId else -stateResId
            }
        }
        return StateSet.trimStateSet(states, j)
    }
}
