package com.huanchengfly.tieba.post.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.huanchengfly.tieba.post.utils.AppCoroutines
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.Util
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.launch

class BootCompleteSignReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_BOOT_COMPLETED != intent.action) {
            return
        }
        val appContext = context.applicationContext ?: context
        val pendingResult = goAsync()
        AppCoroutines.ioScope.launch {
            try {
                runCatching {
                    val autoSign = appContext.appPreferences.autoSign
                    if (autoSign) {
                        val autoSignTimeStr = appContext.appPreferences.autoSignTime ?: "09:00"
                        if (Util.getTimeInMillis(autoSignTimeStr) > System.currentTimeMillis()) {
                            TiebaUtil.initAutoSign(appContext)
                        } else {
                            val signDay = appContext.appPreferences.signDay
                            if (signDay != TiebaUtil.currentSignDayKey()) {
                                TiebaUtil.startSign(appContext)
                            }
                            TiebaUtil.initAutoSign(appContext)
                        }
                    }
                }.onFailure { e ->
                    Log.e(TAG, "BootCompleteSignReceiver execution failed", e)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootCompleteSign"
    }
}
