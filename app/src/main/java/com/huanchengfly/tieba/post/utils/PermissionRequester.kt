package com.huanchengfly.tieba.post.utils

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.hjq.permissions.OnPermissionDescription
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.permission.base.IPermission
import com.huanchengfly.tieba.post.components.dialogs.RequestPermissionTipDialog

class ShowPermissionTipDescription(val permissions: List<String>, val description: String) :
    OnPermissionDescription {
    companion object {
        @JvmStatic
        val HANDLER: Handler = Handler(Looper.getMainLooper())
    }

    constructor(permissionData: PermissionUtils.PermissionData) : this(
        permissionData.permissions,
        permissionData.desc
    )

    private var mRequestFlag = false
    private var tipDialog: RequestPermissionTipDialog? = null

    override fun askWhetherRequestPermission(
        activity: Activity,
        requestList: MutableList<IPermission>,
        continueRequestRunnable: Runnable,
        breakRequestRunnable: Runnable
    ) {
        continueRequestRunnable.run()
    }

    override fun onRequestPermissionStart(
        activity: Activity,
        requestList: MutableList<IPermission>
    ) {
        mRequestFlag = true
        HANDLER.postDelayed({
            if (!mRequestFlag) {
                return@postDelayed
            }
            if (activity.isFinishing || activity.isDestroyed) {
                return@postDelayed
            }
            tipDialog = RequestPermissionTipDialog(
                activity,
                PermissionUtils.PermissionData(permissions, description)
            ).apply { show() }
        }, 300)
    }

    override fun onRequestPermissionEnd(
        activity: Activity,
        requestList: MutableList<IPermission>
    ) {
        mRequestFlag = false
        runCatching { tipDialog?.dismiss() }
    }
}

class PermissionRequester(val context: Context) {
    var permissions: List<String> = emptyList()
    var description: String = ""
    var unchecked: Boolean = false
    var onGranted: (() -> Unit)? = null
    var onDenied: (() -> Unit)? = null

    fun start() {
        val mappedPermissions = PermissionUtils.toIPermissions(permissions)
        if (mappedPermissions.isEmpty() || XXPermissions.isGrantedPermissions(context, mappedPermissions)) {
            onGranted?.invoke()
        } else {
            XXPermissions.with(context)
                .permissions(mappedPermissions)
                .description(ShowPermissionTipDescription(permissions, description))
                .apply {
                    if (unchecked) {
                        unchecked()
                    }
                }
                .request { _, deniedList ->
                    if (deniedList.isEmpty()) {
                        onGranted?.invoke()
                    } else {
                        onDenied?.invoke()
                    }
                }
        }
    }
}

fun Context.requestPermission(
    builder: PermissionRequester.() -> Unit
) {
    PermissionRequester(this).apply(builder).start()
}
