package com.aideck.mobile.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class CryptoVault(context: Context) {

    private val vaultFile = File(context.filesDir, "aideck_vault.enc")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun loadState(): AppVaultState {
        if (!vaultFile.exists()) return AppVaultState()
        return try {
            val raw = vaultFile.readBytes()
            if (raw.size <= GCM_IV_LEN) return AppVaultState()
            val iv = raw.copyOfRange(0, GCM_IV_LEN)
            val cipherText = raw.copyOfRange(GCM_IV_LEN, raw.size)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(cipherText).toString(Charsets.UTF_8)
            json.decodeFromString<AppVaultState>(plain)
        } catch (_: Exception) {
            AppVaultState()
        }
    }

    fun saveState(state: AppVaultState) {
        val plain = json.encodeToString(state).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain)
        val out = ByteArray(iv.size + cipherText.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(cipherText, 0, out, iv.size, cipherText.size)
        vaultFile.writeBytes(out)
    }

    fun exportEncryptedBackup(state: AppVaultState, passphrase: String): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(GCM_IV_LEN).also { SecureRandom().nextBytes(it) }
        val key = deriveAesKey(passphrase, salt)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val payload = json.encodeToString(state).toByteArray(Charsets.UTF_8)
        val encrypted = cipher.doFinal(payload)

        val header = BACKUP_MAGIC.toByteArray(Charsets.US_ASCII)
        val out = ByteArray(header.size + salt.size + iv.size + encrypted.size)
        var pos = 0
        System.arraycopy(header, 0, out, pos, header.size); pos += header.size
        System.arraycopy(salt, 0, out, pos, salt.size); pos += salt.size
        System.arraycopy(iv, 0, out, pos, iv.size); pos += iv.size
        System.arraycopy(encrypted, 0, out, pos, encrypted.size)
        return out
    }

    fun importEncryptedBackup(bytes: ByteArray, passphrase: String): AppVaultState {
        val headerBytes = BACKUP_MAGIC.toByteArray(Charsets.US_ASCII)
        require(bytes.size > headerBytes.size + 16 + GCM_IV_LEN) { "Invalid backup file" }
        val fileHeader = bytes.copyOfRange(0, headerBytes.size)
        require(fileHeader.contentEquals(headerBytes)) { "Unrecognized backup format" }

        var pos = headerBytes.size
        val salt = bytes.copyOfRange(pos, pos + 16); pos += 16
        val iv = bytes.copyOfRange(pos, pos + GCM_IV_LEN); pos += GCM_IV_LEN
        val encrypted = bytes.copyOfRange(pos, bytes.size)

        val key = deriveAesKey(passphrase, salt)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plain = cipher.doFinal(encrypted).toString(Charsets.UTF_8)
        return json.decodeFromString(plain)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "aideck_master_aes_v1"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val GCM_IV_LEN = 12
        private const val GCM_TAG_BITS = 128
        private const val BACKUP_MAGIC = "AIDECK1"

        private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKey {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val spec = PBEKeySpec(passphrase.toCharArray(), salt, 100_000, 256)
            return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        }

        fun hashPin(pin: String): Pair<String, String> {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val hash = pbkdf2(pin, salt)
            return Base64.encodeToString(salt, Base64.NO_WRAP) to
                Base64.encodeToString(hash, Base64.NO_WRAP)
        }

        fun verifyPin(pin: String, saltB64: String, expectedHashB64: String): Boolean {
            if (saltB64.isBlank() || expectedHashB64.isBlank()) return false
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val expected = Base64.decode(expectedHashB64, Base64.NO_WRAP)
            val actual = pbkdf2(pin, salt)
            return MessageDigest.isEqual(actual, expected)
        }

        private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val spec = PBEKeySpec(pin.toCharArray(), salt, 100_000, 256)
            return factory.generateSecret(spec).encoded
        }
    }
}
