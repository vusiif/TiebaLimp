package com.huanchengfly.tieba.post.api

import com.huanchengfly.tieba.post.utils.MobileInfoUtil

interface TiebaSessionProvider {
    fun getBduss(): String? = null
    fun getSToken(): String? = null
    fun getUid(): String? = null
    fun getZid(): String? = null
    fun getTbs(): String? = null
    fun getNameShow(): String? = null
    fun getCookie(): String? = null
    fun isLoggedIn(): Boolean = false
}

data class TiebaOaidInfo(
    val encodedOAID: String = "",
    val statusCode: Int = 0,
    val isOAIDSupported: Boolean = false,
    val isTrackLimited: Boolean = false,
)

interface TiebaNetworkConfig {
    val session: TiebaSessionProvider

    fun getClientId(): String? = null
    fun getBaiduId(): String? = null
    suspend fun saveBaiduId(value: String) {}
    fun canPersistCookies(): Boolean = false
    fun getActiveTimestamp(): Long = 0L
    fun getSampleId(): String? = null
    fun getNewCuid(): String = ""
    fun getFinalCuid(): String = ""
    fun getAid(): String = ""
    fun getAndroidId(defaultValue: String = "000"): String = defaultValue
    fun getPhoneImei(): String = MobileInfoUtil.DEFAULT_IMEI
    fun getUserAgent(): String? = null
    fun getOaidInfo(): TiebaOaidInfo = TiebaOaidInfo()
    fun getFirstInstallTime(): Long = 0L
    fun getLastUpdateTime(): Long = 0L
    fun getScreenDensity(): Float = 1f
    fun getScreenWidth(): Int = 0
    fun getScreenHeight(): Int = 0
    fun isNetworkConnected(): Boolean = false
    fun getNetTypeInt(): Int = 3
    fun getNetTypeString(): String = "3"
    fun getUnknownErrorMessage(): String = "Unknown error"
    fun getTimeoutErrorMessage(): String = "Connection timed out"
    fun getNoConnectivityErrorMessage(): String = "No network connectivity"
}

private object DefaultTiebaSessionProvider : TiebaSessionProvider

private object DefaultTiebaNetworkConfig : TiebaNetworkConfig {
    override val session: TiebaSessionProvider = DefaultTiebaSessionProvider
}

object TiebaNetworkRuntime {
    @Volatile
    var config: TiebaNetworkConfig = DefaultTiebaNetworkConfig
        private set

    fun init(config: TiebaNetworkConfig) {
        this.config = config
    }

    fun initIfDefault(config: TiebaNetworkConfig) {
        if (this.config === DefaultTiebaNetworkConfig) {
            this.config = config
        }
    }
}
