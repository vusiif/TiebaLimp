package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.TiebaNetworkConfig
import com.huanchengfly.tieba.post.api.TiebaOaidInfo
import com.huanchengfly.tieba.post.api.TiebaSessionProvider
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.ClientUtils
import com.huanchengfly.tieba.post.utils.CuidUtils
import com.huanchengfly.tieba.post.utils.MobileInfoUtil
import com.huanchengfly.tieba.post.utils.NetworkUtil
import com.huanchengfly.tieba.post.utils.UIDUtil

internal object AppTiebaNetworkConfig : TiebaNetworkConfig {
    override val session: TiebaSessionProvider = object : TiebaSessionProvider {
        override fun getBduss(): String? = AccountUtil.getBduss()
        override fun getSToken(): String? = AccountUtil.getSToken()
        override fun getUid(): String? = AccountUtil.getUid()
        override fun getZid(): String? = AccountUtil.getAccountInfo { zid }
        override fun getTbs(): String? = AccountUtil.getLoginInfo()?.tbs
        override fun getNameShow(): String? = AccountUtil.getLoginInfo()?.nameShow
        override fun getCookie(): String? = AccountUtil.getCookie()
        override fun isLoggedIn(): Boolean = AccountUtil.isLoggedIn()
    }

    override fun getClientId(): String? = ClientUtils.clientId
    override fun getBaiduId(): String? = ClientUtils.baiduId
    override suspend fun saveBaiduId(value: String) {
        ClientUtils.saveBaiduId(App.INSTANCE, value)
    }

    override fun canPersistCookies(): Boolean = App.isInitialized && !App.isIsolatedProcess
    override fun getActiveTimestamp(): Long = ClientUtils.activeTimestamp
    override fun getSampleId(): String? = ClientUtils.sampleId
    override fun getNewCuid(): String = CuidUtils.getNewCuid()
    override fun getFinalCuid(): String = UIDUtil.finalCUID
    override fun getAid(): String = UIDUtil.getAid()
    override fun getAndroidId(defaultValue: String): String = UIDUtil.getAndroidId(defaultValue)
    override fun getPhoneImei(): String = MobileInfoUtil.getIMEI(App.INSTANCE)
    override fun getUserAgent(): String? = App.Config.userAgent
    override fun getOaidInfo(): TiebaOaidInfo = TiebaOaidInfo(
        encodedOAID = App.Config.encodedOAID,
        statusCode = App.Config.statusCode,
        isOAIDSupported = App.Config.isOAIDSupported,
        isTrackLimited = App.Config.isTrackLimited,
    )

    override fun getFirstInstallTime(): Long = App.Config.appFirstInstallTime
    override fun getLastUpdateTime(): Long = App.Config.appLastUpdateTime
    override fun getScreenDensity(): Float = App.ScreenInfo.DENSITY
    override fun getScreenWidth(): Int = App.ScreenInfo.EXACT_SCREEN_WIDTH
    override fun getScreenHeight(): Int = App.ScreenInfo.EXACT_SCREEN_HEIGHT
    override fun isNetworkConnected(): Boolean =
        runCatching { NetworkUtil.isNetworkConnected(App.INSTANCE) }.getOrDefault(false)

    override fun getNetTypeInt(): Int = NetworkUtil.getNetTypeInt(App.INSTANCE)
    override fun getNetTypeString(): String = NetworkUtil.getNetTypeString(App.INSTANCE)
    override fun getUnknownErrorMessage(): String =
        runCatching { App.INSTANCE.getString(R.string.error_unknown) }.getOrDefault("Unknown error")

    override fun getTimeoutErrorMessage(): String =
        runCatching { App.INSTANCE.getString(R.string.connectivity_timeout) }.getOrDefault("Connection timed out")

    override fun getNoConnectivityErrorMessage(): String =
        runCatching { App.INSTANCE.getString(R.string.no_internet_connectivity) }.getOrDefault("No network connectivity")
}
