package com.huanchengfly.tieba.post.utils;

import android.content.Context;

public class MobileInfoUtil {
    public static final String DEFAULT_IMEI = "000000000000000";

    /**
     * Returns a constant placeholder IMEI.
     * <p>
     * Reading the real device id via {@code TelephonyManager#getDeviceId()} requires the
     * signature-level {@code READ_PRIVILEGED_PHONE_STATE} permission and has been unavailable to
     * third-party apps since Android 10, so the placeholder is used on every API level.
     */
    public static String getIMEI(Context context) {
        return DEFAULT_IMEI;
    }
}
