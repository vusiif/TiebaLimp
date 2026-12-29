package com.huanchengfly.tieba.post.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ext.SdkExtensions.getExtensionVersion
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.savedstate.SavedStateRegistry
import com.huanchengfly.tieba.post.App

/**
 * State storage for pending [PickMediasContract] request metadata across process death.
 */
internal interface PendingPickStateStore {
    var requestId: String?
    var maxItems: Int
}

internal class InMemoryPendingPickStateStore : PendingPickStateStore {
    override var requestId: String? = null
    override var maxItems: Int = 1
}

internal class SavedStatePendingPickStore(
    private val registry: SavedStateRegistry,
    private val key: String,
    lifecycle: Lifecycle? = null,
) : PendingPickStateStore {
    private var _requestId: String? = null
    private var _maxItems: Int = 1
    private var restored: Boolean = false
    private var dirty: Boolean = false

    override var requestId: String?
        get() {
            restoreIfNeeded()
            return _requestId
        }
        set(value) {
            restoreIfNeeded()
            dirty = true
            _requestId = value
        }

    override var maxItems: Int
        get() {
            restoreIfNeeded()
            return _maxItems
        }
        set(value) {
            restoreIfNeeded()
            dirty = true
            _maxItems = value
        }

    init {
        registry.registerSavedStateProvider(key) {
            restoreIfNeeded()
            Bundle().apply {
                putString(KEY_REQUEST_ID, _requestId)
                putInt(KEY_MAX_ITEMS, _maxItems)
            }
        }
        if (registry.isRestored) {
            restoreIfNeeded()
        } else {
            lifecycle?.addObserver(object : LifecycleEventObserver {
                override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                    if (event == Lifecycle.Event.ON_CREATE) {
                        restoreIfNeeded()
                        lifecycle.removeObserver(this)
                    }
                }
            })
        }
    }

    internal fun restoreIfNeeded() {
        if (restored || !registry.isRestored) return
        restored = true
        if (dirty) return
        registry.consumeRestoredStateForKey(key)?.let { restoredBundle ->
            _requestId = restoredBundle.getString(KEY_REQUEST_ID)
            _maxItems = restoredBundle.getInt(KEY_MAX_ITEMS, 1).coerceAtLeast(1)
        }
    }

    private companion object {
        const val KEY_REQUEST_ID = "request_id"
        const val KEY_MAX_ITEMS = "max_items"
    }
}

fun AppCompatActivity.registerPickMediasLauncher(
    stateKey: String = "tieba_pick_medias_${this::class.java.name}",
    callback: (PickMediasResult) -> Unit,
): ActivityResultLauncher<PickMediasRequest> {
    val store = SavedStatePendingPickStore(savedStateRegistry, stateKey, lifecycle)
    val contract = PickMediasContract(store)
    return registerForActivityResult(contract) {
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

class PickMediasContract internal constructor(
    private val stateStore: PendingPickStateStore = InMemoryPendingPickStateStore(),
    private val usePhotoPickerProvider: () -> Boolean = ::shouldUsePhotoPicker,
) : ActivityResultContract<PickMediasRequest, PickMediasResult>() {

    val hasCurrentRequest: Boolean
        get() = stateStore.requestId != null

    override fun createIntent(context: Context, input: PickMediasRequest): Intent {
        val safeMaxItems = input.maxItems.coerceAtLeast(1)
        stateStore.requestId = input.id
        stateStore.maxItems = safeMaxItems
        if (usePhotoPickerProvider()) {
            val visualRequest = PickVisualMediaRequest(PickMediasRequest.toVisualMediaType(input.mediaType))
            return if (safeMaxItems > 1) {
                ActivityResultContracts.PickMultipleVisualMedia(safeMaxItems).createIntent(context, visualRequest)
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
            if (safeMaxItems > 1) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): PickMediasResult {
        val id = stateStore.requestId.orEmpty()
        val maxItems = stateStore.maxItems.coerceAtLeast(1)
        stateStore.requestId = null
        stateStore.maxItems = 1
        if (resultCode != Activity.RESULT_OK || intent == null) {
            return PickMediasResult(id, emptyList())
        }
        return PickMediasResult(id, intent.getClipDataUris().take(maxItems))
    }
}
