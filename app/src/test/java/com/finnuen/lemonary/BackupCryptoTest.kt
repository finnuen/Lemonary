package com.finnuen.lemonary

import com.finnuen.lemonary.data.BackupCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class BackupCryptoTest {
  @Test
  fun encryptsAndDecryptsWithPassword() {
    val plain = """{"hello":"world","n":123}"""
    val encrypted = BackupCrypto.encrypt(plain, "correct horse battery")
    assertTrue(BackupCrypto.isEncrypted(encrypted))
    assertFalse(String(encrypted, Charsets.ISO_8859_1).contains("hello"))
    assertEquals(plain, BackupCrypto.decrypt(encrypted, "correct horse battery"))
  }

  @Test
  fun rejectsWrongPasswordAndTampering() {
    val encrypted = BackupCrypto.encrypt("secret data", "password-123")
    assertNull(BackupCrypto.decrypt(encrypted, "wrong-password"))
    val tampered = encrypted.copyOf()
    tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0x55).toByte()
    assertNull(BackupCrypto.decrypt(tampered, "password-123"))
  }

  @Test
  fun encryptsAndDecryptsWithRawKeyAndSalt() {
    val salt = ByteArray(16) { (it + 1).toByte() }
    val key = BackupCrypto.deriveKey("password-123", salt)
    val encrypted = BackupCrypto.encryptWithKey("raw key payload", key, salt)
    assertEquals("raw key payload", BackupCrypto.decryptWithKey(encrypted, key))
    val otherKey = SecretKeySpec(ByteArray(32) { 7 }, "AES")
    assertNull(BackupCrypto.decryptWithKey(encrypted, otherKey))
  }
}
