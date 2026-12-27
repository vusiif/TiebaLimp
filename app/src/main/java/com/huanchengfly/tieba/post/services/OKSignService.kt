package com.huanchengfly.tieba.post.services

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.models.SignResultBean
import com.huanchengfly.tieba.post.models.SignDataBean
import com.huanchengfly.tieba.post.pendingIntentFlagImmutable
import com.huanchengfly.tieba.post.ui.common.theme.utils.ThemeUtils
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.ProgressListener
import com.huanchengfly.tieba.post.utils.SingleAccountSigner
import com.huanchengfly.tieba.post.utils.extension.addFlag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

class OKSignService : Service(), CoroutineScope, ProgressListener {
    private val job = SupervisorJob()
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Uncaught coroutine exception in OKSignService", throwable)
    }
    override val coroutineContext: CoroutineContext
        get() = Dispatchers.Main + job + exceptionHandler

    private var signJob: Job? = null
    private var lastSignData: SignDataBean? = null
    @Volatile
    private var latestStartId: Int = -1

    private val notificationManager: NotificationManagerCompat by lazy {
        NotificationManagerCompat.from(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand")
        latestStartId = startId
        if (intent?.action == ACTION_START_SIGN) {
            if (signJob?.isActive == true) {
                Log.i(TAG, "Signing already in progress, ignoring duplicate start request")
                return START_NOT_STICKY
            }
            val useOfficialOksign = intent.getBooleanExtra(EXTRA_USE_OFFICIAL_OKSIGN, true)
            val slowMode = intent.getBooleanExtra(EXTRA_SLOW_MODE, true)
            val notification = buildNotification(
                getString(R.string.title_loading_data),
                getString(R.string.text_please_wait)
            ).build()
            val started = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                true
            }.getOrElse { e ->
                Log.e(TAG, "Failed to startForeground: ${e.message}", e)
                false
            }
            if (!started) {
                stopSelf()
                return START_NOT_STICKY
            }

            val loginInfo = AccountUtil.getLoginInfo()
            if (loginInfo != null) {
                lastSignData = null
                signJob = launch(exceptionHandler) {
                    try {
                        SingleAccountSigner(
                            this@OKSignService,
                            loginInfo,
                            useOfficialOksign = useOfficialOksign,
                            slowMode = slowMode
                        )
                            .apply {
                                setProgressListener(this@OKSignService)
                            }
                            .start()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.e(TAG, "Unexpected failure during OKSign", t)
                        runCatching {
                            ServiceCompat.stopForeground(
                                this@OKSignService,
                                ServiceCompat.STOP_FOREGROUND_DETACH
                            )
                        }
                        updateNotification(
                            getString(R.string.title_oksign_fail),
                            t.message ?: getString(R.string.title_oksign_fail),
                            isOngoing = false
                        )
                    } finally {
                        signJob = null
                        stopSelf(latestStartId)
                    }
                }
            } else {
                updateNotification(
                    getString(R.string.title_oksign_fail),
                    getString(R.string.text_login_first),
                    isOngoing = false
                )
                runCatching {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
                }
                stopSelf(latestStartId)
            }
        } else {
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            stopSelf(latestStartId)
        }
        return START_NOT_STICKY
    }

    /**
     * Posts the notification only when notifications are enabled and, on API 33+, the
     * POST_NOTIFICATIONS permission is granted. The notification is built lazily so no work
     * is done when the permission is missing.
     */
    private fun notifyIfPermitted(buildNotification: () -> Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!notificationManager.areNotificationsEnabled()) {
            return
        }
        notificationManager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun createNotificationChannel() {
        runCatching {
            if (notificationManager.getNotificationChannelCompat(NOTIFICATION_CHANNEL_ID) == null) {
                notificationManager.createNotificationChannel(
                    NotificationChannelCompat.Builder(
                        NOTIFICATION_CHANNEL_ID,
                        NotificationManagerCompat.IMPORTANCE_LOW
                    )
                        .setName(getString(R.string.title_oksign))
                        .setLightsEnabled(false)
                        .setShowBadge(false)
                        .build()
                )
            }
        }
    }

    private fun buildNotification(title: String, text: String?): NotificationCompat.Builder {
        createNotificationChannel()
        val color = runCatching {
            ThemeUtils.getColorByAttr(this, R.attr.colorPrimary)
        }.getOrElse {
            ContextCompat.getColor(this, R.color.default_color_primary)
        }
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setForegroundServiceBehavior(FOREGROUND_SERVICE_IMMEDIATE)
            .setContentText(text)
            .setContentTitle(title)
            .setSubText(getString(R.string.title_oksign))
            .setSmallIcon(R.drawable.ic_oksign)
            .setAutoCancel(true)
            .setStyle(NotificationCompat.BigTextStyle())
            .setColor(color)
    }

    private fun updateNotification(title: String, text: String, intent: Intent?) {
        runCatching {
            notifyIfPermitted {
                buildNotification(title, text)
                    .apply {
                        if (intent != null) {
                            setContentIntent(
                                PendingIntent.getActivity(
                                    this@OKSignService,
                                    0,
                                    intent,
                                    PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentFlagImmutable()
                                )
                            )
                        }
                    }
                    .build()
            }
        }
    }

    private fun updateNotification(title: String, text: String?, isOngoing: Boolean = true) {
        runCatching {
            notifyIfPermitted {
                val notification = buildNotification(title, text).build()
                if (isOngoing) {
                    notification.flags = notification.flags.addFlag(NotificationCompat.FLAG_ONGOING_EVENT)
                }
                notification
            }
        }
    }

    override fun onStart(total: Int) {
        updateNotification(getString(R.string.title_start_sign), null)
        if (total > 0) Toast.makeText(
            this,
            R.string.toast_oksign_start,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        coroutineContext.cancel()
    }

    override fun onProgressStart(signDataBean: SignDataBean, current: Int, total: Int) {
        lastSignData = signDataBean
        updateNotification(
            getString(
                R.string.title_signing_progress,
                signDataBean.userName,
                current,
                total
            ),
            getString(
                R.string.title_forum_name,
                signDataBean.forumName
            )
        )
    }

    override fun onProgressFinish(
        signDataBean: SignDataBean,
        signResultBean: SignResultBean,
        current: Int,
        total: Int
    ) {
        updateNotification(
            getString(
                R.string.title_signing_progress,
                signDataBean.userName,
                current + 1,
                total
            ),
            if (signResultBean.userInfo?.signBonusPoint != null)
                getString(
                    R.string.text_singing_progress_exp,
                    signDataBean.forumName,
                    signResultBean.userInfo.signBonusPoint
                )
            else
                getString(R.string.text_singing_progress, signDataBean.forumName)
        )
    }

    override fun onProgressFailure(
        signDataBean: SignDataBean,
        current: Int,
        total: Int,
        errorCode: Int,
        errorMsg: String
    ) {
        lastSignData = signDataBean
        updateNotification(
            getString(
                R.string.title_signing_progress,
                signDataBean.userName,
                current + 1,
                total
            ),
            getString(R.string.text_singing_progress_fail, signDataBean.forumName, errorMsg),
            isOngoing = true
        )
    }

    override fun onFinish(success: Boolean, signedCount: Int, total: Int) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val title = if (success || signedCount > 0 || total == 0) {
            getString(R.string.title_oksign_finish)
        } else {
            getString(R.string.title_oksign_fail)
        }
        val text = when {
            total <= 0 -> getString(R.string.text_oksign_no_signable)
            success -> getString(R.string.text_oksign_done, signedCount)
            else -> "${getString(R.string.text_oksign_done, signedCount)} ($signedCount/$total)"
        }
        updateNotification(title, text, launchIntent)
        if (success) {
            sendBroadcast(Intent(ACTION_SIGN_SUCCESS_ALL).setPackage(packageName))
        }
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        }
    }

    override fun onFailure(current: Int, total: Int, errorCode: Int, errorMsg: String) {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        }
        lastSignData.let {
            if (it == null) {
                updateNotification(getString(R.string.title_oksign_fail), errorMsg, isOngoing = false)
            } else {
                updateNotification(
                    getString(
                        R.string.title_signing_progress,
                        it.userName,
                        current + 1,
                        total
                    ),
                    getString(R.string.text_singing_progress_fail, it.forumName, errorMsg),
                    isOngoing = false
                )
            }
        }
    }

    companion object {
        const val TAG = "OKSignService"
        const val NOTIFICATION_CHANNEL_ID = "1"
        const val NOTIFICATION_ID = 1
        const val ACTION_SIGN_SUCCESS_ALL =
            "com.huanchengfly.tieba.post.service.action.SIGN_SUCCESS_ALL"
        const val ACTION_START_SIGN = "com.huanchengfly.tieba.post.service.action.ACTION_SIGN_START"
        const val EXTRA_USE_OFFICIAL_OKSIGN = "extra_use_official_oksign"
        const val EXTRA_SLOW_MODE = "extra_slow_mode"
    }
}
