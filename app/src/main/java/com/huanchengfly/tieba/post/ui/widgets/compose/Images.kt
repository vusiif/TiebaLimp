package com.huanchengfly.tieba.post.ui.widgets.compose

import android.content.Context
import android.graphics.Color
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.github.panpf.sketch.AsyncImage
import com.github.panpf.sketch.rememberAsyncImageState
import com.github.panpf.sketch.request.Depth
import com.github.panpf.sketch.request.ImageRequest
import com.github.panpf.sketch.request.ImageResult
import com.github.panpf.sketch.state.ThumbnailMemoryCacheStateImage
import com.github.panpf.sketch.state.asStateImage
import com.github.panpf.sketch.transform.MaskTransformation
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivity.Companion.LocalWindowSizeClass
import com.huanchengfly.tieba.post.goToActivity
import com.huanchengfly.tieba.post.models.PhotoViewData
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowWidthSizeClass
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewActivity
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewActivity.Companion.EXTRA_PHOTO_VIEW_DATA
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.NetworkUtil
import com.huanchengfly.tieba.post.utils.appPreferences

fun shouldLoadImage(context: Context, skipNetworkCheck: Boolean): Boolean {
    if (skipNetworkCheck) return true
    val imageLoadSettings =
        context.appPreferences.imageLoadType?.toIntOrNull() ?: ImageUtil.SETTINGS_SMART_ORIGIN
    if (imageLoadSettings == ImageUtil.SETTINGS_ALL_NO) return false
    if (imageLoadSettings == ImageUtil.SETTINGS_ALL_ORIGIN) return true
    // If system Data Saver is enabled and network is metered, avoid auto-loading
    if (NetworkUtil.isDataSaverEnabled(context) && !NetworkUtil.isUnmeteredWifi(context)) {
        return false
    }
    return imageLoadSettings == ImageUtil.SETTINGS_SMART_ORIGIN ||
            (imageLoadSettings == ImageUtil.SETTINGS_SMART_LOAD && NetworkUtil.isUnmeteredWifi(context))
}

