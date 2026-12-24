package com.huanchengfly.tieba.post.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.ext.SdkExtensions.getExtensionVersion
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.huanchengfly.tieba.post.App

fun AppCompatActivity.registerPickMediasLauncher(callback: (PickMediasResult) -> Unit): ActivityResultLauncher<PickMediasRequest> {
    return registerForActivityResult(
        PickMediasContract
    ) {
        callback(it)
    }
}

fun isPhotoPickerAvailable(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        true
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        getExtensionVersion(Build.VERSION_CODES.R) >= 2
    } else {
        false
    }
}

fun shouldUsePhotoPicker(): Boolean {
    return !App.INSTANCE.appPreferences.doNotUsePhotoPicker && isPhotoPickerAvailable()
}

fun Intent.getClipDataUris(): List<Uri> {
    val resultSet = LinkedHashSet<Uri>()
    data?.let { data ->
        resultSet.add(data)
    }
    val clipData = clipData
    if (clipData == null && resultSet.isEmpty()) {
        return emptyList()
    } else if (clipData != null) {
        for (i in 0 until clipData.itemCount) {
            val uri = clipData.getItemAt(i).uri
            if (uri != null) {
                resultSet.add(uri)
            }
        }
    }
    return resultSet.toList()
}

data class PickMediasRequest(
    val id: String = "",
    val maxItems: Int = 1,
    val mediaType: MediaType = ImageAndVideo
) {
    sealed interface MediaType

    data object ImageOnly : MediaType

    data object VideoOnly : MediaType

    data object ImageAndVideo : MediaType

    data class SingleMimeType(val mimeType: String) : MediaType

    companion object {
        internal fun getMimeType(input: MediaType): String? {
            return when (input) {
                is ImageOnly -> "image/*"
                is VideoOnly -> "video/*"
                is SingleMimeType -> input.mimeType
                is ImageAndVideo -> null
            }
        }

        internal fun toVisualMediaType(input: MediaType): ActivityResultContracts.PickVisualMedia.VisualMediaType {
            return when (input) {
                is ImageOnly -> ActivityResultContracts.PickVisualMedia.ImageOnly
                is VideoOnly -> ActivityResultContracts.PickVisualMedia.VideoOnly
                is SingleMimeType -> ActivityResultContracts.PickVisualMedia.SingleMimeType(input.mimeType)
                is ImageAndVideo -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
            }
        }
    }
}

data class PickMediasResult(
    val id: String,
    val uris: List<Uri>
)

object PickMediasContract : ActivityResultContract<PickMediasRequest, PickMediasResult>() {
    private var curRequestId: String? = null
    private var curMaxItems: Int = 1

    val hasCurrentRequest: Boolean
        get() = curRequestId != null

    override fun createIntent(context: Context, input: PickMediasRequest): Intent {
        curRequestId = input.id
        curMaxItems = input.maxItems.coerceAtLeast(1)
        if (shouldUsePhotoPicker()) {
            val visualRequest = PickVisualMediaRequest(PickMediasRequest.toVisualMediaType(input.mediaType))
            return if (curMaxItems > 1) {
                ActivityResultContracts.PickMultipleVisualMedia(curMaxItems).createIntent(context, visualRequest)
            } else {
                ActivityResultContracts.PickVisualMedia().createIntent(context, visualRequest)
            }
        }
        return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            val mimeType = PickMediasRequest.getMimeType(input.mediaType)
            if (mimeType != null) {
                type = mimeType
            } else {
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            }
            if (curMaxItems > 1) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): PickMediasResult {
        val id = curRequestId.orEmpty()
        val maxItems = curMaxItems
        curRequestId = null
        curMaxItems = 1
        if (resultCode != Activity.RESULT_OK || intent == null) {
            return PickMediasResult(id, emptyList())
        }
        return PickMediasResult(id, intent.getClipDataUris().take(maxItems))
    }
}
