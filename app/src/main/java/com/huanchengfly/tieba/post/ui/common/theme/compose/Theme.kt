package com.huanchengfly.tieba.post.ui.common.theme.compose

import android.annotation.SuppressLint
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.rememberPreferenceAsState
import com.huanchengfly.tieba.post.utils.ThemeUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.compose.darken

@Stable
data class ExtendedColors(
    val theme: String,
    val isNightMode: Boolean,
    val primary: Color = Color.Unspecified,
    val onPrimary: Color = Color.Unspecified,
    val accent: Color = Color.Unspecified,
    val onAccent: Color = Color.Unspecified,
    val topBar: Color = Color.Unspecified,
    val onTopBar: Color = Color.Unspecified,
    val onTopBarSecondary: Color = Color.Unspecified,
    val onTopBarActive: Color = Color.Unspecified,
    val topBarSurface: Color = Color.Unspecified,
    val onTopBarSurface: Color = Color.Unspecified,
    val bottomBar: Color = Color.Unspecified,
    val bottomBarSurface: Color = Color.Unspecified,
    val onBottomBarSurface: Color = Color.Unspecified,
    val text: Color = Color.Unspecified,
    val textSecondary: Color = Color.Unspecified,
    val textDisabled: Color = Color.Unspecified,
    val background: Color = Color.Unspecified,
    val chip: Color = Color.Unspecified,
    val onChip: Color = Color.Unspecified,
    val unselected: Color = Color.Unspecified,
    val card: Color = Color.Unspecified,
    val floorCard: Color = Color.Unspecified,
    val divider: Color = Color.Unspecified,
    val shadow: Color = Color.Unspecified,
    val indicator: Color = Color.Unspecified,
    val windowBackground: Color = Color.Unspecified,
    val placeholder: Color = Color.Unspecified,
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        ThemeUtil.THEME_DEFAULT,
        false,
    )
}


private const val MAX_THEME_CACHE_ENTRIES = 32
private val themeCacheLock = Any()
private val themeColorsCache = object : LinkedHashMap<String, ExtendedColors>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ExtendedColors>?): Boolean {
        return size > MAX_THEME_CACHE_ENTRIES
    }
}
private val materialColorsCache = object : LinkedHashMap<Pair<Boolean, ExtendedColors>, ColorScheme>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Boolean, ExtendedColors>, ColorScheme>?): Boolean {
        return size > MAX_THEME_CACHE_ENTRIES
    }
}

fun clearThemeColorsCache() {
    synchronized(themeCacheLock) {
        themeColorsCache.clear()
        materialColorsCache.clear()
    }
    clearDynamicTonalPaletteCache()
}

internal fun materialColorsCacheSize(): Int = synchronized(themeCacheLock) { materialColorsCache.size }

@SuppressLint("ConflictingOnColor")
fun getColorScheme(
    darkTheme: Boolean,
    extendedColors: ExtendedColors
): ColorScheme {
    val cacheKey = darkTheme to extendedColors
    synchronized(themeCacheLock) {
        materialColorsCache[cacheKey]?.let { return it }
    }
    val built = buildColorScheme(darkTheme, extendedColors)
    synchronized(themeCacheLock) {
        materialColorsCache[cacheKey] = built
    }
    return built
}

