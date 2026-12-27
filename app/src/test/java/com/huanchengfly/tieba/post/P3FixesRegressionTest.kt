package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.utils.AppCrashManager
import com.huanchengfly.tieba.post.utils.FileUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class P3FixesRegressionTest {

    @Test
    fun appCrashManagerRedactsSensitiveTokensAndEnforcesAllowedDir() {
        val raw = "GET https://c.tieba.baidu.com/c/f/frs/page?BDUSS=secret_bduss_123&stoken=secret_stoken_456&tbs=secret_tbs_789\n" +
            "Cookie: BDUSS=cookie_bduss; BAIDUID=id_secret; BAIDUZID=zid_secret\n" +
            "Authorization: Bearer top_secret_jwt"

        val scrubbed = AppCrashManager.redactSensitiveData(raw)
        assertFalse(scrubbed.contains("secret_bduss_123"))
        assertFalse(scrubbed.contains("secret_stoken_456"))
        assertFalse(scrubbed.contains("secret_tbs_789"))
        assertFalse(scrubbed.contains("cookie_bduss"))
        assertFalse(scrubbed.contains("id_secret"))
        assertFalse(scrubbed.contains("zid_secret"))
        assertFalse(scrubbed.contains("top_secret_jwt"))
        assertTrue(scrubbed.contains("<redacted>"))

        // Canonical directory containment check
        val rootDir: File = Files.createTempDirectory("crash_root_test").toFile()
        val allowedDir = File(rootDir, "crash_logs").apply { mkdirs() }
        val insideFile = File(allowedDir, "crash_1.txt").apply {
            writeText("Crash BDUSS=leak_me")
        }
        val outsideFile = File(rootDir, "secret.txt").apply {
            writeText("OUTSIDE_SECRET")
        }
        try {
            val readInside = AppCrashManager.readCrashReportFromPath(
                filePath = insideFile.absolutePath,
                fallback = "fallback",
                allowedDir = allowedDir,
            )
            assertTrue(readInside.contains("<redacted>"))
            assertFalse(readInside.contains("leak_me"))

            val readOutside = AppCrashManager.readCrashReportFromPath(
                filePath = outsideFile.absolutePath,
                fallback = "safe_fallback",
                allowedDir = allowedDir,
            )
            assertEquals("safe_fallback", readOutside)

            val readTraversal = AppCrashManager.readCrashReportFromPath(
                filePath = File(allowedDir, "../secret.txt").path,
                fallback = "safe_fallback",
                allowedDir = allowedDir,
            )
            assertEquals("safe_fallback", readTraversal)
        } finally {
            rootDir.deleteRecursively()
        }
    }

    @Test
    fun fileUtilSanitizeDownloadFileNamePreventsPathTraversal() {
        assertEquals("voice_123.mp3", FileUtil.sanitizeDownloadFileName("voice_123.mp3"))
        val traversed = FileUtil.sanitizeDownloadFileName("../../etc/passwd.mp3")
        assertFalse(traversed.contains(".."))
        assertFalse(traversed.contains("/"))
        assertFalse(traversed.contains("\\"))
        assertEquals("passwd.mp3", traversed)

        val winTraversed = FileUtil.sanitizeDownloadFileName("..\\..\\evil\\file name?.mp3")
        assertFalse(winTraversed.contains("\\"))
        assertFalse(winTraversed.contains(".."))
        assertEquals("file_name_.mp3", winTraversed)

        val fallback = FileUtil.sanitizeDownloadFileName("...")
        assertTrue(fallback.startsWith("download_"))
    }
}
