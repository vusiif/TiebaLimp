package com.huanchengfly.tieba.post.utils

import android.annotation.SuppressLint
import androidx.core.content.edit

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.util.Log
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.activities.CrashRecoveryActivity
import com.huanchengfly.tieba.post.ui.page.webview.WebResourceInterceptor
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Enterprise crash supervisor, continuous crash-loop detector, and disaster recovery manager.
 */
object AppCrashManager : Thread.UncaughtExceptionHandler {
    private const val TAG = "AppCrashManager"
    const val SP_NAME = "crash_recovery"
    const val RESET_FLAG_FILE_NAME = "crash_recovery_reset.flag"
    const val KEY_LAST_CRASH_TIME = "last_crash_time"
    const val KEY_CRASH_COUNT = "crash_count"
    const val KEY_IS_CRASH_LOOP = "is_crash_loop"
    private const val MAX_FALLBACK_REPORT_CHARS = 2048

    private val sensitiveHeaderLineRegex = Regex(
        pattern = "(?im)\\b(Cookie|Authorization)(\\s*:\\s*)([^\\r\\n]+)"
    )

    private val sensitiveKeyValueRegex = Regex(
        pattern = "(?i)\\b(BDUSS|STOKEN|BAIDUID|BAIDUZID|tbs)(\\s*[=:]\\s*)([^\\s&;,\"'\\r\\n]+)"
    )

