package com.huanchengfly.tieba.post.utils

import android.app.DownloadManager
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.TextUtils
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.utils.PermissionUtils.PermissionData
import com.huanchengfly.tieba.post.utils.PermissionUtils.askPermission
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Arrays

object FileUtil {
    const val FILE_TYPE_DOWNLOAD = 0
    const val FILE_TYPE_VIDEO = 1
    const val FILE_TYPE_AUDIO = 2
    const val FILE_FOLDER = "TiebaLimp"
    fun deleteAllFiles(root: File) {
        val files = root.listFiles()
        if (files != null) for (f in files) {
            if (f.isDirectory) { // 判断是否为文件夹
                deleteAllFiles(f)
                runCatching { f.delete() }
            } else {
                if (f.exists()) { // 判断是否存在
                    runCatching { f.delete() }
                }
            }
        }
    }

    /**
     * @param context 上下文对象
     * @param dir     存储目录
     * @return
     */
    fun getFilePath(context: Context, dir: String): String {
        val externalDir = if (Environment.MEDIA_MOUNTED == Environment.getExternalStorageState()) {
            context.getExternalFilesDir(dir)
        } else {
            null
        }
        val directoryPath = externalDir?.absolutePath
            ?: (context.filesDir.toString() + File.separator + dir)
        val file = File(directoryPath)
        if (!file.exists()) {
            file.mkdirs()
        }
        return directoryPath
    }

    @JvmStatic
    @JvmOverloads
    fun copyUriToTempFile(context: Context, uri: Uri, prefix: String = "upload_"): File? {
        return runCatching {
            val contentResolver = context.contentResolver
            val extension = resolveUriExtension(context, uri)
            val tempDir = File(context.cacheDir, "upload_temp").apply {
                if (!exists()) mkdirs()
            }
            val safePrefix = if (prefix.length >= 3) prefix else "${prefix}tmp"
            val tempFile = File.createTempFile(safePrefix, ".$extension", tempDir)
            val copied = contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
            if (copied && tempFile.length() >= 0L) {
                tempFile
            } else {
                runCatching { tempFile.delete() }
                null
            }
        }.getOrNull()
    }

    private fun resolveUriExtension(context: Context, uri: Uri): String {
        val mimeExt = runCatching {
            val mimeType = context.contentResolver.getType(uri)
            if (!mimeType.isNullOrBlank()) {
                MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            } else {
                null
            }
        }.getOrNull()
        if (!mimeExt.isNullOrBlank()) {
            return mimeExt.filter { it.isLetterOrDigit() }.lowercase().ifEmpty { "jpg" }
        }
        val displayName = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: uri.lastPathSegment
        val nameExt = displayName?.substringAfterLast('.', "")
            ?.filter { it.isLetterOrDigit() }
            ?.lowercase()
        return nameExt?.takeIf { it.isNotEmpty() && it.length <= 10 } ?: "jpg"
    }

    fun getFilePathByUri(context: Context, uri: Uri): String? {
        val path: String?
        if (ContentResolver.SCHEME_FILE == uri.scheme) {
            path = uri.path
            return path
        }
        if (ContentResolver.SCHEME_CONTENT == uri.scheme) {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                if (isExternalStorageDocument(uri)) {
                    val docId = DocumentsContract.getDocumentId(uri)
                    val split =
                        docId.split(":".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
                    if (split.size >= 2 && "primary".equals(split[0], ignoreCase = true)) {
                        path = Environment.getExternalStorageDirectory().toString() + "/" + split[1]
                        return path
                    }
                } else if (isDownloadsDocument(uri)) {
                    val id = DocumentsContract.getDocumentId(uri)
                    if (id.startsWith("raw:")) {
                        return id.removePrefix("raw:")
                    }
                    val numericId = id.toLongOrNull() ?: return null
                    val contentUri = ContentUris.withAppendedId(
                        "content://downloads/public_downloads".toUri(),
                        numericId
                    )
                    path = getDataColumn(context, contentUri, null, null)
                    return path
                } else if (isMediaDocument(uri)) {
                    val docId = DocumentsContract.getDocumentId(uri)
                    val split =
                        docId.split(":".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
                    if (split.size < 2) return null
                    val type = split[0]
                    var contentUri: Uri? = null
                    if ("image" == type) {
                        contentUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    } else if ("video" == type) {
                        contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else if ("audio" == type) {
                        contentUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    }
                    val selection = "_id=?"
                    val selectionArgs = arrayOf(split[1])
                    path = getDataColumn(context, contentUri, selection, selectionArgs)
                    return path
                }
            }
        }
        return null
    }

    private fun getDataColumn(
        context: Context,
        uri: Uri?,
        selection: String?,
        selectionArgs: Array<String>?,
    ): String? {
        if (uri == null) return null
        val column = "_data"
        val projection = arrayOf(column)
        return runCatching {
            context.contentResolver.query(uri, projection, selection, selectionArgs, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val columnIndex = cursor.getColumnIndex(column)
                        if (columnIndex >= 0) cursor.getString(columnIndex) else null
                    } else {
                        null
                    }
                }
        }.getOrNull()
    }

    private fun isExternalStorageDocument(uri: Uri): Boolean {
        return "com.android.externalstorage.documents" == uri.authority
    }

    private fun isDownloadsDocument(uri: Uri): Boolean {
        return "com.android.providers.downloads.documents" == uri.authority
    }

    private fun isMediaDocument(uri: Uri): Boolean {
        return "com.android.providers.media.documents" == uri.authority
    }

    @JvmStatic
    fun getRealPathFromUri(context: Context, contentUri: Uri?): String {
        if (contentUri == null) return ""
        if (ContentResolver.SCHEME_FILE == contentUri.scheme) {
            return contentUri.path.orEmpty()
        }
        val proj = arrayOf(MediaStore.Images.Media.DATA)
        return runCatching {
            context.contentResolver.query(contentUri, proj, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                    if (columnIndex >= 0) cursor.getString(columnIndex).orEmpty() else ""
                } else {
                    ""
                }
            }.orEmpty()
        }.getOrDefault("")
    }

