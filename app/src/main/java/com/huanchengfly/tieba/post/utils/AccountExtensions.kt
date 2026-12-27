package com.huanchengfly.tieba.post.utils

import com.huanchengfly.tieba.post.models.database.Account

/**
 * Creates an encrypted deep copy of the Account entity, protecting sensitive tokens
 * (bduss, tbs, sToken, cookie, zid).
 */
fun Account.toEncryptedCopy(): Account {
    return copy(
        bduss = AccountSecurityUtil.encrypt(this.bduss),
        tbs = AccountSecurityUtil.encrypt(this.tbs),
        sToken = AccountSecurityUtil.encrypt(this.sToken),
        cookie = AccountSecurityUtil.encrypt(this.cookie),
        zid = this.zid?.let { AccountSecurityUtil.encrypt(it) },
    )
}

/**
 * In-place decrypts sensitive tokens (bduss, tbs, sToken, cookie, zid) of the Account entity.
 */
fun Account.decryptSensitiveFields(): Account {
    this.bduss = AccountSecurityUtil.decrypt(this.bduss)
    this.tbs = AccountSecurityUtil.decrypt(this.tbs)
    this.sToken = AccountSecurityUtil.decrypt(this.sToken)
    this.cookie = AccountSecurityUtil.decrypt(this.cookie)
    this.zid = this.zid?.let { AccountSecurityUtil.decrypt(it) }
    return this
}