@SuppressLint("ConflictingOnColor")
private fun buildColorScheme(
    darkTheme: Boolean,
    extendedColors: ExtendedColors
): ColorScheme {
    val primaryColor = extendedColors.accent
    val secondaryColor = extendedColors.primary
    return if (darkTheme) {
        darkColorScheme(
            primary = primaryColor,
            onPrimary = extendedColors.onAccent,
            primaryContainer = primaryColor.darken(),
            onPrimaryContainer = extendedColors.onAccent,
            secondary = secondaryColor,
            onSecondary = extendedColors.onPrimary,
            secondaryContainer = extendedColors.chip,
            onSecondaryContainer = extendedColors.onChip,
            background = extendedColors.background,
            onBackground = extendedColors.text,
            surface = extendedColors.card,
            onSurface = extendedColors.text,
            surfaceVariant = extendedColors.floorCard,
            onSurfaceVariant = extendedColors.textSecondary,
            surfaceContainerLowest = extendedColors.background,
            surfaceContainerLow = extendedColors.card,
            surfaceContainer = extendedColors.card,
            surfaceContainerHigh = extendedColors.floorCard,
            surfaceContainerHighest = extendedColors.chip,
            inverseSurface = extendedColors.text,
            inverseOnSurface = extendedColors.background,
            inversePrimary = primaryColor,
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            scrim = Color.Black,
            outline = extendedColors.textDisabled,
            outlineVariant = extendedColors.divider,
        )
    } else {
        lightColorScheme(
            primary = primaryColor,
            onPrimary = extendedColors.onAccent,
            primaryContainer = primaryColor.darken(),
            onPrimaryContainer = extendedColors.onAccent,
            secondary = secondaryColor,
            onSecondary = extendedColors.onPrimary,
            secondaryContainer = extendedColors.chip,
            onSecondaryContainer = extendedColors.onChip,
            background = extendedColors.background,
            onBackground = extendedColors.text,
            surface = extendedColors.card,
            onSurface = extendedColors.text,
            surfaceVariant = extendedColors.floorCard,
            onSurfaceVariant = extendedColors.textSecondary,
            surfaceContainerLowest = extendedColors.background,
            surfaceContainerLow = extendedColors.card,
            surfaceContainer = extendedColors.card,
            surfaceContainerHigh = extendedColors.floorCard,
            surfaceContainerHighest = extendedColors.chip,
            inverseSurface = extendedColors.text,
            inverseOnSurface = extendedColors.background,
            inversePrimary = primaryColor,
            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            scrim = Color.Black,
            outline = extendedColors.textDisabled,
            outlineVariant = extendedColors.divider,
        )
    }
}

private fun getDynamicColor(
    theme: String,
    tonalPalette: TonalPalette,
    isToolbarPrimaryColor: Boolean = false,
): ExtendedColors {
    val isDarkColorPalette = ThemeUtil.isNightMode(theme)
    return if (isDarkColorPalette) {
        if (theme.contains(ThemeUtil.THEME_AMOLED_DARK, ignoreCase = true)) {
            getBlackDarkDynamicColor(tonalPalette)
        } else {
            getDarkDynamicColor(tonalPalette)
        }
    } else {
        getLightDynamicColor(tonalPalette, isToolbarPrimaryColor)
    }
}

private fun getDynamicTopBarColor(
    tonalPalette: TonalPalette,
    topBarUsePrimaryColor: Boolean = false,
): Color {
    val primaryColor = tonalPalette.primary40
    val backgroundColor = tonalPalette.neutralVariant99
    return if (topBarUsePrimaryColor) {
        primaryColor
    } else {
        backgroundColor
    }
}

private fun getDynamicOnTopBarColor(
    tonalPalette: TonalPalette,
    topBarUsePrimaryColor: Boolean = false,
): Color {
    val onPrimaryColor = tonalPalette.primary100
    val onBackgroundColor = tonalPalette.neutralVariant10
    return if (topBarUsePrimaryColor) {
        onPrimaryColor
    } else {
        onBackgroundColor
    }
}

private fun getDynamicOnTopBarSecondaryColor(
    tonalPalette: TonalPalette,
    topBarUsePrimaryColor: Boolean = false,
): Color {
    val primaryColor = tonalPalette.primary80
    val backgroundColor = tonalPalette.neutralVariant40
    return if (topBarUsePrimaryColor) {
        primaryColor
    } else {
        backgroundColor
    }
}

private fun getDynamicOnTopBarActiveColor(
    tonalPalette: TonalPalette,
    topBarUsePrimaryColor: Boolean = false,
): Color {
    val primaryColor = tonalPalette.primary100
    val backgroundColor = tonalPalette.neutralVariant0
    return if (topBarUsePrimaryColor) {
        primaryColor
    } else {
        backgroundColor
    }
}

