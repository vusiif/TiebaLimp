package com.huanchengfly.tieba.post

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Looper
import android.os.Process
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import com.github.gzuliyujiang.oaid.DeviceID
import com.github.panpf.sketch.PlatformContext
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.Sketch
import com.huanchengfly.tieba.post.api.retrofit.TiebaDns
import com.huanchengfly.tieba.post.components.ClipBoardLinkDetector
import com.huanchengfly.tieba.post.components.OAIDGetter
import com.huanchengfly.tieba.post.ui.common.theme.interfaces.ThemeSwitcher
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.ActivityStackManager
import com.huanchengfly.tieba.post.utils.AppCrashManager
import com.huanchengfly.tieba.post.utils.AppDatabaseManager
import com.huanchengfly.tieba.post.utils.AppIconUtil
import com.huanchengfly.tieba.post.utils.AppMemoryManager
import com.huanchengfly.tieba.post.utils.AppNetworkManager
import com.huanchengfly.tieba.post.utils.AppPreferencesUtils
import com.huanchengfly.tieba.post.utils.AppStartupProfiler
import com.huanchengfly.tieba.post.utils.BlockManager
import com.huanchengfly.tieba.post.utils.BlockRuleMatcher
import com.huanchengfly.tieba.post.utils.ClientUtils
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.EmoticonManager
import com.huanchengfly.tieba.post.utils.WebViewHelper
import com.huanchengfly.tieba.post.utils.EmoticonUtil
import com.huanchengfly.tieba.post.utils.PreferenceSnapshotCoordinator
import com.huanchengfly.tieba.post.utils.SharedPreferencesUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.packageInfo
import dagger.hilt.android.HiltAndroidApp
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.utils.AppCoroutines
import kotlinx.coroutines.launch

@HiltAndroidApp
class App : Application(), SingletonSketch.Factory {

    @Volatile
    private var isIsolatedProcess: Boolean = false

