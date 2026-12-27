package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.api.Header
import com.huanchengfly.tieba.post.api.models.protos.AlaLiveInfo
import com.huanchengfly.tieba.post.api.models.protos.Error
import com.huanchengfly.tieba.post.api.models.protos.ProtoCommonResponse
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import com.huanchengfly.tieba.post.api.models.protos.VideoInfo
import com.huanchengfly.tieba.post.api.models.protos.addPost.AddPostResponse
import com.huanchengfly.tieba.post.api.models.protos.addPost.AddPostResponseData
import com.huanchengfly.tieba.post.api.models.protos.frsPage.FrsPageResponse
import com.huanchengfly.tieba.post.api.models.protos.frsPage.FrsPageResponseData
import com.huanchengfly.tieba.post.api.models.protos.personalized.PersonalizedResponse
import com.huanchengfly.tieba.post.api.models.protos.personalized.PersonalizedResponseData
import com.huanchengfly.tieba.post.api.models.protos.personalized.ThreadPersonalized
import com.huanchengfly.tieba.post.api.models.protos.threadList.ThreadListResponse
import com.huanchengfly.tieba.post.api.models.protos.threadList.ThreadListResponseData
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaApiException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaNotLoggedInException
import com.huanchengfly.tieba.post.api.retrofit.exception.TiebaUnknownException
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ForceLoginInterceptor
import com.huanchengfly.tieba.post.api.retrofit.interceptors.ProtoFailureResponseInterceptor
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.repository.AddPostRepository
import com.huanchengfly.tieba.post.repository.FrsPageRepository
import com.huanchengfly.tieba.post.repository.PersonalizedRepository
import com.huanchengfly.tieba.post.ui.widgets.compose.picker.PickerTime
import com.huanchengfly.tieba.post.ui.widgets.compose.picker.TimesOfDay
import com.huanchengfly.tieba.post.utils.AccountUtil
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale

class RepositoryAndInterceptorContractTest {

    private class TerminalCapture(
        private val responder: (Request) -> Response,
    ) : Interceptor {
        var proceedCount = 0
        var lastProceededRequest: Request? = null

        override fun intercept(chain: Interceptor.Chain): Response {
            proceedCount++
            val req = chain.request()
            lastProceededRequest = req
            return responder(req)
        }
    }

    private fun runThroughInterceptor(
        interceptor: Interceptor,
        request: Request,
        responder: (Request) -> Response = { buildResponse(it) },
    ): Pair<Response, TerminalCapture> {
        val capture = TerminalCapture(responder)
        val client = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor(capture)
            .build()
        val response = client.newCall(request).execute()
        return response to capture
    }

    private fun buildResponse(
        request: Request,
        code: Int = 200,
        bytes: ByteArray = ByteArray(0),
    ): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message(if (code == 200) "OK" else "ERR")
        .body(bytes.toResponseBody("application/x-protobuf".toMediaType()))
        .build()

    @After
    fun tearDown() {
        AccountUtil.updateCurrentAccount(null)
        AccountUtil.updateAllAccounts(emptyList())
        FrsPageRepository.clearLastResponse()
    }

    // --- FrsPageRepository ---

    @Test
    fun frsPageRepository_hydratesAuthorsFiltersLiveAndVideoThreadsAndBuildsIsolatedCacheKeys() {
        val author = User(id = 101L, name = "alice")
        val normalThread = ThreadInfo(id = 1L, authorId = 101L, title = "Normal")
        val videoThread = ThreadInfo(
            id = 2L,
            authorId = 101L,
            title = "Video",
            videoInfo = VideoInfo(videoUrl = "https://example.com/v.mp4"),
        )
        val liveThread = ThreadInfo(
            id = 3L,
            authorId = 101L,
            title = "Live",
            ala_info = AlaLiveInfo(live_id = 99L),
        )
        val raw = FrsPageResponse(
            data_ = FrsPageResponseData(
                user_list = listOf(author),
                thread_list = listOf(normalThread, videoThread, liveThread),
            )
        )

        val normalized = FrsPageRepository.normalizeFrsPageResponse(raw)
        val threadsAfterNorm = normalized.data_!!.thread_list
        assertEquals(listOf(1L, 2L), threadsAfterNorm.map { it.id })
        assertTrue(threadsAfterNorm.all { it.author == author })

        val keptVideos = FrsPageRepository.applyVideoFilter(normalized, blockVideo = false)
        assertEquals(listOf(1L, 2L), keptVideos.data_!!.thread_list.map { it.id })

        val blockedVideos = FrsPageRepository.applyVideoFilter(normalized, blockVideo = true)
        assertEquals(listOf(1L), blockedVideos.data_!!.thread_list.map { it.id })

        val threadListRaw = ThreadListResponse(
            data_ = ThreadListResponseData(
                user_list = listOf(author),
                thread_list = listOf(normalThread, videoThread, liveThread),
            )
        )
        val threadListFiltered = FrsPageRepository.normalizeThreadListResponse(
            threadListRaw,
            blockVideo = true,
        )
        val threadListData = requireNotNull(threadListFiltered.data_)
        assertEquals(listOf(1L), threadListData.thread_list.map { it.id })
        assertEquals(author, threadListData.thread_list.single().author)

        assertEquals(
            "guest_frs_kotlin_0_0",
            FrsPageRepository.buildFrsCacheKey(null, "kotlin", 0, null),
        )
        assertEquals(
            "guest_frs_kotlin_1_7",
            FrsPageRepository.buildFrsCacheKey("   ", "kotlin", 1, 7),
        )
        assertEquals(
            "42_frs_android_2_0",
            FrsPageRepository.buildFrsCacheKey("42", "android", 2, null),
        )
    }

