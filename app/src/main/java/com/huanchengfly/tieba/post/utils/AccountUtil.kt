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
import com.huanchengfly.tieba.post.models.database.Account
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.litepal.LitePal.findAll
import org.litepal.LitePal.where
import org.litepal.extension.findFirst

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
        val rawAccounts = findAll(Account::class.java)
        val accountsToMigrate = rawAccounts.filter { acc ->
            AccountSecurityUtil.isPlaintext(acc.bduss) ||
                AccountSecurityUtil.isPlaintext(acc.sToken) ||
                AccountSecurityUtil.isPlaintext(acc.cookie) ||
                AccountSecurityUtil.isPlaintext(acc.tbs) ||
                AccountSecurityUtil.isPlaintext(acc.zid)
        }
        if (accountsToMigrate.isNotEmpty()) {
            // Snapshot plaintext copies before in-place decryption, then persist encrypted rows off main thread
            val snapshots = accountsToMigrate.map { acc -> acc.id.toLong() to acc.copy() }
            AppCoroutines.ioScope.launch {
                for ((rowId, snapshot) in snapshots) {
                    runCatching {
                        snapshot.toEncryptedCopy().update(rowId)
                    }.onFailure { e ->
                        Log.e(TAG, "Failed to migrate plaintext account credentials", e)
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

    fun newAccount(uid: String, account: Account, callback: (Boolean) -> Unit) {
        val encrypted = runCatching {
            account.toEncryptedCopy()
        }.getOrElse { e ->
            Log.e(TAG, "Failed to encrypt new account credentials", e)
            callback(false)
            return
        }
        encrypted.saveOrUpdateAsync("uid = ?", uid).listen { success ->
            mutableAllAccountsState.value = findAll(Account::class.java).map { it.decryptSensitiveFields() }
            callback(success)
        }
    }

    private fun getAccountInfo(accountId: Int): Account? {
        return allAccounts.firstOrNull { it.id == accountId }
            ?: where("id = ?", accountId.toString()).findFirst(Account::class.java)?.decryptSensitiveFields()
    }

    @JvmStatic
    fun getAccountInfoByUid(uid: String): Account? {
        return allAccounts.firstOrNull { it.uid == uid }
            ?: where("uid = ?", uid).findFirst<Account>()?.decryptSensitiveFields()
    }

    @JvmStatic
    fun getAccountInfoByBduss(bduss: String): Account {
        return allAccounts.firstOrNull { it.bduss == bduss }
            ?: runCatching {
                findAll(Account::class.java)
                    .map { it.decryptSensitiveFields() }
                    .firstOrNull { it.bduss == bduss }
            }.getOrNull()
            ?: Account()
    }

    @JvmStatic
    fun isLoggedIn(): Boolean {
        val account = getLoginInfo()
        return account != null && account.uid.isNotBlank() && account.bduss.isNotBlank()
    }

    @JvmStatic
    fun switchAccount(context: Context, id: Int): Boolean {
        val account = runCatching { getAccountInfo(id) }.getOrNull() ?: return false
        if (account.uid.isBlank() && account.bduss.isBlank()) return false

        mutableCurrentAccountState.value = account
        context.getSharedPreferences("accountData", Context.MODE_PRIVATE).edit()
            .putInt("now", id)
            .apply()

        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            if (account.bduss.isNotBlank()) {
                val bdussCookie = AccountCookieUtil.getBdussCookie(account.bduss)
                cookieManager.setCookie("https://tieba.baidu.com", bdussCookie)
                cookieManager.setCookie("https://baidu.com", bdussCookie)
                cookieManager.flush()
            }
        }

        context.sendBroadcast(Intent(ACTION_SWITCH_ACCOUNT).setPackage(context.packageName))
        CoroutineScope(Dispatchers.Main.immediate).launch {
            emitGlobalEventSuspend(GlobalEvent.AccountSwitched)
        }
        return true
    }

    fun fetchAccountFlow(account: Account = getLoginInfo()!!): Flow<Account> =
        AccountSyncHelper.fetchAccountFlow(account)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun fetchAccountFlow(
        bduss: String,
        sToken: String,
        cookie: String? = null
    ): Flow<Account> = AccountSyncHelper.fetchAccountFlow(bduss, sToken, cookie)

    @JvmStatic
    fun parseCookie(cookie: String): Map<String, String> = AccountCookieUtil.parseCookie(cookie)

    @JvmStatic
    fun updateLoginInfo(cookie: String): Boolean {
        val bduss = AccountCookieUtil.extractBduss(cookie)
        val sToken = AccountCookieUtil.extractSToken(cookie)
        if (bduss != null && sToken != null) {
            val account = getAccountInfoByBduss(bduss)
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
            account.apply {
                this.sToken = sToken
                this.cookie = cookie
            }
            encrypted.update(account.id.toLong())
            mutableAllAccountsState.value = allAccounts.map { if (it.id == account.id) account else it }
            if (currentAccount?.id == account.id) {
                mutableCurrentAccountState.value = account
            }
            return true
        }
        return false
    }

    fun exit(context: Context) {
        val account = getLoginInfo() ?: return
        account.delete()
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
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
        }
        context.sendBroadcast(Intent(ACTION_SWITCH_ACCOUNT).setPackage(context.packageName))
        CoroutineScope(Dispatchers.Main.immediate).launch {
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
