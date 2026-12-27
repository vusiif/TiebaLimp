package com.huanchengfly.tieba.post.utils

import android.content.Context
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.utils.ThemeUtil.TRANSLUCENT_THEME_LIGHT
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import java.lang.ref.WeakReference

open class AppPreferencesUtils private constructor(ctx: Context) : DataStorePreferenceOwner {
    companion object {
        private const val FONT_SCALE_CACHE_SP = "font_scale_cache"
        private const val KEY_CACHED_FONT_SCALE = "font_scale"
        const val KEY_ENABLE_CLIPBOARD_LINK_DETECT = "enable_clipboard_link_detect"
        const val DEFAULT_ENABLE_CLIPBOARD_LINK_DETECT = true
        const val KEY_ENABLE_OAID_COLLECTION = "enable_oaid_collection"
        const val DEFAULT_ENABLE_OAID_COLLECTION = true

        @Volatile
        private var cachedFontScale: Float? = null

        @Volatile
        private var instance: AppPreferencesUtils? = null

        fun getInstance(context: Context): AppPreferencesUtils {
            return instance ?: synchronized(this) {
                instance ?: AppPreferencesUtils(context.applicationContext ?: context).also {
                    instance = it
                    PreferenceSnapshotCoordinator.attach(it.preferencesDataStore, it.coroutineScope)
                }
            }
        }

        @JvmStatic
        fun getCachedFontScaleSync(context: Context): Float {
            cachedFontScale?.let { return it }
            val appContext = context.applicationContext ?: context
            val value = runCatching {
                appContext.getSharedPreferences(FONT_SCALE_CACHE_SP, Context.MODE_PRIVATE)
                    .getFloat(KEY_CACHED_FONT_SCALE, 1.0f)
            }.getOrDefault(1.0f)
            cachedFontScale = value
            return value
        }

        internal fun updateCachedFontScale(context: Context?, value: Float) {
            cachedFontScale = value
            val appContext = context?.applicationContext ?: context ?: return
            runCatching {
                appContext.getSharedPreferences(FONT_SCALE_CACHE_SP, Context.MODE_PRIVATE).edit {
                    putFloat(KEY_CACHED_FONT_SCALE, value)
                }
            }
        }
    }

    private val contextWeakReference: WeakReference<Context> = WeakReference(ctx)

    private val context: Context
        get() = contextWeakReference.get() ?: App.INSTANCE

    override val preferencesDataStore: DataStore<Preferences>
        get() = context.dataStore

    @OptIn(ExperimentalCoroutinesApi::class)
    override val coroutineScope: CoroutineScope = AppCoroutines.createSupervisedScope(
        Dispatchers.IO.limitedParallelism(1)
    )

    var userLikeLastRequestUnix by DataStoreDelegates.long(defaultValue = 0L)

    var ignoreBatteryOptimizationsDialog by DataStoreDelegates.boolean(defaultValue = false)

    var appIcon by DataStoreDelegates.string(
        defaultValue = LauncherIcons.DEFAULT_ICON,
        key = AppIconUtil.PREF_KEY_APP_ICON
    )

    var useThemedIcon by DataStoreDelegates.boolean(defaultValue = false)

    var autoSign by DataStoreDelegates.boolean(defaultValue = false, key = "auto_sign")

    var autoSignTime by DataStoreDelegates.string(
        defaultValue = "09:00",
        key = "auto_sign_time"
    )

    var blockVideo by DataStoreDelegates.boolean(defaultValue = false)

    var checkCIUpdate by DataStoreDelegates.boolean(
        defaultValue = false
    )