    @Test
    fun frsPageRepository_throwsTiebaUnknownExceptionWhenDataIsNull() {
        try {
            FrsPageRepository.normalizeFrsPageResponse(FrsPageResponse(data_ = null))
            fail("Expected TiebaUnknownException for null FrsPageResponse.data_")
        } catch (_: TiebaUnknownException) {
            // expected
        }
        try {
            FrsPageRepository.normalizeThreadListResponse(ThreadListResponse(data_ = null), blockVideo = false)
            fail("Expected TiebaUnknownException for null ThreadListResponse.data_")
        } catch (_: TiebaUnknownException) {
            // expected
        }
    }

    // --- PersonalizedRepository ---

    @Test
    fun personalizedRepository_filtersLiveThreadsAndMatchingPersonalizedEntries() {
        val raw = PersonalizedResponse(
            data_ = PersonalizedResponseData(
                thread_list = listOf(
                    ThreadInfo(id = 10L, title = "Keep 1"),
                    ThreadInfo(id = 20L, title = "Live", ala_info = AlaLiveInfo(live_id = 77L)),
                    ThreadInfo(id = 30L, title = "Keep 2"),
                ),
                thread_personalized = listOf(
                    ThreadPersonalized(tid = 10L, source = "rec"),
                    ThreadPersonalized(tid = 20L, source = "live"),
                    ThreadPersonalized(tid = 30L, source = "rec"),
                ),
            )
        )

        val filtered = PersonalizedRepository.filterLiveThreads(raw)
        val filteredData = requireNotNull(filtered.data_)
        assertEquals(listOf(10L, 30L), filteredData.thread_list.map { it.id })
        assertEquals(listOf(10L, 30L), filteredData.thread_personalized.map { it.tid })
        assertNull(PersonalizedRepository.filterLiveThreads(PersonalizedResponse(data_ = null)).data_)

        assertEquals("guest_personalized_feed_first_page", PersonalizedRepository.buildCacheKey(null))
        assertEquals("guest_personalized_feed_first_page", PersonalizedRepository.buildCacheKey(""))
        assertEquals("888_personalized_feed_first_page", PersonalizedRepository.buildCacheKey("888"))
    }

    // --- AddPostRepository ---

    @Test
    fun addPostRepository_buildsThreadFloorAndSubPostReplyEventsAndIgnoresInvalidPid() {
        val threadReply = AddPostRepository.buildReplySuccessEvent(
            response = AddPostResponse(data_ = AddPostResponseData(pid = "555")),
            threadId = 100L,
        )
        assertEquals(
            GlobalEvent.ReplySuccess(threadId = 100L, newPostId = 555L),
            threadReply,
        )

        val subPostReply = AddPostRepository.buildReplySuccessEvent(
            response = AddPostResponse(data_ = AddPostResponseData(pid = "999")),
            threadId = 100L,
            postId = 200L,
            subPostId = 300L,
        )
        assertEquals(
            GlobalEvent.ReplySuccess(
                threadId = 100L,
                newPostId = 200L,
                postId = 200L,
                subPostId = 300L,
                newSubPostId = 999L,
            ),
            subPostReply,
        )

        assertNull(
            AddPostRepository.buildReplySuccessEvent(
                response = AddPostResponse(data_ = AddPostResponseData(pid = "not_a_number")),
                threadId = 100L,
            )
        )
        assertNull(
            AddPostRepository.buildReplySuccessEvent(
                response = AddPostResponse(data_ = null),
                threadId = 100L,
            )
        )
    }

    // --- ProtoFailureResponseInterceptor ---

