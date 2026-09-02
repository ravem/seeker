package com.seeker.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import java.io.File
import javax.crypto.AEADBadTagException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gestisce le credenziali sensibili (API key, password) in modo sicuro
 * usando EncryptedSharedPreferences (AES-256 GCM).
 *
 * I dati vengono crittografati con una chiave master protetta dall'Android KeyStore,
 * quindi non estraibili neppure con backup o accesso fisico al file system.
 *
 * Se il file delle preferenze risulta corrotto (es. dopo reinstallazione o cambio
 * signing key), viene automaticamente eliminato e ricreato da capo.
 */
@Singleton
class SecurePreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences by lazy {
        try {
            createEncryptedPrefs()
        } catch (e: AEADBadTagException) {
            // File preferenze corrotto o chiave KeyStore non valida
            // Elimina il file corrotto e ricrea
            android.util.Log.w("SeekerSecurePrefs", "Preferenze crittografate corrotte, ricreazione: ${e.message}")
            deletePrefsFile()
            createEncryptedPrefs()
        } catch (e: Exception) {
            // Altri errori: tenta la ricreazione
            android.util.Log.w("SeekerSecurePrefs", "Errore inizializzazione preferenze, ricreazione: ${e.message}")
            try {
                deletePrefsFile()
                createEncryptedPrefs()
            } catch (e2: Exception) {
                android.util.Log.e("SeekerSecurePrefs", "Impossibile ricreare le preferenze: ${e2.message}")
                throw e2
            }
        }
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            "seeker_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    /**
     * Elimina il file delle preferenze crittografate.
     * Il file si trova in /data/data/<package>/shared_prefs/seeker_secure_prefs.xml
     */
    private fun deletePrefsFile() {
        try {
            val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
            val prefsFile = File(prefsDir, "seeker_secure_prefs.xml")
            if (prefsFile.exists()) {
                prefsFile.delete()
                android.util.Log.i("SeekerSecurePrefs", "File preferenze corrotto eliminato")
            }
            // Elimina anche eventuali backup
            val backupFile = File(prefsDir, "seeker_secure_prefs.xml.bak")
            if (backupFile.exists()) {
                backupFile.delete()
            }
        } catch (e: Exception) {
            android.util.Log.e("SeekerSecurePrefs", "Errore cancellazione file preferenze: ${e.message}")
        }
    }

    // ── Lettura/Scrittura ──

    private fun get(key: String): String = prefs.getString(key, "") ?: ""
    private fun set(key: String, value: String) = prefs.edit().putString(key, value).apply()
    private fun remove(key: String) = prefs.edit().remove(key).apply()

    /**
     * Flow che emette il valore corrente e si aggiorna sui cambiamenti.
     */
    private fun observe(key: String): Flow<String> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
            if (k == key) trySend(get(key))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(get(key))
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.flowOn(Dispatchers.IO)

    // ── Meraki ──

    companion object {
        private const val KEY_MERAKI_API_KEY = "meraki_api_key"
        private const val KEY_MERAKI_ORG_ID = "meraki_org_id"
        private const val KEY_UNIFI_URL = "unifi_url"
        private const val KEY_UNIFI_USERNAME = "unifi_username"
        private const val KEY_UNIFI_PASSWORD = "unifi_password"
        private const val KEY_OMADA_URL = "omada_url"
        private const val KEY_OMADA_USERNAME = "omada_username"
        private const val KEY_OMADA_PASSWORD = "omada_password"
        private const val KEY_OMADA_AUTH_MODE = "omada_auth_mode"
        private const val KEY_OMADA_APP_ID = "omada_app_id"
        private const val KEY_OMADA_APP_SECRET = "omada_app_secret"
        private const val KEY_OMADA_OMADAC_ID = "omada_omadac_id"
    }

