package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.retrofit.adapter.BodyCallAdapter
import com.huanchengfly.tieba.post.api.retrofit.adapter.ResponseCallAdapter
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.ui.page.webview.WebResourceInterceptor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import okio.Timeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class P1FixesRegressionTest {

    private class SingleUseFakeCall<T>(
        private val attemptCounter: AtomicInteger,
        private val handler: (attempt: Int) -> Result<Response<T>>,
    ) : Call<T> {
        private val executed = AtomicBoolean(false)
        private val canceled = AtomicBoolean(false)

        override fun enqueue(callback: Callback<T>) {
            if (!executed.compareAndSet(false, true)) {
                throw IllegalStateException("Already executed.")
            }
            val attempt = attemptCounter.incrementAndGet()
            val result = handler(attempt)
            result.onSuccess { callback.onResponse(this, it) }
                .onFailure { callback.onFailure(this, it) }
        }

        override fun isExecuted(): Boolean = executed.get()
        override fun clone(): Call<T> = SingleUseFakeCall(attemptCounter, handler)
        override fun isCanceled(): Boolean = canceled.get()
        override fun cancel() {
            canceled.set(true)
        }

        override fun execute(): Response<T> {
            if (!executed.compareAndSet(false, true)) {
                throw IllegalStateException("Already executed.")
            }
            return handler(attemptCounter.incrementAndGet()).getOrThrow()
        }

        override fun request(): Request = Request.Builder().url("https://example.com/").build()
        override fun timeout(): Timeout = Timeout.NONE
    }

    @Test
    fun bodyCallAdapterClonesCallForRetryAndRecollection() = runBlocking {
        val attempts = AtomicInteger(0)
        val originalCall = SingleUseFakeCall(attempts) { attempt ->
            if (attempt == 1) {
                Result.failure(IOException("transient error"))
            } else {
                Result.success(Response.success("ok-$attempt"))
            }
        }

        val flow = BodyCallAdapter<String>(String::class.java).adapt(originalCall)
        val firstResult = flow.retry(1).first()
        val secondResult = flow.first()

        assertEquals("ok-2", firstResult)
        assertEquals("ok-3", secondResult)
        assertEquals(3, attempts.get())
        assertFalse("Original template call must remain unexecuted", originalCall.isExecuted)
    }

    @Test
    fun responseCallAdapterClonesCallForRecollection() = runBlocking {
        val attempts = AtomicInteger(0)
        val originalCall = SingleUseFakeCall(attempts) { attempt ->
            Result.success(Response.success("resp-$attempt"))
        }

        val flow = ResponseCallAdapter<String>(String::class.java).adapt(originalCall)
        assertEquals("resp-1", flow.first().body())
        assertEquals("resp-2", flow.first().body())
        assertEquals(2, attempts.get())
        assertFalse("Original template call must remain unexecuted", originalCall.isExecuted)
    }

    @Test
    fun webResourceInterceptorNeverCachesAuthenticatedHosts() {
        val authHosts = listOf(
            "tieba.baidu.com",
            "wapp.baidu.com",
            "wappass.baidu.com",
            "passport.baidu.com",
            "sub.passport.baidu.com",
        )
        for (host in authHosts) {
            assertTrue("Expected $host to be classified as authenticated", WebResourceInterceptor.isAuthenticatedHost(host))
            assertFalse("Must never attach cookies in interceptor for $host", WebResourceInterceptor.shouldAttachCookies(host))
            assertFalse("Must never disk-cache JS on $host", WebResourceInterceptor.shouldInterceptForDiskCache(host, "application/javascript"))
            assertFalse("Must never disk-cache images on $host", WebResourceInterceptor.shouldInterceptForDiskCache(host, "image/png"))
        }
        assertTrue(WebResourceInterceptor.shouldInterceptForDiskCache("tb1.bdstatic.com", "image/webp"))
    }

    private sealed interface BurstIntent : UiIntent {
        data class Bump(val value: Int) : BurstIntent
    }

    private data class BurstPartialChange(val value: Int) : PartialChange<BurstState> {
        override fun reduce(oldState: BurstState): BurstState = oldState.copy(count = value)
    }

    private data class BurstState(val count: Int = 0) : UiState
    private data class BurstEvent(val value: Int) : UiEvent

    private class BurstViewModel : BaseViewModel<BurstIntent, BurstPartialChange, BurstState, BurstEvent>() {
        override fun createInitialState(): BurstState = BurstState()
        override fun createPartialChangeProducer(): PartialChangeProducer<BurstIntent, BurstPartialChange, BurstState> {
            return object : PartialChangeProducer<BurstIntent, BurstPartialChange, BurstState> {
                override fun toPartialChangeFlow(intentFlow: Flow<BurstIntent>): Flow<BurstPartialChange> {
                    return intentFlow.map { intent ->
                        when (intent) {
                            is BurstIntent.Bump -> BurstPartialChange(intent.value)
                        }
                    }
                }
            }
        }

        override fun dispatchEvent(partialChange: BurstPartialChange): UiEvent = BurstEvent(partialChange.value)
    }

    @Test
    fun baseViewModelEventBackpressureDoesNotStallUiState() = runBlocking {
        val vm = BurstViewModel()
        // Emit well over the 64-item SharedFlow buffer without any active uiEventFlow collector.
        for (i in 1..150) {
            vm.send(BurstIntent.Bump(i))
        }
        val finalState = withTimeout(5_000L) {
            vm.uiState.first { it.count == 150 }
        }
        assertEquals(150, finalState.count)
    }

    @Test
    fun r8KeepXmlProtectsDynamicThemeColorsEmoticonsAndAudioLottie() {
        val candidates = listOf(
            File("src/main/res/raw/keep.xml"),
            File("app/src/main/res/raw/keep.xml"),
        )
        val keepFile = candidates.firstOrNull { it.isFile }
        assertNotNull("app/src/main/res/raw/keep.xml must exist for R8 optimized resource shrinking", keepFile)
        val content = keepFile!!.readText()
        assertTrue(content.contains("@color/theme_color_*"))
        assertTrue(content.contains("@color/color_text_*"))
        assertTrue(content.contains("@drawable/image_emoticon*"))
        assertTrue(content.contains("@raw/lottie_audio_wave"))
    }
}
