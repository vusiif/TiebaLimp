package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.util.Log
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.ForumRecommend
import com.huanchengfly.tieba.post.api.models.MSignBean
import com.huanchengfly.tieba.post.api.models.SignResultBean
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorCode
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.models.SignDataBean
import com.huanchengfly.tieba.post.models.database.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.ThreadLocalRandom
import kotlin.properties.Delegates

abstract class IOKSigner(
    context: Context,
    private val slowMode: Boolean = true,
) {
    private val contextWeakReference: WeakReference<Context> = WeakReference(context)

    val context: Context?
        get() = contextWeakReference.get()

    abstract suspend fun start(): Boolean

    fun signFlow(signDataBean: SignDataBean): Flow<SignResultBean> {
        return TiebaApi.getInstance()
            .signFlow(signDataBean.forumId, signDataBean.forumName, signDataBean.tbs)
    }

    fun getSignDelay(): Long {
        return if (slowMode) {
            ThreadLocalRandom.current().nextInt(3500, 8000).toLong()
        } else {
            2000
        }
    }
}

/*
class MultiAccountSigner(
        context: Context
) : IOKSigner(context) {
    private val accounts: MutableList<Account> = mutableListOf()

    override suspend fun start() {
        accounts.clear()
        accounts.addAll(AccountUtil.allAccounts)
    }

    interface ProgressListener {
        fun onStart(
                total: Int
        )

        fun onProgressStart(
                signDataBean: SignDataBean,
                current: Int,
                total: Int
        )

        fun onProgressFinish(
                signResultBean: SignResultBean,
                current: Int,
                total: Int
        )

        fun onProgressFailure(
        signDataBean: SignDataBean,
        current: Int,
        total: Int,
        errorCode: Int,
        errorMsg: String
    ) {
        onFailure(current, total, errorCode, errorMsg)
    }

    fun onFinish(
                success: Boolean,
                signedCount: Int,
                total: Int
        )

        fun onFailure(
                current: Int,
                total: Int,
                errorCode: Int,
                errorMsg: String
        )
    }
}
*/

