package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.utils.AppJson
import com.huanchengfly.tieba.post.utils.MD5Util
import kotlinx.serialization.encodeToString
import java.io.File

inline fun <reified Data> String.fromJson(): Data =
    AppJson.decodeFromString(this)

inline fun <reified Data> File.fromJson(): Data =
    AppJson.decodeFromString(readText())

inline fun <reified T> T.toJson(): String =
    AppJson.encodeToString(this)

fun String.toMD5(): String = MD5Util.toMd5(this).orEmpty()

fun ByteArray.toMD5(): String = MD5Util.toMd5(this).orEmpty()
