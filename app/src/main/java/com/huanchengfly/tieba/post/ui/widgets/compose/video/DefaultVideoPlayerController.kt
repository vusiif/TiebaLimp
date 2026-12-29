package com.huanchengfly.tieba.post.ui.widgets.compose.video

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Player.STATE_READY
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.huanchengfly.tieba.post.ui.widgets.compose.video.util.FlowDebouncer
import com.huanchengfly.tieba.post.ui.widgets.compose.video.util.set
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

interface OnFullScreenModeChangedListener {
    fun onFullScreenModeChanged(isFullScreen: Boolean)
}

internal class DefaultVideoPlayerController(
    context: Context,
    private val initialState: VideoPlayerState,
    private val coroutineScope: CoroutineScope,
    private var fullScreenModeChangedListener: OnFullScreenModeChangedListener? = null
) : VideoPlayerController {
    private val appContext: Context = context.applicationContext
    private val fullScreenSupported: Boolean = fullScreenModeChangedListener != null
    private val released = AtomicBoolean(false)

    private val _state = MutableStateFlow(initialState)
    override val state: StateFlow<VideoPlayerState>
        get() = _state.asStateFlow()

    /**
     * Some properties in initial state are not applicable until player is ready.
     * These are kept in this container. Once the player is ready for the first time,
     * they are applied and removed.
     */
    private var initialStateRunner: (() -> Unit)? = {
        if (!released.get()) {
            _exoPlayer?.seekTo(initialState.currentPosition)
        }
    }

    fun <T> currentState(filter: (VideoPlayerState) -> T): T {
        return filter(_state.value)
    }

    @Composable
    fun collect(): State<VideoPlayerState> {
        return _state.collectAsStateWithLifecycle()
    }

    @SuppressLint("StateFlowValueCalledInComposition")
    @Composable
    fun <T> collect(filter: VideoPlayerState.() -> T): State<T> {
        return remember(filter) {
            _state.map { it.filter() }.distinctUntilChanged()
        }.collectAsStateWithLifecycle(
            initialValue = _state.value.filter()
        )
    }

    var videoPlayerBackgroundColor: Int = DefaultVideoPlayerBackgroundColor.toArgb()

    private lateinit var source: VideoPlayerSource
    private var videoTextureView: TextureView? = null
    private var previewTextureView: TextureView? = null

    private var previewSeekJob: Job? = null
    private var updateDurationAndPositionJob: Job? = null
    private var autoHideControllerJob: Job? = null

    private fun startPositionUpdatesIfPlaying() {
        val player = _exoPlayer ?: return
        if (released.get() || !player.isPlaying) {
            stopPositionUpdates()
            return
        }
        if (updateDurationAndPositionJob?.isActive == true) return
        updateDurationAndPositionJob = coroutineScope.launch {
            while (this.isActive && !released.get()) {
                updateDurationAndPosition()
                delay(250)
            }
        }
    }

    private fun stopPositionUpdates() {
        updateDurationAndPositionJob?.cancel()
        updateDurationAndPositionJob = null
    }

    private val playerListener = object : Player.Listener {
        @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (released.get()) return
            if (PlaybackState.of(playbackState) == PlaybackState.READY) {
                initialStateRunner = initialStateRunner?.let {
                    it.invoke()
                    null
                }
                startPositionUpdatesIfPlaying()
            } else {
                stopPositionUpdates()
            }

            _state.set {
                copy(
                    playbackState = PlaybackState.of(playbackState),
                    startedPlay = playbackState != STATE_IDLE
                )
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (released.get()) return
            if (isPlaying) {
                startPositionUpdatesIfPlaying()
            } else {
                stopPositionUpdates()
                updateDurationAndPosition()
            }
            _state.set {
                copy(isPlaying = isPlaying)
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (released.get()) return
            if (!playWhenReady) {
                stopPositionUpdates()
            }
            _state.set {
                copy(isPlaying = playWhenReady)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (released.get()) return
            Log.e("VideoPlayerController", "Playback error", error)
            stopPositionUpdates()
            _state.set {
                copy(
                    isPlaying = false,
                    playbackState = PlaybackState.IDLE,
                    controlsVisible = true
                )
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (released.get()) return
            _state.set {
                copy(videoSize = videoSize.width.toFloat() to videoSize.height.toFloat())
            }
        }
    }

    /**
     * Internal exoPlayer instance
     */
    private var _exoPlayer: ExoPlayer? = null
    private val exoPlayer: ExoPlayer
        get() {
            if (_exoPlayer == null) {
                _exoPlayer = createExoPlayer()
            }
            return _exoPlayer!!
        }

    private fun createExoPlayer() = ExoPlayer.Builder(appContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            playWhenReady = initialState.isPlaying
            addListener(playerListener)
        }

    /**
     * Not so efficient way of showing preview in video slider.
     */
    private var _previewExoPlayer: ExoPlayer? = null
    private val previewExoPlayer: ExoPlayer
        get() {
            if (_previewExoPlayer == null) {
                _previewExoPlayer = createPreviewExoPlayer()
            }
            return _previewExoPlayer!!
        }

    private fun createPreviewExoPlayer() = ExoPlayer.Builder(appContext)
        .build()
        .apply {
            playWhenReady = false
        }

    private val previewSeekDebouncer = FlowDebouncer<Long>(200L)
    private var isPrepared = false
    private var isPreviewPrepared = false

    init {
        MediaPlaybackCoordinator.register(this)
        if (initialState.isPlaying) {
            MediaPlaybackCoordinator.requestPlayback(this)
            exoPlayer.playWhenReady = true
        }
        startPreviewSeekJob()
    }

    private fun startPreviewSeekJob() {
        if (previewSeekJob?.isActive == true) return
        previewSeekJob = coroutineScope.launch {
            previewSeekDebouncer.collect { position ->
                if (!released.get()) {
                    _previewExoPlayer?.seekTo(position)
                }
            }
        }
    }

    private fun releasePreviewPlayer() {
        _previewExoPlayer?.release()
        _previewExoPlayer = null
        isPreviewPrepared = false
    }

    fun initialize() {
        released.set(false)
        startPreviewSeekJob()
        Log.i("VideoPlayerController", "$this initialize")
        MediaPlaybackCoordinator.register(this)
        val currentState = _state.value
        if (currentState.startedPlay || currentState.isPlaying) {
            if (currentState.isPlaying) {
                MediaPlaybackCoordinator.requestPlayback(this)
            }
            exoPlayer.playWhenReady = currentState.isPlaying
            initialStateRunner = {
                if (!released.get()) {
                    _exoPlayer?.seekTo(currentState.currentPosition)
                }
            }
            if (this::source.isInitialized) {
                setSource(source)
            }
            videoTextureView?.let { playerSurfaceAvailable(it) }
        }
    }

    /**
     * A flag to indicate whether source is already set and waiting for
     * playerView to become available.
     */
    private val waitPlayerViewToPrepare = AtomicBoolean(false)

    override fun play() {
        if (released.get()) return
        MediaPlaybackCoordinator.requestPlayback(this)
        _state.set { copy(startedPlay = true) }
        if (waitPlayerViewToPrepare.compareAndSet(true, false) || !isPrepared) {
            prepare()
        }
        val player = exoPlayer
        if (player.playbackState == STATE_ENDED) {
            player.seekTo(0)
        }
        player.playWhenReady = true
        autoHideControls()
    }

    override fun pause() {
        if (released.get()) return
        _exoPlayer?.playWhenReady = false
    }

    override fun togglePlaying() {
        if (released.get()) return
        if (_exoPlayer?.isPlaying == true) pause()
        else play()
    }

    override fun quickSeekForward() {
        if (released.get()) return
        val player = _exoPlayer ?: return
        if (_state.value.quickSeekAction.direction != QuickSeekDirection.None) {
            // Currently animating
            return
        }
        val duration = player.duration
        if (duration <= 0L) return
        val target = (player.currentPosition + 10_000).coerceAtMost(duration)
        player.seekTo(target)
        updateDurationAndPosition()
        _state.set { copy(quickSeekAction = QuickSeekAction.forward()) }
    }

    override fun quickSeekRewind() {
        if (released.get()) return
        val player = _exoPlayer ?: return
        if (_state.value.quickSeekAction.direction != QuickSeekDirection.None) {
            // Currently animating
            return
        }
        val target = (player.currentPosition - 10_000).coerceAtLeast(0)
        player.seekTo(target)
        updateDurationAndPosition()
        _state.set { copy(quickSeekAction = QuickSeekAction.rewind()) }
    }

    override fun seekTo(position: Long) {
        if (released.get()) return
        val player = _exoPlayer ?: return
        player.seekTo(position)
        updateDurationAndPosition()
    }

    override fun setSource(source: VideoPlayerSource) {
        if (released.get()) return
        this.source = source
        isPrepared = false
        isPreviewPrepared = false
        if (videoTextureView == null || (!_state.value.startedPlay && !_state.value.isPlaying)) {
            waitPlayerViewToPrepare.set(true)
        } else {
            prepare()
        }
    }

    fun enableGestures(isEnabled: Boolean) {
        _state.set { copy(gesturesEnabled = isEnabled) }
    }

    fun enableControls(enabled: Boolean) {
        _state.set { copy(controlsEnabled = enabled) }
    }

    fun showControls(autoHide: Boolean = true) {
        _state.set { copy(controlsVisible = true) }
        if (autoHide) {
            autoHideControls()
        } else {
            cancelAutoHideControls()
        }
    }

    private fun cancelAutoHideControls() {
        Log.i("VideoPlayerController", "cancelAutoHideControls")
        autoHideControllerJob?.cancel()
    }

    private fun autoHideControls() {
        cancelAutoHideControls()
        if (released.get()) return
        Log.i("VideoPlayerController", "autoHideControls")
        autoHideControllerJob = coroutineScope.launch {
            delay(5000)
            if (!released.get()) {
                hideControls()
            }
        }
    }

    fun hideControls() {
        _state.set { copy(controlsVisible = false) }
    }

    fun setDraggingProgress(draggingProgress: DraggingProgress?) {
        _state.set { copy(draggingProgress = draggingProgress) }
        if (draggingProgress == null) {
            releasePreviewPlayer()
        }
    }

    fun setQuickSeekAction(quickSeekAction: QuickSeekAction) {
        _state.set { copy(quickSeekAction = quickSeekAction) }
    }

    private fun updateDurationAndPosition() {
        val player = _exoPlayer ?: return
        if (player.playbackState == STATE_READY || player.playbackState == STATE_ENDED) {
            _state.set {
                copy(
                    duration = player.duration.coerceAtLeast(0),
                    currentPosition = player.currentPosition.coerceAtLeast(0),
                    secondaryProgress = player.bufferedPosition.coerceAtLeast(0),
                    isPlaying = player.isPlaying
                )
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun createVideoSource(): MediaSource {
        val dataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(appContext)

        return when (val source = source) {
            is VideoPlayerSource.Raw -> {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(
                        MediaItem.fromUri(
                            "android.resource://${appContext.packageName}/${source.resId}".toUri()
                        )
                    )
            }

            is VideoPlayerSource.Network -> {
                ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(source.url))
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun prepare() {
        if (released.get() || isPrepared || !this::source.isInitialized) return
        isPrepared = true
        exoPlayer.setMediaSource(createVideoSource())
        exoPlayer.prepare()
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun preparePreviewIfNeeded() {
        if (!released.get() && _previewExoPlayer != null && !isPreviewPrepared && this::source.isInitialized) {
            isPreviewPrepared = true
            _previewExoPlayer?.setMediaSource(createVideoSource())
            _previewExoPlayer?.prepare()
        }
    }

    fun playerSurfaceAvailable(textureView: TextureView) {
        if (released.get()) return
        videoTextureView = textureView
        exoPlayer.setVideoTextureView(textureView)

        if (_state.value.startedPlay || _state.value.isPlaying) {
            if (waitPlayerViewToPrepare.compareAndSet(true, false) || !isPrepared) {
                prepare()
            }
        }
    }

    fun playerSurfaceReleased(textureView: TextureView) {
        if (videoTextureView === textureView) {
            videoTextureView = null
        }
        _exoPlayer?.clearVideoTextureView(textureView)
    }

    fun previewSurfaceAvailable(textureView: TextureView) {
        if (released.get()) return
        previewTextureView = textureView
        previewExoPlayer.setVideoTextureView(textureView)
        preparePreviewIfNeeded()
    }

    fun previewSurfaceReleased(textureView: TextureView) {
        if (previewTextureView === textureView) {
            previewTextureView = null
        }
        _previewExoPlayer?.clearVideoTextureView(textureView)
    }

    fun previewSeekTo(position: Long) {
        if (released.get()) return
        preparePreviewIfNeeded()
        // position is very accurate. Thumbnail doesn't have to be.
        // Roll to the nearest "even" integer.
        val seconds = position.toInt() / 1000
        val nearestEven = (seconds - seconds.rem(2)).toLong()
        coroutineScope.launch {
            previewSeekDebouncer.put(nearestEven * 1000)
        }
    }

    override fun reset() {
        if (released.get()) return
        stopPositionUpdates()
        _exoPlayer?.stop()
        releasePreviewPlayer()
        isPrepared = false
    }

    override fun release() {
        MediaPlaybackCoordinator.unregister(this)
        Log.i("VideoPlayerController", "$this release")
        previewSeekJob?.cancel()
        previewSeekJob = null
        updateDurationAndPositionJob?.cancel()
        updateDurationAndPositionJob = null
        autoHideControllerJob?.cancel()
        autoHideControllerJob = null
        if (released.compareAndSet(false, true)) {
            if (_state.value.isFullScreen) {
                _state.set { copy(isFullScreen = false) }
                fullScreenModeChangedListener?.onFullScreenModeChanged(false)
            }
            initialStateRunner = null
            videoTextureView?.let { _exoPlayer?.clearVideoTextureView(it) }
            videoTextureView = null
            previewTextureView?.let { _previewExoPlayer?.clearVideoTextureView(it) }
            previewTextureView = null
            _exoPlayer?.removeListener(playerListener)
            _exoPlayer?.release()
            releasePreviewPlayer()
            _exoPlayer = null
            isPrepared = false
        }
    }

    override fun supportFullScreen(): Boolean {
        return fullScreenSupported
    }

    override fun toggleFullScreen() {
        if (released.get()) return
        val listener = fullScreenModeChangedListener
        require(listener != null) { "Full screen mode is not supported" }
        val nextFullScreen = !currentState { it.isFullScreen }
        _state.set { copy(isFullScreen = nextFullScreen) }
        listener.onFullScreenModeChanged(nextFullScreen)
    }
}

val DefaultVideoPlayerBackgroundColor = Color.Black