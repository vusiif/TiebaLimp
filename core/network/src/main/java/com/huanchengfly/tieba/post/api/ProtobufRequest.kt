package com.huanchengfly.tieba.post.api

import android.content.Context
import android.os.Build
import com.huanchengfly.tieba.post.api.models.OAID
import com.huanchengfly.tieba.post.api.models.protos.AppPosInfo
import com.huanchengfly.tieba.post.api.models.protos.CommonRequest
import com.huanchengfly.tieba.post.api.models.protos.frsPage.AdParam
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import com.huanchengfly.tieba.post.api.retrofit.body.MyMultipartBody
import com.huanchengfly.tieba.post.toJson
import com.huanchengfly.tieba.post.utils.DeviceUtils
import com.huanchengfly.tieba.post.utils.MobileInfoUtil
import com.huanchengfly.tieba.post.utils.NetworkUtil
import com.huanchengfly.tieba.post.utils.base64EncodeUtf8
import com.squareup.wire.Message
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val BOUNDARY = "--------7da3d81520810*"

fun buildProtobufRequestBody(
    data: Message<*, *>,
    clientVersion: ClientVersion = ClientVersion.TIEBA_V11,
    needSToken: Boolean = true,
    stoken: String? = null,
): MyMultipartBody {
    return MyMultipartBody.Builder(BOUNDARY)
        .apply {
            setType(MyMultipartBody.FORM)
            if (clientVersion != ClientVersion.TIEBA_V12 && clientVersion != ClientVersion.TIEBA_V12_POST) {
                addFormDataPart(Param.CLIENT_VERSION, clientVersion.version)
            }
            if (needSToken) {
                val sToken = stoken ?: TiebaNetworkRuntime.config.session.getSToken()
                if (sToken != null) addFormDataPart(Param.STOKEN, sToken)
            }
            addFormDataPart("data", "file", data.encode().toRequestBody())
        }
        .build()
}

fun buildAdParam(
    load_count: Int = 0,
    refresh_count: Int = 4,
    yoga_lib_version: String? = "1.0"
): AdParam {
    return AdParam(
        load_count = load_count,
        refresh_count = refresh_count,
        yoga_lib_version = yoga_lib_version
    )
}

fun buildAppPosInfo(): AppPosInfo {
    return AppPosInfo(
        addr_timestamp = 0L,
        ap_connected = true,
        ap_mac = "02:00:00:00:00:00",
        asp_shown_info = "",
        coordinate_type = "BD09LL"
    )
}

interface CommonRequestDeps {
    fun getBduss(): String?
    fun getSToken(): String?
    fun getZid(): String?
    fun getClientId(): String
    fun getOsVersion(): String
    fun getPhoneImei(): String
    fun getTimestamp(): Long
    fun getActiveTimestamp(): Long
    fun getAndroidId(): String
    fun getEncodedAndroidId(): String
    fun getBrand(): String
    fun getAid(): String
    fun getCuid(): String
    fun getDeviceScore(): String
    fun getEventDay(): String
    fun getFirstInstallTime(): Long
    fun getLastUpdateTime(): Long
    fun getModel(): String
    fun getNetType(): Int
    fun getOaidJson(): String
    fun getEncodedOaid(): String
    fun getSampleId(): String?
    fun getScreenDip(): Double
    fun getScreenHeight(): Int
    fun getScreenWidth(): Int
    fun getUserAgent(append: String): String
}

private class RuntimeCommonRequestDeps(
    private val context: Context?,
) : CommonRequestDeps {
    private val config get() = TiebaNetworkRuntime.config
    override fun getBduss(): String? = config.session.getBduss()
    override fun getSToken(): String? = config.session.getSToken()
    override fun getZid(): String? = config.session.getZid()
    override fun getClientId(): String = config.getClientId() ?: RetrofitTiebaApi.randomClientId
    override fun getOsVersion(): String = "${Build.VERSION.SDK_INT}"
    override fun getPhoneImei(): String = context?.let { MobileInfoUtil.getIMEI(it) } ?: config.getPhoneImei()
    override fun getTimestamp(): Long = System.currentTimeMillis()
    override fun getActiveTimestamp(): Long = config.getActiveTimestamp()
    override fun getAndroidId(): String = config.getAndroidId("000")
    override fun getEncodedAndroidId(): String = base64EncodeUtf8(config.getAndroidId("000"))
    override fun getBrand(): String = Build.BRAND
    override fun getAid(): String = config.getAid()
    override fun getCuid(): String = config.getNewCuid()
    override fun getDeviceScore(): String = "${DeviceUtils.getDeviceScore()}"
    override fun getEventDay(): String = SimpleDateFormat("yyyyMdd", Locale.getDefault()).format(
        Date(System.currentTimeMillis())
    )
    override fun getFirstInstallTime(): Long = config.getFirstInstallTime()
    override fun getLastUpdateTime(): Long = config.getLastUpdateTime()
    override fun getModel(): String = Build.MODEL
    override fun getNetType(): Int = context?.let { NetworkUtil.getNetTypeInt(it) } ?: config.getNetTypeInt()
    override fun getOaidJson(): String = OAID().toJson()
    override fun getEncodedOaid(): String = config.getOaidInfo().encodedOAID
    override fun getSampleId(): String? = config.getSampleId()
    override fun getScreenDip(): Double = config.getScreenDensity().toDouble()
    override fun getScreenHeight(): Int = com.huanchengfly.tieba.post.api.getScreenHeight()
    override fun getScreenWidth(): Int = com.huanchengfly.tieba.post.api.getScreenWidth()
    override fun getUserAgent(append: String): String =
        com.huanchengfly.tieba.post.api.getUserAgent(append)
}

