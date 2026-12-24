package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.util.Base64
import kotlinx.serialization.encodeToString
import java.io.File
import java.nio.charset.StandardCharsets

object CacheUtil {
    inline fun <reified T> getCache(context: Context?, cacheId: String?): T? {
        if (context == null || cacheId == null) return null
        val cacheDir = context.externalCacheDir ?: context.cacheDir ?: return null
        val fileName = MD5Util.toMd5("${T::class.java.name}_$cacheId") ?: return null
        val cacheFile = File(cacheDir, fileName)
        if (!cacheFile.exists()) return null
        return try {
            val raw = FileUtil.readFile(cacheFile)
            if (raw.isNullOrEmpty()) return null
            AppJson.decodeFromString<T>(base64Decode(raw))
        } catch (_: Exception) {
            cacheFile.delete()
            null
        }
    }

    inline fun <reified T : Any> putCache(context: Context?, cacheId: String?, value: T?) {
        if (context == null || cacheId == null || value == null) return
        val cacheDir = context.externalCacheDir ?: context.cacheDir ?: return
        val fileName = MD5Util.toMd5("${T::class.java.name}_$cacheId") ?: return
        val cacheFile = File(cacheDir, fileName)
        try {
            if (cacheFile.exists() || cacheFile.createNewFile()) {
                FileUtil.writeFile(cacheFile, base64Encode(AppJson.encodeToString(value)), false)
            }
        } catch (_: Exception) {
        }
    }

    @JvmStatic
    fun base64Encode(s: String?): String {
        if (s == null) return ""
        return Base64.encodeToString(s.toByteArray(StandardCharsets.UTF_8), Base64.DEFAULT)
    }

    @JvmStatic
    fun base64Decode(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        return String(Base64.decode(s.toByteArray(StandardCharsets.UTF_8), Base64.DEFAULT), StandardCharsets.UTF_8)
    }
}
