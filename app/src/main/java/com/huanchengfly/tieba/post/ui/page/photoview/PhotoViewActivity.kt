package com.huanchengfly.tieba.post.ui.page.photoview

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.MotionEvent
import android.webkit.MimeTypeMap
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.panpf.sketch.compose.rememberAsyncImageState
import com.github.panpf.sketch.request.DisplayRequest
import com.github.panpf.sketch.request.LoadState
import com.github.panpf.sketch.stateimage.ThumbnailMemoryCacheStateImage
import com.github.panpf.zoomimage.SketchZoomAsyncImage
import com.github.panpf.zoomimage.compose.rememberZoomState
import com.github.panpf.zoomimage.compose.zoom.ZoomAnimationSpec
import com.github.panpf.zoomimage.zoom.ReadMode
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivityWithParcelable
import com.huanchengfly.tieba.post.models.PhotoViewData
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.utils.SystemBarsController
import com.huanchengfly.tieba.post.ui.utils.rememberSystemBarsController
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.ProvideContentColor
import com.huanchengfly.tieba.post.utils.ImagePreloader
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.NetworkUtil
import com.huanchengfly.tieba.post.utils.TiebaUtil
import com.huanchengfly.tieba.post.utils.download
import kotlin.math.roundToInt

@Composable
private fun ViewPhoto(
    imageUri: String,
    thumbnailUri: String? = null,
    modifier: Modifier = Modifier,
    onTap: (offset: Offset) -> Unit = {},
    onLongPress: (offset: Offset) -> Unit = {},
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val context = LocalContext.current
        val state = rememberAsyncImageState()
        val progress by remember {
            derivedStateOf {
                val total = state.progress?.totalLength ?: 0L
                val completed = state.progress?.completedLength ?: 0L
                if (total > 0L) {
                    (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
        }
        val showProgress by remember {
            derivedStateOf {
                state.loadState is LoadState.Started
            }
        }
        val isError by remember {
            derivedStateOf {
                state.loadState is LoadState.Error
            }
        }
        val request = remember(context, imageUri, thumbnailUri) {
            DisplayRequest(context, imageUri) {
                if (!thumbnailUri.isNullOrBlank()) {
                    placeholder(ThumbnailMemoryCacheStateImage(thumbnailUri))
                }
                crossfade()
            }
        }
        val zoomState = rememberZoomState()
        LaunchedEffect(zoomState) {
            zoomState.zoomable.readMode = ReadMode.Default
            zoomState.zoomable.threeStepScale = true
            zoomState.zoomable.rubberBandScale = true
            zoomState.zoomable.animationSpec = ZoomAnimationSpec.Default.copy(durationMillis = 280)
            zoomState.subsampling.disabledTileBitmapReuse = false
            zoomState.subsampling.disabledTileBitmapCache = false
        }
        SketchZoomAsyncImage(
            request = request,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            onTap = onTap,
            onLongPress = onLongPress,
            imageState = state,
            state = zoomState,
        )
        if (showProgress) {
            Box(
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    progress = progress,
                    color = ExtendedTheme.colors.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "${(progress * 100).roundToInt()}%",
                    color = ExtendedTheme.colors.accent,
                    fontSize = 12.sp
                )
            }
        }
        AnimatedVisibility(
            visible = isError,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.75f),
                contentColor = Color.White,
                elevation = 4.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { state.restart() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(id = R.string.button_retry),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${stringResource(id = R.string.text_load_failed)}，${stringResource(id = R.string.button_retry)}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

class PhotoViewActivity : BaseComposeActivityWithParcelable<PhotoViewData>() {
    private val viewModel: PhotoViewViewModel by viewModels()

    override val dataExtraKey: String = EXTRA_PHOTO_VIEW_DATA

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Content(data: PhotoViewData) {
        LazyLoad(loaded = viewModel.initialized) {
            viewModel.send(PhotoViewUiIntent.Init(data))
            viewModel.initialized = true
        }
        val uiState by viewModel.uiState.collectAsState()
        val items = uiState.data
        val initialIndex = uiState.initialIndex
        val totalAmount = uiState.totalAmount
        val hasPrev = uiState.hasPrev
        val hasNext = uiState.hasNext
        val loadPicPageData = uiState.loadPicPageData
        val loaded = items.isNotEmpty()

        val systemBarsController = rememberSystemBarsController()
        DisposableEffect(systemBarsController) {
            onDispose {
                systemBarsController.isSystemBarsVisible = true
            }
        }

        Surface(color = Color.Black) {
            if (loaded) {
                val pageCount = items.size

                val pagerState = rememberPagerState(initialPage = initialIndex) { pageCount }
                var showActionMenu by remember { mutableStateOf(false) }

                val currentItem = items.getOrNull(pagerState.currentPage)
                val shareAction: () -> Unit = {
                    currentItem?.let { item ->
                        toastShort(R.string.toast_preparing_share_pic)
                        ImageUtil.download(
                            this@PhotoViewActivity,
                            item.originUrl,
                            true
                        ) { uri: Uri ->
                            val resolvedMime = contentResolver.getType(uri)
                                ?: inferImageMimeType(uri, item.originUrl)
                            val chooser = Intent(Intent.ACTION_SEND).apply {
                                type = Intent.normalizeMimeType(resolvedMime)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                } else {
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                }
                            }.let {
                                Intent.createChooser(
                                    it,
                                    getString(R.string.title_share_pic)
                                )
                            }
                            runCatching {
                                startActivity(chooser)
                            }
                        }
                    }
                }
                val downloadAction: () -> Unit = {
                    currentItem?.let { item ->
                        ImageUtil.download(
                            this@PhotoViewActivity,
                            item.originUrl
                        )
                    }
                }
                val copyLinkAction: () -> Unit = {
                    currentItem?.let { item ->
                        TiebaUtil.copyText(this@PhotoViewActivity, item.originUrl)
                    }
                }

                LaunchedEffect(initialIndex) {
                    if (pagerState.currentPage != initialIndex) pagerState.scrollToPage(initialIndex)
                }

                LaunchedEffect(pagerState.currentPage, items) {
                    val context = this@PhotoViewActivity
                    val curr = pagerState.currentPage
                    val isUnmetered = NetworkUtil.isUnmeteredWifi(context)
                    if (curr + 1 in items.indices) {
                        val nextItem = items[curr + 1]
                        val preloadUrl = if (isUnmetered) nextItem.originUrl else (nextItem.url ?: nextItem.originUrl)
                        ImagePreloader.preload(context, preloadUrl)
                    }
                    if (curr - 1 in items.indices) {
                        val prevItem = items[curr - 1]
                        val preloadUrl = if (isUnmetered) prevItem.originUrl else (prevItem.url ?: prevItem.originUrl)
                        ImagePreloader.preload(context, preloadUrl)
                    }
                }

                LaunchedEffect(pagerState.currentPage, pageCount, loadPicPageData) {
                    loadPicPageData?.let {
                        val item = items.getOrNull(pagerState.currentPage) ?: return@let
                        if (pagerState.currentPage == 0 && hasPrev) {
                            viewModel.send(
                                PhotoViewUiIntent.LoadPrev(
                                    item.picId,
                                    item.overallIndex,
                                    it
                                )
                            )
                        } else if (pagerState.currentPage == pageCount - 1 && hasNext) {
                            viewModel.send(
                                PhotoViewUiIntent.LoadMore(
                                    item.picId,
                                    item.overallIndex,
                                    it
                                )
                            )
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        key = { "${items[it].picId}_${items[it].postId}" },
                        beyondViewportPageCount = 1,
                    ) {
                        val item = items[it]
                        ViewPhoto(
                            imageUri = item.originUrl,
                            thumbnailUri = item.url,
                            modifier = Modifier.fillMaxSize(),
                            onTap = {
                                finish()
                            },
                            onLongPress = {
                                showActionMenu = true
                            },
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    ) {
                        ProvideContentColor(color = Color.White) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.0f),
                                                Color.Black.copy(alpha = 0.5f)
                                            )
                                        )
                                    )
                                    .padding(horizontal = 16.dp)
                                    .displayCutoutPadding()
                                    .navigationBarsPadding(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val index = pagerState.currentPage
                                val picItem = items.getOrNull(index)
                                if (totalAmount > 1 && picItem != null) {
                                    Text(
                                        text = "${picItem.overallIndex} / $totalAmount",
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                                IconButton(onClick = shareAction) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = stringResource(id = R.string.title_share_pic)
                                    )
                                }
                                IconButton(onClick = downloadAction) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = stringResource(id = R.string.desc_download_pic)
                                    )
                                }
                            }
                        }
                    }
                    PhotoActionMenu(
                        visible = showActionMenu,
                        onDismiss = { showActionMenu = false },
                        onDownload = downloadAction,
                        onShare = shareAction,
                        onCopyLink = copyLinkAction,
                    )
                }
            }
        }
    }

    override fun onCreateContent(systemBarsController: SystemBarsController) {
        systemBarsController.isSystemBarsVisible = false
    }

    private fun inferImageMimeType(uri: Uri, originUrl: String): String {
        val candidate = uri.lastPathSegment
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.ifBlank { null }
            ?: originUrl.substringBefore('?').substringBefore('#')
                .substringAfterLast('.', missingDelimiterValue = "")
                .ifBlank { null }
        val ext = candidate?.lowercase()
        val mapped = ext?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
        return when {
            mapped != null && mapped.startsWith("image/") -> mapped
            ext == "jpg" || ext == "jpeg" -> "image/jpeg"
            ext == "png" -> "image/png"
            ext == "gif" -> "image/gif"
            ext == "webp" -> "image/webp"
            else -> "image/*"
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        return try {
            super.dispatchTouchEvent(ev)
        } catch (e: RuntimeException) {
            e.printStackTrace()
            true
        }
    }

    companion object {
        const val EXTRA_PHOTO_VIEW_DATA = "photo_view_data"
    }
}

@Composable
private fun PhotoActionMenu(
    visible: Boolean,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
) {
    if (!visible) return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                color = Color(0xFF222222),
                contentColor = Color.White,
                elevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(vertical = 8.dp)
                ) {
                    PhotoActionMenuItem(
                        icon = Icons.Rounded.Download,
                        title = stringResource(id = R.string.desc_download_pic),
                        onClick = {
                            onDismiss()
                            onDownload()
                        }
                    )
                    PhotoActionMenuItem(
                        icon = Icons.Rounded.Share,
                        title = stringResource(id = R.string.title_share_pic),
                        onClick = {
                            onDismiss()
                            onShare()
                        }
                    )
                    PhotoActionMenuItem(
                        icon = Icons.Rounded.ContentCopy,
                        title = stringResource(id = R.string.title_copy_link),
                        onClick = {
                            onDismiss()
                            onCopyLink()
                        }
                    )
                    Divider(
                        color = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    PhotoActionMenuItem(
                        icon = Icons.Rounded.Close,
                        title = stringResource(id = R.string.button_cancel),
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoActionMenuItem(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
