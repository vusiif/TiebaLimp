package com.huanchengfly.tieba.post.utils

import android.content.Context
import android.content.Intent
import android.util.Log
import android.webkit.CookieManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import androidx.compose.runtime.staticCompositionLocalOf
import com.huanchengfly.tieba.post.AppTiebaNetworkConfig
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.TiebaNetworkRuntime
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.emitGlobalEventSuspend
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.repository.FrsPageRepository
import com.huanchengfly.tieba.post.ui.page.webview.WebResourceInterceptor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

@Stable
object AccountUtil {
    init {
        TiebaNetworkRuntime.initIfDefault(AppTiebaNetworkConfig)
    }

    const val TAG = "AccountUtil"
    const val ACTION_SWITCH_ACCOUNT = "com.huanchengfly.tieba.post.action.SWITCH_ACCOUNT"

    val LocalAccount = staticCompositionLocalOf<Account?> { null }
    val LocalAllAccounts = staticCompositionLocalOf<List<Account>> { emptyList() }

    @Composable
    fun LocalAccountProvider(content: @Composable () -> Unit) {
        val account by mutableCurrentAccountState
        val allAccounts by mutableAllAccountsState
        CompositionLocalProvider(
            LocalAccount provides account,
            LocalAllAccounts provides allAccounts
        ) {
            content()
        }
    }

    @set:Synchronized
    private var mutableCurrentAccountState: MutableState<Account?> = mutableStateOf(null)

    private var mutableAllAccountsState: MutableState<List<Account>> = mutableStateOf(emptyList())

    private val accountPersistMutex = Mutex()
    private val stateLock = Any()
    private val stateVersion = AtomicLong(0L)

    @Volatile
    private var initDeferred: CompletableDeferred<Unit> = CompletableDeferred(Unit)

    private var initJob: Job? = null

    internal fun updateAllAccounts(accounts: List<Account>) {
        synchronized(stateLock) {
            stateVersion.incrementAndGet()
            mutableAllAccountsState.value = accounts
        }
    }

    internal fun updateCurrentAccount(account: Account?) {
        synchronized(stateLock) {
            stateVersion.incrementAndGet()
            mutableCurrentAccountState.value = account
        }
    }

    val currentAccount
        get() = mutableCurrentAccountState.value

    val allAccounts: List<Account>
        get() = mutableAllAccountsState.value

    private fun hasPlaintextCredentials(acc: Account): Boolean =
        AccountSecurityUtil.isPlaintext(acc.bduss) ||
            AccountSecurityUtil.isPlaintext(acc.sToken) ||
            AccountSecurityUtil.isPlaintext(acc.cookie) ||
            AccountSecurityUtil.isPlaintext(acc.tbs) ||
            AccountSecurityUtil.isPlaintext(acc.zid)

    suspend fun awaitInit() {
        initDeferred.await()
    }

    fun init(context: Context) {
        val appContext = context.applicationContext ?: context
        val (deferred, startVersion) = synchronized(stateLock) {
            if (initJob?.isActive == true) {
                return
            }
            val newDeferred = CompletableDeferred<Unit>()
            initDeferred = newDeferred
            newDeferred to stateVersion.get()
        }
        initJob = AppCoroutines.ioScope.launch {
            try {
                // Ensure WAL mode and pragmas are initialized on IO before querying account table.
                AppDatabaseManager.prepareWal(appContext)
                val accountDao = TiebaDatabase.getInstance(appContext).accountDao()
                val rawAccounts = runCatching { accountDao.getAll() }.getOrElse { e ->
                    runCatching { Log.e(TAG, "Failed to load accounts from database", e) }
                    return@launch
                }
                val migrationIds = rawAccounts.filter(::hasPlaintextCredentials).map { it.id }
                val decryptedAccounts = rawAccounts.map { it.decryptSensitiveFields() }
                val activeAccount = runCatching {
                    val loginUser = appContext
                        .getSharedPreferences("accountData", Context.MODE_PRIVATE)
                        .getInt("now", -1)
                    if (loginUser == -1) {
                        null
                    } else {
                        decryptedAccounts.firstOrNull { it.id == loginUser }
                    }
                }.getOrNull()

                withContext(Dispatchers.Main.immediate) {
                    synchronized(stateLock) {
                        // Do not clobber newer login/switch/update/exit state produced while loading.
                        if (stateVersion.get() == startVersion) {
                            mutableAllAccountsState.value = decryptedAccounts
                            mutableCurrentAccountState.value = activeAccount
                        }
                    }
                }

                if (migrationIds.isNotEmpty()) {
                    accountPersistMutex.withLock {
                        for (accountId in migrationIds) {
                            runCatching {
                                val latest = accountDao.findById(accountId) ?: return@runCatching
                                if (hasPlaintextCredentials(latest)) {
                                    accountDao.update(latest.toEncryptedCopy())
                                }
                            }.onFailure { e ->
                                runCatching { Log.e(TAG, "Failed to migrate plaintext account credentials", e) }
                            }
                        }
                    }
                }
            } finally {
                deferred.complete(Unit)
            }
        }
    }

