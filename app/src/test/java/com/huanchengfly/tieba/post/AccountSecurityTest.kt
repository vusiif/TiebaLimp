package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.models.database.Account
import com.huanchengfly.tieba.post.utils.AccountSecurityUtil
import com.huanchengfly.tieba.post.utils.decryptSensitiveFields
import com.huanchengfly.tieba.post.utils.toEncryptedCopy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import javax.crypto.KeyGenerator

class AccountSecurityTest {

    @Before
    fun setUp() {
        val keyGenerator = KeyGenerator.getInstance("AES").apply { init(256) }
        AccountSecurityUtil.setTestSecretKeyForTesting(keyGenerator.generateKey())
    }

    @After
    fun tearDown() {
        AccountSecurityUtil.setTestSecretKeyForTesting(null)
    }

    @Test
    fun encryptAndDecrypt_roundTripPreservesContent() {
        val original = "BDUSS_SECRET_TOKEN_EXAMPLE_1234567890abcdef"
        val encrypted = AccountSecurityUtil.encrypt(original)

        assertNotEquals(original, encrypted)
        assertTrue(encrypted.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))

        val decrypted = AccountSecurityUtil.decrypt(encrypted)
        assertEquals(original, decrypted)
    }

    @Test
    fun encrypt_emptyOrBlank_handlesGracefully() {
        assertEquals("", AccountSecurityUtil.encrypt(""))
        assertEquals("", AccountSecurityUtil.encrypt(null))
        assertEquals("", AccountSecurityUtil.decrypt(""))
        assertEquals("", AccountSecurityUtil.decrypt(null))
    }

    @Test
    fun encrypt_idempotent_avoidsDoubleEncryption() {
        val original = "MY_STOKEN_VALUE"
        val once = AccountSecurityUtil.encrypt(original)
        val twice = AccountSecurityUtil.encrypt(once)

        assertEquals(once, twice)
        assertEquals(original, AccountSecurityUtil.decrypt(twice))
    }

    @Test
    fun decrypt_legacyPlaintext_returnsAsIsForBackwardCompatibility() {
        val legacyPlaintext = "raw_legacy_bduss_from_older_version"
        val result = AccountSecurityUtil.decrypt(legacyPlaintext)

        assertEquals(legacyPlaintext, result)
    }

    @Test
    fun isPlaintext_identifiesPlaintextVersusEncrypted() {
        assertTrue(AccountSecurityUtil.isPlaintext("regular_plaintext_token"))
        assertFalse(AccountSecurityUtil.isPlaintext(AccountSecurityUtil.encrypt("some_token")))
        assertFalse(AccountSecurityUtil.isPlaintext(""))
        assertFalse(AccountSecurityUtil.isPlaintext(null))
    }

    @Test
    fun encrypt_withoutAvailableKey_failsClosedWithSecurityException() {
        AccountSecurityUtil.setTestSecretKeyForTesting(null)
        try {
            AccountSecurityUtil.encrypt("sensitive_bduss_should_never_return_plaintext")
            fail("Expected SecurityException when no encryption key is available")
        } catch (_: SecurityException) {
            // Expected fail-closed behavior
        }
    }

    @Test
    fun decrypt_corruptedCiphertext_returnsEmptyString() {
        val corrupted = "${AccountSecurityUtil.ENCRYPTED_PREFIX}not_valid_ciphertext"
        assertEquals("", AccountSecurityUtil.decrypt(corrupted))
    }

    @Test
    fun accountExtensions_encryptAndDecryptIncludesTbsAndZid() {
        val account = Account(
            uid = "20001",
            name = "SecurityTester",
            bduss = "secret_bduss_value",
            tbs = "secret_tbs_value",
            sToken = "secret_stoken_value",
            cookie = "BDUSS=secret_bduss_value; STOKEN=secret_stoken_value",
            zid = "secret_zid_value",
        )

        val encrypted = account.toEncryptedCopy()
        assertTrue(encrypted.bduss.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertTrue(encrypted.tbs.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertTrue(encrypted.sToken.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertTrue(encrypted.cookie.startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertTrue(encrypted.zid.orEmpty().startsWith(AccountSecurityUtil.ENCRYPTED_PREFIX))
        assertNotEquals("secret_tbs_value", encrypted.tbs)
        assertNotEquals("secret_zid_value", encrypted.zid)

        val decrypted = encrypted.decryptSensitiveFields()
        assertEquals("secret_bduss_value", decrypted.bduss)
        assertEquals("secret_tbs_value", decrypted.tbs)
        assertEquals("secret_stoken_value", decrypted.sToken)
        assertEquals("BDUSS=secret_bduss_value; STOKEN=secret_stoken_value", decrypted.cookie)
        assertEquals("secret_zid_value", decrypted.zid)

        val nullZidEncrypted = account.copy(zid = null).toEncryptedCopy()
        assertNull(nullZidEncrypted.zid)
        assertNull(nullZidEncrypted.decryptSensitiveFields().zid)
    }

    @Test
    fun accountToString_redactsAllSensitiveFields() {
        val account = Account(
            uid = "30001",
            name = "VisibleUser",
            bduss = "SENTINEL_BDUSS_SECRET",
            tbs = "SENTINEL_TBS_SECRET",
            sToken = "SENTINEL_STOKEN_SECRET",
            cookie = "SENTINEL_COOKIE_SECRET",
            zid = "SENTINEL_ZID_SECRET",
        )

        val rendered = account.toString()
        assertTrue(rendered.contains("uid=30001"))
        assertTrue(rendered.contains("name=VisibleUser"))
        assertTrue(rendered.contains("<redacted>"))
        assertFalse(rendered.contains("SENTINEL_BDUSS_SECRET"))
        assertFalse(rendered.contains("SENTINEL_TBS_SECRET"))
        assertFalse(rendered.contains("SENTINEL_STOKEN_SECRET"))
        assertFalse(rendered.contains("SENTINEL_COOKIE_SECRET"))
        assertFalse(rendered.contains("SENTINEL_ZID_SECRET"))
    }
}
