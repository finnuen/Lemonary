package com.finnuen.lemonary.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts saved site logins with an app-private Android Keystore AES-GCM key.
 * Nothing is stored in plaintext in SQLite; only the encrypted base64 string.
 */
object CredentialCrypto {
  private const val KEYSTORE = "AndroidKeyStore"
  private const val ALIAS = "lemonary_login_vault"
  private const val IV_LEN = 12
  @Volatile private var cachedKey: SecretKey? = null

  private fun key(): SecretKey {
    cachedKey?.let { return it }
    synchronized(this) {
      cachedKey?.let { return it }
      val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
      val existing = store.getKey(ALIAS, null) as? SecretKey
      val result = existing ?: run {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
          ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
          .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
          .setKeySize(256)
          .build()
        generator.init(spec)
        generator.generateKey()
      }
      cachedKey = result
      return result
    }
  }

  fun encrypt(plainText: String): String? = runCatching {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key())
    val iv = cipher.iv
    val body = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
    Base64.encodeToString(iv + body, Base64.NO_WRAP)
  }.getOrNull()

  fun decrypt(encoded: String): String? = runCatching {
    val data = Base64.decode(encoded, Base64.NO_WRAP)
    val iv = data.copyOfRange(0, IV_LEN)
    val body = data.copyOfRange(IV_LEN, data.size)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
    String(cipher.doFinal(body), Charsets.UTF_8)
  }.getOrNull()
}
