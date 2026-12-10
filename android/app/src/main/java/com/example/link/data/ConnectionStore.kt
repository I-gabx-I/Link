package com.example.link.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.link.BuildConfig
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ConnectionStore(context: Context) {
    private val prefs = context.getSharedPreferences("guardian_connection", Context.MODE_PRIVATE)

    val installId: String
        get() = prefs.getString(KEY_INSTALL_ID, null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_INSTALL_ID, it).apply() }

    val baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, null) ?: DEFAULT_BASE_URL

    // Copia local de "setup_completed" del servidor: permite abrir el panel sin conexión
    var setupCompleted: Boolean
        get() = prefs.getBoolean(KEY_SETUP_COMPLETED, false)
        set(value) = prefs.edit().putBoolean(KEY_SETUP_COMPLETED, value).apply()

    // Los builds de desarrollo anteriores conservan la clave de local.properties como respaldo.
    val appSecret: String
        get() = prefs.getString(KEY_APP_SECRET, null)
            ?.let { runCatching { decrypt(it) }.getOrNull() }
            ?: BuildConfig.APP_SECRET

    fun saveConnection(address: String, newSecret: String) {
        val encrypted = newSecret.takeIf { it.isNotEmpty() }?.let(::encrypt)
        val editor = prefs.edit().putString(KEY_BASE_URL, address)
        if (encrypted != null) editor.putString(KEY_APP_SECRET, encrypted)
        check(editor.commit()) { "Could not save the connection settings" }
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun encrypt(secret: String): String {
        val key = keyStore().getKey(KEY_ALIAS, null) as? SecretKey ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build())
            }.generateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val body = Base64.encodeToString(cipher.doFinal(secret.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "$iv:$body"
    }

    private fun decrypt(value: String): String {
        val (iv, body) = value.split(':', limit = 2)
        val key = keyStore().getKey(KEY_ALIAS, null) as SecretKey
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        }
        return cipher.doFinal(Base64.decode(body, Base64.NO_WRAP)).toString(Charsets.UTF_8)
    }

    companion object {
        private const val KEY_INSTALL_ID = "install_id"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_APP_SECRET = "encrypted_app_secret"
        private const val KEY_ALIAS = "guardian_connection_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val DEFAULT_BASE_URL = "http://127.0.0.1:8000"
    }
}
