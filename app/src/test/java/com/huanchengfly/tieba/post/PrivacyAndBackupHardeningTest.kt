package com.huanchengfly.tieba.post

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.huanchengfly.tieba.post.components.ClipBoardLinkDetector
import com.huanchengfly.tieba.post.components.OAIDGetter
import com.huanchengfly.tieba.post.utils.AppPreferencesUtils
import com.huanchengfly.tieba.post.utils.DataStoreDelegates
import com.huanchengfly.tieba.post.utils.DataStorePreferenceOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class PrivacyAndBackupHardeningTest {

    private class FakeDataStore : DataStore<Preferences> {
        private var prefs: Preferences = emptyPreferences()
        private val flow = MutableStateFlow(prefs)
        override val data: Flow<Preferences> = flow

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            prefs = transform(prefs)
            flow.value = prefs
            return prefs
        }
    }

    private class PrivacyPreferenceHolder(
        override val preferencesDataStore: DataStore<Preferences> = FakeDataStore(),
        override val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
    ) : DataStorePreferenceOwner {
        var enableClipboardLinkDetect by DataStoreDelegates.boolean(
            defaultValue = AppPreferencesUtils.DEFAULT_ENABLE_CLIPBOARD_LINK_DETECT,
            key = AppPreferencesUtils.KEY_ENABLE_CLIPBOARD_LINK_DETECT,
        )
        var enableOaidCollection by DataStoreDelegates.boolean(
            defaultValue = AppPreferencesUtils.DEFAULT_ENABLE_OAID_COLLECTION,
            key = AppPreferencesUtils.KEY_ENABLE_OAID_COLLECTION,
        )
    }

    private fun resolveResFile(relativePath: String): File {
        val candidates = listOf(
            File("src/main/res/$relativePath"),
            File("app/src/main/res/$relativePath"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate res/$relativePath from cwd=${File(".").absolutePath}")
    }

    private fun parseXml(file: File): Element {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }
        return factory.newDocumentBuilder().parse(file).documentElement
    }

    private fun assertAllDomainsExcluded(section: Element, expectedSectionName: String) {
        assertEquals(0, section.getElementsByTagName("include").length)
        val excludes = section.getElementsByTagName("exclude")
        val excludedDomains = mutableSetOf<String>()
        for (i in 0 until excludes.length) {
            val node = excludes.item(i) as Element
            if (node.getAttribute("path") == ".") {
                excludedDomains.add(node.getAttribute("domain"))
            }
        }
        val requiredDomains = setOf("root", "file", "database", "sharedpref", "external")
        assertTrue(
            "$expectedSectionName must exclude all domains with path=\".\", found=$excludedDomains",
            excludedDomains.containsAll(requiredDomains),
        )
    }

    @Test
    fun privacyPreferenceKeysAndDefaultsMatchContract() {
        assertEquals("enable_clipboard_link_detect", AppPreferencesUtils.KEY_ENABLE_CLIPBOARD_LINK_DETECT)
        assertTrue(AppPreferencesUtils.DEFAULT_ENABLE_CLIPBOARD_LINK_DETECT)
        assertEquals("enable_oaid_collection", AppPreferencesUtils.KEY_ENABLE_OAID_COLLECTION)
        assertTrue(AppPreferencesUtils.DEFAULT_ENABLE_OAID_COLLECTION)

        val holder = PrivacyPreferenceHolder()
        assertTrue(holder.enableClipboardLinkDetect)
        assertTrue(holder.enableOaidCollection)

        holder.enableClipboardLinkDetect = false
        holder.enableOaidCollection = false
        assertFalse(holder.enableClipboardLinkDetect)
        assertFalse(holder.enableOaidCollection)
    }

    @Test
    fun backupDescriptorEnforcesStrictDenyByDefault() {
        val file = resolveResFile("xml/backup_descriptor.xml")
        val content = file.readText()
        assertFalse(content.contains("tools:ignore=\"FullBackupContent\""))

        val root = parseXml(file)
        assertEquals("full-backup-content", root.tagName)
        assertAllDomainsExcluded(root, "backup_descriptor.xml")
    }

    @Test
    fun dataExtractionRulesEnforceStrictDenyByDefaultForCloudAndDeviceTransfer() {
        val file = resolveResFile("xml/data_extraction_rules.xml")
        val content = file.readText()
        assertFalse(content.contains("tools:ignore=\"FullBackupContent\""))

        val root = parseXml(file)
        assertEquals("data-extraction-rules", root.tagName)

        val cloudBackupNodes = root.getElementsByTagName("cloud-backup")
        assertEquals(1, cloudBackupNodes.length)
        assertAllDomainsExcluded(cloudBackupNodes.item(0) as Element, "cloud-backup")

        val deviceTransferNodes = root.getElementsByTagName("device-transfer")
        assertEquals(1, deviceTransferNodes.length)
        assertAllDomainsExcluded(deviceTransferNodes.item(0) as Element, "device-transfer")
    }

    @Test
    fun clipBoardLinkDetectorDisabledNeverReadsClipboardAndClearsPreview() {
        var hashReadCount = 0
        var textReadCount = 0
        var linkDetectedCount = 0

        ClipBoardLinkDetector.checkClipBoard(
            isEnabled = false,
            isSupportedActivity = true,
            readClipBoardHash = {
                hashReadCount++
                "12345"
            },
            readClipBoardText = {
                textReadCount++
                "https://tieba.baidu.com/p/123456"
            },
            onLinkDetected = {
                linkDetectedCount++
                fail("onLinkDetected must not be called when clipboard detection is disabled")
            },
        )

        assertEquals(0, hashReadCount)
        assertEquals(0, textReadCount)
        assertEquals(0, linkDetectedCount)
        assertNull(ClipBoardLinkDetector.previewInfoStateFlow.value)

        // Enabled path with plain text verifies hash & clipboard read still happen when opted in.
        ClipBoardLinkDetector.checkClipBoard(
            isEnabled = true,
            isSupportedActivity = true,
            readClipBoardHash = {
                hashReadCount++
                "unique-hash-for-privacy-test"
            },
            readClipBoardText = {
                textReadCount++
                "no links here"
            },
            onLinkDetected = {
                linkDetectedCount++
                fail("No URL should be detected in plain text")
            },
        )

        assertEquals(1, hashReadCount)
        assertEquals(1, textReadCount)
        assertEquals(0, linkDetectedCount)
        assertNull(ClipBoardLinkDetector.previewInfoStateFlow.value)
    }

    @Test
    fun oaidGetterDisabledSkipsCollectionAndClearsState() {
        val prevInited = App.Config.inited
        val prevSupported = App.Config.isOAIDSupported
        val prevOaid = App.Config.oaid
        val prevEncoded = App.Config.encodedOAID
        val prevStatus = App.Config.statusCode
        val prevLimited = App.Config.isTrackLimited
        try {
            App.Config.inited = false
            App.Config.isOAIDSupported = true
            App.Config.oaid = "existing-oaid"
            App.Config.encodedOAID = "existing-encoded"
            App.Config.statusCode = 0
            App.Config.isTrackLimited = false

            var supportedCalled = false
            var fetchCalled = false
            OAIDGetter.fetchOaidIfEnabled(
                isEnabled = false,
                isSupported = {
                    supportedCalled = true
                    true
                },
                fetch = {
                    fetchCalled = true
                },
            )

            assertFalse(supportedCalled)
            assertFalse(fetchCalled)
            assertTrue(App.Config.inited)
            assertFalse(App.Config.isOAIDSupported)
            assertEquals("", App.Config.oaid)
            assertEquals("", App.Config.encodedOAID)
            assertEquals(-200, App.Config.statusCode)
            assertTrue(App.Config.isTrackLimited)

            OAIDGetter.handleOaidComplete(isEnabled = false, result = "leaked-oaid")
            assertEquals("", App.Config.oaid)
            assertEquals("", App.Config.encodedOAID)
            assertTrue(App.Config.isTrackLimited)

            OAIDGetter.handleOaidComplete(isEnabled = true, result = "allowed-oaid")
            assertEquals("allowed-oaid", App.Config.oaid)
            assertTrue(App.Config.encodedOAID.isNotEmpty())
            assertEquals(0, App.Config.statusCode)
            assertFalse(App.Config.isTrackLimited)
        } finally {
            App.Config.inited = prevInited
            App.Config.isOAIDSupported = prevSupported
            App.Config.oaid = prevOaid
            App.Config.encodedOAID = prevEncoded
            App.Config.statusCode = prevStatus
            App.Config.isTrackLimited = prevLimited
        }
    }

    @Test
    fun obsoleteSdkResourceFoldersAreRemovedAndMerged() {
        val resDir = resolveResFile("values/strings.xml").parentFile!!.parentFile!!
        assertFalse("drawable-v23 should be merged into drawable", File(resDir, "drawable-v23").exists())
        assertFalse("mipmap-anydpi-v26 should be merged into mipmap-anydpi", File(resDir, "mipmap-anydpi-v26").exists())

        val splashXml = File(resDir, "drawable/splash.xml").readText()
        assertTrue(splashXml.contains("@drawable/ic_splash"))
        assertTrue(splashXml.contains("@drawable/ic_splash_text"))

        val anyDpiDir = File(resDir, "mipmap-anydpi")
        assertTrue(anyDpiDir.isDirectory)
        assertEquals(12, anyDpiDir.listFiles()?.count { it.extension == "xml" })
        val roundIconXml = File(anyDpiDir, "ic_launcher_new_round.xml").readText()
        assertTrue(roundIconXml.contains("<monochrome"))
    }
}
