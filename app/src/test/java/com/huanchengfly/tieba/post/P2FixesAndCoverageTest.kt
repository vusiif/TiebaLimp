package com.huanchengfly.tieba.post

import androidx.compose.ui.graphics.Color
import com.huanchengfly.tieba.post.api.Header
import com.huanchengfly.tieba.post.api.adapters.PortraitSerializer
import com.huanchengfly.tieba.post.api.adapters.StringToBooleanSerializer
import com.huanchengfly.tieba.post.api.models.ForumPageBean
import com.huanchengfly.tieba.post.api.models.SearchForumBean
import com.huanchengfly.tieba.post.api.models.SearchUserBean
import com.huanchengfly.tieba.post.api.models.ThreadContentBean
import com.huanchengfly.tieba.post.api.models.protos.Error
import com.huanchengfly.tieba.post.api.models.protos.ProtoCommonResponse
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ForceLoginInterceptor
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ProtoFailureResponseInterceptor
import com.huanchengfly.tieba.post.components.ThreadInfoSerializer
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.ui.common.theme.compose.BadgeHotBackground
import com.huanchengfly.tieba.post.ui.common.theme.compose.BadgeNewBackground
import com.huanchengfly.tieba.post.ui.common.theme.compose.BadgeRank3Background
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedColors
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankGoldDark
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankGoldLight
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankOrangeDark
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankOrangeLight
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankRedDark
import com.huanchengfly.tieba.post.ui.common.theme.compose.RankRedLight
import com.huanchengfly.tieba.post.ui.common.theme.compose.TonalPalette
import com.huanchengfly.tieba.post.ui.common.theme.compose.White
import com.huanchengfly.tieba.post.ui.common.theme.compose.clearThemeColorsCache
import com.huanchengfly.tieba.post.ui.common.theme.compose.getBlackDarkDynamicColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.getColorScheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.getDarkDynamicColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.getLightDynamicColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.materialColorsCacheSize
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewItem
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewPartialChange
import com.huanchengfly.tieba.post.ui.page.photoview.PhotoViewUiState
import com.huanchengfly.tieba.post.ui.page.photoview.buildUniquePhotoPagerKeys
import com.huanchengfly.tieba.post.utils.AccountSecurityUtil
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.AppJson
import com.huanchengfly.tieba.post.utils.BlockManager.FilterResult
import com.huanchengfly.tieba.post.utils.BlockRuleMatcher
import com.huanchengfly.tieba.post.utils.InMemoryPendingPickStateStore
import com.huanchengfly.tieba.post.utils.PickMediasContract
import com.huanchengfly.tieba.post.utils.SwrCacheManager
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Base64
import javax.crypto.KeyGenerator
import kotlin.math.pow

class P2FixesAndCoverageTest {

    @After
    fun tearDown() {
        AccountSecurityUtil.setTestSecretKeyForTesting(null)
        AccountUtil.updateCurrentAccount(null)
        SwrCacheManager.clearAll()
        SwrCacheManager.setCustomBaseDirForTesting(null)
        ThreadInfoSerializer.clearCache()
        clearThemeColorsCache()
        BlockRuleMatcher.clearCache()
    }

    // --- High-09: Sketch & SWR cache bounds ---

    @Test
    fun appSketchFactoryCalculatesBoundedMemoryCacheBytes() {
        assertEquals(
            AppSketchFactory.LOW_RAM_MEMORY_CACHE_BYTES,
            AppSketchFactory.calculateMemoryCacheBytes(maxHeapBytes = 512L * 1024 * 1024, isLowRam = true)
        )
        assertEquals(
            AppSketchFactory.MAX_MEMORY_CACHE_BYTES,
            AppSketchFactory.calculateMemoryCacheBytes(maxHeapBytes = 1024L * 1024 * 1024, isLowRam = false)
        )
        val midHeap = 200L * 1024 * 1024
        assertEquals(
            (midHeap * 15L) / 100L,
            AppSketchFactory.calculateMemoryCacheBytes(maxHeapBytes = midHeap, isLowRam = false)
        )
    }