    /**
     * Redacts sensitive authentication tokens (BDUSS, STOKEN, tbs, Cookie, Authorization, etc.)
     * from crash logs and diagnostic stack traces before persisting or displaying them.
     */
    fun redactSensitiveData(raw: String): String {
        if (raw.isEmpty()) return raw
        val headersScrubbed = sensitiveHeaderLineRegex.replace(raw) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}<redacted>"
        }
        return sensitiveKeyValueRegex.replace(headersScrubbed) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}<redacted>"
        }
    }

    // Continuous crash window: 60 seconds
    const val CRASH_LOOP_WINDOW_MS = 60_000L
    // Threshold to trigger safe mode / crash loop alert
    const val CRASH_LOOP_THRESHOLD = 2

    private var defaultHandler: Thread.UncaughtExceptionHandler? = null
    private val isCrashing = AtomicBoolean(false)
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        isInitialized = true
        defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(this)
    }

    internal fun markResetRequestedInDir(filesDir: File) {
        runCatching {
            val flagFile = File(filesDir, RESET_FLAG_FILE_NAME)
            flagFile.writeText(System.currentTimeMillis().toString())
        }
    }

    internal fun consumeResetFlagInDir(filesDir: File): Boolean {
        return runCatching {
            val flagFile = File(filesDir, RESET_FLAG_FILE_NAME)
            if (flagFile.exists()) {
                flagFile.delete()
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    internal fun trimHistoricalCrashLogs(dir: File, maxKeep: Int = 5) {
        val files = dir.listFiles()
            ?.filter { it.isFile && it.name != "latest_crash.txt" }
            ?.sortedByDescending { it.lastModified() }
        if (files != null && files.size > maxKeep) {
            files.drop(maxKeep).forEach { runCatching { it.delete() } }
        }
    }

    /**
     * Writes a cross-process flag file requesting the main process to reset crash-loop state
     * on next startup (avoids writing MODE_PRIVATE SharedPreferences from ':crash').
     */
    fun markResetRequested(context: Context) {
        markResetRequestedInDir(context.filesDir)
    }

    /**
     * Consumes the cross-process reset flag file if present and clears SP state in the caller process.
     */
    fun consumeResetFlag(context: Context): Boolean {
        val consumed = runCatching { consumeResetFlagInDir(context.filesDir) }.getOrDefault(false)
        if (consumed) {
            markAppStartedSuccessfully(context)
        }
        return consumed
    }

    /**
     * Reads a crash report from disk path, enforcing canonical containment under [allowedDir] when
     * provided, and falling back to a provided inline string if unavailable.
     */
    fun readCrashReportFromPath(
        filePath: String?,
        fallback: String? = null,
        allowedDir: File? = null,
    ): String {
        if (!filePath.isNullOrBlank()) {
            val fromFile = runCatching {
                val file = File(filePath).canonicalFile
                if (allowedDir != null) {
                    val root = allowedDir.canonicalFile
                    val rootPrefix = root.path.trimEnd(File.separatorChar) + File.separatorChar
                    if (!file.path.startsWith(rootPrefix)) {
                        return@runCatching null
                    }
                }
                if (file.exists() && file.isFile) file.readText() else null
            }.getOrNull()
            if (!fromFile.isNullOrBlank()) {
                return redactSensitiveData(fromFile)
            }
        }
        return fallback?.takeIf { it.isNotBlank() }?.let(::redactSensitiveData) ?: "No crash report available"
    }

    /**
     * Resets crash count once the app runs stably for an initial grace period.
     */
    fun markAppStartedSuccessfully(context: Context) {
        runCatching {
            File(context.filesDir, RESET_FLAG_FILE_NAME).delete()
        }
        runCatching {
            val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
            sp.edit {
                putInt(KEY_CRASH_COUNT, 0)
                putBoolean(KEY_IS_CRASH_LOOP, false)
            }
        }
    }

    fun isCrashLoop(context: Context): Boolean {
        return runCatching {
            val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
            sp.getBoolean(KEY_IS_CRASH_LOOP, false)
        }.getOrDefault(false)
    }

    /**
     * Pure calculation logic for crash loop detection.
     * Returns Pair(newCount, isLoop).
     */
    fun calculateCrashLoop(
        lastCrashTime: Long,
        prevCount: Int,
        currentTime: Long,
        windowMs: Long = CRASH_LOOP_WINDOW_MS,
        threshold: Int = CRASH_LOOP_THRESHOLD
    ): Pair<Int, Boolean> {
        val newCount = if (currentTime - lastCrashTime in 0 until windowMs) {
            prevCount + 1
        } else {
            1
        }
        val isLoop = newCount >= threshold
        return Pair(newCount, isLoop)
    }

    /**
     * Checks and updates crash count in SharedPreferences. Returns whether crash loop threshold was reached.
     */
    @SuppressLint("ApplySharedPref")
    fun recordCrashAndCheckLoop(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        return runCatching {
            consumeResetFlag(context)
            val sp = context.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)
            val lastCrashTime = sp.getLong(KEY_LAST_CRASH_TIME, 0L)
            val prevCount = sp.getInt(KEY_CRASH_COUNT, 0)

            val (newCount, isLoop) = calculateCrashLoop(lastCrashTime, prevCount, now)

            // Synchronous commit is required here because the process is about to terminate.
            sp.edit(commit = true) {
                putLong(KEY_LAST_CRASH_TIME, now)
                putInt(KEY_CRASH_COUNT, newCount)
                putBoolean(KEY_IS_CRASH_LOOP, isLoop)
            }

            isLoop
        }.getOrDefault(false)
    }

    fun buildCrashReport(context: Context?, throwable: Throwable, isLoop: Boolean = false): String {
        val sb = StringBuilder()
        val pInfo: PackageInfo? = context?.let { ctx ->
            runCatching {
                val pm = ctx.packageManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(ctx.packageName, 0)
                }
            }.getOrNull()
        }

        val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
        val crashTimeStr = timeFormat.format(Date())

        sb.append("========== TiebaLimp Crash Report ==========\n")
        sb.append("Time: ").append(crashTimeStr).append("\n")
        val vCode = pInfo?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong()
        } ?: 0L
        sb.append("App Version: ").append(pInfo?.versionName ?: "unknown")
            .append(" (").append(vCode).append(")\n")
        sb.append("OS Version: Android ").append(Build.VERSION.RELEASE ?: "unknown")
            .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
        sb.append("Device: ").append(Build.MANUFACTURER ?: "unknown").append(" ")
            .append(Build.MODEL ?: "unknown").append(" (").append(Build.PRODUCT ?: "unknown").append(")\n")
        val abis = Build.SUPPORTED_ABIS?.joinToString(", ") ?: "unknown"
        sb.append("ABIs: ").append(abis).append("\n")
        sb.append("Crash Loop Detected: ").append(if (isLoop) "YES (Multiple crashes within 60s)" else "NO").append("\n")
        sb.append("--------------------------------------------\n")
        sb.append("Exception: ").append(throwable.javaClass.name).append(": ").append(throwable.message ?: "No message").append("\n\n")

        val sw = StringWriter()
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        pw.flush()
        sb.append(sw.toString())

        return redactSensitiveData(sb.toString())
    }

    fun saveCrashReportToDisk(context: Context, report: String): File? {
        return runCatching {
            val dir = File(context.filesDir, "crash_logs")
            if (!dir.exists()) dir.mkdirs()

            // Keep at most 5 historical crash logs (excluding latest_crash.txt)
            trimHistoricalCrashLogs(dir, maxKeep = 5)

            val file = File(dir, "crash_${System.currentTimeMillis()}.txt")
            file.writeText(report)

            // Also update latest_crash.txt
            val latest = File(dir, "latest_crash.txt")
            latest.writeText(report)
            file
        }.getOrNull()
    }

    /**
     * Performs a non-destructive safe recovery reset.
     * Clears disk caches, Webview caches, Sketch caches, and resets volatile states.
     * Preserves user account credentials, login cookies, and offline SQLite data.
     */
    fun performSafeReset(context: Context) {
        runCatching {
            // 1. Clear WebResourceInterceptor cache
            WebResourceInterceptor.clearCache()
        }
        runCatching {
            // 2. Clear volatile cache directories
            context.cacheDir?.deleteRecursively()
            context.codeCacheDir?.deleteRecursively()
        }
        runCatching {
            // 3. Clear WebView app cache directory
            File(context.dataDir, "app_webview").deleteRecursively()
        }
        runCatching {
            // 4. Signal main process to reset crash-loop counter via flag file
            markResetRequested(context)
        }
    }

    override fun uncaughtException(t: Thread, e: Throwable) {
        if (!isCrashing.compareAndSet(false, true)) {
            // Secondary crash in the middle of crash handling
            defaultHandler?.uncaughtException(t, e)
            return
        }

        try {
            val app = App.INSTANCE
            val isLoop = recordCrashAndCheckLoop(app)
            val report = buildCrashReport(app, e, isLoop)
            val savedFile = saveCrashReportToDisk(app, report)

            // Launch CrashRecoveryActivity in :crash process; pass file path to avoid Binder size limit
            val intent = Intent(app, CrashRecoveryActivity::class.java).apply {
                if (savedFile != null) {
                    putExtra(CrashRecoveryActivity.EXTRA_CRASH_FILE_PATH, savedFile.absolutePath)
                } else {
                    putExtra(CrashRecoveryActivity.EXTRA_CRASH_REPORT, report.take(MAX_FALLBACK_REPORT_CHARS))
                }
                putExtra(CrashRecoveryActivity.EXTRA_IS_CRASH_LOOP, isLoop)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            app.startActivity(intent)

            // Terminate main process cleanly
            app.removeAllActivity()
            Process.killProcess(Process.myPid())
            exitProcess(10)
        } catch (fatal: Throwable) {
            Log.e(TAG, "Fatal error inside crash handler", fatal)
            defaultHandler?.uncaughtException(t, e)
        }
    }
}
