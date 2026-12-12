package com.huanchengfly.tieba.post.ui.widgets.compose

import android.content.pm.ActivityInfo
import android.util.Log
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.huanchengfly.tieba.post.findActivity
import com.huanchengfly.tieba.post.ui.utils.rememberSystemBarsController
import com.huanchengfly.tieba.post.ui.widgets.compose.video.DefaultVideoPlayerController
import com.huanchengfly.tieba.post.ui.widgets.compose.video.OnFullScreenModeChangedListener
import com.huanchengfly.tieba.post.ui.widgets.compose.video.VideoPlayerSource
import com.huanchengfly.tieba.post.ui.widgets.compose.video.rememberVideoPlayerController
import java.lang.ref.WeakReference

@Composable
fun VideoPlayer(
    videoUrl: String,
    thumbnailUrl: String,
    modifier: Modifier = Modifier,
    title: String = "",
) {
    val context = LocalContext.current
    val activityRef = remember(context) { WeakReference(context.findActivity()) }
    val systemBarsController = rememberSystemBarsController()
    val source = remember(videoUrl) { VideoPlayerSource.Network(videoUrl) }
    val fullScreenModeChangedListener = remember(systemBarsController, activityRef) {
        object : OnFullScreenModeChangedListener {
            override fun onFullScreenModeChanged(isFullScreen: Boolean) {
                Log.i("VideoPlayer", "onFullScreenModeChanged $isFullScreen")
                systemBarsController.isStatusBarVisible = !isFullScreen
                systemBarsController.isNavigationBarVisible = !isFullScreen
                activityRef.get()?.requestedOrientation = if (isFullScreen) {
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }
    val videoPlayerController = rememberVideoPlayerController(
        source = source,
        thumbnailUrl = thumbnailUrl,
        fullScreenModeChangedListener = fullScreenModeChangedListener
    )

    val defaultController = videoPlayerController as DefaultVideoPlayerController
    val fullScreen by defaultController.collect { isFullScreen }
    DisposableEffect(defaultController, systemBarsController, activityRef) {
        onDispose {
            if (defaultController.currentState { it.isFullScreen }) {
                systemBarsController.isStatusBarVisible = true
                systemBarsController.isNavigationBarVisible = true
                activityRef.get()?.requestedOrientation =
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }
    val videoPlayerContent = remember(videoPlayerController) {
        movableContentOf { isFullScreen: Boolean, playerModifier: Modifier ->
            com.huanchengfly.tieba.post.ui.widgets.compose.video.VideoPlayer(
                videoPlayerController = videoPlayerController,
                modifier = playerModifier,
                backgroundColor = if (isFullScreen) Color.Black else Color.Transparent
            )
        }
    }

    if (fullScreen) {
        Spacer(
            modifier = modifier
        )
        FullScreen {
            videoPlayerContent(
                true,
                Modifier.fillMaxSize()
            )
        }
    } else {
        videoPlayerContent(
            false,
            modifier
        )
    }
}