    @Test
    fun swrCacheManagerEnforcesL1MemoryByteBudget() {
        val tempDir: File = Files.createTempDirectory("swr_budget_test").toFile()
        try {
            SwrCacheManager.setCustomBaseDirForTesting(tempDir)
            val payload = ByteArray(1_500_000) { 0x42 }
            for (i in 1..5) {
                SwrCacheManager.put(
                    key = "large_key_$i",
                    data = payload,
                    serializer = { it },
                )
            }
            assertTrue(
                "L1 SWR memory cache must respect 4 MB byte cap, actual=${SwrCacheManager.currentMemoryCacheBytes()}",
                SwrCacheManager.currentMemoryCacheBytes() <= SwrCacheManager.MAX_MEMORY_BYTES
            )
            assertTrue(SwrCacheManager.currentMemoryCacheSize() <= 2)
        } finally {
            SwrCacheManager.clearAll()
            SwrCacheManager.setCustomBaseDirForTesting(null)
            tempDir.deleteRecursively()
        }
    }

    // --- High-10: PickMediasContract per-instance & restored state ---

    @Test
    fun pickMediasContractIsolatesInstancesAndPreservesRestoredState() {
        val storeA = InMemoryPendingPickStateStore().apply {
            requestId = "reply_picker"
            maxItems = 9
        }
        val storeB = InMemoryPendingPickStateStore().apply {
            requestId = "avatar_picker"
            maxItems = 1
        }
        val contractA = PickMediasContract(stateStore = storeA, usePhotoPickerProvider = { false })
        val contractB = PickMediasContract(stateStore = storeB, usePhotoPickerProvider = { false })

        assertTrue(contractA.hasCurrentRequest)
        assertTrue(contractB.hasCurrentRequest)

        val cancelledA = contractA.parseResult(0, null)
        assertEquals("reply_picker", cancelledA.id)
        assertFalse(contractA.hasCurrentRequest)
        // Instance B remains untouched (no singleton clobbering)
        assertTrue(contractB.hasCurrentRequest)
        assertEquals("avatar_picker", contractB.parseResult(0, null).id)
    }

    // --- High-11: NavSerializer compact route + PhotoView pager keys & prepend shift ---

    @Test
    fun threadInfoSerializerUsesCompactCacheKeyAndBoundsLru() {
        val serializer = ThreadInfoSerializer()
        val sample = ThreadInfo(id = 12345L, threadId = 12345L, title = "Huge Thread Preview Title")
        val route = serializer.toRouteString(sample)
        assertTrue("Route string should be compact cache key, got: $route", route.length < 32)
        assertEquals(sample, serializer.fromRouteString(route))

        // Process-death cache miss falls back cleanly to minimal ThreadInfo carrying threadId
        ThreadInfoSerializer.clearCache()
        val restored = serializer.fromRouteString(route)
        assertEquals(12345L, restored.threadId)

        // LRU cap <= 32 entries
        for (i in 1..50) {
            serializer.toRouteString(ThreadInfo(id = i.toLong(), threadId = i.toLong()))
        }
        assertTrue(ThreadInfoSerializer.cacheSize() <= 32)
    }

    @Test
    fun photoPagerKeysAreAlwaysUniqueAndLoadPrevTracksPrependShift() {
        val duplicateItems = listOf(
            PhotoViewItem(picId = "", originUrl = "https://a/1.jpg", url = null, overallIndex = 0, postId = null),
            PhotoViewItem(picId = "", originUrl = "https://a/2.jpg", url = null, overallIndex = 0, postId = null),
            PhotoViewItem(picId = "p1", originUrl = "https://a/3.jpg", url = null, overallIndex = 1, postId = 10L),
            PhotoViewItem(picId = "p1", originUrl = "https://a/4.jpg", url = null, overallIndex = 1, postId = 10L),
        )
        val keys = buildUniquePhotoPagerKeys(duplicateItems)
        assertEquals(duplicateItems.size, keys.toSet().size)

        val initialState = PhotoViewUiState(
            data = persistentListOf(
                PhotoViewItem(picId = "p3", originUrl = "u3", url = null, overallIndex = 3, postId = 3L),
            ),
            hasPrev = true,
            initialIndex = 0,
        )
        val prepended = PhotoViewPartialChange.LoadPrev.Success(
            items = listOf(
                PhotoViewItem(picId = "p1", originUrl = "u1", url = null, overallIndex = 1, postId = 1L),
                PhotoViewItem(picId = "p2", originUrl = "u2", url = null, overallIndex = 2, postId = 2L),
            ),
            currentPicId = "p3",
            hasPrev = false,
        ).reduce(initialState)

        assertEquals(3, prepended.data.size)
        assertEquals(2, prepended.prependCount)
        assertEquals(1, prepended.prependVersion)
    }

    // --- High-12: M3 dynamic/OLED theme separation, bounded cache, WCAG AA contrast ---