@Composable
private fun PreviewImage(
    imageUri: String,
    show: Boolean,
    layoutSizeProvider: () -> IntSize,
    layoutOffsetProvider: () -> Offset,
    imageAspectRatioProvider: () -> Float,
    originImageUri: String? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var showFullScreenLayout by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    LaunchedEffect(show) {
        if (show) {
            showFullScreenLayout = true
            showPreview = true
        } else {
            showPreview = false
        }
    }

    val windowWidthSizeClass = LocalWindowSizeClass.current.widthSizeClass
    val widthFraction = remember(windowWidthSizeClass) {
        when (windowWidthSizeClass) {
            WindowWidthSizeClass.Compact -> 0.8f
            WindowWidthSizeClass.Medium -> 0.6f
            else -> 0.4f
        }
    }
    val imageAspectRatio = imageAspectRatioProvider()
    val previewImageWidthPx = remember(widthFraction) {
        App.ScreenInfo.EXACT_SCREEN_WIDTH * widthFraction
    }
    val previewImageHeightPx = remember(imageAspectRatio, previewImageWidthPx) {
        previewImageWidthPx * imageAspectRatio
    }
    val previewImageWidthDp = remember(previewImageWidthPx, density) {
        with(density) { previewImageWidthPx.toDp() }
    }
    val previewImageHeightDp = remember(previewImageHeightPx, density) {
        with(density) { previewImageHeightPx.toDp() }
    }

    val screenWidth = App.ScreenInfo.EXACT_SCREEN_WIDTH
    val screenCenterX = screenWidth / 2
    val screenHeight = App.ScreenInfo.EXACT_SCREEN_HEIGHT
    val screenCenterY = screenHeight / 2
    val statusBarHeight = WindowInsets.statusBars.getTop(density)

    if (showFullScreenLayout) {
        val animProgress = remember { Animatable(0f) }

        LaunchedEffect(showPreview) {
            animProgress.animateTo(
                if (showPreview) 1f else 0f,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMedium,
                )
            )
            if (!showPreview) {
                showFullScreenLayout = false
            }
        }

        FullScreen {
            val (layoutWidthPx, layoutHeightPx) = layoutSizeProvider()
            val layoutWidthDp = remember(layoutWidthPx, density) {
                with(density) { layoutWidthPx.toDp() }
            }
            val layoutHeightDp = remember(layoutHeightPx, density) {
                with(density) { layoutHeightPx.toDp() }
            }

            val request = remember(imageUri) {
                ImageRequest(context, imageUri)
            }

            val originRequest = remember(imageUri, originImageUri) {
                ImageRequest(context, originImageUri ?: imageUri) {
                    placeholder(ThumbnailMemoryCacheStateImage(imageUri))
                    crossfade(fadeStart = false)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(
                            lerp(layoutWidthDp, previewImageWidthDp, animProgress.value)
                        )
                        .height(
                            lerp(layoutHeightDp, previewImageHeightDp, animProgress.value)
                        )
                        .absoluteOffset {
                            val layoutOffset = layoutOffsetProvider()
                            val currentLayoutWidthPx = lerp(
                                layoutWidthPx.toFloat(),
                                previewImageWidthPx,
                                animProgress.value
                            )
                            val currentLayoutHeightPx = lerp(
                                layoutHeightPx.toFloat(),
                                previewImageHeightPx,
                                animProgress.value
                            )
                            IntOffset(
                                lerp(
                                    layoutOffset.x - (screenCenterX - currentLayoutWidthPx / 2),
                                    0f,
                                    animProgress.value
                                ).toInt(),
                                lerp(
                                    layoutOffset.y - (screenCenterY - currentLayoutHeightPx / 2 + statusBarHeight / 2),
                                    0f,
                                    animProgress.value
                                ).toInt()
                            )
                        }
                        .clip(RoundedCornerShape(6.dp))
                ) {
                    AsyncImage(
                        request = request,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )

                    if (originImageUri != null && animProgress.value >= 1f) {
                        AsyncImage(
                            request = originRequest,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NetworkImage(
    imageUri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    photoViewData: PhotoViewData? = null,
    contentScale: ContentScale = ContentScale.Fit,
    skipNetworkCheck: Boolean = false,
    enablePreview: Boolean = false,
) {
    val context = LocalContext.current

    var shouldLoad by remember { mutableStateOf(shouldLoadImage(context, skipNetworkCheck)) }
    val state = rememberAsyncImageState()
    val isError by remember {
        derivedStateOf { state.result is ImageResult.Error }
    }
    val enableClick by remember {
        derivedStateOf { photoViewData != null || !shouldLoad || isError }
    }

    val isNightMode = ExtendedTheme.colors.isNightMode
    val imageDarkenWhenNightMode = context.appPreferences.imageDarkenWhenNightMode
    val colorMask = remember(isNightMode, imageDarkenWhenNightMode) {
        if (isNightMode && imageDarkenWhenNightMode) {
            MaskTransformation(Color.parseColor("#99000000"))
        } else null
    }

    var layoutSize by remember { mutableStateOf(IntSize.Zero) }

    var layoutOffset by remember { mutableStateOf(Offset.Zero) }

    val placeholderDrawable = remember(context, isNightMode) {
        ImageUtil.getPlaceHolder(context, 0)
    }

    val request = remember(imageUri, shouldLoad, colorMask, placeholderDrawable) {
        ImageRequest(context, imageUri) {
            placeholder(placeholderDrawable.asStateImage("network_image_placeholder_$isNightMode"))
            crossfade()
            if (!shouldLoad) {
                depth(Depth.LOCAL)
            }
            if (colorMask != null) {
                transformations(colorMask)
            }
        }
    }

    val imageAspectRatio by remember {
        derivedStateOf {
            with(state.result) {
                if (this is ImageResult.Success && imageInfo.width > 0) {
                    imageInfo.height.toFloat() / imageInfo.width
                } else {
                    0f
                }
            }
        }
    }

    var isLongPressing by remember { mutableStateOf(false) }

    if (enablePreview) {
        PreviewImage(
            imageUri = imageUri,
            show = isLongPressing,
            layoutSizeProvider = { layoutSize },
            layoutOffsetProvider = { layoutOffset },
            imageAspectRatioProvider = { imageAspectRatio },
            originImageUri = photoViewData?.data?.originUrl
        )
    }

    val imageModifier = if (enablePreview) {
        Modifier
            .fillMaxSize()
            .onSizeChanged { layoutSize = it }
            .onGloballyPositioned { layoutOffset = it.positionInWindow() }
    } else {
        Modifier.fillMaxSize()
    }

    val currentShouldLoad by rememberUpdatedState(shouldLoad)
    val currentPhotoViewData by rememberUpdatedState(photoViewData)

    Box(
        modifier = Modifier
            .pointerInput(enableClick, enablePreview, isError, photoViewData, shouldLoad) {
                if (enableClick) {
                    detectTapGestures(
                        onLongPress = if (enablePreview) {
                            { isLongPressing = true }
                        } else null,
                        onPress = {
                            if (enablePreview) {
                                tryAwaitRelease()
                                isLongPressing = false
                            }
                        },
                        onTap = {
                            if (!currentShouldLoad) {
                                shouldLoad = true
                            } else if (isError) {
                                state.restart()
                            } else if (currentPhotoViewData != null) {
                                context.goToActivity<PhotoViewActivity> {
                                    putExtra(
                                        EXTRA_PHOTO_VIEW_DATA,
                                        currentPhotoViewData
                                    )
                                }
                            }
                        }
                    )
                }
            }
            .then(modifier)
    ) {
        AsyncImage(
            request = request,
            modifier = imageModifier,
            contentDescription = contentDescription,
            contentScale = contentScale,
            state = state,
        )

        AnimatedVisibility(
            visible = isError,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ExtendedTheme.colors.chip.copy(alpha = 0.92f),
                contentColor = ExtendedTheme.colors.onChip,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { state.restart() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.button_retry),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.button_retry),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun NetworkImage(
    imageUriProvider: () -> String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    photoViewDataProvider: (() -> PhotoViewData)? = null,
    contentScale: ContentScale = ContentScale.Fit,
    skipNetworkCheck: Boolean = false,
    enablePreview: Boolean = false,
) {
    val imageUri by rememberUpdatedState(newValue = imageUriProvider())
    val photoViewData by rememberUpdatedState(newValue = photoViewDataProvider?.invoke())

    NetworkImage(
        imageUri = imageUri,
        contentDescription = contentDescription,
        modifier = modifier,
        photoViewData = photoViewData,
        contentScale = contentScale,
        skipNetworkCheck = skipNetworkCheck,
        enablePreview = enablePreview
    )
}