private fun getDynamicTopBarSurfaceColor(
    tonalPalette: TonalPalette,
    topBarUsePrimaryColor: Boolean = false,
): Color {
    val primaryColor = tonalPalette.primary90
    val backgroundColor = tonalPalette.neutralVariant95
    return if (topBarUsePrimaryColor) {
        primaryColor
    } else {
        backgroundColor
    }
}

private fun getDynamicOnTopBarSurfaceColor(
    tonalPalette: TonalPalette,
    topBarUsePrimaryColor: Boolean = false,
): Color {
    val primaryColor = tonalPalette.primary10
    val backgroundColor = tonalPalette.neutralVariant30
    return if (topBarUsePrimaryColor) {
        primaryColor
    } else {
        backgroundColor
    }
}

internal fun getLightDynamicColor(
    tonalPalette: TonalPalette,
    topBarUsePrimaryColor: Boolean = false,
): ExtendedColors {
    return ExtendedColors(
        theme = "dynamic",
        isNightMode = false,
        primary = tonalPalette.primary40,
        onPrimary = tonalPalette.primary100,
        accent = tonalPalette.secondary40,
        onAccent = tonalPalette.secondary100,
        topBar = getDynamicTopBarColor(tonalPalette, topBarUsePrimaryColor),
        onTopBar = getDynamicOnTopBarColor(tonalPalette, topBarUsePrimaryColor),
        onTopBarSecondary = getDynamicOnTopBarSecondaryColor(tonalPalette, topBarUsePrimaryColor),
        onTopBarActive = getDynamicOnTopBarActiveColor(tonalPalette, topBarUsePrimaryColor),
        topBarSurface = getDynamicTopBarSurfaceColor(tonalPalette, topBarUsePrimaryColor),
        onTopBarSurface = getDynamicOnTopBarSurfaceColor(tonalPalette, topBarUsePrimaryColor),
        bottomBar = tonalPalette.neutralVariant99,
        bottomBarSurface = tonalPalette.neutralVariant95,
        onBottomBarSurface = tonalPalette.neutralVariant30,
        text = tonalPalette.neutralVariant10,
        textSecondary = tonalPalette.neutralVariant40,
        textDisabled = tonalPalette.neutralVariant70,
        background = tonalPalette.neutralVariant95,
        chip = tonalPalette.neutralVariant90,
        onChip = tonalPalette.neutralVariant30,
        unselected = tonalPalette.neutralVariant60,
        card = tonalPalette.neutralVariant99,
        floorCard = tonalPalette.neutralVariant95,
        divider = tonalPalette.neutralVariant90,
        shadow = tonalPalette.neutralVariant80,
        indicator = tonalPalette.neutralVariant95,
        windowBackground = tonalPalette.neutralVariant95,
        placeholder = tonalPalette.neutralVariant100,
    )
}

internal fun getDarkDynamicColor(tonalPalette: TonalPalette): ExtendedColors {
    return ExtendedColors(
        theme = "dynamic",
        isNightMode = true,
        primary = tonalPalette.primary80,
        onPrimary = tonalPalette.primary10,
        accent = tonalPalette.secondary80,
        onAccent = tonalPalette.secondary20,
        topBar = tonalPalette.neutralVariant10,
        onTopBar = tonalPalette.neutralVariant90,
        onTopBarSecondary = tonalPalette.neutralVariant70,
        onTopBarActive = tonalPalette.neutralVariant100,
        topBarSurface = tonalPalette.neutralVariant20,
        onTopBarSurface = tonalPalette.neutralVariant70,
        bottomBar = tonalPalette.neutralVariant10,
        bottomBarSurface = tonalPalette.neutralVariant20,
        onBottomBarSurface = tonalPalette.neutralVariant70,
        text = tonalPalette.neutralVariant90,
        textSecondary = tonalPalette.neutralVariant70,
        textDisabled = tonalPalette.neutralVariant50,
        background = tonalPalette.neutralVariant10,
        chip = tonalPalette.neutralVariant30,
        onChip = tonalPalette.neutralVariant80,
        unselected = tonalPalette.neutralVariant40,
        card = tonalPalette.neutralVariant20,
        floorCard = tonalPalette.neutralVariant30,
        divider = tonalPalette.neutralVariant40,
        shadow = tonalPalette.neutralVariant0,
        indicator = tonalPalette.neutralVariant20,
        windowBackground = tonalPalette.neutralVariant10,
        placeholder = tonalPalette.neutralVariant50,
    )
}