    fun downloadBySystem(context: Context, fileType: Int, url: String?) {
        val fileName = URLUtil.guessFileName(url, null, null)
        downloadBySystem(context, fileType, url, fileName)
    }

    internal fun sanitizeDownloadFileName(rawName: String?): String {
        val base = rawName.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('.')
        return if (base.none { it.isLetterOrDigit() }) {
            "download_${System.currentTimeMillis()}"
        } else {
            base.take(120)
        }
    }

    private fun downloadBySystemWithPermission(
        context: Context,
        fileType: Int,
        url: String?,
        fileName: String,
    ) {
        if (url.isNullOrBlank()) return
        val uri = runCatching { url.toUri() }.getOrNull() ?: return
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        val safeFileName = sanitizeDownloadFileName(fileName)
        // 指定下载地址
        val request = DownloadManager.Request(uri)
        // 设置通知的显示类型，下载进行时和完成后显示通知
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            request.allowScanningByMediaScanner()
            @Suppress("DEPRECATION")
            request.setVisibleInDownloadsUi(true)
        }
        // 允许漫游时下载
        request.setAllowedOverRoaming(false)
        // 设置下载文件保存的路径和文件名
        val directory: String = when (fileType) {
            FILE_TYPE_VIDEO -> Environment.DIRECTORY_MOVIES
            FILE_TYPE_AUDIO -> Environment.DIRECTORY_PODCASTS
            FILE_TYPE_DOWNLOAD -> Environment.DIRECTORY_DOWNLOADS
            else -> Environment.DIRECTORY_DOWNLOADS
        }
        request.setDestinationInExternalPublicDir(
            directory,
            FILE_FOLDER + File.separator + safeFileName
        )
        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        // 添加一个下载任务
        downloadManager.enqueue(request)
    }

    fun downloadBySystem(context: Context, fileType: Int, url: String?, fileName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            downloadBySystemWithPermission(context, fileType, url, fileName)
            return
        }
        askPermission(
            context,
            PermissionData(
                Arrays.asList(
                    PermissionUtils.READ_EXTERNAL_STORAGE,
                    PermissionUtils.WRITE_EXTERNAL_STORAGE
                ),
                context.getString(R.string.tip_permission_storage_download)
            )
        ) {
            downloadBySystemWithPermission(context, fileType, url, fileName)
            null
        }
    }

    @JvmStatic
    fun readFile(file: File?): String? {
        if (file == null || !file.exists() || !file.canRead()) {
            return null
        }
        return try {
            FileInputStream(file).use { input ->
                String(input.readBytes(), StandardCharsets.UTF_8)
            }
        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }

    @JvmStatic
    fun writeFile(file: File?, content: String, append: Boolean): Boolean {
        if (file == null || !file.exists() || !file.canWrite()) {
            return false
        }
        return try {
            FileOutputStream(file, append).use { fos ->
                fos.write(content.toByteArray(StandardCharsets.UTF_8))
                fos.flush()
            }
            true
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }
    }

    fun writeFile(file: File, inputStream: InputStream): Boolean {
        if (!file.exists() || !file.canWrite()) {
            return false
        }
        return try {
            inputStream.use { input ->
                FileOutputStream(file).use { fos ->
                    input.copyTo(fos)
                    fos.flush()
                }
            }
            true
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }
    }

    //修改文件扩展名
    fun changeFileExtension(fileName: String, newExtension: String): String {
        if (TextUtils.isEmpty(fileName)) {
            return fileName
        }
        val index = fileName.lastIndexOf(".")
        return if (index == -1) {
            fileName + newExtension
        } else fileName.substring(0, index) + newExtension
    }
}