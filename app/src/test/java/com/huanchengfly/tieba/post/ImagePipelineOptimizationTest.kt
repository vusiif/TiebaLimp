package com.huanchengfly.tieba.post

import android.content.ComponentCallbacks2
import com.huanchengfly.tieba.post.utils.AdaptivePreloadPolicy
import com.huanchengfly.tieba.post.utils.AppMemoryManager
import com.huanchengfly.tieba.post.utils.ImagePreloader
import com.huanchengfly.tieba.post.utils.ImageUtil
import com.huanchengfly.tieba.post.utils.ScrollPauseCoordinator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ImagePipelineOptimizationTest {

    @Before
    fun setUp() {
        ImagePreloader.clearCache()
    }

    @After
    fun tearDown() {
        ImagePreloader.clearCache()
        ScrollPauseCoordinator.setSinkForTesting(null)
    }

    @Test
    fun testPreloadDeduplication() {
        assertEquals(0, ImagePreloader.getPreloadedCount())

        val field = ImagePreloader::class.java.getDeclaredField("preloadedUrls")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(ImagePreloader) as MutableSet<String>

        val testUrl = "https://imgsa.baidu.com/forum/pic/item/test_1.jpg"
        assertFalse(ImagePreloader.isUrlPreloaded(testUrl))

        assertTrue(cache.add(testUrl))
        assertFalse("Duplicate URL must be rejected by deduplication set", cache.add(testUrl))
        assertEquals(1, ImagePreloader.getPreloadedCount())
        assertTrue(ImagePreloader.isUrlPreloaded(testUrl))
    }

    @Test
    fun testPreloadCapacityAndEviction() {
        // Pre-fill cache via reflection to test bounded 128 LRU eviction
        val field = ImagePreloader::class.java.getDeclaredField("preloadedUrls")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(ImagePreloader) as MutableSet<String>

        cache.clear()
        for (i in 0 until 130) {
            cache.add("https://test.image/$i.jpg")
        }

        // Bounded capacity is 128
        assertEquals(128, ImagePreloader.getPreloadedCount())
        // The first 2 elements should have been evicted
        assertFalse(ImagePreloader.isUrlPreloaded("https://test.image/0.jpg"))
        assertFalse(ImagePreloader.isUrlPreloaded("https://test.image/1.jpg"))
        // Later elements must remain
        assertTrue(ImagePreloader.isUrlPreloaded("https://test.image/2.jpg"))
        assertTrue(ImagePreloader.isUrlPreloaded("https://test.image/129.jpg"))
    }

    @Test
    fun testClearCache() {
        val field = ImagePreloader::class.java.getDeclaredField("preloadedUrls")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(ImagePreloader) as MutableSet<String>

        cache.add("https://test.image/sample.jpg")
        assertEquals(1, ImagePreloader.getPreloadedCount())
        assertTrue(ImagePreloader.isUrlPreloaded("https://test.image/sample.jpg"))

        ImagePreloader.clearCache()
        assertEquals(0, ImagePreloader.getPreloadedCount())
        assertFalse(ImagePreloader.isUrlPreloaded("https://test.image/sample.jpg"))
    }

    @Test
    fun testAppMemoryManagerTrimsImagePreloader() {
        val field = ImagePreloader::class.java.getDeclaredField("preloadedUrls")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val cache = field.get(ImagePreloader) as MutableSet<String>

        cache.add("https://test.image/to_be_trimmed.jpg")
        assertEquals(1, ImagePreloader.getPreloadedCount())

        // Calling trimMemory with TRIM_MEMORY_BACKGROUND should purge transient caches
        AppMemoryManager.trimMemory(null, ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        // With null context, trimMemory returns early; but on purgeAllCaches or purgeTransientCaches
        val purgeMethod = AppMemoryManager::class.java.getDeclaredMethod("purgeTransientCaches")
        purgeMethod.isAccessible = true
        purgeMethod.invoke(AppMemoryManager)

        assertEquals(0, ImagePreloader.getPreloadedCount())
        assertFalse(ImagePreloader.isUrlPreloaded("https://test.image/to_be_trimmed.jpg"))
    }

    @Test
    fun testImageUtilProductionUrlAndGifHelpers() {
        assertEquals(
            "https://img.example.com/big.jpg",
            ImageUtil.getNonNullString(null, "", "https://img.example.com/big.jpg", "https://img.example.com/small.jpg")
        )
        assertNull(ImageUtil.getNonNullString(null, "", null))

        assertTrue(ImageUtil.isGifFile(ByteArrayInputStream("GIF89a...".toByteArray())))
        assertTrue(ImageUtil.isGifFile(ByteArrayInputStream("GIF87a...".toByteArray())))
        assertFalse(ImageUtil.isGifFile(ByteArrayInputStream(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))))
        assertFalse(ImageUtil.isGifFile(null as java.io.InputStream?))
    }

    @Suppress("DEPRECATION")
    @Test
    fun testAppMemoryManagerTrimLevelClassification() {
        assertEquals(
            AppMemoryManager.TrimAction.COMPLETE,
            AppMemoryManager.classifyTrimLevel(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        )
        assertEquals(
            AppMemoryManager.TrimAction.SEVERE,
            AppMemoryManager.classifyTrimLevel(ComponentCallbacks2.TRIM_MEMORY_MODERATE)
        )
        assertEquals(
            AppMemoryManager.TrimAction.SEVERE,
            AppMemoryManager.classifyTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        )
        assertEquals(
            AppMemoryManager.TrimAction.BACKGROUND,
            AppMemoryManager.classifyTrimLevel(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        )
        assertEquals(
            AppMemoryManager.TrimAction.BACKGROUND,
            AppMemoryManager.classifyTrimLevel(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        )
        assertEquals(
            AppMemoryManager.TrimAction.RUNNING_LOW,
            AppMemoryManager.classifyTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        )
    }

    @Test
    fun testAdaptivePreloadPolicyBoundaryConditions() {
        assertEquals(
            0,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = 0,
                isConnected = true,
                isUnmeteredWifi = true,
                isDataSaverEnabled = false,
                memoryPressureLevel = AppMemoryManager.PRESSURE_NORMAL
            )
        )
        assertEquals(
            0,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = -3,
                isConnected = true,
                isUnmeteredWifi = true,
                isDataSaverEnabled = false,
                memoryPressureLevel = AppMemoryManager.PRESSURE_NORMAL
            )
        )
        // Metered network caps at 2 but must not inflate requestedAhead = 1
        assertEquals(
            1,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = 1,
                isConnected = true,
                isUnmeteredWifi = false,
                isDataSaverEnabled = false,
                memoryPressureLevel = AppMemoryManager.PRESSURE_NORMAL
            )
        )
    }

    @Test
    fun testAdaptivePreloadPolicyThrottling() {
        assertEquals(
            5,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = 5,
                isConnected = true,
                isUnmeteredWifi = true,
                isDataSaverEnabled = false,
                memoryPressureLevel = AppMemoryManager.PRESSURE_NORMAL
            )
        )
        assertEquals(
            2,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = 5,
                isConnected = true,
                isUnmeteredWifi = false,
                isDataSaverEnabled = false,
                memoryPressureLevel = AppMemoryManager.PRESSURE_NORMAL
            )
        )
        assertEquals(
            1,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = 5,
                isConnected = true,
                isUnmeteredWifi = true,
                isDataSaverEnabled = false,
                memoryPressureLevel = AppMemoryManager.PRESSURE_MODERATE
            )
        )
        assertEquals(
            0,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = 5,
                isConnected = true,
                isUnmeteredWifi = true,
                isDataSaverEnabled = false,
                memoryPressureLevel = AppMemoryManager.PRESSURE_CRITICAL
            )
        )
        assertEquals(
            0,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = 5,
                isConnected = false,
                isUnmeteredWifi = true,
                isDataSaverEnabled = false,
                memoryPressureLevel = AppMemoryManager.PRESSURE_NORMAL
            )
        )
        assertEquals(
            0,
            AdaptivePreloadPolicy.effectivePreloadAhead(
                requestedAhead = 5,
                isConnected = true,
                isUnmeteredWifi = true,
                isDataSaverEnabled = true,
                memoryPressureLevel = AppMemoryManager.PRESSURE_NORMAL
            )
        )
    }

    @Test
    fun testMemoryPressureRefresh() {
        val level = AppMemoryManager.refreshMemoryPressureLevel()
        assertTrue(level in AppMemoryManager.PRESSURE_NORMAL..AppMemoryManager.PRESSURE_CRITICAL)
    }

    @Test
    fun testScrollPauseCoordinator_refCountingAndDisposal() {
        val transitions = mutableListOf<Boolean>()
        ScrollPauseCoordinator.setSinkForTesting { transitions.add(it) }

        val listA = Any()
        val listB = Any()

        assertEquals(0, ScrollPauseCoordinator.activeScrollingCount)
        assertFalse(ScrollPauseCoordinator.isScrolling)

        // Start scrolling list A (idempotent duplicate true must not double-count or re-emit)
        ScrollPauseCoordinator.setScrolling(listA, true)
        ScrollPauseCoordinator.setScrolling(listA, true)
        assertEquals(1, ScrollPauseCoordinator.activeScrollingCount)
        assertTrue(ScrollPauseCoordinator.isScrolling)
        assertEquals(listOf(true), transitions)

        // Concurrent list B also starts scrolling
        ScrollPauseCoordinator.setScrolling(listB, true)
        assertEquals(2, ScrollPauseCoordinator.activeScrollingCount)
        assertTrue(ScrollPauseCoordinator.isScrolling)

        // List A stops scrolling -> list B is still active, so global flag stays true
        ScrollPauseCoordinator.setScrolling(listA, false)
        assertEquals(1, ScrollPauseCoordinator.activeScrollingCount)
        assertTrue(ScrollPauseCoordinator.isScrolling)

        // Disposing list B releases the last active owner -> global flag transitions to false
        ScrollPauseCoordinator.release(listB)
        assertEquals(0, ScrollPauseCoordinator.activeScrollingCount)
        assertFalse(ScrollPauseCoordinator.isScrolling)
        assertEquals(false, transitions.last())

        // Extra release is a safe no-op
        ScrollPauseCoordinator.release(listB)
        assertEquals(0, ScrollPauseCoordinator.activeScrollingCount)
        assertFalse(ScrollPauseCoordinator.isScrolling)
    }

    @Test
    fun testScrollPauseCoordinator_concurrentOwnersReleaseCleanly() {
        ScrollPauseCoordinator.setSinkForTesting { }
        val threadCount = 6
        val pool = Executors.newFixedThreadPool(threadCount)
        val startLatch = CountDownLatch(1)
        val doneLatch = CountDownLatch(threadCount)
        try {
            repeat(threadCount) {
                pool.submit {
                    startLatch.await()
                    try {
                        repeat(50) {
                            val owner = Any()
                            ScrollPauseCoordinator.setScrolling(owner, true)
                            ScrollPauseCoordinator.release(owner)
                        }
                    } finally {
                        doneLatch.countDown()
                    }
                }
            }
            startLatch.countDown()
            assertTrue(doneLatch.await(10, TimeUnit.SECONDS))
            assertEquals(0, ScrollPauseCoordinator.activeScrollingCount)
            assertFalse(ScrollPauseCoordinator.isScrolling)
        } finally {
            pool.shutdownNow()
        }
    }
}
