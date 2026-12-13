package com.cleanvault.app.data

import android.content.Context
import android.util.Base64
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object LockCrypto {
    private val MAGIC = "CFENC1".toByteArray(Charsets.US_ASCII) // 6 bytes
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private const val HEADER_SIZE = 6 + SALT_BYTES + IV_BYTES // 34 bytes
    private const val MIN_ENCRYPTED_BYTES = HEADER_SIZE + 16 // header + 16-byte GCM tag

    private val random = SecureRandom()

    fun isEncrypted(bytes: ByteArray): Boolean {
        if (bytes.size < MIN_ENCRYPTED_BYTES) return false
        for (i in MAGIC.indices) {
            if (bytes[i] != MAGIC[i]) return false
        }
        return true
    }

    fun isEncryptedFile(file: File): Boolean {
        if (!file.isFile || file.length() < MIN_ENCRYPTED_BYTES) return false
        return try {
            val header = ByteArray(MAGIC.size)
            file.inputStream().use { input ->
                var read = 0
                while (read < header.size) {
                    val n = input.read(header, read, header.size - read)
                    if (n <= 0) return false
                    read += n
                }
            }
            header.contentEquals(MAGIC)
        } catch (_: Exception) {
            false
        }
    }

    fun generateSaltBase64(): String {
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun hashPin(pin: String, saltBase64: String): String {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val derived = deriveKeyBytes(pin, salt)
        return Base64.encodeToString(derived, Base64.NO_WRAP)
    }

    fun verifyPinHash(pin: String, saltBase64: String, expectedHash: String): Boolean {
        return try {
            val expected = Base64.decode(expectedHash, Base64.NO_WRAP)
            val actual = Base64.decode(hashPin(pin, saltBase64), Base64.NO_WRAP)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    fun encrypt(plainBytes: ByteArray, pin: String): ByteArray {
        if (isEncrypted(plainBytes)) return plainBytes
        val salt = ByteArray(SALT_BYTES)
        val iv = ByteArray(IV_BYTES)
        random.nextBytes(salt)
        random.nextBytes(iv)

        val key = SecretKeySpec(deriveKeyBytes(pin, salt), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        val out = ByteArray(HEADER_SIZE + cipherBytes.size)
        System.arraycopy(MAGIC, 0, out, 0, MAGIC.size)
        System.arraycopy(salt, 0, out, MAGIC.size, SALT_BYTES)
        System.arraycopy(iv, 0, out, MAGIC.size + SALT_BYTES, IV_BYTES)
        System.arraycopy(cipherBytes, 0, out, HEADER_SIZE, cipherBytes.size)
        return out
    }

    fun decrypt(encryptedBytes: ByteArray, pin: String): ByteArray {
        if (!isEncrypted(encryptedBytes)) return encryptedBytes
        val salt = encryptedBytes.copyOfRange(MAGIC.size, MAGIC.size + SALT_BYTES)
        val iv = encryptedBytes.copyOfRange(MAGIC.size + SALT_BYTES, HEADER_SIZE)
        val cipherBytes = encryptedBytes.copyOfRange(HEADER_SIZE, encryptedBytes.size)

        return try {
            val key = SecretKeySpec(deriveKeyBytes(pin, salt), "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(cipherBytes)
        } catch (_: Exception) {
            throw SecurityException("Incorrect PIN")
        }
    }

    fun encryptFileInPlace(file: File, pin: String) {
        val plain = file.readBytes()
        if (isEncrypted(plain)) return
        val encrypted = encrypt(plain, pin)
        replaceFileAtomically(file, encrypted)
    }

    fun decryptFileInPlace(file: File, pin: String) {
        val encrypted = file.readBytes()
        if (!isEncrypted(encrypted)) return
        val plain = decrypt(encrypted, pin)
        replaceFileAtomically(file, plain)
    }

    fun decryptToTempFile(context: Context, doc: VaultDocument, pin: String): File {
        val srcFile = File(doc.filePath)
        if (!srcFile.isFile) throw IllegalStateException("File not found locally")
        val plain = decrypt(srcFile.readBytes(), pin)
        val previewDir = File(context.cacheDir, "unlocked_preview").apply { mkdirs() }
        val ext = when {
            doc.mimeType.contains("pdf", ignoreCase = true) -> "pdf"
            doc.mimeType.contains("text", ignoreCase = true) -> "txt"
            doc.mimeType.contains("png", ignoreCase = true) -> "png"
            doc.mimeType.contains("image", ignoreCase = true) -> "jpg"
            srcFile.extension.isNotBlank() -> srcFile.extension
            else -> "bin"
        }
        val runDir = File(previewDir, "${System.currentTimeMillis()}_${System.nanoTime() % 100000}").apply { mkdirs() }
        val safeBase = VaultRepository.sanitizeFileBaseName(doc.name, ext)
        val outFile = File(runDir, "$safeBase.$ext")
        outFile.writeBytes(plain)
        return outFile
    }

    private fun replaceFileAtomically(target: File, data: ByteArray) {
        val tmp = File(target.parentFile, ".tmp_${target.name}_${System.currentTimeMillis()}")
        tmp.writeBytes(data)
        if (!tmp.renameTo(target)) {
            target.writeBytes(data)
            tmp.delete()
        }
    }

    private fun deriveKeyBytes(pin: String, salt: ByteArray): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        return factory.generateSecret(spec).encoded
    }
}
