package com.huanchengfly.tieba.post.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.huanchengfly.tieba.post.utils.AppCoroutines
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.launch

class AutoSignAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext ?: context
        val pendingResult = goAsync()
        AppCoroutines.ioScope.launch {
            try {
                runCatching {
                    TiebaUtil.startSign(appContext)
                }.onFailure { e ->
                    Log.e(TAG, "Failed to start sign in AutoSignAlarm", e)
                }
                runCatching {
                    if (appContext.appPreferences.autoSign) {
                        TiebaUtil.initAutoSign(appContext)
                    }
                }.onFailure { e ->
                    Log.e(TAG, "Failed to re-init auto sign in AutoSignAlarm", e)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val TAG: String = "AutoSignAlarm"
    }
}