    @RequiresApi(api = 28)
    private fun setWebViewPath(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val processName = getProcessName(context)
            if (applicationContext.packageName != processName) {
                WebView.setDataDirectorySuffix(processName!!)
            }
        }
    }

    private fun getProcessName(context: Context): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Application.getProcessName()
        }
        try {
            val cmdline = java.io.File("/proc/self/cmdline").readText().trim().trimEnd('\u0000')
            if (cmdline.isNotEmpty()) return cmdline
        } catch (_: Throwable) {
        }
        val manager = context.getSystemService(ACTIVITY_SERVICE) as? ActivityManager ?: return null
        for (processInfo in manager.runningAppProcesses ?: emptyList()) {
            if (processInfo.pid == Process.myPid()) {
                return processInfo.processName
            }
        }
        return null
    }

    override fun onCreate() {
        val processName = getProcessName(this)
        if (processName != null && processName.endsWith(":crash")) {
            isIsolatedProcess = true
            INSTANCE = this
            super.onCreate()
            return
        }
        if (processName != null && processName.endsWith(":oksign")) {
            // Isolated background sign process: initialize only what OKSignService strictly needs.
            // Do NOT attach single-process DataStore listeners, run DB maintenance, or warm UI/image stacks.
            isIsolatedProcess = true
            INSTANCE = this
            super.onCreate()
            TiebaDatabase.init(this)
            AppDatabaseManager.prepareWal(this)
            AccountUtil.init(this)
            Config.init(this)
            val cachedUa = SharedPreferencesUtil.get(this, SharedPreferencesUtil.SP_WEBVIEW_INFO)
                .getString("user_agent", null)
            if (!cachedUa.isNullOrEmpty()) {
                Config.userAgent = cachedUa
            }
            return
        }
        AppStartupProfiler.markAppCreateStart()
        INSTANCE = this
        super.onCreate()
        AppCrashManager.init(this)
        // Start warming DataStore snapshot as early as possible on IO before first synchronous preference read
        PreferenceSnapshotCoordinator.attach(dataStore, AppCoroutines.ioScope)
        AppStartupProfiler.traceStage("ClientUtils") {
            ClientUtils.init(this)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            setWebViewPath(this)
        }
        AppStartupProfiler.traceStage("Room") {
            TiebaDatabase.init(this)
            // Enable WAL synchronously before early queries to prevent enableWriteAheadLogging() races
            AppDatabaseManager.prepareWal(this)
        }
        AppStartupProfiler.traceStage("AccountUtil") {
            AccountUtil.init(this)
        }
        // Run heavy index verification and periodic maintenance asynchronously after WAL & account init
        AppDatabaseManager.initAsync(this)
        AppStartupProfiler.traceStage("Config") {
            Config.init(this)
        }
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        AppStartupProfiler.traceStage("ThemeUtils") {
            ThemeUtils.init(ThemeDelegate)
        }
        registerActivityLifecycleCallbacks(ClipBoardLinkDetector)
        registerActivityLifecycleCallbacks(OAIDGetter)
        val cachedUa = SharedPreferencesUtil.get(this, SharedPreferencesUtil.SP_WEBVIEW_INFO)
            .getString("user_agent", null)
        if (!cachedUa.isNullOrEmpty()) {
            Config.userAgent = cachedUa
        }
        AppCoroutines.ioScope.launch {
            if (Config.userAgent == null) {
                val ua = runCatching { WebSettings.getDefaultUserAgent(this@App) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: System.getProperty("http.agent")
                Config.userAgent = ua
                if (!ua.isNullOrBlank()) {
                    SharedPreferencesUtil.put(this@App, SharedPreferencesUtil.SP_WEBVIEW_INFO, "user_agent", ua)
                }
            }
            AppIconUtil.setIcon()
            AppNetworkManager.init(this@App)
            BlockManager.init()
            EmoticonManager.init(this@App)
            WebViewHelper.warmupAsync(this@App)
            kotlinx.coroutines.delay(30_000L)
            AppCrashManager.markAppStartedSuccessfully(this@App)
        }
        AppStartupProfiler.markAppCreateEnd()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!isIsolatedProcess) {
            AppMemoryManager.trimMemory(this, level)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (!isIsolatedProcess) {
            AppMemoryManager.onLowMemory(this)
        }
    }

    @Keep
    fun mzNightModeUseOf(): Int = 2

    override fun getResources(): Resources {
        val resources = super.getResources()
        if (isIsolatedProcess) {
            return resources
        }
        val fontScale = AppPreferencesUtils.getCachedFontScaleSync(this)
        if (resources.configuration.fontScale != fontScale) {
            val configuration = resources.configuration
            configuration.fontScale = fontScale
            resources.updateConfiguration(configuration, resources.displayMetrics)
        }
        return resources
    }

    fun addActivity(activity: Activity) = ActivityStackManager.addActivity(activity)

    @JvmOverloads
    fun removeActivity(activity: Activity, finish: Boolean = false) =
        ActivityStackManager.removeActivity(activity, finish)

    fun removeAllActivity() = ActivityStackManager.removeAllActivity()

    object Config {
        @Volatile
        var inited: Boolean = false

        @Volatile
        var isOAIDSupported: Boolean = false
        @Volatile
        var statusCode: Int = -200
        @Volatile
        var oaid: String = ""
        @Volatile
        var encodedOAID: String = ""
        @Volatile
        var isTrackLimited: Boolean = false
        @Volatile
        var userAgent: String? = null
        @Volatile
        var appFirstInstallTime: Long = 0L
        @Volatile
        var appLastUpdateTime: Long = 0L

        fun init(context: Context) {
            if (!inited) {
                val pkgInfo = context.packageInfo
                appFirstInstallTime = pkgInfo.firstInstallTime
                appLastUpdateTime = pkgInfo.lastUpdateTime
                inited = true

                AppCoroutines.ioScope.launch {
                    runCatching {
                        val supported = DeviceID.supportedOAID(context)
                        isOAIDSupported = supported
                        if (supported) {
                            DeviceID.getOAID(context, OAIDGetter)
                        } else {
                            statusCode = -200
                            isTrackLimited = false
                        }
                    }
                }
            }
        }
    }

    object ScreenInfo {
        @JvmField
        var EXACT_SCREEN_HEIGHT = 0

        @JvmField
        var EXACT_SCREEN_WIDTH = 0

        @JvmField
        var SCREEN_HEIGHT = 0

        @JvmField
        var SCREEN_WIDTH = 0

        @JvmField
        var DENSITY = 0f
    }

    companion object {
        const val TAG = "App"

        @JvmStatic
        var translucentBackground: Drawable? = null

        private val packageName: String
            get() = INSTANCE.packageName

        @JvmStatic
        lateinit var INSTANCE: App
            private set

        val isInitialized: Boolean
            get() = this::INSTANCE.isInitialized

        val isSystemNight: Boolean
            get() = nightMode == Configuration.UI_MODE_NIGHT_YES

        val isFirstRun: Boolean
            get() = SharedPreferencesUtil.get(SharedPreferencesUtil.SP_APP_DATA)
                .getBoolean("first", true)

        private val nightMode: Int
            get() = INSTANCE.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    }

    object ThemeDelegate : ThemeSwitcher by AppThemeDelegate {
        @SuppressLint("DiscouragedApi")
        fun getColorByAttr(context: Context, attrId: Int, theme: String): Int =
            AppThemeDelegate.getColorByAttr(context, attrId, theme)
    }

    override fun createSketch(context: PlatformContext): Sketch = AppSketchFactory.createSketch(context)
}
