package com.huanchengfly.tieba.post.utils

import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

object ImageFileUtil {
    fun isGifFile(file: File?): Boolean {
        if (file == null) return false
        try {
            return FileInputStream(file).use { isGifFile(it) }
        } catch (e: FileNotFoundException) {
            e.printStackTrace()
        }
        return false
    }

    fun isGifFile(inputStream: InputStream?): Boolean {
        if (inputStream == null) return false
        val bytes = ByteArray(4)
        return try {
            val read = inputStream.read(bytes)
            if (read < 4) return false
            String(bytes, 0, 4, StandardCharsets.US_ASCII).equals("GIF8", ignoreCase = true)
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }
    }

    fun copyFile(src: FileInputStream?, dest: FileOutputStream?): Boolean {
        if (src == null || dest == null) {
            return false
        }
        return try {
            src.use { srcStream ->
                dest.use { destStream ->
                    srcStream.channel.use { srcChannel ->
                        destStream.channel.use { dstChannel ->
                            val size = srcChannel.size()
                            var position = 0L
                            while (position < size) {
                                val transferred = srcChannel.transferTo(position, size - position, dstChannel)
                                if (transferred <= 0L) break
                                position += transferred
                            }
                        }
                    }
                }
            }
            true
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }
    }

    fun copyFile(src: File?, dest: File?): Boolean {
        if (src == null || dest == null) {
            return false
        }
        if (dest.exists()) {
            dest.delete()
        }
        try {
            dest.createNewFile()
        } catch (e: IOException) {
            e.printStackTrace()
        }
        return try {
            FileInputStream(src).use { fis ->
                FileOutputStream(dest).use { fos ->
                    copyFile(fis, fos)
                }
            }
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }
    }

    fun checkGifFile(file: File) {
        if (isGifFile(file)) {
            val gifFile = File(file.parentFile, FileUtil.changeFileExtension(file.name, ".gif"))
            if (gifFile.exists()) {
                file.delete()
            } else {
                file.renameTo(gifFile)
            }
        }
    }
}