    @Test
    fun protoFailureResponseInterceptor_throwsOnNonZeroProtoErrorAndPassesSuccessThroughIntact() {
        val request = Request.Builder().url("https://c.tieba.baidu.com/c/f/pb/page").build()

        val errorBytes = ProtoCommonResponse(
            error = Error(error_code = 110001, error_msg = "need login")
        ).encode()
        try {
            runThroughInterceptor(ProtoFailureResponseInterceptor, request) {
                buildResponse(it, 200, errorBytes)
            }
            fail("Expected TiebaApiException on non-zero error_code")
        } catch (e: TiebaApiException) {
            assertEquals(110001, e.code)
            assertEquals("need login", e.message)
        }

        val okBytes = ProtoCommonResponse(
            error = Error(error_code = 0, error_msg = "success")
        ).encode()
        val (okResponse, _) = runThroughInterceptor(ProtoFailureResponseInterceptor, request) {
            buildResponse(it, 200, okBytes)
        }
        // Body must remain unread and intact for downstream Wire converter.
        assertTrue(okBytes.contentEquals(okResponse.body.bytes()))
    }

    @Test
    fun protoFailureResponseInterceptor_skipsNon2xxEmptyOversizedAndMalformedPayloads() {
        val request = Request.Builder().url("https://c.tieba.baidu.com/c/f/frs/page").build()
        val errorBytes = ProtoCommonResponse(
            error = Error(error_code = 1, error_msg = "err")
        ).encode()

        val (http500, _) = runThroughInterceptor(ProtoFailureResponseInterceptor, request) {
            buildResponse(it, 500, errorBytes)
        }
        assertEquals(500, http500.code)

        val (emptyResp, _) = runThroughInterceptor(ProtoFailureResponseInterceptor, request) {
            buildResponse(it, 200, ByteArray(0))
        }
        assertEquals(0, emptyResp.body.bytes().size)

        val oversized = ByteArray((ProtoFailureResponseInterceptor.MAX_ERROR_PEEK_BYTES + 16).toInt())
        val (oversizedResp, _) = runThroughInterceptor(ProtoFailureResponseInterceptor, request) {
            buildResponse(it, 200, oversized)
        }
        assertEquals(oversized.size, oversizedResp.body.bytes().size)

        val malformed = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
        val (malformedResp, _) = runThroughInterceptor(ProtoFailureResponseInterceptor, request) {
            buildResponse(it, 200, malformed)
        }
        assertTrue(malformed.contentEquals(malformedResp.body.bytes()))
    }

    // --- ForceLoginInterceptor ---

    @Test
    fun forceLoginInterceptor_blocksUnauthenticatedForcedRequestsAndStripsHeaderWhenAllowed() {
        AccountUtil.updateCurrentAccount(null)

        val forcedReq = Request.Builder()
            .url("https://c.tieba.baidu.com/c/c/post/add")
            .header(Header.FORCE_LOGIN, Header.FORCE_LOGIN_TRUE)
            .build()
        var blockedProceedCount = 0
        try {
            runThroughInterceptor(ForceLoginInterceptor, forcedReq) {
                blockedProceedCount++
                buildResponse(it)
            }
            fail("Expected TiebaNotLoggedInException when logged out")
        } catch (_: TiebaNotLoggedInException) {
            assertEquals(0, blockedProceedCount)
        }

        // Unforced request with header = false proceeds when logged out and strips internal header
        val optionalReq = Request.Builder()
            .url("https://c.tieba.baidu.com/c/f/frs/page")
            .header(Header.FORCE_LOGIN, "false")
            .build()
        val (_, optionalCapture) = runThroughInterceptor(ForceLoginInterceptor, optionalReq)
        assertEquals(1, optionalCapture.proceedCount)
        assertNull(optionalCapture.lastProceededRequest!!.header(Header.FORCE_LOGIN))

        // Logged-in forced request proceeds and strips internal ForceLogin header
        AccountUtil.updateCurrentAccount(
            Account(id = 1, uid = "12345", name = "tester", bduss = "bduss_ok", sToken = "st_ok")
        )
        val (_, authedCapture) = runThroughInterceptor(ForceLoginInterceptor, forcedReq)
        assertEquals(1, authedCapture.proceedCount)
        assertNotNull(authedCapture.lastProceededRequest)
        assertNull(authedCapture.lastProceededRequest!!.header(Header.FORCE_LOGIN))
        assertFalse(authedCapture.lastProceededRequest!!.headers.names().contains(Header.FORCE_LOGIN))
    }

    // --- PickerTime Locale safety regression ---

    @Test
    fun pickerTime_toStringAlwaysUsesAsciiDigitsAcrossNonLatinLocales() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("09:05", PickerTime(9, 5).toString())
            assertEquals("08:03 PM", PickerTime(8, 3, TimesOfDay.PM).toString())
        } finally {
            Locale.setDefault(previous)
        }
    }
}
