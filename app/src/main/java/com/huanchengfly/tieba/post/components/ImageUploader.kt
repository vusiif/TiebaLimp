package com.huanchengfly.tieba.post.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.BOUNDARY
import com.huanchengfly.tieba.post.api.booleanToString
import com.huanchengfly.tieba.post.api.models.UploadPictureResultBean
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import com.huanchengfly.tieba.post.api.retrofit.body.MyMultipartBody
import com.huanchengfly.tieba.post.api.retrofit.body.buildMultipartBody
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaException
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorCode
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.utils.ExifUtil
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.MD5Util
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.withContext
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.RandomAccessFile

class ImageUploader(
    private val forumName: String,
    private val chunkSize: Int = DEFAULT_CHUNK_SIZE
) {
    companion object {
        const val DEFAULT_CHUNK_SIZE = 512000

        const val IMAGE_MAX_SIZE = 5242880
        const val ORIGIN_IMAGE_MAX_SIZE = 10485760

        const val PIC_WATER_TYPE_NO = "0"
        const val PIC_WATER_TYPE_USER_NAME = "1"
        const val PIC_WATER_TYPE_FORUM_NAME = "2"
    }

    fun uploadImages(
        filePaths: List<String>,
        isOriginImage: Boolean = false,
    ): Flow<List<UploadPictureResultBean>> {
        return filePaths.asFlow()
            .map { filePath ->
                uploadSinglePicture(filePath, isOriginImage)
            }
            .runningFold<UploadPictureResultBean, MutableList<UploadPictureResultBean>>(initial = mutableListOf()) { list, result ->
                list.add(result)
                list
            }
            .filter { it.size == filePaths.size }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while (width / inSampleSize > maxDim * 2 || height / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private suspend fun compressImage(
        filePath: String,
        isOriginImage: Boolean,
        outWidth: Int,
        outHeight: Int,
    ): File {
        val originFile = File(filePath)
        val fileLength = originFile.length()
        val maxSize = if (isOriginImage) ORIGIN_IMAGE_MAX_SIZE else IMAGE_MAX_SIZE
        val tempFile = withContext(Dispatchers.IO) {
            File.createTempFile("temp", ".tmp")
        }
        try {
            withContext<Unit>(Dispatchers.IO) {
                if (isOriginImage && fileLength <= maxSize) {
                    originFile.copyTo(tempFile, true)
                    ExifUtil.sanitizeExif(tempFile)
                } else {
                    val targetMaxDim = if (isOriginImage) 2160 else 1080
                    val decodeOptions = BitmapFactory.Options().apply {
                        inSampleSize = calculateInSampleSize(outWidth, outHeight, targetMaxDim)
                    }
                    val bitmap = BitmapFactory.decodeFile(filePath, decodeOptions)
                        ?: throw IllegalStateException("无法解码图片")
                    var newBitmap: Bitmap? = null
                    try {
                        val firstCompressResult = ImageUtil.compressImage(bitmap, quality = 95)
                        tempFile.writeBytes(firstCompressResult)
                        if (firstCompressResult.size > maxSize) {
                            // 压缩尺寸至 1080P
                            val width = bitmap.width
                            val height = bitmap.height
                            val scale = if (width > height) {
                                1080f / width
                            } else {
                                1080f / height
                            }
                            if (scale < 1f) {
                                val newWidth = (width * scale).toInt().coerceAtLeast(1)
                                val newHeight = (height * scale).toInt().coerceAtLeast(1)
                                newBitmap = bitmap.scale(newWidth, newHeight)
                                tempFile.writeBytes(ImageUtil.compressImage(newBitmap, quality = 95))
                            }
                        }
                    } finally {
                        if (newBitmap != null && newBitmap !== bitmap) {
                            newBitmap.recycle()
                        }
                        bitmap.recycle()
                    }
                }
            }
            return tempFile
        } catch (t: Throwable) {
            withContext(Dispatchers.IO) {
                tempFile.delete()
            }
            throw t
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun uploadSinglePicture(
        filePath: String,
        isOriginImage: Boolean = false,
    ): UploadPictureResultBean {
        val (origWidth, origHeight) = withContext(Dispatchers.IO) {
            val option = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(filePath, option)
            option.outWidth to option.outHeight
        }
        check(origWidth > 0 && origHeight > 0) { "图片宽高不正确" }
        val file = compressImage(filePath, isOriginImage, origWidth, origHeight)
        try {
            val (width, height, fileLength, fileMd5) = withContext(Dispatchers.IO) {
                val compressedOpt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, compressedOpt)
                val finalWidth = compressedOpt.outWidth.takeIf { it > 0 } ?: origWidth
                val finalHeight = compressedOpt.outHeight.takeIf { it > 0 } ?: origHeight
                val len = file.length()
                val md5 = MD5Util.toMd5(file)
                Quad(finalWidth, finalHeight, len, md5)
            }
            val maxSize = if (isOriginImage) ORIGIN_IMAGE_MAX_SIZE else IMAGE_MAX_SIZE
            check(fileLength <= maxSize) { "图片大小超过限制" }
            val isMultipleChunkSize = fileLength % chunkSize == 0L
            val totalChunkNum = fileLength / chunkSize + if (isMultipleChunkSize) 0 else 1
            val picWatermarkType =
                App.INSTANCE.appPreferences.picWatermarkType ?: PIC_WATER_TYPE_FORUM_NAME
            return (0 until totalChunkNum).asFlow()
                .flatMapConcat { chunk ->
                    val isFinish = chunk == totalChunkNum - 1
                    val curChunkSize = if (isFinish) {
                        if (isMultipleChunkSize) {
                            chunkSize
                        } else {
                            fileLength % chunkSize
                        }
                    } else {
                        chunkSize
                    }.toInt()
                    val chunkBytes = ByteArray(curChunkSize)
                    withContext(Dispatchers.IO) {
                        RandomAccessFile(file, "r").use {
                            it.seek(chunk * chunkSize.toLong())
                            it.readFully(chunkBytes)
                        }
                    }
                    val body = buildMultipartBody(BOUNDARY) {
                        setType(MyMultipartBody.FORM)
                        addFormDataPart("alt", "json")
                        addFormDataPart("chunkNo", "${chunk + 1}")
                        if (forumName.isNotEmpty()) addFormDataPart("forum_name", forumName)
                        addFormDataPart("groupId", "1")
                        addFormDataPart("height", "$height")
                        addFormDataPart("isFinish", isFinish.booleanToString())
                        addFormDataPart("is_bjh", "0")
                        addFormDataPart("pic_water_type", picWatermarkType)
                        addFormDataPart("resourceId", "$fileMd5$chunkSize")
                        addFormDataPart("saveOrigin", isOriginImage.booleanToString())
                        addFormDataPart("size", "$fileLength")
                        if (forumName.isNotEmpty()) addFormDataPart("small_flow_fname", forumName)
                        addFormDataPart("width", "$width")
                        addFormDataPart("chunk", "file", chunkBytes.toRequestBody())
                    }
                    RetrofitTiebaApi.OFFICIAL_TIEBA_API.uploadPicture(body)
                }
                .catch { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    throw UploadPictureFailedException(e.getErrorCode(), e.getErrorMessage())
                }
                .last()
        } finally {
            withContext(Dispatchers.IO) {
                file.delete()
            }
        }
    }

    private data class Quad(
        val width: Int,
        val height: Int,
        val fileLength: Long,
        val md5: String?,
    )
}

class UploadPictureFailedException(
    override val code: Int = -1,
    override val message: String = "上传图片失败",
) : TiebaException(message)