    @JvmStatic
    fun getLoginInfo(): Account? {
        return currentAccount
    }

    @JvmStatic
    fun <T> getAccountInfo(getter: Account.() -> T): T? {
        return currentAccount?.getter()
    }

    suspend fun persistAccount(account: Account, uid: String = account.uid): Boolean =
        accountPersistMutex.withLock {
            val (saved, decryptedAccounts) = withContext(Dispatchers.IO) {
                val encrypted = runCatching {
                    account.toEncryptedCopy()
                }.getOrElse { e ->
                    Log.e(TAG, "Failed to encrypt account credentials", e)
                    return@withContext false to emptyList<Account>()
                }
                val persisted = runCatching {
                    val dao = TiebaDatabase.getOrNull()?.accountDao() ?: return@runCatching false
                    dao.upsertByUid(encrypted, uid) > 0L
                }.getOrElse { e ->
                    Log.e(TAG, "Failed to persist account credentials", e)
                    false
                }
                if (!persisted) {
                    return@withContext false to emptyList<Account>()
                }
                val reloaded = runCatching {
                    TiebaDatabase.getOrNull()?.accountDao()?.getAll()
                        ?.map { it.decryptSensitiveFields() }
                        ?: emptyList()
                }.getOrElse { e ->
                    Log.e(TAG, "Failed to reload accounts after save", e)
                    emptyList()
                }
                true to reloaded
            }
            if (!saved) {
                return@withLock false
            }
            withContext(Dispatchers.Main.immediate) {
                synchronized(stateLock) {
                    stateVersion.incrementAndGet()
                    if (decryptedAccounts.isNotEmpty()) {
                        mutableAllAccountsState.value = decryptedAccounts
                    }
                    if (currentAccount?.uid == uid) {
                        mutableCurrentAccountState.value =
                            decryptedAccounts.firstOrNull { it.uid == uid } ?: account
                    }
                }
            }
            true
        }

    suspend fun saveAndSwitchAccount(context: Context, account: Account): Boolean {
        val saved = persistAccount(account, account.uid)
        if (!saved) return false
        return withContext(Dispatchers.Main.immediate) {
            switchAccountByUid(context, account.uid) ||
                (account.id > 0 && switchAccount(context, account.id))
        }
    }

    fun newAccount(uid: String, account: Account, callback: (Boolean) -> Unit) {
        AppCoroutines.ioScope.launch {
            val success = persistAccount(account, uid)
            withContext(Dispatchers.Main.immediate) {
                callback(success)
            }
        }
    }

    private fun getAccountInfo(accountId: Int): Account? {
        return allAccounts.firstOrNull { it.id == accountId }
    }

    @JvmStatic
    fun getAccountInfoByUid(uid: String): Account? {
        return allAccounts.firstOrNull { it.uid == uid }
    }

    @JvmStatic
    fun getAccountInfoByBduss(bduss: String): Account {
        return allAccounts.firstOrNull { it.bduss == bduss } ?: Account()
    }

    @JvmStatic
    fun isLoggedIn(): Boolean {
        val account = getLoginInfo()
        return account != null && account.uid.isNotBlank() && account.bduss.isNotBlank()
    }

    @JvmStatic
    fun switchAccountByUid(context: Context, uid: String): Boolean {
        if (uid.isBlank()) return false
        val account = runCatching { getAccountInfoByUid(uid) }.getOrNull() ?: return false
        if (account.id <= 0) return false
        return switchAccount(context, account.id)
    }

    private fun clearSessionCaches() {
        runCatching { WebResourceInterceptor.clearCache() }
        runCatching { SwrCacheManager.clearAll() }
        runCatching { PollVoteStore.clearCache() }
        runCatching { FrsPageRepository.clearLastResponse() }
    }

    @JvmStatic
    fun switchAccount(context: Context, id: Int): Boolean {
        val account = runCatching { getAccountInfo(id) }.getOrNull() ?: return false
        if (account.uid.isBlank() && account.bduss.isBlank()) return false

        synchronized(stateLock) {
            stateVersion.incrementAndGet()
            mutableCurrentAccountState.value = account
        }
        context.getSharedPreferences("accountData", Context.MODE_PRIVATE).edit {
            putInt("now", id)
        }

        clearSessionCaches()

        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.removeAllCookies {
                if (account.bduss.isNotBlank()) {
                    val bdussCookie = AccountCookieUtil.getBdussCookie(account.bduss)
                    cookieManager.setCookie("https://tieba.baidu.com", bdussCookie)
                    cookieManager.setCookie("https://baidu.com", bdussCookie)
                }
                cookieManager.flush()
            }
        }

