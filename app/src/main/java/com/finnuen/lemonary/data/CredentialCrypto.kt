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

  private fun key(): SecretKey {
    val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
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
    return generator.generateKey()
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