    private fun sampleTonalPalette(): TonalPalette = TonalPalette(
        neutral100 = Color(0xFFFFFFFF), neutral99 = Color(0xFFFCFCFC), neutral95 = Color(0xFFF2F2F2),
        neutral90 = Color(0xFFE5E5E5), neutral80 = Color(0xFFCCCCCC), neutral70 = Color(0xFFB3B3B3),
        neutral60 = Color(0xFF999999), neutral50 = Color(0xFF808080), neutral40 = Color(0xFF666666),
        neutral30 = Color(0xFF4D4D4D), neutral20 = Color(0xFF333333), neutral10 = Color(0xFF1A1A1A),
        neutral0 = Color(0xFF000000),
        neutralVariant100 = Color(0xFFFFFFFF), neutralVariant99 = Color(0xFFFCFDFD), neutralVariant95 = Color(0xFFEFF2F4),
        neutralVariant90 = Color(0xFFE1E5E8), neutralVariant80 = Color(0xFFC5CBD0), neutralVariant70 = Color(0xFFA9B1B8),
        neutralVariant60 = Color(0xFF8E97A0), neutralVariant50 = Color(0xFF737D87), neutralVariant40 = Color(0xFF5A636D),
        neutralVariant30 = Color(0xFF424A53), neutralVariant20 = Color(0xFF2B323A), neutralVariant10 = Color(0xFF171C22),
        neutralVariant0 = Color(0xFF000000),
        primary100 = Color(0xFFFFFFFF), primary99 = Color(0xFFFDFBFF), primary95 = Color(0xFFEBF0FF),
        primary90 = Color(0xFFD6E2FF), primary80 = Color(0xFFAAC7FF), primary70 = Color(0xFF7EA9FF),
        primary60 = Color(0xFF538BFF), primary50 = Color(0xFF2F6EEB), primary40 = Color(0xFF1A56D6),
        primary30 = Color(0xFF0E3FA6), primary20 = Color(0xFF072B75), primary10 = Color(0xFF021947),
        primary0 = Color(0xFF000000),
        secondary100 = Color(0xFFFFFFFF), secondary99 = Color(0xFFFDFBFF), secondary95 = Color(0xFFEEF0FA),
        secondary90 = Color(0xFFDCE2F4), secondary80 = Color(0xFFBDC7DF), secondary70 = Color(0xFFA1ABC4),
        secondary60 = Color(0xFF8690AA), secondary50 = Color(0xFF6C768F), secondary40 = Color(0xFF535D75),
        secondary30 = Color(0xFF3B455C), secondary20 = Color(0xFF252E44), secondary10 = Color(0xFF10192D),
        secondary0 = Color(0xFF000000),
        tertiary100 = Color(0xFFFFFFFF), tertiary99 = Color(0xFFFFFBFF), tertiary95 = Color(0xFFFCEEFF),
        tertiary90 = Color(0xFFF7D8FF), tertiary80 = Color(0xFFE7B6F5), tertiary70 = Color(0xFFD296E3),
        tertiary60 = Color(0xFFBC77D0), tertiary50 = Color(0xFFA25BB8), tertiary40 = Color(0xFF86429C),
        tertiary30 = Color(0xFF6B2A81), tertiary20 = Color(0xFF511466), tertiary10 = Color(0xFF36034A),
        tertiary0 = Color(0xFF000000),
    )

