package com.finnuen.lemonary.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the auto-backup encryption key wrapped by an Android Keystore key so
 * background work can encrypt backups without prompting. Only this app/install
 * can unwrap it; the user's password is still required to verify disabling.
 */
object BackupKeyStore {
  private const val PREFS = "lemonary_backup_keys"
  private const val KEY_SALT = "auto_salt"
  private const val KEY_WRAPPED = "auto_wrapped_key"
  private const val KEYSTORE = "AndroidKeyStore"
  private const val ALIAS = "lemonary_backup_wrap"
  private const val SALT_LEN = 16
  private const val IV_LEN = 12

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun hasAutoBackupKey(context: Context): Boolean =
    prefs(context).contains(KEY_SALT) && prefs(context).contains(KEY_WRAPPED)

  private fun keystoreKey(): SecretKey {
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

  private fun wrap(raw: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
    val iv = cipher.iv
    val body = cipher.doFinal(raw)
    return iv + body
  }

  private fun unwrap(data: ByteArray): ByteArray? = runCatching {
    val iv = data.copyOfRange(0, IV_LEN)
    val body = data.copyOfRange(IV_LEN, data.size)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, iv))
    cipher.doFinal(body)
  }.getOrNull()

  fun setPassword(context: Context, password: String): Boolean = runCatching {
    val salt = ByteArray(SALT_LEN).also { java.security.SecureRandom().nextBytes(it) }
    val key = BackupCrypto.deriveKey(password, salt)
    val wrapped = wrap(key.encoded)
    prefs(context).edit()
      .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
      .putString(KEY_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP))
      .apply()
    true
  }.getOrDefault(false)

  fun verifyPassword(context: Context, password: String): Boolean {
    val p = prefs(context)
    val saltB64 = p.getString(KEY_SALT, null) ?: return false
    val wrappedB64 = p.getString(KEY_WRAPPED, null) ?: return false
    return runCatching {
      val salt = Base64.decode(saltB64, Base64.NO_WRAP)
      val wrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
      val stored = unwrap(wrapped) ?: return false
      val derived = BackupCrypto.deriveKey(password, salt).encoded
      java.security.MessageDigest.isEqual(stored, derived)
    }.getOrDefault(false)
  }

  fun encryptAutoBackup(context: Context, plainText: String): ByteArray? {
    val p = prefs(context)
    val saltB64 = p.getString(KEY_SALT, null) ?: return null
    val wrappedB64 = p.getString(KEY_WRAPPED, null) ?: return null
    return runCatching {
      val salt = Base64.decode(saltB64, Base64.NO_WRAP)
      val raw = unwrap(Base64.decode(wrappedB64, Base64.NO_WRAP)) ?: return null
      val key = javax.crypto.spec.SecretKeySpec(raw, "AES")
      BackupCrypto.encryptWithKey(plainText, key, salt)
    }.getOrNull()
  }

  fun decryptAutoBackup(context: Context, data: ByteArray): String? {
    val p = prefs(context)
    val wrappedB64 = p.getString(KEY_WRAPPED, null) ?: return null
    return runCatching {
      val raw = unwrap(Base64.decode(wrappedB64, Base64.NO_WRAP)) ?: return null
      val key = javax.crypto.spec.SecretKeySpec(raw, "AES")
      BackupCrypto.decryptWithKey(data, key)
    }.getOrNull()
  }

  fun clear(context: Context) {
    prefs(context).edit().remove(KEY_SALT).remove(KEY_WRAPPED).apply()
  }
}