internal fun getBlackDarkDynamicColor(tonalPalette: TonalPalette): ExtendedColors {
    return ExtendedColors(
        theme = "dynamic",
        isNightMode = true,
        primary = tonalPalette.primary80,
        onPrimary = tonalPalette.primary10,
        accent = tonalPalette.secondary80,
        onAccent = tonalPalette.secondary20,
        topBar = tonalPalette.neutralVariant0,
        onTopBar = tonalPalette.neutralVariant90,
        onTopBarSecondary = tonalPalette.neutralVariant70,
        onTopBarActive = tonalPalette.neutralVariant100,
        topBarSurface = tonalPalette.neutralVariant10,
        onTopBarSurface = tonalPalette.neutralVariant70,
        bottomBar = tonalPalette.neutralVariant0,
        bottomBarSurface = tonalPalette.neutralVariant10,
        onBottomBarSurface = tonalPalette.neutralVariant70,
        text = tonalPalette.neutralVariant90,
        textSecondary = tonalPalette.neutralVariant70,
        textDisabled = tonalPalette.neutralVariant50,
        background = tonalPalette.neutralVariant0,
        chip = tonalPalette.neutralVariant20,
        onChip = tonalPalette.neutralVariant80,
        unselected = tonalPalette.neutralVariant40,
        card = tonalPalette.neutralVariant10,
        floorCard = tonalPalette.neutralVariant20,
        divider = tonalPalette.neutralVariant30,
        shadow = tonalPalette.neutralVariant0,
        indicator = tonalPalette.neutralVariant10,
        windowBackground = tonalPalette.neutralVariant0,
        placeholder = tonalPalette.neutralVariant50,
    )
}

private fun getThemeColorForTheme(context: android.content.Context, theme: String): ExtendedColors {
    val nowTheme = ThemeUtil.getCurrentTheme(theme)
    val isCustom = ThemeUtil.THEME_CUSTOM == nowTheme || ThemeUtil.isTranslucentTheme(nowTheme)
    val isToolbarPrimaryColor = context.appPreferences.toolbarPrimaryColor
    if (!isCustom) {
        val cacheKey = "$nowTheme:toolbarPrimary=$isToolbarPrimaryColor"
        synchronized(themeCacheLock) {
            themeColorsCache[cacheKey]?.let { return it }
        }
        val built = buildThemeColorForTheme(context, nowTheme)
        synchronized(themeCacheLock) {
            themeColorsCache[cacheKey] = built
        }
        return built
    }
    return buildThemeColorForTheme(context, nowTheme)
}