    var collectThreadSeeLz by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "collect_thread_see_lz"
    )

    var collectThreadDescSort by DataStoreDelegates.boolean(
        defaultValue = false,
        key = "collect_thread_desc_sort"
    )

    var customPrimaryColor by DataStoreDelegates.string(key = "custom_primary_color")

    var customStatusBarFontDark by DataStoreDelegates.boolean(
        defaultValue = false,
        key = "custom_status_bar_font_dark"
    )

    var toolbarPrimaryColor by DataStoreDelegates.boolean(
        defaultValue = false,
        key = "custom_toolbar_primary_color"
    )

    var defaultSortType by DataStoreDelegates.string(
        key = "default_sort_type",
        defaultValue = "0"
    )

    var darkTheme by DataStoreDelegates.string(key = "dark_theme", defaultValue = "grey_dark")

    var doNotUsePhotoPicker by DataStoreDelegates.boolean(defaultValue = false)

    var enableClipboardLinkDetect by DataStoreDelegates.boolean(
        defaultValue = DEFAULT_ENABLE_CLIPBOARD_LINK_DETECT,
        key = KEY_ENABLE_CLIPBOARD_LINK_DETECT
    )

    var enableOaidCollection by DataStoreDelegates.boolean(
        defaultValue = DEFAULT_ENABLE_OAID_COLLECTION,
        key = KEY_ENABLE_OAID_COLLECTION
    )

    var useDynamicColorTheme by DataStoreDelegates.boolean(defaultValue = false)

    var followSystemNight by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "follow_system_night"
    )

    private var fontScalePref by DataStoreDelegates.float(defaultValue = 1.0f, key = "fontScale")

    var fontScale: Float
        get() = fontScalePref.also { value ->
            if (cachedFontScale != value) {
                updateCachedFontScale(contextWeakReference.get(), value)
            }
        }
        set(value) {
            fontScalePref = value
            updateCachedFontScale(contextWeakReference.get(), value)
        }

    var forumFabFunction by DataStoreDelegates.string(defaultValue = "post")

    var hideBlockedContent by DataStoreDelegates.boolean(defaultValue = false)

    var hideExplore by DataStoreDelegates.boolean(defaultValue = false)

    var hideForumIntroAndStat by DataStoreDelegates.boolean(defaultValue = false)

    var hideMedia by DataStoreDelegates.boolean(defaultValue = false)

    var hideReply by DataStoreDelegates.boolean(defaultValue = false)

    var homePageScroll by DataStoreDelegates.boolean(defaultValue = false)

    var homePageShowHistoryForum by DataStoreDelegates.boolean(defaultValue = true)

    var imageDarkenWhenNightMode by DataStoreDelegates.boolean(defaultValue = true)

    var imageLoadType by DataStoreDelegates.string(
        key = "image_load_type",
        defaultValue = "0"
    )

    var imeHeight by DataStoreDelegates.int(defaultValue = 800)

    var liftUpBottomBar by DataStoreDelegates.boolean(defaultValue = true)

    var listItemsBackgroundIntermixed by DataStoreDelegates.boolean(defaultValue = true)

    var listSingle by DataStoreDelegates.boolean(defaultValue = false)

    var littleTail by DataStoreDelegates.string(key = "little_tail")

    var loadPictureWhenScroll by DataStoreDelegates.boolean(defaultValue = true)

    var oldTheme by DataStoreDelegates.string(key = "old_theme")

    var oksignSlowMode by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "oksign_slow_mode"
    )

    var oksignUseOfficialOksign by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "oksign_use_official_oksign"
    )

    var picWatermarkType by DataStoreDelegates.string(
        defaultValue = "2",
        key = "pic_watermark_type",
    )

    var postOrReplyWarning by DataStoreDelegates.boolean(defaultValue = true)

    var radius by DataStoreDelegates.int(defaultValue = 8)

    var signDay by DataStoreDelegates.int(defaultValue = -1, key = "sign_day")

    var showBlockTip by DataStoreDelegates.boolean(defaultValue = true)

    var showBothUsernameAndNickname by DataStoreDelegates.boolean(
        defaultValue = false,
        key = "show_both_username_and_nickname"
    )

    var showExperimentalFeatures by DataStoreDelegates.boolean(defaultValue = false)

    var showShortcutInThread by DataStoreDelegates.boolean(defaultValue = true)

    var showTopForumInNormalList by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "show_top_forum_in_normal_list"
    )

    var statusBarDarker by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "status_bar_darker"
    )

    var theme by DataStoreDelegates.string(defaultValue = ThemeUtil.THEME_DEFAULT)

    var translucentBackgroundAlpha by DataStoreDelegates.int(
        defaultValue = 255,
        key = "translucent_background_alpha"
    )

    var translucentBackgroundBlur by DataStoreDelegates.int(key = "translucent_background_blur")

    var translucentBackgroundTheme by DataStoreDelegates.int(
        defaultValue = TRANSLUCENT_THEME_LIGHT,
        key = "translucent_background_theme"
    )

    var translucentThemeBackgroundPath by DataStoreDelegates.string(key = "translucent_theme_background_path")

    var translucentPrimaryColor by DataStoreDelegates.string(key = "translucent_primary_color")

    var useCustomTabs by DataStoreDelegates.boolean(
        defaultValue = true,
        key = "use_custom_tabs"
    )

    var useWebView by DataStoreDelegates.boolean(defaultValue = false, key = "use_webview")
}

val Context.appPreferences: AppPreferencesUtils
    get() = AppPreferencesUtils.getInstance(this)