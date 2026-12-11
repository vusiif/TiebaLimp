package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.interfaces.IExploreApi
import com.huanchengfly.tieba.post.api.interfaces.IForumApi
import com.huanchengfly.tieba.post.api.interfaces.ISearchAndMessageApi
import com.huanchengfly.tieba.post.api.interfaces.IThreadApi
import com.huanchengfly.tieba.post.api.interfaces.ITiebaApi
import com.huanchengfly.tieba.post.api.interfaces.IUserApi
import com.huanchengfly.tieba.post.api.interfaces.impls.MixedTiebaApiImpl
import com.huanchengfly.tieba.post.utils.AppCoroutines
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class ApiAndCoroutineArchitectureTest {

    @Test
    fun mixedTiebaApiImplImplementsAllDomainInterfaces() {
        val api: Any = MixedTiebaApiImpl
        assertTrue(api is ITiebaApi)
        assertTrue(api is IForumApi)
        assertTrue(api is IThreadApi)
        assertTrue(api is IUserApi)
        assertTrue(api is IExploreApi)
        assertTrue(api is ISearchAndMessageApi)
    }

    @Test
    fun domainApiMethodsAreDelegatedToDomainImplementations() {
        val delegatedTypes = listOf(
            IForumApi::class.java to "MixedForumApiImpl",
            IThreadApi::class.java to "MixedThreadApiImpl",
            IUserApi::class.java to "MixedUserApiImpl",
            IExploreApi::class.java to "MixedExploreApiImpl",
            ISearchAndMessageApi::class.java to "MixedSearchAndMessageApiImpl",
        )
        val facadeFields = MixedTiebaApiImpl.javaClass.declaredFields.map { it.type.simpleName }
        delegatedTypes.forEach { (iface, implName) ->
            assertTrue("$iface is not implemented by the facade", iface.isInstance(MixedTiebaApiImpl))
            assertTrue(
                "Facade should hold a delegate field of $implName or its interface",
                facadeFields.any { it == iface.simpleName || it == implName }
            )
        }
    }

    @Test
    fun supervisedScopeIsolatesChildFailures() = runBlocking {
        val handled = CopyOnWriteArrayList<Throwable>()
        val completed = AtomicInteger(0)
        val scope = AppCoroutines.createSupervisedScope(
            Dispatchers.Default,
            CoroutineExceptionHandler { _, throwable -> handled.add(throwable) }
        )

        val failing = scope.launch { throw IllegalStateException("boom") }
        val siblings = List(3) {
            scope.launch {
                kotlinx.coroutines.delay(50)
                completed.incrementAndGet()
            }
        }
        joinAll(failing, *siblings.toTypedArray())

        assertEquals(3, completed.get())
        assertEquals(1, handled.size)
        assertTrue(handled.first() is IllegalStateException)
        assertTrue(failing.isCancelled)
        assertTrue(siblings.none { it.isCancelled })
        // The parent job must stay active so later work can still be launched.
        val later = AtomicInteger(0)
        scope.launch { later.incrementAndGet() }.join()
        assertEquals(1, later.get())
        assertFalse(scope.coroutineContext[kotlinx.coroutines.Job]!!.isCancelled)
        scope.cancel()
    }

    @Test
    fun defaultExceptionHandlerDoesNotCrashOnJvm() = runBlocking {
        val scope = AppCoroutines.createSupervisedScope(Dispatchers.Default)
        val failing = scope.launch { throw IllegalArgumentException("handled by default handler") }
        failing.join()
        assertTrue(failing.isCancelled)
        scope.cancel()
    }
}