    @Test
    fun dynamicThemesKeepDistinctSurfaceAndDividerTokensAndBoundSchemeCache() {
        val palette = sampleTonalPalette()
        val light = getLightDynamicColor(palette)
        assertNotEquals(light.background, light.card)
        assertNotEquals(light.card, light.divider)

        val dark = getDarkDynamicColor(palette)
        assertNotEquals(dark.background, dark.card)
        assertNotEquals(dark.card, dark.floorCard)
        assertNotEquals(dark.floorCard, dark.divider)

        val oled = getBlackDarkDynamicColor(palette)
        assertEquals(Color.Black, oled.background)
        assertNotEquals(oled.background, oled.card)
        assertNotEquals(oled.card, oled.floorCard)
        assertNotEquals(oled.floorCard, oled.divider)

        val schemeA = getColorScheme(darkTheme = true, extendedColors = dark)
        val schemeB = getColorScheme(darkTheme = true, extendedColors = dark.copy(divider = Color.White))
        assertEquals(dark.chip, schemeA.secondaryContainer)
        assertNotEquals(schemeA.outlineVariant, schemeB.outlineVariant)

        // Bounded LRU cache <= 32
        for (i in 0 until 45) {
            getColorScheme(
                darkTheme = true,
                extendedColors = ExtendedColors(theme = "custom_$i", isNightMode = true, divider = Color(0xFF000000 + i)),
            )
        }
        assertTrue(materialColorsCacheSize() <= 32)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linear(c: Float): Double = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    @Test
    fun hotRankAndBadgeTokensMeetWcagAaContrast() {
        val lightBg = Color(0xFFFFFFFF)
        val darkBg = Color(0xFF121212)
        assertTrue(contrastRatio(RankRedLight, lightBg) >= 4.5)
        assertTrue(contrastRatio(RankOrangeLight, lightBg) >= 4.5)
        assertTrue(contrastRatio(RankGoldLight, lightBg) >= 4.5)
        assertTrue(contrastRatio(RankRedDark, darkBg) >= 4.5)
        assertTrue(contrastRatio(RankOrangeDark, darkBg) >= 4.5)
        assertTrue(contrastRatio(RankGoldDark, darkBg) >= 4.5)
        assertTrue(contrastRatio(White, BadgeHotBackground) >= 4.5)
        assertTrue(contrastRatio(White, BadgeNewBackground) >= 4.5)
        assertTrue(contrastRatio(White, BadgeRank3Background) >= 4.5)
    }

    // --- High-13: Custom kotlinx.serialization serializers ---

    @Serializable
    private data class PortraitWrapper(
        @Serializable(with = PortraitSerializer::class)
        val portrait: String? = null,
    )

    @Serializable
    private data class BoolWrapper(
        @Serializable(with = StringToBooleanSerializer::class)
        val flag: Boolean = false,
    )

    @Test
    fun customSerializersPreserveAllFieldsAndEdgeCases() {
        // MediaListSerializer preserves is_gif and dynamic_pic
        val forumPage = AppJson.decodeFromString<ForumPageBean>(
            """
            {
              "error_code": "0",
              "thread_list": [{
                "id": "1",
                "media": [{
                  "type": "3",
                  "big_pic": "b.jpg",
                  "origin_pic": "o.jpg",
                  "src_pic": "s.jpg",
                  "is_gif": "1",
                  "dynamic_pic": "d.gif"
                }]
              }]
            }
            """.trimIndent()
        )
        val media = forumPage.threadList!!.first().media!!.first()
        assertEquals("1", media.isGif)
        assertEquals("d.gif", media.dynamicPic)

        // ForumFuzzyMatchSerializer preserves intro, slogan, is_jiucuo in both map & array forms
        val forumMap = AppJson.decodeFromString<SearchForumBean>(
            """
            {
              "no": 0,
              "error": "",
              "data": {
                "has_more": 1,
                "pn": 1,
                "exactMatch": {"forum_id": 1, "forum_name": "exact", "intro": "exact_intro", "slogan": "exact_slogan"},
                "fuzzyMatch": {
                  "0": {"forum_id": 2, "forum_name": "fuzzy", "intro": "my_intro", "slogan": "my_slogan", "is_jiucuo": 1}
                }
              }
            }
            """.trimIndent()
        )
        assertEquals("exact_intro", forumMap.data?.exactMatch?.intro)
        val fuzzyForum = forumMap.data!!.fuzzyMatch.first()
        assertEquals("my_intro", fuzzyForum.intro)
        assertEquals("my_slogan", fuzzyForum.slogan)
        assertEquals(1, fuzzyForum.isJiuCuo)

        val forumArray = AppJson.decodeFromString<SearchForumBean>(
            """
            {
              "no": 0,
              "error": "",
              "data": {
                "has_more": 0,
                "pn": 1,
                "exactMatch": null,
                "fuzzyMatch": [{"forum_id": 3, "forum_name": "arr", "slogan": "arr_slogan"}]
              }
            }
            """.trimIndent()
        )
        assertNull(forumArray.data?.exactMatch)
        assertEquals("arr_slogan", forumArray.data?.fuzzyMatch?.first()?.slogan)

        // UserExactMatchSerializer & UserFuzzyMatchSerializer object-map shape
        val userMap = AppJson.decodeFromString<SearchUserBean>(
            """
            {
              "no": 0,
              "error": "",
              "data": {
                "pn": 1,
                "has_more": 0,
                "exactMatch": {"id": "10", "name": "exact_u", "intro": "bio"},
                "fuzzyMatch": {"0": {"id": "11", "name": "fuzzy_u", "intro": "fuzzy_bio", "has_concerned": 1}}
              }
            }
            """.trimIndent()
        )
        assertEquals("exact_u", userMap.data?.exactMatch?.name)
        assertEquals("fuzzy_bio", userMap.data?.fuzzyMatch?.first()?.intro)

        // PortraitSerializer (raw portrait, legacy HTTP URL normalization, empty string, JSON null)
        val pRaw = AppJson.decodeFromString<PortraitWrapper>("""{"portrait":"tb.1.abc"}""")
        val rawUrl = requireNotNull(pRaw.portrait)
        assertTrue(rawUrl.contains("tb.1.abc"))
        assertTrue(rawUrl.startsWith("https://"))
        val pLegacy = AppJson.decodeFromString<PortraitWrapper>("""{"portrait":"http://tb.himg.baidu.com/sys/portrait/item/tb.1.old"}""")
        assertEquals("https://himg.bdimg.com/sys/portrait/item/tb.1.old", pLegacy.portrait)
        val pEmpty = AppJson.decodeFromString<PortraitWrapper>("""{"portrait":""}""")
        assertEquals("", pEmpty.portrait)
        val pNull = AppJson.decodeFromString<PortraitWrapper>("""{"portrait":null}""")
        assertNull(pNull.portrait)

        // StringToBooleanSerializer decode & encode round-trip
        assertTrue(AppJson.decodeFromString<BoolWrapper>("""{"flag":"true"}""").flag)
        assertFalse(AppJson.decodeFromString<BoolWrapper>("""{"flag":"false"}""").flag)
        assertFalse(AppJson.decodeFromString<BoolWrapper>("""{"flag":null}""").flag)
        assertEquals("""{"flag":"1"}""", AppJson.encodeToString(BoolWrapper.serializer(), BoolWrapper(true)))
        assertEquals("""{"flag":"0"}""", AppJson.encodeToString(BoolWrapper.serializer(), BoolWrapper(false)))

        // SubPostListSerializer populated object + null
        val threadWithSub = AppJson.decodeFromString<ThreadContentBean>(
            """{"error_code":"0","post_list":[{"id":"1","sub_post_list":{"pid":"1","sub_post_list":[{"id":"2"}]}}]}"""
        )
        assertEquals("1", threadWithSub.postList?.first()?.subPostList?.pid)
    }

    // --- High-14: Interceptors, BlockRuleMatcher, AccountSecurityUtil tamper ---

    private class SimpleFakeChain(
        private val initialRequest: Request,
        private val responseProvider: (Request) -> Response,
    ) : BaseFakeChain() {
        var proceededRequest: Request? = null
        override fun request(): Request = initialRequest
        override fun proceed(request: Request): Response {
            proceededRequest = request
            return responseProvider(request)
        }
    }

    @Test
    fun protoFailureResponseInterceptorThrowsOnNonZeroErrorAndPassesSuccessOrCorrupt() {
        val req = Request.Builder().url("https://c.tieba.baidu.com/c/f/frs/page").build()

        // Non-zero error code -> throws TiebaApiException
        val errBytes = ProtoCommonResponse.ADAPTER.encode(
            ProtoCommonResponse(error = Error(error_code = 110001, error_msg = "need login"))
        )
        val errChain = SimpleFakeChain(req) {
            Response.Builder()
                .request(it)
                .protocol(Protocol.HTTP_2)
                .code(200)
                .message("OK")
                .body(errBytes.toResponseBody("application/octet-stream".toMediaType()))
                .build()
        }
        try {
            ProtoFailureResponseInterceptor.intercept(errChain)
            fail("Expected TiebaApiException for non-zero proto error_code")
        } catch (e: TiebaApiException) {
            assertEquals(110001, e.code)
            assertEquals("need login", e.message)
        }

        // Zero error code -> passes through
        val okBytes = ProtoCommonResponse.ADAPTER.encode(
            ProtoCommonResponse(error = Error(error_code = 0, error_msg = ""))
        )
        val okChain = SimpleFakeChain(req) {
            Response.Builder()
                .request(it)
                .protocol(Protocol.HTTP_2)
                .code(200)
                .message("OK")
                .body(okBytes.toResponseBody("application/octet-stream".toMediaType()))
                .build()
        }
        assertEquals(200, ProtoFailureResponseInterceptor.intercept(okChain).code)

        // Corrupt/non-proto payload -> passes through cleanly
        val badChain = SimpleFakeChain(req) {
            Response.Builder()
                .request(it)
                .protocol(Protocol.HTTP_2)
                .code(200)
                .message("OK")
                .body("not-a-proto".toByteArray().toResponseBody("application/octet-stream".toMediaType()))
                .build()
        }
        assertEquals(200, ProtoFailureResponseInterceptor.intercept(badChain).code)
    }

    @Test
    fun forceLoginInterceptorBlocksUnauthenticatedAndStripsHeaderWhenAuthenticated() {
        val req = Request.Builder()
            .url("https://c.tieba.baidu.com/c/c/post/add")
            .header(Header.FORCE_LOGIN, Header.FORCE_LOGIN_TRUE)
            .build()

        AccountUtil.updateCurrentAccount(null)
        val unauthChain = SimpleFakeChain(req) {
            Response.Builder().request(it).protocol(Protocol.HTTP_2).code(200).message("OK").build()
        }
        try {
            ForceLoginInterceptor.intercept(unauthChain)
            fail("Expected TiebaNotLoggedInException when logged out")
        } catch (_: TiebaNotLoggedInException) {
            // Expected
        }

        AccountUtil.updateCurrentAccount(Account(uid = "1001", bduss = "valid_bduss"))
        val authChain = SimpleFakeChain(req) {
            Response.Builder().request(it).protocol(Protocol.HTTP_2).code(200).message("OK").build()
        }
        val resp = ForceLoginInterceptor.intercept(authChain)
        assertEquals(200, resp.code)
        assertNull("Internal force_login header must be stripped", authChain.proceededRequest?.header(Header.FORCE_LOGIN))
    }

    @Test
    fun blockRuleMatcherEnforcesWhitelistPrecedenceForumScopeAnd4000CharBoundary() {
        val rules = listOf(
            Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = """["spam"]""", forum = "android"),
            Block(category = Block.CATEGORY_WHITE_LIST, type = Block.TYPE_KEYWORD, keywords = """["official"]""", forum = "android"),
            Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_REGEX, pattern = "bad\\d+"),
        )

