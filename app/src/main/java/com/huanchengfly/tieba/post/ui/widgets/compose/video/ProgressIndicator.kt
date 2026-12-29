package com.huanchengfly.tieba.post.ui.widgets.compose.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp


@Composable
fun ProgressIndicator(
    modifier: Modifier = Modifier
) {
    val controller = LocalVideoPlayerController.current
    val videoPlayerUiState by controller.collect()

    with(videoPlayerUiState) {
        SeekBar(
            progress = currentPosition,
            max = duration,
            enabled = controlsVisible && controlsEnabled,
            onSeek = {
                controller.showControls(autoHide = false)
                controller.previewSeekTo(it)
            },
            onSeekStopped = {
                controller.showControls(autoHide = true)
                controller.seekTo(it)
            },
            secondaryProgress = secondaryProgress,
            seekerPopup = {
                val aspectRatio = if (videoSize.second > 0f && videoSize.first > 0f) {
                    (videoSize.first / videoSize.second).takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
                } else {
                    16f / 9f
                }
                PlayerSurface(
                    modifier = Modifier
                        .height(48.dp)
                        .width(48.dp * aspectRatio)
                        .background(Color.DarkGray),
                    onRelease = { controller.previewSurfaceReleased(it) },
                ) {
                    controller.previewSurfaceAvailable(it)
                }
            },
            modifier = modifier
        )
    }
}