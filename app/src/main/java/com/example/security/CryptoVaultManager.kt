package com.example.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * F18: Manages Android Keystore DB key wrapping, BiometricPrompt authentication,
 * and AES-256-GCM PBKDF2 encryption for exported ZIP backups.
 */
object CryptoVaultManager {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "signal_logger_master_aes_v1"
    private const val PREFS_NAME = "signal_logger_crypto_vault"
    private const val PREF_WRAPPED_DB_KEY = "wrapped_db_key_b64"
    private const val PREF_WRAPPED_DB_IV = "wrapped_db_iv_b64"

    private val ENCRYPTED_ARCHIVE_MAGIC = byteArrayOf('S'.code.toByte(), 'G'.code.toByte(), 'L'.code.toByte(), 'E'.code.toByte(), 0x01)
    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_LEN = 16
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128

    fun isEncryptedBackupStream(prefix: ByteArray): Boolean {
        if (prefix.size < ENCRYPTED_ARCHIVE_MAGIC.size) return false
        return ENCRYPTED_ARCHIVE_MAGIC.indices.all { prefix[it] == ENCRYPTED_ARCHIVE_MAGIC[it] }
    }

    fun encryptArchiveBytes(plainZipBytes: ByteArray, password: String): ByteArray {
        require(password.isNotEmpty()) { "Password must not be empty" }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
        val iv = ByteArray(GCM_IV_LEN).also { rng.nextBytes(it) }
        val key = deriveAes256Key(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainZipBytes)

        val out = ByteArrayOutputStream(ENCRYPTED_ARCHIVE_MAGIC.size + SALT_LEN + GCM_IV_LEN + ciphertext.size)
        out.write(ENCRYPTED_ARCHIVE_MAGIC)
        out.write(salt)
        out.write(iv)
        out.write(ciphertext)
        return out.toByteArray()
    }

    fun decryptArchiveBytes(encryptedBytes: ByteArray, password: String): ByteArray {
        val headerSize = ENCRYPTED_ARCHIVE_MAGIC.size + SALT_LEN + GCM_IV_LEN
        require(encryptedBytes.size > headerSize) { "Invalid encrypted backup archive" }
        require(isEncryptedBackupStream(encryptedBytes)) { "Not a SignalLogger encrypted archive" }
        require(password.isNotEmpty()) { "Password required for encrypted backup" }

        val saltStart = ENCRYPTED_ARCHIVE_MAGIC.size
        val ivStart = saltStart + SALT_LEN
        val dataStart = ivStart + GCM_IV_LEN

        val salt = encryptedBytes.copyOfRange(saltStart, ivStart)
        val iv = encryptedBytes.copyOfRange(ivStart, dataStart)
        val ciphertext = encryptedBytes.copyOfRange(dataStart, encryptedBytes.size)
        val key = deriveAes256Key(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun writeArchiveAuto(plainZipBytes: ByteArray, password: String?, outputStream: OutputStream) {
        val payload = if (!password.isNullOrEmpty()) {
            encryptArchiveBytes(plainZipBytes, password)
        } else {
            plainZipBytes
        }
        outputStream.write(payload)
        outputStream.flush()
    }

    fun readArchiveBytes(inputStream: InputStream, password: String?): ByteArray {
        val raw = inputStream.readBytes()
        return if (isEncryptedBackupStream(raw)) {
            if (password.isNullOrEmpty()) {
                throw SecurityException("ENCRYPTED_BACKUP_NEEDS_PASSWORD")
            }
            decryptArchiveBytes(raw, password)
        } else {
            raw
        }
    }

    private fun deriveAes256Key(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun getOrCreateDbPassphrase(context: Context): ByteArray? {
        return try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val wrappedB64 = prefs.getString(PREF_WRAPPED_DB_KEY, null)
            val ivB64 = prefs.getString(PREF_WRAPPED_DB_IV, null)
            val masterKey = getOrCreateKeystoreKey()

            if (!wrappedB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                val rawPass = cipher.doFinal(Base64.decode(wrappedB64, Base64.NO_WRAP))
                return rawPass
            }

            val secretBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            // Convert to hex char bytes for SQLCipher compatibility
            val hexChars = secretBytes.joinToString("") { "%02x".format(it) }.toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, masterKey)
            val encrypted = cipher.doFinal(hexChars)
            prefs.edit()
                .putString(PREF_WRAPPED_DB_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(PREF_WRAPPED_DB_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .apply()
            hexChars
        } catch (_: Throwable) {
            null
        }
    }

    fun canUseBiometrics(context: Context): Boolean {
        return try {
            val bm = BiometricManager.from(context)
            val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            } else {
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            }
            bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Throwable) {
            false
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeText: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        onError(errString.toString())
                    }
                }
            )
            val infoBuilder = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                infoBuilder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                infoBuilder.setNegativeButtonText(negativeText)
            }
            prompt.authenticate(infoBuilder.build())
        } catch (t: Throwable) {
            onError(t.message ?: "Biometric unavailable")
        }
    }
}
