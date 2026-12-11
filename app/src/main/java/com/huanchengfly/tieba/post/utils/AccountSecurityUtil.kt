package com.huanchengfly.tieba.post.utils

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.security.KeyPairGeneratorSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.annotation.VisibleForTesting
import com.huanchengfly.tieba.post.App
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.security.auth.x500.X500Principal

object AccountSecurityUtil {
    private const val TAG = "AccountSecurityUtil"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "tblite_account_master_key"
    private const val LEGACY_RSA_KEY_ALIAS = "tblite_account_rsa_wrap_key"
    private const val LEGACY_PREFS_NAME = "account_security_keystore"
    private const val PREF_WRAPPED_AES_KEY = "wrapped_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val RSA_TRANSFORMATION = "RSA/ECB/PKCS1Padding"
    private const val AES_KEY_SIZE_BYTES = 32
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_LENGTH = 128
    const val ENCRYPTED_PREFIX = "enc:v1:"

    private val keyLock = Any()

    @Volatile
    private var testSecretKey: SecretKey? = null

    @Volatile
    private var cachedLegacyKey: SecretKey? = null

    @VisibleForTesting
    internal fun setTestSecretKeyForTesting(key: SecretKey?) {
        testSecretKey = key
        if (key == null) {
            cachedLegacyKey = null
        }
    }

