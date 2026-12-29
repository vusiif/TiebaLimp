package com.huanchengfly.tieba.post.ui.widgets.compose

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.SimpleColorFilter
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.icons.filled.Pause
import com.huanchengfly.tieba.post.utils.FileUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoicePlaybackState {
    IDLE,
    LOADING,
    PLAYING,
    PAUSED,
}

data class VoicePlaybackSnapshot(
    val activeUrl: String? = null,
    val state: VoicePlaybackState = VoicePlaybackState.IDLE,
)

object VoicePlayerManager {
    private const val TAG = "VoicePlayerManager"

    @Volatile
    private var exoPlayer: ExoPlayer? = null

    private val _snapshot = MutableStateFlow(VoicePlaybackSnapshot())
    val snapshot: StateFlow<VoicePlaybackSnapshot> = _snapshot.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val activeUrl = _snapshot.value.activeUrl ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _snapshot.value = VoicePlaybackSnapshot(activeUrl, VoicePlaybackState.LOADING)
                }

                Player.STATE_READY -> {
                    val playing = exoPlayer?.isPlaying == true
                    _snapshot.value = VoicePlaybackSnapshot(
                        activeUrl,
                        if (playing) VoicePlaybackState.PLAYING else VoicePlaybackState.PAUSED,
                    )
                }

                Player.STATE_ENDED -> {
                    _snapshot.value = VoicePlaybackSnapshot(activeUrl, VoicePlaybackState.IDLE)
                }

                Player.STATE_IDLE -> {
                    _snapshot.value = VoicePlaybackSnapshot()
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val cur = _snapshot.value
            val activeUrl = cur.activeUrl ?: return
            if (cur.state == VoicePlaybackState.LOADING && !isPlaying) return
            _snapshot.value = VoicePlaybackSnapshot(
                activeUrl,
                if (isPlaying) VoicePlaybackState.PLAYING else VoicePlaybackState.PAUSED,
            )
        }
    }

    @OptIn(UnstableApi::class)
    private fun getOrCreatePlayer(context: Context): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing
        return synchronized(this) {
            exoPlayer ?: ExoPlayer.Builder(context.applicationContext)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                        .build(),
                    true,
                )
                .setHandleAudioBecomingNoisy(true)
                .setRenderersFactory(
                    DefaultRenderersFactory(context.applicationContext).setExtensionRendererMode(
                        DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER,
                    )
                )
                .build()
                .apply {
                    playWhenReady = true
                    addListener(listener)
                }
                .also { exoPlayer = it }
        }
    }

    @OptIn(UnstableApi::class)
    fun toggle(context: Context, url: String) {
        val player = getOrCreatePlayer(context)
        val cur = _snapshot.value
        if (cur.activeUrl != url || cur.state == VoicePlaybackState.IDLE) {
            runCatching {
                player.stop()
                player.setMediaSource(
                    DefaultMediaSourceFactory(context.applicationContext)
                        .createMediaSource(MediaItem.fromUri(url))
                )
                _snapshot.value = VoicePlaybackSnapshot(url, VoicePlaybackState.LOADING)
                player.playWhenReady = true
                player.prepare()
            }.onFailure {
                Log.e(TAG, "Failed to play voice: $url", it)
                _snapshot.value = VoicePlaybackSnapshot()
            }
        } else if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun currentPositionMs(url: String): Long {
        if (_snapshot.value.activeUrl != url) return 0L
        return exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
    }

    fun releaseIfPlaying(url: String) {
        if (_snapshot.value.activeUrl == url) {
            release()
        }
    }

    fun release() {
        synchronized(this) {
            exoPlayer?.removeListener(listener)
            exoPlayer?.release()
            exoPlayer = null
            _snapshot.value = VoicePlaybackSnapshot()
        }
    }
}

internal fun formatVoiceTime(sec: Int): String {
    val safeSec = sec.coerceAtLeast(0)
    val min = safeSec / 60
    return if (min > 0) "$min'${safeSec % 60}''" else "$safeSec''"
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoicePlayer(
    url: String,
    duration: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snapshot by VoicePlayerManager.snapshot.collectAsState()
    val isActive = snapshot.activeUrl == url
    val state = if (isActive) snapshot.state else VoicePlaybackState.IDLE
    var positionMs by remember(url) { mutableLongStateOf(0L) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(url, state) {
        if (state == VoicePlaybackState.PLAYING) {
            while (true) {
                positionMs = VoicePlayerManager.currentPositionMs(url)
                delay(100L)
            }
        } else if (state == VoicePlaybackState.IDLE) {
            positionMs = 0L
        }
    }

    DisposableEffect(url) {
        onDispose {
            VoicePlayerManager.releaseIfPlaying(url)
        }
    }

    val accentColor = ExtendedTheme.colors.accent
    val primaryColor = ExtendedTheme.colors.primary
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.lottie_audio_wave))
    val dynamicProperties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR_FILTER,
            value = SimpleColorFilter(primaryColor.toArgb()),
            keyPath = arrayOf("**"),
        )
    )

    val displaySeconds = if (state == VoicePlaybackState.PLAYING || state == VoicePlaybackState.PAUSED) {
        (positionMs / 1000L).toInt()
    } else {
        duration / 1000
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(accentColor.copy(alpha = 0.12f))
                .combinedClickable(
                    onClick = { VoicePlayerManager.toggle(context, url) },
                    onLongClick = { menuExpanded = true },
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier.size(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (state) {
                    VoicePlaybackState.LOADING -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = primaryColor,
                        )
                    }

                    VoicePlaybackState.PLAYING -> {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (state == VoicePlaybackState.PLAYING || state == VoicePlaybackState.PAUSED) {
                LottieAnimation(
                    composition = composition,
                    isPlaying = state == VoicePlaybackState.PLAYING,
                    iterations = LottieConstants.IterateForever,
                    dynamicProperties = dynamicProperties,
                    modifier = Modifier.size(width = 96.dp, height = 18.dp),
                )
            }

            Text(
                text = formatVoiceTime(displaySeconds),
                color = accentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(text = stringResource(id = R.string.menu_save_audio)) },
                onClick = {
                    menuExpanded = false
                    val uri = url.toUri()
                    val md5 = uri.getQueryParameter("voice_md5")
                    FileUtil.downloadBySystem(
                        context,
                        FileUtil.FILE_TYPE_AUDIO,
                        url,
                        "${md5 ?: System.currentTimeMillis()}.mp3",
                    )
                },
            )
        }
    }
}
