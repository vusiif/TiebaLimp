package com.huanchengfly.tieba.post

import androidx.lifecycle.viewModelScope
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class BaseViewModelEventTest {

    private sealed interface TestIntent : UiIntent {
        data class Init(val tag: String) : TestIntent
        data class Load(val index: Int) : TestIntent
        data class EmitToast(val message: String) : TestIntent
        data class EmitNavigate(val destination: String) : TestIntent
    }

    private data class TestState(
        val processed: List<String> = emptyList(),
    ) : UiState

    private sealed interface TestPartialChange : PartialChange<TestState> {
        data class Recorded(val label: String) : TestPartialChange {
            override fun reduce(oldState: TestState): TestState =
                oldState.copy(processed = oldState.processed + label)
        }

        data class ToastTriggered(val message: String) : TestPartialChange {
            override fun reduce(oldState: TestState): TestState =
                oldState.copy(processed = oldState.processed + "toast:$message")
        }

        data class NavigateTriggered(val destination: String) : TestPartialChange {
            override fun reduce(oldState: TestState): TestState =
                oldState.copy(processed = oldState.processed + "nav:$destination")
        }
    }

    private sealed interface TestEvent : UiEvent {
        data class Toast(val message: String) : TestEvent
        data class Navigate(val destination: String) : TestEvent
    }

    private class OrderedViewModel :
        BaseViewModel<TestIntent, TestPartialChange, TestState, TestEvent>() {
        override fun createInitialState(): TestState = TestState()

        override fun createPartialChangeProducer(): PartialChangeProducer<TestIntent, TestPartialChange, TestState> =
            object : PartialChangeProducer<TestIntent, TestPartialChange, TestState> {
                override fun toPartialChangeFlow(intentFlow: Flow<TestIntent>): Flow<TestPartialChange> =
                    intentFlow.map { intent ->
                        when (intent) {
                            is TestIntent.Init -> TestPartialChange.Recorded("init:${intent.tag}")
                            is TestIntent.Load -> TestPartialChange.Recorded("load:${intent.index}")
                            is TestIntent.EmitToast -> TestPartialChange.ToastTriggered(intent.message)
                            is TestIntent.EmitNavigate -> TestPartialChange.NavigateTriggered(intent.destination)
                        }
                    }
            }

        override fun dispatchEvent(partialChange: TestPartialChange): UiEvent? =
            when (partialChange) {
                is TestPartialChange.ToastTriggered -> TestEvent.Toast(partialChange.message)
                is TestPartialChange.NavigateTriggered -> TestEvent.Navigate(partialChange.destination)
                is TestPartialChange.Recorded -> null
            }

        fun clearForTest() {
            viewModelScope.cancel()
        }
    }

    private class MergedBranchesViewModel :
        BaseViewModel<TestIntent, TestPartialChange, TestState, TestEvent>() {
        override fun createInitialState(): TestState = TestState()

        override fun createPartialChangeProducer(): PartialChangeProducer<TestIntent, TestPartialChange, TestState> =
            object : PartialChangeProducer<TestIntent, TestPartialChange, TestState> {
                override fun toPartialChangeFlow(intentFlow: Flow<TestIntent>): Flow<TestPartialChange> =
                    merge(
                        intentFlow.filterIsInstance<TestIntent.Init>()
                            .map { TestPartialChange.Recorded("init:${it.tag}") },
                        intentFlow.filterIsInstance<TestIntent.Load>()
                            .map { TestPartialChange.Recorded("load:${it.index}") },
                    )
            }

        fun clearForTest() {
            viewModelScope.cancel()
        }
    }

    private class FailingStartupViewModel(
        private val failureLatch: CountDownLatch,
    ) : BaseViewModel<TestIntent, TestPartialChange, TestState, TestEvent>() {
        override fun createInitialState(): TestState = TestState()

        override fun createPartialChangeProducer(): PartialChangeProducer<TestIntent, TestPartialChange, TestState> =
            object : PartialChangeProducer<TestIntent, TestPartialChange, TestState> {
                override fun toPartialChangeFlow(intentFlow: Flow<TestIntent>): Flow<TestPartialChange> = flow {
                    failureLatch.countDown()
                    throw IllegalStateException("unrecoverable startup failure")
                }
            }

        fun clearForTest() {
            viewModelScope.cancel()
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun strictFifoIntentOrderingOnEagerStartup() = runBlocking {
        val vm = OrderedViewModel()
        try {
            vm.send(TestIntent.Init("boot"))
            for (i in 1..25) {
                vm.send(TestIntent.Load(i))
            }
            vm.send(TestIntent.Init("tail"))

            val expected = listOf("init:boot") + (1..25).map { "load:$it" } + listOf("init:tail")
            val finalState = withTimeout(5_000L) {
                vm.uiState.first { it.processed.size == expected.size }
            }
            assertEquals(expected, finalState.processed)
        } finally {
            vm.clearForTest()
        }
    }

    @Test
    fun mergedBranchesReceiveAllEagerStartupIntentsWithoutDrops() = runBlocking {
        val vm = MergedBranchesViewModel()
        try {
            vm.send(TestIntent.Init("first"))
            for (i in 1..10) {
                vm.send(TestIntent.Load(i))
            }
            vm.send(TestIntent.Init("second"))

            val finalState = withTimeout(5_000L) {
                vm.uiState.first { it.processed.size == 12 }
            }
            val initItems = finalState.processed.filter { it.startsWith("init:") }
            val loadItems = finalState.processed.filter { it.startsWith("load:") }

            assertEquals(listOf("init:first", "init:second"), initItems)
            assertEquals((1..10).map { "load:$it" }, loadItems)
        } finally {
            vm.clearForTest()
        }
    }

    @Test
    fun broadcastDeliveryToMultipleConcurrentUiEventCollectors() = runBlocking {
        val vm = OrderedViewModel()
        val collector1 = Channel<TestEvent.Toast>(Channel.UNLIMITED)
        val collector2 = Channel<TestEvent.Toast>(Channel.UNLIMITED)
        val navCollector = Channel<TestEvent.Navigate>(Channel.UNLIMITED)

        val job1 = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.uiEventFlow
                .filterIsInstance<TestEvent.Toast>()
                .collect { collector1.send(it) }
        }
        val job2 = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.uiEventFlow
                .filterIsInstance<TestEvent.Toast>()
                .collect { collector2.send(it) }
        }
        val navJob = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.uiEventFlow
                .filterIsInstance<TestEvent.Navigate>()
                .collect { navCollector.send(it) }
        }

        try {
            val expectedToasts = (1..5).map { TestEvent.Toast("msg-$it") }
            expectedToasts.forEach { vm.send(TestIntent.EmitToast(it.message)) }
            vm.send(TestIntent.EmitNavigate("profile"))

            val received1 = withTimeout(5_000L) {
                List(expectedToasts.size) { collector1.receive() }
            }
            val received2 = withTimeout(5_000L) {
                List(expectedToasts.size) { collector2.receive() }
            }
            val receivedNav = withTimeout(5_000L) {
                navCollector.receive()
            }

            assertEquals(expectedToasts, received1)
            assertEquals(expectedToasts, received2)
            assertEquals(TestEvent.Navigate("profile"), receivedNav)
        } finally {
            job1.cancel()
            job2.cancel()
            navJob.cancel()
            vm.clearForTest()
        }
    }

    @Test
    fun referenceIdentityForDistinctViewModelInstances() {
        val vm1 = OrderedViewModel()
        val vm2 = OrderedViewModel()
        try {
            assertEquals(vm1, vm1)
            assertNotEquals(vm1, vm2)

            vm1.initialized = true
            vm2.initialized = true
            assertNotEquals(vm1, vm2)
            assertEquals(2, setOf(vm1, vm2).size)
        } finally {
            vm1.clearForTest()
            vm2.clearForTest()
        }
    }

    @Test
    fun sendDoesNotHangAfterUpstreamTermination() {
        val latch = CountDownLatch(6)
        val vm = FailingStartupViewModel(latch)
        try {
            // Start lazy uiState collection after subclass constructor initializes failureLatch
            vm.uiState
            assertTrue(latch.await(5, TimeUnit.SECONDS))
            // Synchronous trySend must return immediately even after upstream stops collecting
            vm.send(TestIntent.Init("after-termination"))
        } finally {
            vm.clearForTest()
        }
    }
}