        context.sendBroadcast(Intent(ACTION_SWITCH_ACCOUNT).setPackage(context.packageName))
        AppCoroutines.mainScope.launch {
            emitGlobalEventSuspend(GlobalEvent.AccountSwitched)
        }
        return true
    }

    fun fetchAccountFlow(
        account: Account = getLoginInfo()!!,
        persist: Boolean = true,
    ): Flow<Account> = AccountSyncHelper.fetchAccountFlow(account, persist)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun fetchAccountFlow(
        bduss: String,
        sToken: String,
        cookie: String? = null,
        persist: Boolean = true,
    ): Flow<Account> = AccountSyncHelper.fetchAccountFlow(bduss, sToken, cookie, persist)

    @JvmStatic
    fun parseCookie(cookie: String): Map<String, String> = AccountCookieUtil.parseCookie(cookie)

    @JvmStatic
    fun updateLoginInfo(cookie: String): Boolean {
        val bduss = AccountCookieUtil.extractBduss(cookie)
        val sToken = AccountCookieUtil.extractSToken(cookie)
        if (bduss != null && sToken != null) {
            val savedId = synchronized(stateLock) {
                val account = getAccountInfoByBduss(bduss)
                if (account.id <= 0 || account.uid.isBlank()) {
                    return false
                }
                val updatedAccount = account.copy(
                    sToken = sToken,
                    cookie = cookie
                )
                stateVersion.incrementAndGet()
                mutableAllAccountsState.value = allAccounts.map { if (it.id == account.id) updatedAccount else it }
                if (currentAccount?.id == account.id) {
                    mutableCurrentAccountState.value = updatedAccount
                }
                account.id
            }
            AppCoroutines.ioScope.launch {
                accountPersistMutex.withLock {
                    // Re-read the latest in-memory snapshot so out-of-order updates cannot clobber newer tokens
                    // or resurrect an account removed by exit().
                    val latestAccount = synchronized(stateLock) {
                        allAccounts.firstOrNull { it.id == savedId }
                    } ?: return@withLock
                    val encrypted = runCatching {
                        latestAccount.toEncryptedCopy()
                    }.getOrElse { e ->
                        runCatching { Log.e(TAG, "Failed to encrypt updated account credentials", e) }
                        return@withLock
                    }
                    runCatching {
                        TiebaDatabase.getOrNull()?.accountDao()?.update(encrypted)
                    }.onFailure { e ->
                        runCatching { Log.e(TAG, "Failed to persist updated login info", e) }
                    }
                }
            }
            return true
        }
        return false
    }

    fun exit(context: Context) {
        val account = getLoginInfo() ?: return
        val appContext = context.applicationContext ?: context
        val deletedAccountId = account.id
        AppCoroutines.ioScope.launch {
            accountPersistMutex.withLock {
                runCatching {
                    TiebaDatabase.getInstance(appContext).accountDao().deleteById(deletedAccountId)
                }.onFailure { e ->
                    Log.e(TAG, "Failed to delete exited account id=$deletedAccountId", e)
                }
            }
        }
        val remaining = synchronized(stateLock) {
            stateVersion.incrementAndGet()
            allAccounts.filter { it.id != account.id }.also {
                mutableAllAccountsState.value = it
            }
        }

        if (remaining.isNotEmpty()) {
            val nextAccount = remaining.first()
            switchAccount(context, nextAccount.id)
            val displayName = nextAccount.nameShow?.takeIf { it.isNotBlank() } ?: nextAccount.name
            Toast.makeText(context, "退出登录成功，已切换至账号 $displayName", Toast.LENGTH_SHORT).show()
            return
        }

        synchronized(stateLock) {
            stateVersion.incrementAndGet()
            mutableCurrentAccountState.value = null
        }
        context.getSharedPreferences("accountData", Context.MODE_PRIVATE).edit {
            clear()
        }
        clearSessionCaches()
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
        }
        context.sendBroadcast(Intent(ACTION_SWITCH_ACCOUNT).setPackage(context.packageName))
        AppCoroutines.mainScope.launch {
            emitGlobalEventSuspend(GlobalEvent.AccountSwitched)
        }
        Toast.makeText(context, R.string.toast_exit_account_success, Toast.LENGTH_SHORT).show()
    }

    fun getSToken(): String? = getLoginInfo()?.sToken

    fun getCookie(): String? = getLoginInfo()?.cookie

    fun getUid(): String? = getLoginInfo()?.uid

    fun getBduss(): String? = getLoginInfo()?.bduss

    @JvmStatic
    fun getBdussCookie(): String? = getBduss()?.let { AccountCookieUtil.getBdussCookie(it) }

    @JvmStatic
    fun getBdussCookie(bduss: String): String = AccountCookieUtil.getBdussCookie(bduss)
}
