package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.utils.ActivityStackStore
import com.huanchengfly.tieba.post.utils.AppCrashManager
import com.huanchengfly.tieba.post.utils.TiebaUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Calendar
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class ArchLifecycleFixesTest {

    @Test
    fun activityStackStoreReturnsSnapshotAndHandlesConcurrentRemoveAll() {
        val finished = CopyOnWriteArrayList<String>()
        val store = ActivityStackStore<String> { finished.add(it) }

        store.add("a1")
        store.add("a2")
        store.add("a1") // duplicate ignored
        val snapshot = store.snapshot()
        assertEquals(listOf("a1", "a2"), snapshot)

        store.remove("a1", finish = true)
        assertEquals(listOf("a1", "a2"), snapshot) // snapshot unaffected
        assertEquals(listOf("a2"), store.snapshot())
        assertEquals(listOf("a1"), finished)

        store.removeAll()
        assertTrue(store.snapshot().isEmpty())
        assertEquals(listOf("a1", "a2"), finished)

        // Ensure concurrent add/snapshot/remove/removeAll does not throw CME
        val concurrentStore = ActivityStackStore<String> { item ->
            if (item.endsWith("0")) {
                throw IllegalStateException("finish error must be swallowed")
            }
        }
        val executor = Executors.newFixedThreadPool(4)
        val latch = CountDownLatch(4)
        val error = AtomicReference<Throwable?>(null)
        try {
            repeat(4) { threadIdx ->
                executor.execute {
                    try {
                        repeat(50) { i ->
                            val item = "t${threadIdx}_$i"
                            concurrentStore.add(item)
                            concurrentStore.snapshot().size
                            if (i % 5 == 0) {
                                concurrentStore.removeAll()
                            } else {
                                concurrentStore.remove(item, finish = true)
                            }
                        }
                    } catch (t: Throwable) {
                        error.compareAndSet(null, t)
                    } finally {
                        latch.countDown()
                    }
                }
            }
            assertTrue(latch.await(10, TimeUnit.SECONDS))
            assertEquals(null, error.get())
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun currentSignDayKeyDistinguishesSameDayAcrossMonthsAndYears() {
        val jan15 = Calendar.getInstance().apply { set(2026, Calendar.JANUARY, 15, 9, 0, 0) }
        val feb15 = Calendar.getInstance().apply { set(2026, Calendar.FEBRUARY, 15, 9, 0, 0) }
        val jan15NextYear = Calendar.getInstance().apply { set(2027, Calendar.JANUARY, 15, 9, 0, 0) }

        val keyJan = TiebaUtil.currentSignDayKey(jan15)
        val keyFeb = TiebaUtil.currentSignDayKey(feb15)
        val keyNextYear = TiebaUtil.currentSignDayKey(jan15NextYear)

        assertNotEquals(keyJan, keyFeb)
        assertNotEquals(keyJan, keyNextYear)
        assertEquals(2026015, keyJan)
        assertEquals(2026046, keyFeb)
        assertEquals(2027015, keyNextYear)
    }

    @Test
    fun crashReportPathResetFlagAndLogRetentionWorkCleanly() {
        val tempDir = Files.createTempDirectory("crash_test").toFile()
        try {
            // File path read + fallback
            val reportFile = File(tempDir, "crash_1.txt").apply {
                writeText("SAMPLE CRASH REPORT CONTENT")
            }
            assertEquals(
                "SAMPLE CRASH REPORT CONTENT",
                AppCrashManager.readCrashReportFromPath(reportFile.absolutePath, "fallback")
            )
            assertEquals(
                "fallback text",
                AppCrashManager.readCrashReportFromPath(File(tempDir, "missing.txt").absolutePath, "fallback text")
            )
            assertEquals(
                "No crash report available",
                AppCrashManager.readCrashReportFromPath(null, null)
            )
            assertFalse(AppCrashManager.readCrashReportFromPath(tempDir.absolutePath, "").isBlank())

            // Reset flag file lifecycle
            assertFalse(AppCrashManager.consumeResetFlagInDir(tempDir))
            AppCrashManager.markResetRequestedInDir(tempDir)
            assertTrue(File(tempDir, AppCrashManager.RESET_FLAG_FILE_NAME).exists())
            assertTrue(AppCrashManager.consumeResetFlagInDir(tempDir))
            assertFalse(AppCrashManager.consumeResetFlagInDir(tempDir))

            // Retention trim keeps 5 newest historical logs and preserves latest_crash.txt
            val logDir = File(tempDir, "crash_logs").apply { mkdirs() }
            val latestFile = File(logDir, "latest_crash.txt").apply {
                writeText("latest")
                setLastModified(9_999_999L)
            }
            val historicalFiles = (1..7).map { idx ->
                File(logDir, "crash_$idx.txt").apply {
                    writeText("log $idx")
                    setLastModified(idx * 1000L)
                }
            }
            AppCrashManager.trimHistoricalCrashLogs(logDir, maxKeep = 5)
            assertTrue(latestFile.exists())
            assertFalse(historicalFiles[0].exists())
            assertFalse(historicalFiles[1].exists())
            (2..6).forEach { assertTrue(historicalFiles[it].exists()) }
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
