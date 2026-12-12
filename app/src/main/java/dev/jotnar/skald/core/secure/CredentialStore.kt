package dev.jotnar.skald.core.secure

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private val Context.secureStore by preferencesDataStore(name = "secure")

/**
 * Guarda secretos (contraseña del servidor de música, API key, token de refresco de Audiobookshelf)
 * cifrados con una clave AES-256 del Android Keystore que nunca sale del dispositivo.
 * El archivo queda fuera de copias de seguridad (res/xml/data_extraction_rules.xml).
 */
class CredentialStore(private val context: Context) {

    suspend fun put(name: String, value: String) {
        val blob = SecretBox.seal(key(), value)
        context.secureStore.edit { it[stringPreferencesKey(name)] = blob }
    }

    suspend fun get(name: String): String? {
        val blob = context.secureStore.data.first()[stringPreferencesKey(name)] ?: return null
        return SecretBox.open(key(), blob)
    }

    suspend fun remove(name: String) {
        context.secureStore.edit { it.remove(stringPreferencesKey(name)) }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "skald_credentials_v1"

        /** Nombre del secreto de una fuente, p. ej. secret("srv-1", "password"). */
        fun secret(sourceId: String, kind: String) = "$sourceId:$kind"
    }
}
