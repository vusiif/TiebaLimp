package com.huanchengfly.tieba.post.utils

import android.util.Log
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Qualifier for the process-wide, supervised [CoroutineScope] provided by [AppCoroutinesModule].
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/**
 * Process-wide structured coroutine scopes.
 *
 * Every scope uses a [SupervisorJob], so a failing child never cancels its siblings,
 * and a [CoroutineExceptionHandler], so uncaught failures are logged instead of crashing the app.
 */
object AppCoroutines {
    private const val TAG = "AppCoroutines"

    /**
     * Logs uncaught coroutine exceptions. Guarded with [runCatching] because
     * [android.util.Log] throws in plain JVM unit tests.
     */
    val exceptionHandler: CoroutineExceptionHandler =
        CoroutineExceptionHandler { _, throwable ->
            runCatching { Log.e(TAG, "Uncaught coroutine exception", throwable) }
        }

    /**
     * Creates a supervised scope on top of [context] (typically a dispatcher).
     *
     * @param context base context, usually a dispatcher
     * @param handler handler for uncaught child exceptions
     */
    fun createSupervisedScope(
        context: CoroutineContext = EmptyCoroutineContext,
        handler: CoroutineExceptionHandler = exceptionHandler,
    ): CoroutineScope = CoroutineScope(SupervisorJob() + context + handler)

    /** Application-wide scope for background work. */
    val ioScope: CoroutineScope by lazy { createSupervisedScope(Dispatchers.IO) }

    /** Application-wide scope for work that must run on the main thread. */
    val mainScope: CoroutineScope by lazy { createSupervisedScope(Dispatchers.Main.immediate) }
}

@Module
@InstallIn(SingletonComponent::class)
object AppCoroutinesModule {

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = AppCoroutines.ioScope
}
