package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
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
 * F18 + v1.11 (A3/A12/A14): Manages Android Keystore DB key wrapping, BiometricPrompt/device-lock authentication,
 * and AES-256-GCM PBKDF2 (600,000 iter, 1 MB streaming chunks) encryption for exported ZIP backups.
 */
object CryptoVaultManager {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "signal_logger_master_aes_v1"
    const val PREFS_NAME = "signal_logger_crypto_vault"
    private const val PREF_WRAPPED_DB_KEY = "wrapped_db_key_b64"
    private const val PREF_WRAPPED_DB_IV = "wrapped_db_iv_b64"

    private val ENCRYPTED_ARCHIVE_MAGIC_V1 = byteArrayOf('S'.code.toByte(), 'G'.code.toByte(), 'L'.code.toByte(), 'E'.code.toByte(), 0x01)
    private val ENCRYPTED_ARCHIVE_MAGIC_V2 = byteArrayOf('S'.code.toByte(), 'G'.code.toByte(), 'L'.code.toByte(), 'E'.code.toByte(), 0x02)
    private const val PBKDF2_ITERATIONS_V1 = 120_000
    const val PBKDF2_ITERATIONS_V2 = 600_000
    private const val SALT_LEN = 16
    private const val GCM_IV_LEN = 12
    private const val V2_IV_PREFIX_LEN = 8
    private const val GCM_TAG_BITS = 128
    const val STREAM_CHUNK_BYTES = 1_048_576 // 1 MiB
    const val MIN_BACKUP_PASSWORD_LEN = 8
    private const val MAX_LEGACY_STREAM_BYTES = 512L * 1024L * 1024L
    private const val MAX_PLAIN_STREAM_BYTES = 2L * 1024L * 1024L * 1024L

    enum class PasswordStrength {
        EMPTY,
        TOO_SHORT,
        WEAK,
        MEDIUM,
        STRONG
    }

    fun evaluatePasswordStrength(password: String): PasswordStrength {
        if (password.isEmpty()) return PasswordStrength.EMPTY
        if (password.length < MIN_BACKUP_PASSWORD_LEN) return PasswordStrength.TOO_SHORT
        var classes = 0
        if (password.any { it.isLowerCase() }) classes++
        if (password.any { it.isUpperCase() }) classes++
        if (password.any { it.isDigit() }) classes++
        if (password.any { !it.isLetterOrDigit() }) classes++
        return when {
            password.length >= 12 && classes >= 3 -> PasswordStrength.STRONG
            classes >= 2 -> PasswordStrength.MEDIUM
            else -> PasswordStrength.WEAK
        }
    }

    fun isEncryptedBackupStream(prefix: ByteArray): Boolean {
        if (prefix.size < ENCRYPTED_ARCHIVE_MAGIC_V1.size) return false
        val isV1 = ENCRYPTED_ARCHIVE_MAGIC_V1.indices.all { prefix[it] == ENCRYPTED_ARCHIVE_MAGIC_V1[it] }
        val isV2 = ENCRYPTED_ARCHIVE_MAGIC_V2.indices.all { prefix[it] == ENCRYPTED_ARCHIVE_MAGIC_V2[it] }
        return isV1 || isV2
    }

    private fun isV2Header(prefix: ByteArray): Boolean {
        if (prefix.size < ENCRYPTED_ARCHIVE_MAGIC_V2.size) return false
        return ENCRYPTED_ARCHIVE_MAGIC_V2.indices.all { prefix[it] == ENCRYPTED_ARCHIVE_MAGIC_V2[it] }
    }

    fun encryptArchiveBytes(plainZipBytes: ByteArray, password: String): ByteArray {
        require(password.isNotEmpty()) { "Password must not be empty" }
        val out = ByteArrayOutputStream(plainZipBytes.size + 128)
        encryptArchiveStream(ByteArrayInputStream(plainZipBytes), out, password)
        return out.toByteArray()
    }

    fun decryptArchiveBytes(encryptedBytes: ByteArray, password: String): ByteArray {
        require(encryptedBytes.size >= ENCRYPTED_ARCHIVE_MAGIC_V1.size) { "Invalid encrypted backup archive" }
        require(isEncryptedBackupStream(encryptedBytes)) { "Not a GNSS & Net Logger encrypted archive" }
        require(password.isNotEmpty()) { "Password required for encrypted backup" }
        val out = ByteArrayOutputStream(encryptedBytes.size)
        decryptArchiveStream(ByteArrayInputStream(encryptedBytes), out, password)
        return out.toByteArray()
    }

    fun writeArchiveAuto(plainZipBytes: ByteArray, password: String?, outputStream: OutputStream) {
        writeArchiveStreamAuto(ByteArrayInputStream(plainZipBytes), password, outputStream)
    }

