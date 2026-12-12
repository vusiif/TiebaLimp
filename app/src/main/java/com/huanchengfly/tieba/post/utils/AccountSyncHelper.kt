package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.LoginBean
import com.huanchengfly.tieba.post.models.database.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.zip
import java.util.UUID

/**
 * Helper class handling remote Baidu account synchronization flow and persistence.
 */
object AccountSyncHelper {
    fun updateAccount(
        account: Account,
        loginBean: LoginBean,
    ) {
        account.apply {
            uid = loginBean.user.id
            name = loginBean.user.name
            portrait = loginBean.user.portrait
            tbs = loginBean.anti.tbs
            if (uuid.isNullOrBlank()) uuid = UUID.randomUUID().toString()
        }
    }

    fun fetchAccountFlow(
        account: Account = AccountUtil.getLoginInfo()!!,
        persist: Boolean = true,
    ): Flow<Account> {
        return fetchAccountFlow(account.bduss, account.sToken, account.cookie, persist)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun fetchAccountFlow(
        bduss: String,
        sToken: String,
        cookie: String? = null,
        persist: Boolean = true,
    ): Flow<Account> {
        val initNickNameFlow = TiebaApi.getInstance()
            .initNickNameFlow(bduss, sToken)
            .map<Any, Unit> { Unit }
            .catch { emit(Unit) }

        return TiebaApi.getInstance()
            .loginFlow(bduss, sToken)
            .zip(initNickNameFlow) { loginBean, _ ->
                AccountUtil.getAccountInfoByUid(loginBean.user.id)?.copy(
                    bduss = bduss,
                    sToken = sToken,
                    cookie = cookie ?: AccountCookieUtil.getBdussCookie(bduss),
                )?.apply {
                    updateAccount(this, loginBean)
                } ?: Account(
                    uid = loginBean.user.id,
                    name = loginBean.user.name,
                    bduss = bduss,
                    tbs = loginBean.anti.tbs,
                    portrait = loginBean.user.portrait,
                    sToken = sToken,
                    cookie = cookie ?: AccountCookieUtil.getBdussCookie(bduss),
                    uuid = UUID.randomUUID().toString(),
                )
            }
            .zip(SofireUtils.fetchZid().catch { emit("") }) { account, zid ->
                account.apply { this.zid = zid }
            }
            .flatMapConcat { account ->
                TiebaApi.getInstance()
                    .getUserInfoFlow(account.uid.toLong(), account.bduss, account.sToken)
                    .map { checkNotNull(it.data_?.user) }
                    .map { user ->
                        account.apply {
                            nameShow = user.nameShow
                            portrait = user.portrait
                        }
                    }
                    .catch {
                        emit(account)
                    }
            }
            .onEach { account ->
                if (persist) {
                    AccountUtil.persistAccount(account)
                }
            }
            .flowOn(Dispatchers.IO)
    }
}
