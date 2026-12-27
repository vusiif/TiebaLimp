package com.huanchengfly.tieba.post.arch

import android.util.Log
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

internal const val MAX_RAPID_STREAM_RETRIES = 5
private const val RAPID_RETRY_WINDOW_NANOS = 1_000_000_000L

internal fun <Intent : UiIntent, PC : PartialChange<State>, State : UiState> buildSafeUiStateFlow(
    intentFlow: Flow<Intent>,
    initialState: State,
    partialChangeProducer: PartialChangeProducer<Intent, PC, State>,
    onPartialChange: suspend (PC) -> Unit,
    tag: String,
    maxRapidRetries: Int = MAX_RAPID_STREAM_RETRIES,
    rapidRetryWindowNanos: Long = RAPID_RETRY_WINDOW_NANOS,
    nanoTimeProvider: () -> Long = System::nanoTime,
): Flow<State> = flow {
    var rapidFailureCount = 0
    var rapidWindowStartNanos = 0L

    val safePartialChanges = flow {
        if (intentFlow is SharedFlow<*>) {
            emitAll(partialChangeProducer.toPartialChangeFlow(intentFlow))
        } else {
            coroutineScope {
                val sharedIntents = MutableSharedFlow<Intent>(extraBufferCapacity = 64)
                val drainerJob = launch {
                    sharedIntents.subscriptionCount.first { it > 0 }
                    yield()
                    intentFlow.collect { intent ->
                        sharedIntents.emit(intent)
                    }
                }
                try {
                    emitAll(partialChangeProducer.toPartialChangeFlow(sharedIntents))
                } finally {
                    drainerJob.cancel()
                }
            }
        }
    }
        .onEach { partialChange ->
            rapidFailureCount = 0
            try {
                onPartialChange(partialChange)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(tag, "Unhandled error in dispatchEvent: ${t.javaClass.simpleName}")
            }
        }
        .retryWhen { cause, _ ->
            if (cause is CancellationException) {
                return@retryWhen false
            }
            val now = nanoTimeProvider()
            if (rapidFailureCount == 0 || (now - rapidWindowStartNanos) > rapidRetryWindowNanos) {
                rapidWindowStartNanos = now
                rapidFailureCount = 1
            } else {
                rapidFailureCount += 1
            }
            val shouldRetry = rapidFailureCount <= maxRapidRetries
            Log.e(
                tag,
                "Unhandled error in state stream (${cause.javaClass.simpleName}), " +
                    if (shouldRetry) "recovering ($rapidFailureCount/$maxRapidRetries)"
                    else "retry limit reached"
            )
            shouldRetry
        }

    emitAll(
        safePartialChanges
            .scan(initialState) { oldState, partialChange ->
                try {
                    partialChange.reduce(oldState)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e(tag, "Unhandled error in reduce: ${t.javaClass.simpleName}")
                    oldState
                }
            }
            .distinctUntilChanged()
            .catch { cause ->
                if (cause is CancellationException) {
                    throw cause
                }
                Log.e(tag, "State stream terminated after unrecoverable error: ${cause.javaClass.simpleName}")
            }
    )
}

interface PartialChangeProducer<Intent : UiIntent, PC : PartialChange<State>, State : UiState> {
    fun toPartialChangeFlow(intentFlow: Flow<Intent>): Flow<PC>
}

@Stable
abstract class BaseViewModel<
        Intent : UiIntent,
        PC : PartialChange<State>,
        State : UiState,
        Event : UiEvent
        > :
    ViewModel() {

    @Volatile
    var initialized = false

    private val _internalUiEventFlow: MutableSharedFlow<UiEvent> =
        MutableSharedFlow(
            extraBufferCapacity = 64,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    val uiEventFlow: Flow<UiEvent>
        get() {
            uiState
            return _internalUiEventFlow
        }

    private val _intentChannel = Channel<Intent>(Channel.UNLIMITED)

    private val initialState: State by lazy { createInitialState() }

    private val partialChangeProducer: PartialChangeProducer<Intent, PC, State> by lazy { createPartialChangeProducer() }

    protected abstract fun createInitialState(): State
    protected abstract fun createPartialChangeProducer(): PartialChangeProducer<Intent, PC, State>

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<State> by lazy {
        buildSafeUiStateFlow(
            intentFlow = _intentChannel.receiveAsFlow(),
            initialState = initialState,
            partialChangeProducer = partialChangeProducer,
            onPartialChange = { partialChange ->
                val event = dispatchEvent(partialChange)
                if (event != null) {
                    _internalUiEventFlow.emit(event)
                }
            },
            tag = javaClass.simpleName,
        )
            .flowOn(Dispatchers.IO.limitedParallelism(1))
            .stateIn(viewModelScope, SharingStarted.Eagerly, initialState)
    }

    protected open fun dispatchEvent(partialChange: PC): UiEvent? = null

    fun send(intent: Intent) {
        uiState
        _intentChannel.trySend(intent)
    }

    override fun onCleared() {
        _intentChannel.close()
    }
}