        // Forum-scoped blacklist blocks inside target forum, allows outside
        assertTrue(BlockRuleMatcher.checkBlockContent(rules, "buy spam now", forumName = "android") is FilterResult.Blocked)
        assertEquals(FilterResult.Allowed, BlockRuleMatcher.checkBlockContent(rules, "buy spam now", forumName = "kotlin"))

        // Whitelist overrides blacklist
        assertEquals(FilterResult.Allowed, BlockRuleMatcher.checkBlockContent(rules, "official spam notice", forumName = "android"))

        // Regex match within 4000 chars blocks; beyond 4000-char ReDoS cap is ignored
        assertTrue(BlockRuleMatcher.checkBlockContent(rules, "prefix bad999 suffix") is FilterResult.Blocked)
        val longSafePrefix = "a".repeat(4010) + "bad999"
        assertEquals(FilterResult.Allowed, BlockRuleMatcher.checkBlockContent(rules, longSafePrefix))
    }

    @Test
    fun accountSecurityUtilRejectsWrongKeyTamperedTagAndTruncatedPayload() {
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        val key1 = kg.generateKey()
        val key2 = kg.generateKey()

        AccountSecurityUtil.setTestSecretKeyForTesting(key1)
        val encrypted = AccountSecurityUtil.encrypt("super_secret_bduss")
        assertNotNull(encrypted)

        // Wrong key -> fail closed to empty string
        AccountSecurityUtil.setTestSecretKeyForTesting(key2)
        assertEquals("", AccountSecurityUtil.decrypt(encrypted))

        // Bit-flipped ciphertext/auth-tag -> fail closed to empty string
        AccountSecurityUtil.setTestSecretKeyForTesting(key1)
        val rawPayload = Base64.getDecoder().decode(encrypted.removePrefix(AccountSecurityUtil.ENCRYPTED_PREFIX))
        rawPayload[rawPayload.lastIndex] = (rawPayload[rawPayload.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = AccountSecurityUtil.ENCRYPTED_PREFIX + Base64.getEncoder().encodeToString(rawPayload)
        assertEquals("", AccountSecurityUtil.decrypt(tampered))

        // Truncated payload (<= 12 bytes IV) -> fail closed to empty string
        val truncated = AccountSecurityUtil.ENCRYPTED_PREFIX + Base64.getEncoder().encodeToString(ByteArray(8))
        assertEquals("", AccountSecurityUtil.decrypt(truncated))
    }
}