private fun buildThemeColorForTheme(context: android.content.Context, nowTheme: String): ExtendedColors {
    val textColor =
        Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorText, nowTheme))
    val bottomBarColor =
        Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorNavBar, nowTheme))
    return ExtendedColors(
        theme = nowTheme,
        isNightMode = ThemeUtil.isNightMode(nowTheme),
        primary = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorNewPrimary,
                nowTheme
            )
        ),
        onPrimary = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorOnAccent,
                nowTheme
            )
        ),
        accent = Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorAccent, nowTheme)),
        onAccent = Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorOnAccent, nowTheme)),
        topBar = Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorToolbar, nowTheme)),
        onTopBar = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorToolbarItem,
                nowTheme
            )
        ),
        onTopBarSecondary = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorToolbarItemSecondary,
                nowTheme
            )
        ),
        onTopBarActive = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorToolbarItemActive,
                nowTheme
            )
        ),
        topBarSurface = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorToolbarSurface,
                nowTheme
            )
        ),
        onTopBarSurface = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorOnToolbarSurface,
                nowTheme
            )
        ),
        bottomBar = bottomBarColor,
        bottomBarSurface = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorNavBarSurface,
                nowTheme
            )
        ),
        onBottomBarSurface = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorOnNavBarSurface,
                nowTheme
            )
        ),
        text = textColor.copy(alpha = if (ThemeUtil.isNightMode(nowTheme)) 1.0f else 0.87f),
        textSecondary = textColor.copy(alpha = if (ThemeUtil.isNightMode(nowTheme)) 0.74f else 0.60f),
        textDisabled = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.color_text_disabled,
                nowTheme
            )
        ),
        background = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorBackground,
                nowTheme
            )
        ),
        chip = Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorChip, nowTheme)),
        onChip = Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorOnChip, nowTheme)),
        unselected = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorUnselected,
                nowTheme
            )
        ),
        card = Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorCard, nowTheme)),
        floorCard = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorFloorCard,
                nowTheme
            )
        ),
        divider = Color(App.ThemeDelegate.getColorByAttr(context, R.attr.colorDivider, nowTheme)),
        shadow = Color(App.ThemeDelegate.getColorByAttr(context, R.attr.shadow_color, nowTheme)),
        indicator = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorIndicator,
                nowTheme
            )
        ),
        windowBackground = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorWindowBackground,
                nowTheme
            )
        ),
        placeholder = Color(
            App.ThemeDelegate.getColorByAttr(
                context,
                R.attr.colorPlaceholder,
                nowTheme
            )
        ),
    )
}

@RequiresApi(Build.VERSION_CODES.S)
private fun getCachedDynamicColors(
    context: android.content.Context,
    theme: String,
    isToolbarPrimaryColor: Boolean,
): ExtendedColors {
    val cacheKey = "dynamic:$theme:toolbarPrimary=$isToolbarPrimaryColor"
    synchronized(themeCacheLock) {
        themeColorsCache[cacheKey]?.let { return it }
    }
    val built = getDynamicColor(theme, dynamicTonalPalette(context), isToolbarPrimaryColor)
    synchronized(themeCacheLock) {
        themeColorsCache[cacheKey] = built
    }
    return built
}

@Composable
fun TiebaLiteTheme(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val theme by remember { ThemeUtil.themeState }
    val isDynamicTheme by rememberPreferenceAsState(
        key = booleanPreferencesKey("useDynamicColorTheme"),
        defaultValue = false
    )
    val isDarkColorPalette = remember(theme) {
        val effectiveTheme = ThemeUtil.getCurrentTheme(theme)
        ThemeUtil.isNightMode(effectiveTheme) ||
                (ThemeUtil.isTranslucentTheme(effectiveTheme) && effectiveTheme.contains("light", ignoreCase = true))
    }

    val useDynamicTheme = isDynamicTheme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val isToolbarPrimaryColor by rememberPreferenceAsState(
        key = booleanPreferencesKey(ThemeUtil.KEY_CUSTOM_TOOLBAR_PRIMARY_COLOR),
        defaultValue = context.appPreferences.toolbarPrimaryColor
    )

    val extendedColors = remember(theme, useDynamicTheme, isToolbarPrimaryColor) {
        if (!useDynamicTheme || ThemeUtil.isTranslucentTheme(theme)) {
            getThemeColorForTheme(context, theme)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getCachedDynamicColors(context, theme, isToolbarPrimaryColor)
        } else {
            getThemeColorForTheme(context, theme)
        }
    }

    val colorScheme = remember(isDarkColorPalette, extendedColors) {
        getColorScheme(isDarkColorPalette, extendedColors)
    }

    CompositionLocalProvider(LocalExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}

object ExtendedTheme {
    val colors: ExtendedColors
        @Composable
        get() = LocalExtendedColors.current
}
