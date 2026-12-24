package com.huanchengfly.tieba.post.utils

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.URLUtil
import android.widget.Toast
import androidx.core.content.FileProvider
import com.github.panpf.sketch.request.DownloadRequest
import com.github.panpf.sketch.request.DownloadResult
import com.github.panpf.sketch.request.execute
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.utils.ImageUtil.ShareTaskCallback
import com.huanchengfly.tieba.post.utils.PermissionUtils.PermissionData
import com.huanchengfly.tieba.post.utils.PermissionUtils.askPermission
import com.zhihu.matisse.MimeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream

object ImageDownloader {
    private fun pruneShareCache(folder: File) {
        runCatching {
            val oneDayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            folder.listFiles()?.forEach { file ->
                if (file.isFile && (file.lastModified() < oneDayAgo || file.length() == 0L)) {
                    file.delete()
                }
            }
        }
    }

    fun downloadForShare(context: Context, url: String?, taskCallback: ShareTaskCallback) {
        if (url == null) return
        val appContext = context.applicationContext
        AppCoroutines.ioScope.launch {
            val downloadResult = DownloadRequest(appContext, url).execute()
            if (downloadResult is DownloadResult.Success) {
                val pictureFolder = File(appContext.cacheDir, ".shareTemp")
                if (!(pictureFolder.exists() || pictureFolder.mkdirs())) {
                    return@launch
                }
                pruneShareCache(pictureFolder)
                val guessedName = URLUtil.guessFileName(url, null, MimeType.JPEG.toString())
                val rawExt = guessedName.substringAfterLast('.', "jpg").lowercase()
                    .filter { it.isLetterOrDigit() }
                    .ifEmpty { "jpg" }
                val baseName = "share_${System.currentTimeMillis()}"
                val destFile = File(pictureFolder, "$baseName.$rawExt")
                downloadResult.data.data.newInputStream().use { input ->
                    BufferedInputStream(input).use { buffered ->
                        buffered.mark(8)
                        val isGif = ImageFileUtil.isGifFile(buffered)
                        buffered.reset()
                        val targetFile = if (isGif && !rawExt.equals("gif", ignoreCase = true)) {
                            File(pictureFolder, "$baseName.gif")
                        } else {
                            destFile
                        }
                        if (!targetFile.exists()) {
                            targetFile.createNewFile()
                        }
                        if (targetFile.canWrite()) {
                            targetFile.outputStream().use { output ->
                                buffered.copyTo(output)
                            }
                        }
                        ExifUtil.sanitizeExif(targetFile)
                        val shareUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            FileProvider.getUriForFile(
                                appContext,
                                appContext.packageName + ".share.FileProvider",
                                targetFile
                            )
                        } else {
                            Uri.fromFile(targetFile)
                        }
                        withContext(Dispatchers.Main) {
                            taskCallback.onGetUri(shareUri)
                        }
                    }
                }
            }
        }
    }

    fun downloadAboveQ(context: Context, url: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return
        }
        val appContext = context.applicationContext
        AppCoroutines.ioScope.launch {
            val downloadResult = DownloadRequest(appContext, url).execute()
            if (downloadResult is DownloadResult.Success) {
                var mimeType = MimeType.JPEG.toString()
                var fileName = URLUtil.guessFileName(url, null, mimeType)
                val relativePath =
                    Environment.DIRECTORY_PICTURES + File.separator + FileUtil.FILE_FOLDER
                val cr = appContext.contentResolver
                var insertedUri: Uri? = null
                try {
                    downloadResult.data.data.newInputStream().use { rawStream ->
                        BufferedInputStream(rawStream).use { buffered ->
                            buffered.mark(8)
                            if (ImageFileUtil.isGifFile(buffered)) {
                                mimeType = MimeType.GIF.toString()
                                fileName = FileUtil.changeFileExtension(fileName, ".gif")
                            }
                            buffered.reset()

                            val values = ContentValues().apply {
                                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                                put(MediaStore.Images.Media.DESCRIPTION, fileName)
                                put(MediaStore.Images.Media.IS_PENDING, 1)
                            }
                            val uri: Uri = cr.insert(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                values
                            ) ?: throw IllegalStateException("Failed to insert MediaStore entry")
                            insertedUri = uri

                            cr.openFileDescriptor(uri, "w")?.use { pfd ->
                                FileOutputStream(pfd.fileDescriptor).use { outputStream ->
                                    buffered.copyTo(outputStream)
                                }
                            } ?: throw IllegalStateException("Failed to open MediaStore descriptor")

                            val clearPending = ContentValues().apply {
                                put(MediaStore.Images.Media.IS_PENDING, 0)
                            }
                            cr.update(uri, clearPending, null, null)
                        }
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            appContext,
                            appContext.getString(R.string.toast_photo_saved, relativePath),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    insertedUri?.let { runCatching { cr.delete(it, null, null) } }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            appContext,
                            "保存图片失败",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    fun downloadBelowQ(context: Context, url: String?) {
        val appContext = context.applicationContext
        AppCoroutines.ioScope.launch {
            val downloadResult = DownloadRequest(appContext, url).execute()
            if (downloadResult is DownloadResult.Success) {
                var fileName = URLUtil.guessFileName(url, null, MimeType.JPEG.toString())
                try {
                    downloadResult.data.data.newInputStream().use { rawStream ->
                        BufferedInputStream(rawStream).use { buffered ->
                            buffered.mark(8)
                            if (ImageFileUtil.isGifFile(buffered)) {
                                fileName = FileUtil.changeFileExtension(fileName, ".gif")
                            }
                            buffered.reset()
                            val pictureFolder =
                                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                            val appDir = File(pictureFolder, FileUtil.FILE_FOLDER)
                            val dirExists = appDir.exists() || appDir.mkdirs()
                            if (dirExists) {
                                val destFile = File(appDir, fileName)
                                if (!destFile.exists()) {
                                    destFile.createNewFile()
                                }
                                destFile.outputStream().use { outputStream ->
                                    buffered.copyTo(outputStream)
                                }
                                MediaScannerConnection.scanFile(
                                    appContext,
                                    arrayOf(destFile.absolutePath),
                                    null,
                                    null
                                )
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        appContext,
                                        appContext.getString(R.string.toast_photo_saved, destFile.path),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            appContext,
                            "保存图片失败",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    @SuppressLint("StaticFieldLeak")
    fun download(context: Context, url: String?) {
        download(context, url, false, null)
    }

    @SuppressLint("StaticFieldLeak")
    fun download(
        context: Context,
        url: String?,
        forShare: Boolean,
        taskCallback: ShareTaskCallback?
    ) {
        if (forShare) {
            if (taskCallback != null) downloadForShare(context, url, taskCallback)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            downloadAboveQ(context, url)
            return
        }
        askPermission(
            context,
            PermissionData(
                listOf(
                    PermissionUtils.READ_EXTERNAL_STORAGE,
                    PermissionUtils.WRITE_EXTERNAL_STORAGE
                ),
                context.getString(R.string.tip_permission_storage)
            ),
            R.string.toast_no_permission_save_photo
        ) {
            downloadBelowQ(context, url)
        }
    }
}
