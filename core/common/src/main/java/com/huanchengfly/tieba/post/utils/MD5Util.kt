package com.huanchengfly.tieba.post.utils

import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object MD5Util {
    private val HEX_CHARS = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'A', 'B', 'C', 'D', 'E', 'F',
    )

    @JvmStatic
    fun toHexString(bytes: ByteArray?): String? {
        if (bytes == null) return null
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt()
            sb.append(HEX_CHARS[(v and 0xF0) ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    @JvmStatic
    fun toMd5(text: String?): String? {
        if (text == null) return null
        return runCatching {
            toHexString(MessageDigest.getInstance("MD5").digest(text.toByteArray(StandardCharsets.UTF_8)))
        }.getOrNull()
    }

    @JvmStatic
    fun toMd5(bytes: ByteArray?): String? {
        if (bytes == null) return null
        return runCatching {
            toHexString(MessageDigest.getInstance("MD5").digest(bytes))
        }.getOrNull()
    }

    @JvmStatic
    fun toMd5(file: File): String {
        if (!file.isFile) return ""
        return runCatching {
            val digest = MessageDigest.getInstance("MD5")
            val buffer = ByteArray(1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val len = input.read(buffer)
                    if (len == -1) break
                    digest.update(buffer, 0, len)
                }
            }
            toHexString(digest.digest()).orEmpty()
        }.getOrDefault("")
    }
}