fun buildCommonRequest(
    context: Context? = null,
    clientVersion: ClientVersion = ClientVersion.TIEBA_V11,
    bduss: String? = null,
    stoken: String? = null,
    tbs: String? = null,
): CommonRequest = buildCommonRequestInternal(
    clientVersion = clientVersion,
    bduss = bduss,
    stoken = stoken,
    tbs = tbs,
    deps = RuntimeCommonRequestDeps(context),
)

fun buildCommonRequestInternal(
    clientVersion: ClientVersion = ClientVersion.TIEBA_V11,
    bduss: String? = null,
    stoken: String? = null,
    tbs: String? = null,
    deps: CommonRequestDeps,
): CommonRequest = when (clientVersion) {
    ClientVersion.TIEBA_V11 -> {
        CommonRequest(
            BDUSS = bduss ?: deps.getBduss(),
            _client_id = deps.getClientId(),
            _client_type = 2,
            _client_version = clientVersion.version,
            _os_version = deps.getOsVersion(),
            _phone_imei = deps.getPhoneImei(),
            _timestamp = deps.getTimestamp(),
            brand = deps.getBrand(),
            c3_aid = deps.getAid(),
            cuid = deps.getCuid(),
            cuid_galaxy2 = deps.getCuid(),
            cuid_gid = "",
            from = "1024324o",
            is_teenager = 0,
            lego_lib_version = "3.0.0",
            model = deps.getModel(),
            net_type = deps.getNetType(),
            oaid = deps.getOaidJson(),
            pversion = "1.0.3",
            sample_id = deps.getSampleId(),
            stoken = stoken ?: deps.getSToken(),
        )
    }

    ClientVersion.TIEBA_V12 -> {
        CommonRequest(
            BDUSS = bduss ?: deps.getBduss(),
            _client_id = deps.getClientId(),
            _client_type = 2,
            _client_version = clientVersion.version,
            _os_version = deps.getOsVersion(),
            _phone_imei = deps.getPhoneImei(),
            _timestamp = deps.getTimestamp(),
            active_timestamp = deps.getActiveTimestamp(),
            android_id = deps.getEncodedAndroidId(),
            brand = deps.getBrand(),
            c3_aid = deps.getAid(),
            cmode = 1,
            cuid = deps.getCuid(),
            cuid_galaxy2 = deps.getCuid(),
            cuid_gid = "",
            event_day = deps.getEventDay(),
            extra = "",
            first_install_time = deps.getFirstInstallTime(),
            framework_ver = "3340042",
            from = "1020031h",
            is_teenager = 0,
            last_update_time = deps.getLastUpdateTime(),
            lego_lib_version = "3.0.0",
            model = deps.getModel(),
            net_type = deps.getNetType(),
            oaid = "",
            personalized_rec_switch = 1,
            pversion = "1.0.3",
            q_type = 0,
            sample_id = deps.getSampleId(),
            scr_dip = deps.getScreenDip(),
            scr_h = deps.getScreenHeight(),
            scr_w = deps.getScreenWidth(),
            sdk_ver = "2.34.0",
            start_scheme = "",
            start_type = 1,
            stoken = stoken ?: deps.getSToken(),
            swan_game_ver = "1038000",
            user_agent = deps.getUserAgent("tieba/${clientVersion.version}"),
            z_id = deps.getZid()
        )
    }

    ClientVersion.TIEBA_V12_POST -> {
        CommonRequest(
            BDUSS = bduss ?: deps.getBduss(),
            _client_id = deps.getClientId(),
            _client_type = 2,
            _client_version = clientVersion.version,
            _os_version = deps.getOsVersion(),
            _phone_imei = deps.getPhoneImei(),
            _timestamp = deps.getTimestamp(),
            active_timestamp = deps.getActiveTimestamp(),
            android_id = deps.getAndroidId(),
            applist = "",
            brand = deps.getBrand(),
            c3_aid = deps.getAid(),
            cmode = 1,
            cuid = deps.getCuid(),
            cuid_galaxy2 = deps.getCuid(),
            cuid_gid = "",
            device_score = deps.getDeviceScore(),
            event_day = deps.getEventDay(),
            extra = "",
            first_install_time = deps.getFirstInstallTime(),
            framework_ver = "3340042",
            from = "1020031h",
            is_teenager = 0,
            last_update_time = deps.getLastUpdateTime(),
            lego_lib_version = "3.0.0",
            model = deps.getModel(),
            net_type = deps.getNetType(),
            oaid = deps.getEncodedOaid(),
            personalized_rec_switch = 1,
            pversion = "1.0.3",
            q_type = 0,
            sample_id = deps.getSampleId(),
            scr_dip = deps.getScreenDip(),
            scr_h = deps.getScreenHeight(),
            scr_w = deps.getScreenWidth(),
            sdk_ver = "2.34.0",
            start_scheme = "",
            start_type = 1,
            stoken = stoken ?: deps.getSToken(),
            swan_game_ver = "1038000",
            tbs = tbs,
            user_agent = deps.getUserAgent("tieba/${clientVersion.version}"),
            z_id = deps.getZid()
        )
    }
}