    fun writeArchiveStreamAuto(input: InputStream, password: String?, outputStream: OutputStream) {
        if (!password.isNullOrEmpty()) {
            encryptArchiveStream(input, outputStream, password)
        } else {
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                outputStream.write(buf, 0, n)
            }
            outputStream.flush()
        }
    }

    fun readArchiveBytes(inputStream: InputStream, password: String?): ByteArray {
        val out = ByteArrayOutputStream()
        readArchiveToStream(inputStream, out, password)
        return out.toByteArray()
    }

    fun readArchiveToFile(inputStream: InputStream, outFile: File, password: String?) {
        FileOutputStream(outFile).use { fos ->
            readArchiveToStream(inputStream, fos, password)
        }
    }

    fun readArchiveToStream(inputStream: InputStream, output: OutputStream, password: String?) {
        val pb = PushbackInputStream(BufferedInputStream(inputStream, 64 * 1024), 8)
        val prefix = ByteArray(5)
        var readPrefix = 0
        while (readPrefix < prefix.size) {
            val r = pb.read(prefix, readPrefix, prefix.size - readPrefix)
            if (r < 0) break
            readPrefix += r
        }
        if (readPrefix > 0) {
            pb.unread(prefix, 0, readPrefix)
        }

        if (readPrefix >= 5 && isEncryptedBackupStream(prefix)) {
            if (password.isNullOrEmpty()) {
                throw SecurityException("ENCRYPTED_BACKUP_NEEDS_PASSWORD")
            }
            decryptArchiveStream(pb, output, password)
        } else {
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = pb.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_PLAIN_STREAM_BYTES) {
                    throw SecurityException("Backup stream exceeds maximum supported size")
                }
                output.write(buf, 0, n)
            }
            output.flush()
        }
    }

    fun encryptArchiveStream(
        input: InputStream,
        output: OutputStream,
        password: String,
        iterations: Int = PBKDF2_ITERATIONS_V2,
        chunkSize: Int = STREAM_CHUNK_BYTES
    ) {
        require(password.isNotEmpty()) { "Password must not be empty" }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
        val ivPrefix = ByteArray(V2_IV_PREFIX_LEN).also { rng.nextBytes(it) }
        val key = deriveAes256Key(password, salt, iterations)

        val dos = DataOutputStream(output)
        dos.write(ENCRYPTED_ARCHIVE_MAGIC_V2)
        dos.writeInt(iterations)
        dos.write(salt)
        dos.write(ivPrefix)
        dos.writeInt(chunkSize)

        val buf = ByteArray(chunkSize)
        var chunkIndex = 0
        var nextByte = input.read()
        while (true) {
            var filled = 0
            if (nextByte != -1) {
                buf[filled++] = nextByte.toByte()
                while (filled < chunkSize) {
                    val r = input.read(buf, filled, chunkSize - filled)
                    if (r < 0) break
                    filled += r
                }
                nextByte = if (filled == chunkSize) input.read() else -1
            }
            val isLast = (nextByte == -1)
            val iv = buildChunkIv(ivPrefix, chunkIndex)
            val aad = buildChunkAad(chunkIndex, isLast)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            val encryptedChunk = cipher.doFinal(buf, 0, filled)

            dos.writeInt(chunkIndex)
            dos.writeByte(if (isLast) 1 else 0)
            dos.writeInt(encryptedChunk.size)
            dos.write(encryptedChunk)

            if (isLast) break
            chunkIndex++
        }
        dos.flush()
    }

    fun decryptArchiveStream(input: InputStream, output: OutputStream, password: String) {
        require(password.isNotEmpty()) { "Password required for encrypted backup" }
        val dis = DataInputStream(BufferedInputStream(input, 64 * 1024))
        val magic = ByteArray(5)
        dis.readFully(magic)
        if (!isEncryptedBackupStream(magic)) {
            throw IllegalArgumentException("Not a GNSS & Net Logger encrypted archive")
        }

        if (!isV2Header(magic)) {
            // Legacy v1 format: 16B salt + 12B IV + single GCM blob (120k PBKDF2)
            val salt = ByteArray(SALT_LEN)
            val iv = ByteArray(GCM_IV_LEN)
            dis.readFully(salt)
            dis.readFully(iv)
            val cipherBytesOut = ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            var total = 0L
            while (true) {
                val n = dis.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_LEGACY_STREAM_BYTES) {
                    throw SecurityException("Legacy encrypted archive too large")
                }
                cipherBytesOut.write(buf, 0, n)
            }
            val key = deriveAes256Key(password, salt, PBKDF2_ITERATIONS_V1)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(cipherBytesOut.toByteArray())
            output.write(plain)
            output.flush()
            return
        }

        // V2 streaming chunked format
        val iterations = dis.readInt()
        if (iterations !in 10_000..5_000_000) {
            throw SecurityException("Unsupported PBKDF2 iteration count: $iterations")
        }
        val salt = ByteArray(SALT_LEN)
        val ivPrefix = ByteArray(V2_IV_PREFIX_LEN)
        dis.readFully(salt)
        dis.readFully(ivPrefix)
        val declaredChunkSize = dis.readInt()
        if (declaredChunkSize <= 0 || declaredChunkSize > 16 * 1024 * 1024) {
            throw SecurityException("Invalid chunk size: $declaredChunkSize")
        }

        val key = deriveAes256Key(password, salt, iterations)
        var expectedIndex = 0
        var seenLast = false
        while (!seenLast) {
            val chunkIndex = try {
                dis.readInt()
            } catch (_: EOFException) {
                throw SecurityException("Truncated encrypted archive (missing final chunk)")
            }
            if (chunkIndex != expectedIndex) {
                throw SecurityException("Corrupt chunk sequence: expected $expectedIndex, got $chunkIndex")
            }
            val isLastByte = dis.readUnsignedByte()
            val isLast = when (isLastByte) {
                0 -> false
                1 -> true
                else -> throw SecurityException("Invalid chunk terminator flag")
            }
            val cipherLen = dis.readInt()
            if (cipherLen < 16 || cipherLen > declaredChunkSize + 1024) {
                throw SecurityException("Invalid encrypted chunk length: $cipherLen")
            }
            val cipherChunk = ByteArray(cipherLen)
            dis.readFully(cipherChunk)

            val iv = buildChunkIv(ivPrefix, chunkIndex)
            val aad = buildChunkAad(chunkIndex, isLast)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            val plainChunk = cipher.doFinal(cipherChunk)
            output.write(plainChunk)

            expectedIndex++
            seenLast = isLast
        }
        output.flush()
    }

    private fun buildChunkIv(ivPrefix: ByteArray, chunkIndex: Int): ByteArray {
        val iv = ByteArray(GCM_IV_LEN)
        System.arraycopy(ivPrefix, 0, iv, 0, V2_IV_PREFIX_LEN)
        iv[8] = ((chunkIndex ushr 24) and 0xFF).toByte()
        iv[9] = ((chunkIndex ushr 16) and 0xFF).toByte()
        iv[10] = ((chunkIndex ushr 8) and 0xFF).toByte()
        iv[11] = (chunkIndex and 0xFF).toByte()
        return iv
    }

    private fun buildChunkAad(chunkIndex: Int, isLast: Boolean): ByteArray {
        val aad = ByteArray(ENCRYPTED_ARCHIVE_MAGIC_V2.size + 5)
        System.arraycopy(ENCRYPTED_ARCHIVE_MAGIC_V2, 0, aad, 0, ENCRYPTED_ARCHIVE_MAGIC_V2.size)
        val o = ENCRYPTED_ARCHIVE_MAGIC_V2.size
        aad[o] = ((chunkIndex ushr 24) and 0xFF).toByte()
        aad[o + 1] = ((chunkIndex ushr 16) and 0xFF).toByte()
        aad[o + 2] = ((chunkIndex ushr 8) and 0xFF).toByte()
        aad[o + 3] = (chunkIndex and 0xFF).toByte()
        aad[o + 4] = if (isLast) 1 else 0
        return aad
    }

    private fun deriveAes256Key(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun getExistingKeystoreKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            ks.getKey(KEY_ALIAS, null) as? SecretKey
        } catch (_: Throwable) {
            null
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        getExistingKeystoreKey()?.let { return it }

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

    fun getExistingDbPassphrase(context: Context): ByteArray? {
        return try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val wrappedB64 = prefs.getString(PREF_WRAPPED_DB_KEY, null) ?: return null
            val ivB64 = prefs.getString(PREF_WRAPPED_DB_IV, null) ?: return null
            if (wrappedB64.isBlank() || ivB64.isBlank()) return null
            val masterKey = getExistingKeystoreKey() ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(Base64.decode(wrappedB64, Base64.NO_WRAP))
        } catch (_: Throwable) {
            null
        }
    }

    fun getOrCreateDbPassphrase(context: Context): ByteArray? {
        return try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val wrappedB64 = prefs.getString(PREF_WRAPPED_DB_KEY, null)
            val ivB64 = prefs.getString(PREF_WRAPPED_DB_IV, null)

            if (!wrappedB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
                return getExistingDbPassphrase(context)
            }

            val masterKey = getOrCreateKeystoreKey()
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

    fun clearDbPassphrase(context: Context) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        } catch (_: Throwable) {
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

    fun isDeviceSecure(context: Context): Boolean {
        return try {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.isDeviceSecure == true
        } catch (_: Throwable) {
            false
        }
    }

    @Suppress("DEPRECATION")
    fun createConfirmDeviceCredentialIntent(
        context: Context,
        title: String,
        subtitle: String
    ): Intent? {
        return try {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
            if (!km.isDeviceSecure) return null
            km.createConfirmDeviceCredentialIntent(title, subtitle)
        } catch (_: Throwable) {
            null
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
