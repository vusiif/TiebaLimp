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
import androidx.compose.runtime.staticCompositionLocalOf
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.emitGlobalEventSuspend
import com.huanchengfly.tieba.post.database.TiebaDatabase
import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.repository.FrsPageRepository
import com.huanchengfly.tieba.post.ui.page.webview.WebResourceInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Stable
object AccountUtil {
    const val TAG = "AccountUtil"
    const val ACTION_SWITCH_ACCOUNT = "com.huanchengfly.tieba.post.action.SWITCH_ACCOUNT"

    val LocalAccount = staticCompositionLocalOf<Account?> { null }
    val AllAccounts = staticCompositionLocalOf<List<Account>> { emptyList() }

    @Composable
    fun LocalAccountProvider(content: @Composable () -> Unit) {
        val account by mutableCurrentAccountState
        val allAccounts by mutableAllAccountsState
        CompositionLocalProvider(
            LocalAccount provides account,
            AllAccounts provides allAccounts
        ) {
            content()
        }
    }

    @set:Synchronized
    private var mutableCurrentAccountState: MutableState<Account?> = mutableStateOf(null)

    private var mutableAllAccountsState: MutableState<List<Account>> = mutableStateOf(emptyList())

    private val accountPersistMutex = Mutex()

    internal fun updateAllAccounts(accounts: List<Account>) {
        mutableAllAccountsState.value = accounts
    }

    internal fun updateCurrentAccount(account: Account?) {
        mutableCurrentAccountState.value = account
    }

    val currentAccount
        get() = mutableCurrentAccountState.value

    val allAccounts: List<Account>
        get() = mutableAllAccountsState.value

    fun init(context: Context) {
        val accountDao = TiebaDatabase.getInstance(context).accountDao()
        val rawAccounts = accountDao.getAll()
        val accountsToMigrate = rawAccounts.filter { acc ->
            AccountSecurityUtil.isPlaintext(acc.bduss) ||
                AccountSecurityUtil.isPlaintext(acc.sToken) ||
                AccountSecurityUtil.isPlaintext(acc.cookie) ||
                AccountSecurityUtil.isPlaintext(acc.tbs) ||
                AccountSecurityUtil.isPlaintext(acc.zid)
        }
        if (accountsToMigrate.isNotEmpty()) {
            val snapshots = accountsToMigrate.map { acc -> acc.copy() }
            AppCoroutines.ioScope.launch {
                accountPersistMutex.withLock {
                    for (snapshot in snapshots) {
                        runCatching {
                            accountDao.update(snapshot.toEncryptedCopy())
                        }.onFailure { e ->
                            Log.e(TAG, "Failed to migrate plaintext account credentials", e)
                        }
                    }
                }
            }
        }
        val decryptedAccounts = rawAccounts.map { it.decryptSensitiveFields() }
        mutableAllAccountsState.value = decryptedAccounts

        val account = runCatching {
            val loginUser =
                context.getSharedPreferences("accountData", Context.MODE_PRIVATE).getInt("now", -1)
            if (loginUser == -1) {
                null
            } else {
                decryptedAccounts.firstOrNull { it.id == loginUser } ?: getAccountInfo(loginUser)
            }
        }.getOrNull()
        mutableCurrentAccountState.value = account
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
                if (decryptedAccounts.isNotEmpty()) {
                    mutableAllAccountsState.value = decryptedAccounts
                }
                if (currentAccount?.uid == uid) {
                    mutableCurrentAccountState.value =
                        decryptedAccounts.firstOrNull { it.uid == uid } ?: account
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
            ?: TiebaDatabase.getOrNull()?.accountDao()?.findById(accountId)?.decryptSensitiveFields()
    }

    @JvmStatic
    fun getAccountInfoByUid(uid: String): Account? {
        return allAccounts.firstOrNull { it.uid == uid }
            ?: TiebaDatabase.getOrNull()?.accountDao()?.findByUid(uid)?.decryptSensitiveFields()
    }

    @JvmStatic
    fun getAccountInfoByBduss(bduss: String): Account {
        return allAccounts.firstOrNull { it.bduss == bduss }
            ?: runCatching {
                TiebaDatabase.getOrNull()?.accountDao()?.getAll()
                    ?.map { it.decryptSensitiveFields() }
                    ?.firstOrNull { it.bduss == bduss }
            }.getOrNull()
            ?: Account()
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

        mutableCurrentAccountState.value = account
        context.getSharedPreferences("accountData", Context.MODE_PRIVATE).edit()
            .putInt("now", id)
            .apply()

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
            val account = getAccountInfoByBduss(bduss)
            if (account.id <= 0 || account.uid.isBlank()) {
                return false
            }
            val updatedAccount = account.copy(
                sToken = sToken,
                cookie = cookie
            )
            val encrypted = runCatching {
                updatedAccount.toEncryptedCopy()
            }.getOrElse { e ->
                Log.e(TAG, "Failed to encrypt updated account credentials", e)
                return false
            }
            val rowsUpdated = runCatching {
                TiebaDatabase.getOrNull()?.accountDao()?.update(encrypted) ?: 0
            }.getOrElse { e ->
                Log.e(TAG, "Failed to persist updated login info", e)
                return false
            }
            if (rowsUpdated <= 0) {
                return false
            }
            val savedId = account.id
            AppCoroutines.ioScope.launch {
                val reloaded = runCatching {
                    TiebaDatabase.getOrNull()?.accountDao()?.findById(savedId)?.decryptSensitiveFields()
                }.getOrNull() ?: updatedAccount
                mutableAllAccountsState.value = allAccounts.map { if (it.id == savedId) reloaded else it }
                if (currentAccount?.id == savedId) {
                    mutableCurrentAccountState.value = reloaded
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
        val remaining = allAccounts.filter { it.id != account.id }
        mutableAllAccountsState.value = remaining

        if (remaining.isNotEmpty()) {
            val nextAccount = remaining.first()
            switchAccount(context, nextAccount.id)
            val displayName = nextAccount.nameShow?.takeIf { it.isNotBlank() } ?: nextAccount.name
            Toast.makeText(context, "退出登录成功，已切换至账号 $displayName", Toast.LENGTH_SHORT).show()
            return
        }

        mutableCurrentAccountState.value = null
        context.getSharedPreferences("accountData", Context.MODE_PRIVATE).edit().clear().apply()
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