    private fun getSecretKey(): SecretKey {
        testSecretKey?.let { return it }

        return synchronized(keyLock) {
            testSecretKey?.let { return@synchronized it }

            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> getOrCreateKeyStoreAesKey()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP -> getOrCreateLegacyWrappedAesKey()
                else -> throw SecurityException(
                    "AndroidKeyStore is unavailable (SDK_INT=${Build.VERSION.SDK_INT}); refusing to use insecure fallback key"
                )
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun getOrCreateKeyStoreAesKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(KEY_ALIAS)) {
                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE
                )
                val keyGenSpec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(keyGenSpec)
                keyGenerator.generateKey()
            }
            (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)
                ?: throw SecurityException("AndroidKeyStore returned null or non-SecretKey for $KEY_ALIAS")
        } catch (e: SecurityException) {
            throw e
        } catch (e: Throwable) {
            throw SecurityException("Failed to obtain AndroidKeyStore AES key", e)
        }
    }

    private fun getOrCreateLegacyWrappedAesKey(): SecretKey {
        cachedLegacyKey?.let { return it }

        return try {
            val context = runCatching {
                if (App.isInitialized) App.INSTANCE.applicationContext else null
            }.getOrNull()
                ?: throw SecurityException("Application context is unavailable for legacy keystore")

            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(LEGACY_RSA_KEY_ALIAS)) {
                val start = Calendar.getInstance()
                val end = Calendar.getInstance().apply { add(Calendar.YEAR, 25) }
                @Suppress("DEPRECATION")
                val spec = KeyPairGeneratorSpec.Builder(context)
                    .setAlias(LEGACY_RSA_KEY_ALIAS)
                    .setSubject(X500Principal("CN=$LEGACY_RSA_KEY_ALIAS"))
                    .setSerialNumber(BigInteger.ONE)
                    .setStartDate(start.time)
                    .setEndDate(end.time)
                    .setKeySize(2048)
                    .build()
                val keyPairGenerator = KeyPairGenerator.getInstance("RSA", ANDROID_KEYSTORE)
                keyPairGenerator.initialize(spec)
                keyPairGenerator.generateKeyPair()
            }

            val prefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            val wrappedBase64 = prefs.getString(PREF_WRAPPED_AES_KEY, null)
            val keyBytes = if (!wrappedBase64.isNullOrEmpty()) {
                val privateKeyEntry = keyStore.getEntry(LEGACY_RSA_KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
                    ?: throw SecurityException("Legacy RSA private key entry missing")
                val unwrapCipher = Cipher.getInstance(RSA_TRANSFORMATION)
                unwrapCipher.init(Cipher.DECRYPT_MODE, privateKeyEntry.privateKey)
                val unwrapped = unwrapCipher.doFinal(decodeBase64(wrappedBase64))
                if (unwrapped.size != AES_KEY_SIZE_BYTES) {
                    throw SecurityException("Unwrapped legacy AES key has invalid length: ${unwrapped.size}")
                }
                unwrapped
            } else {
                val generated = ByteArray(AES_KEY_SIZE_BYTES).also { SecureRandom().nextBytes(it) }
                val publicKey = keyStore.getCertificate(LEGACY_RSA_KEY_ALIAS)?.publicKey
                    ?: throw SecurityException("Legacy RSA public key missing")
                val wrapCipher = Cipher.getInstance(RSA_TRANSFORMATION)
                wrapCipher.init(Cipher.ENCRYPT_MODE, publicKey)
                val wrapped = wrapCipher.doFinal(generated)
                val saved = prefs.edit()
                    .putString(PREF_WRAPPED_AES_KEY, encodeBase64(wrapped))
                    .commit()
                if (!saved) {
                    throw SecurityException("Failed to persist wrapped legacy AES key")
                }
                generated
            }

            SecretKeySpec(keyBytes, "AES").also { cachedLegacyKey = it }
        } catch (e: SecurityException) {
            throw e
        } catch (e: Throwable) {
            throw SecurityException("Failed to obtain legacy RSA-wrapped AES key", e)
        }
    }

    @SuppressLint("NewApi")
    private fun encodeBase64(bytes: ByteArray): String {
        return runCatching {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }.getOrElse {
            java.util.Base64.getEncoder().encodeToString(bytes)
        }
    }

    @SuppressLint("NewApi")
    private fun decodeBase64(str: String): ByteArray {
        return runCatching {
            android.util.Base64.decode(str, android.util.Base64.NO_WRAP)
        }.getOrElse {
            java.util.Base64.getDecoder().decode(str)
        }
    }

    fun isPlaintext(value: String?): Boolean {
        return !value.isNullOrBlank() && !value.startsWith(ENCRYPTED_PREFIX)
    }

    fun encrypt(plaintext: String?): String {
        if (plaintext.isNullOrEmpty()) return ""
        if (plaintext.startsWith(ENCRYPTED_PREFIX)) return plaintext

        return try {
            val key = getSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv?.takeIf { it.size == GCM_IV_LENGTH }
                ?: throw SecurityException("AES/GCM cipher failed to generate a valid IV")
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + ciphertext.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
            ENCRYPTED_PREFIX + encodeBase64(combined)
        } catch (e: SecurityException) {
            throw e
        } catch (e: Throwable) {
            throw SecurityException("Failed to encrypt sensitive account field", e)
        }
    }

    fun decrypt(encryptedString: String?): String {
        if (encryptedString.isNullOrEmpty()) return ""
        if (!encryptedString.startsWith(ENCRYPTED_PREFIX)) {
            // Legacy plaintext format, return as-is for backward compatibility
            return encryptedString
        }

        return runCatching {
            val base64Payload = encryptedString.removePrefix(ENCRYPTED_PREFIX)
            val combined = decodeBase64(base64Payload)
            if (combined.size <= GCM_IV_LENGTH) {
                throw SecurityException("Encrypted payload too short")
            }

            val iv = ByteArray(GCM_IV_LENGTH)
            val ciphertextLength = combined.size - GCM_IV_LENGTH
            val ciphertext = ByteArray(ciphertextLength)
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH)
            System.arraycopy(combined, GCM_IV_LENGTH, ciphertext, 0, ciphertextLength)

            val key = getSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)
            val decryptedBytes = cipher.doFinal(ciphertext)
            String(decryptedBytes, Charsets.UTF_8)
        }.getOrElse { e ->
            runCatching { Log.e(TAG, "Failed to decrypt account field", e) }
            ""
        }
    }
}