class SingleAccountSigner(
    context: Context,
    private val account: Account,
    private val useOfficialOksign: Boolean = true,
    slowMode: Boolean = true,
) : IOKSigner(context, slowMode) {
    companion object {
        const val TAG = "SingleAccountSigner"

        internal fun buildSignDataList(
            likeForums: List<ForumRecommend.LikeForum>,
            userName: String,
            tbs: String,
            mSignLevel: Int,
            mSignMax: Int,
        ): List<SignDataBean> {
            var mSignSelected = 0
            return likeForums
                .filter { it.isSign != "1" }
                .map { forum ->
                    val forumLevel = forum.levelId.toIntOrNull() ?: 0
                    val canUseMSign = forumLevel >= mSignLevel && mSignSelected < mSignMax
                    if (canUseMSign) {
                        mSignSelected++
                    }
                    SignDataBean(
                        forum.forumName,
                        forum.forumId,
                        userName,
                        tbs,
                        canUseMSign
                    )
                }
        }
    }

    private val signData: MutableList<SignDataBean> = mutableListOf()
    private var position = 0
    private var successCount = 0
    private var failedCount = 0
    private var totalCount = 0
    private var mSignCount = 0

    var lastFailure: Throwable? = null

    private var mProgressListener: ProgressListener? = null

    fun setProgressListener(listener: ProgressListener?): SingleAccountSigner {
        mProgressListener = listener
        return this
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun start(): Boolean {
        var result = false
        signData.clear()
        position = 0
        successCount = 0
        failedCount = 0
        totalCount = 0
        mSignCount = 0
        lastFailure = null
        var userName: String by Delegates.notNull()
        var tbs: String by Delegates.notNull()
        Log.i(TAG, "start")
        AccountUtil.fetchAccountFlow(account)
            .flatMapConcat { account ->
                userName = account.name
                tbs = account.tbs
                TiebaApi.getInstance().getForumListFlow()
            }
            .zip(
                TiebaApi.getInstance().forumRecommendFlow()
            ) { getForumListBean, forumRecommendBean ->
                val useMSign = useOfficialOksign
                val mSignLevel = getForumListBean.level.toIntOrNull() ?: 0
                val mSignMax = getForumListBean.msignStepNum.toIntOrNull() ?: 0
                signData.addAll(
                    buildSignDataList(
                        likeForums = forumRecommendBean.likeForum,
                        userName = userName,
                        tbs = tbs,
                        mSignLevel = mSignLevel,
                        mSignMax = mSignMax
                    )
                )
                totalCount = signData.size
                mSignCount = 0
                val mSignData = if (useMSign) signData.filter { it.canUseMSign } else emptyList()
                (if (mSignData.isNotEmpty()) {
                    TiebaApi.getInstance().mSign(mSignData.joinToString(",") { it.forumId }, tbs)
                        .map { it.info }
                } else {
                    flow { emit(emptyList()) }
                })
                    .onStart {
                        withContext(Dispatchers.Main) {
                            mProgressListener?.onStart(totalCount)
                        }
                    }
                    .catch { emit(emptyList()) }
            }
            .flattenConcat()
            .flatMapConcat { mSignInfo ->
                val newSignData = if (mSignInfo.isNotEmpty()) {
                    val mSignInfoMap = mutableMapOf<String, MSignBean.Info>()
                    mSignInfo.forEach {
                        mSignInfoMap[it.forumId] = it
                    }
                    val signedCount = mSignInfo.filter { it.signed == "1" }.size
                    successCount += signedCount
                    signData
                        .filter { !it.canUseMSign || mSignInfoMap[it.forumId]?.signed != "1" }
                } else {
                    signData.toList()
                }
                mSignCount = totalCount - newSignData.size
                newSignData
                    .asFlow()
                    .onEach {
                        position = signData.indexOf(it)
                        withContext(Dispatchers.Main) {
                            mProgressListener?.onProgressStart(
                                it,
                                position,
                                signData.size
                            )
                        }
                    }
                    .onEmpty {
                        result = true
                    }
                    .flatMapConcat { item ->
                        signFlow(item)
                            .catch { e ->
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                failedCount += 1
                                withContext(Dispatchers.Main) {
                                    mProgressListener?.onProgressFailure(
                                        item,
                                        position,
                                        totalCount,
                                        e.getErrorCode(),
                                        e.getErrorMessage()
                                    )
                                }
                                delay(getSignDelay())
                            }
                    }
            }
            .catch { e ->
                result = false
                lastFailure = e
                withContext(Dispatchers.Main) {
                    mProgressListener?.onFailure(
                        position,
                        totalCount,
                        e.getErrorCode(),
                        e.getErrorMessage()
                    )
                }
                delay(getSignDelay())
            }
            .onCompletion { cause ->
                if (cause == null && lastFailure == null) {
                    val allSucceeded = failedCount == 0 && successCount == totalCount
                    result = allSucceeded
                    withContext(Dispatchers.Main) {
                        mProgressListener?.onFinish(
                            allSucceeded,
                            successCount,
                            totalCount
                        )
                    }
                }
            }
            .collect {
                result = true
                successCount += 1
                val currentSignData = signData.getOrNull(position)
                if (currentSignData != null) {
                    withContext(Dispatchers.Main) {
                        mProgressListener?.onProgressFinish(
                            currentSignData,
                            it,
                            position,
                            totalCount
                        )
                    }
                }
                delay(getSignDelay())
            }
        return result
    }
}

interface ProgressListener {
    fun onStart(
        total: Int
    )

    fun onProgressStart(
        signDataBean: SignDataBean,
        current: Int,
        total: Int
    )

    fun onProgressFinish(
        signDataBean: SignDataBean,
        signResultBean: SignResultBean,
        current: Int,
        total: Int
    )

    fun onProgressFailure(
        signDataBean: SignDataBean,
        current: Int,
        total: Int,
        errorCode: Int,
        errorMsg: String
    ) {
        onFailure(current, total, errorCode, errorMsg)
    }

    fun onFinish(
        success: Boolean,
        signedCount: Int,
        total: Int
    )

    fun onFailure(
        current: Int,
        total: Int,
        errorCode: Int,
        errorMsg: String
    )
}