    val merakiApiKey: Flow<String> get() = observe(KEY_MERAKI_API_KEY)
    val merakiOrgId: Flow<String> get() = observe(KEY_MERAKI_ORG_ID)
    val unifiUrl: Flow<String> get() = observe(KEY_UNIFI_URL)
    val unifiUsername: Flow<String> get() = observe(KEY_UNIFI_USERNAME)
    val unifiPassword: Flow<String> get() = observe(KEY_UNIFI_PASSWORD)
    val omadaUrl: Flow<String> get() = observe(KEY_OMADA_URL)
    val omadaUsername: Flow<String> get() = observe(KEY_OMADA_USERNAME)
    val omadaPassword: Flow<String> get() = observe(KEY_OMADA_PASSWORD)
    val omadaAuthMode: Flow<String> get() = observe(KEY_OMADA_AUTH_MODE)
    val omadaAppId: Flow<String> get() = observe(KEY_OMADA_APP_ID)
    val omadaAppSecret: Flow<String> get() = observe(KEY_OMADA_APP_SECRET)
    val omadaOmadacId: Flow<String> get() = observe(KEY_OMADA_OMADAC_ID)

    suspend fun getMerakiApiKey(): String = get(KEY_MERAKI_API_KEY)
    suspend fun getMerakiOrgId(): String = get(KEY_MERAKI_ORG_ID)
    suspend fun getUnifiUrl(): String = get(KEY_UNIFI_URL)
    suspend fun getUnifiUsername(): String = get(KEY_UNIFI_USERNAME)
    suspend fun getUnifiPassword(): String = get(KEY_UNIFI_PASSWORD)
    suspend fun getOmadaUrl(): String = get(KEY_OMADA_URL)
    suspend fun getOmadaUsername(): String = get(KEY_OMADA_USERNAME)
    suspend fun getOmadaPassword(): String = get(KEY_OMADA_PASSWORD)
    suspend fun getOmadaAuthMode(): String = get(KEY_OMADA_AUTH_MODE).ifEmpty { "classic" }
    suspend fun getOmadaAppId(): String = get(KEY_OMADA_APP_ID)
    suspend fun getOmadaAppSecret(): String = get(KEY_OMADA_APP_SECRET)
    suspend fun getOmadaOmadacId(): String = get(KEY_OMADA_OMADAC_ID)

    suspend fun setMerakiCredentials(apiKey: String, orgId: String) {
        set(KEY_MERAKI_API_KEY, apiKey)
        set(KEY_MERAKI_ORG_ID, orgId)
    }

    suspend fun setUnifiCredentials(url: String, username: String, password: String) {
        set(KEY_UNIFI_URL, url)
        set(KEY_UNIFI_USERNAME, username)
        set(KEY_UNIFI_PASSWORD, password)
    }

    suspend fun setOmadaCredentials(url: String, username: String, password: String) {
        set(KEY_OMADA_URL, url)
        set(KEY_OMADA_USERNAME, username)
        set(KEY_OMADA_PASSWORD, password)
    }

    suspend fun setOmadaOpenApiCredentials(url: String, appId: String, appSecret: String, omadacId: String = "") {
        set(KEY_OMADA_URL, url)
        set(KEY_OMADA_AUTH_MODE, "openapi")
        set(KEY_OMADA_APP_ID, appId)
        set(KEY_OMADA_APP_SECRET, appSecret)
        set(KEY_OMADA_OMADAC_ID, omadacId)
        // Pulisce le credenziali classiche
        set(KEY_OMADA_USERNAME, "")
        set(KEY_OMADA_PASSWORD, "")
    }

    suspend fun setOmadaAuthMode(mode: String) {
        set(KEY_OMADA_AUTH_MODE, mode)
        if (mode == "classic") {
            set(KEY_OMADA_APP_ID, "")
            set(KEY_OMADA_APP_SECRET, "")
            set(KEY_OMADA_OMADAC_ID, "")
        } else {
            set(KEY_OMADA_USERNAME, "")
            set(KEY_OMADA_PASSWORD, "")
        }
    }
}
