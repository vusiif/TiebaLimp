package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.dataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

object ClientUtils {
    private const val TAG = "ClientUtils"
    private const val CLIENT_ID = "client_id"
    private const val SAMPLE_ID = "sample_id"
    private const val BAIDU_ID = "baidu_id"
    private const val ACTIVE_TIMESTAMP = "active_timestamp"

    private val clientIdKey by lazy { stringPreferencesKey(CLIENT_ID) }
    private val sampleIdKey by lazy { stringPreferencesKey(SAMPLE_ID) }
    private val baiduIdKey by lazy { stringPreferencesKey(BAIDU_ID) }
    private val activeTimestampKey by lazy { longPreferencesKey(ACTIVE_TIMESTAMP) }

    private lateinit var contextWeakReference: WeakReference<Context>
    private val context: Context
        get() = contextWeakReference.get() ?: App.INSTANCE

    @Volatile
    var clientId: String? = null
    @Volatile
    var sampleId: String? = null
    @Volatile
    var baiduId: String? = null
    @Volatile
    var activeTimestamp: Long = System.currentTimeMillis()

    fun init(context: Context) {
        contextWeakReference = WeakReference(context)
        AppCoroutines.ioScope.launch {
            val prefs = context.dataStore.data.firstOrNull()
            if (prefs != null) {
                clientId = prefs[clientIdKey]
                sampleId = prefs[sampleIdKey]
                baiduId = prefs[baiduIdKey]
                activeTimestamp = prefs[activeTimestampKey] ?: System.currentTimeMillis()
            }
            sync(context)
        }
    }

    suspend fun saveBaiduId(context: Context, id: String) {
        baiduId = id
        context.dataStore.edit {
            it[baiduIdKey] = id
        }
    }

    suspend fun setActiveTimestamp() {
        activeTimestamp = System.currentTimeMillis()
        context.dataStore.edit {
            it[activeTimestampKey] = activeTimestamp
        }
    }

    private suspend fun save(context: Context, clientId: String, sampleId: String) {
        context.dataStore.edit {
            it[clientIdKey] = clientId
            it[sampleIdKey] = sampleId
        }
    }

    private suspend fun sync(context: Context) {
        TiebaApi.getInstance()
            .syncFlow(clientId)
            .catch { Log.w(TAG, "Failed to sync client id", it) }
            .collect {
                clientId = it.client.clientId
                sampleId = it.wlConfig.sampleId
                save(context, it.client.clientId, it.wlConfig.sampleId)
            }
    }
}