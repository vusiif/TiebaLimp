package com.huanchengfly.tieba.post.components

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.github.gzuliyujiang.oaid.DeviceID
import com.github.gzuliyujiang.oaid.IGetter
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.helios.Base32

object OAIDGetter : Application.ActivityLifecycleCallbacks, IGetter {
    internal fun applyDisabledOaidState() {
        App.Config.inited = true
        App.Config.isOAIDSupported = false
        App.Config.oaid = ""
        App.Config.encodedOAID = ""
        App.Config.statusCode = -200
        App.Config.isTrackLimited = true
    }

    fun onPreferenceChanged(enabled: Boolean) {
        if (!enabled) {
            applyDisabledOaidState()
        } else if (App.Config.oaid.isEmpty()) {
            App.Config.inited = false
        }
    }

    internal fun fetchOaidIfEnabled(
        isEnabled: Boolean,
        isSupported: () -> Boolean,
        fetch: () -> Unit,
    ) {
        if (!isEnabled) {
            applyDisabledOaidState()
            return
        }
        val supported = isSupported()
        App.Config.isOAIDSupported = supported
        if (supported) {
            fetch()
        } else {
            App.Config.inited = true
            App.Config.statusCode = -200
            App.Config.isTrackLimited = false
        }
    }

    internal fun handleOaidComplete(isEnabled: Boolean, result: String) {
        if (!isEnabled) {
            applyDisabledOaidState()
            return
        }
        App.Config.inited = true
        App.Config.oaid = result
        App.Config.encodedOAID = Base32.encode(result.encodeToByteArray())
        App.Config.statusCode = 0
        App.Config.isTrackLimited = false
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {}

    override fun onActivityResumed(activity: Activity) {
        if (!App.Config.inited) {
            fetchOaidIfEnabled(
                isEnabled = activity.appPreferences.enableOaidCollection,
                isSupported = { DeviceID.supportedOAID(activity) },
                fetch = { DeviceID.getOAID(activity, this) },
            )
        }
    }

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityStopped(activity: Activity) {}

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {}

    override fun onOAIDGetComplete(result: String) {
        handleOaidComplete(
            isEnabled = App.INSTANCE.appPreferences.enableOaidCollection,
            result = result,
        )
    }

    override fun onOAIDGetError(error: Exception?) {
        if (!App.INSTANCE.appPreferences.enableOaidCollection) {
            applyDisabledOaidState()
            return
        }
        App.Config.inited = true
        App.Config.statusCode = -100
        App.Config.isTrackLimited = true
    }
}