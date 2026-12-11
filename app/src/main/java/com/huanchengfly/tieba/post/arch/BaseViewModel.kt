package com.huanchengfly.tieba.post.arch

import android.util.Log
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
        emitAll(partialChangeProducer.toPartialChangeFlow(intentFlow))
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

    var initialized = false

    private val _internalUiEventFlow: MutableSharedFlow<UiEvent> = MutableSharedFlow()

    val uiEventFlow: Flow<UiEvent> = _internalUiEventFlow

    private val _intentFlow = MutableSharedFlow<Intent>()

    private val initialState: State by lazy { createInitialState() }

    private val partialChangeProducer: PartialChangeProducer<Intent, PC, State> by lazy { createPartialChangeProducer() }

    protected abstract fun createInitialState(): State
    protected abstract fun createPartialChangeProducer(): PartialChangeProducer<Intent, PC, State>

    val uiState = buildSafeUiStateFlow(
        intentFlow = _intentFlow,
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
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialState)

    protected open fun dispatchEvent(partialChange: PC): UiEvent? = null

    fun send(intent: Intent) {
        viewModelScope.launch {
            _intentFlow.emit(intent)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as BaseViewModel<*, *, *, *>

        if (initialized != other.initialized) return false

        return true
    }
}