package com.finnuen.lemonary.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based encryption for Lemonary backups.
 *
 * File layout: magic "LMB1" (4 bytes) + salt (16) + IV (12) + AES-GCM ciphertext.
 * The JSON payload is gzip-compressed before encryption. Pure JCE so it can be
 * unit-tested on the JVM.
 */
object BackupCrypto {
  private val MAGIC = "LMB1".toByteArray(Charsets.US_ASCII)
  private const val SALT_LEN = 16
  private const val IV_LEN = 12
  private const val TAG_BITS = 128
  private const val ITERATIONS = 120_000
  const val MIN_PASSWORD_LENGTH = 8

  private val random = SecureRandom()

  fun isEncrypted(data: ByteArray): Boolean =
    data.size >= MAGIC.size + SALT_LEN + IV_LEN &&
      data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

  fun deriveKey(password: String, salt: ByteArray): SecretKey {
    val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val encoded = factory.generateSecret(spec).encoded
    return SecretKeySpec(encoded, "AES")
  }

  fun encrypt(plainText: String, password: String): ByteArray {
    val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
    return encryptWithKey(plainText, deriveKey(password, salt), salt)
  }

  fun encryptWithKey(plainText: String, key: SecretKey, salt: ByteArray = ByteArray(SALT_LEN)): ByteArray {
    val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
    val compressed = gzip(plainText.toByteArray(Charsets.UTF_8))
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
    val encrypted = cipher.doFinal(compressed)
    return ByteArrayOutputStream().apply {
      write(MAGIC)
      write(salt.copyOf(SALT_LEN).let { if (it.size == SALT_LEN) it else it.copyOf(SALT_LEN) })
      write(iv)
      write(encrypted)
    }.toByteArray()
  }

  fun decrypt(data: ByteArray, password: String): String? {
    if (!isEncrypted(data)) return null
    return runCatching {
      val salt = data.copyOfRange(MAGIC.size, MAGIC.size + SALT_LEN)
      decryptWithKey(data, deriveKey(password, salt))
    }.getOrNull()
  }

  fun decryptWithKey(data: ByteArray, key: SecretKey): String? {
    if (!isEncrypted(data)) return null
    return runCatching {
      val ivStart = MAGIC.size + SALT_LEN
      val iv = data.copyOfRange(ivStart, ivStart + IV_LEN)
      val body = data.copyOfRange(ivStart + IV_LEN, data.size)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
      val compressed = cipher.doFinal(body)
      String(gunzip(compressed), Charsets.UTF_8)
    }.getOrNull()
  }

  private fun gzip(input: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    GZIPOutputStream(out).use { it.write(input) }
    return out.toByteArray()
  }

  private fun gunzip(input: ByteArray): ByteArray =
    GZIPInputStream(ByteArrayInputStream(input)).use { it.readBytes() }
}
