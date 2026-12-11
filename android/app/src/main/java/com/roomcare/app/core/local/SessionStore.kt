package com.roomcare.app.core.local

import android.content.Context
import android.provider.Settings
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.roomcare.app.BuildConfig
import com.roomcare.app.core.network.ApiClient
import com.roomcare.app.core.ui.BusinessException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "roomcare_session")

data class UserSession(
    val accessToken: String = "",
    val userId: String = "",
    val organizationId: String = "",
    val fullName: String = "",
    val role: String = "",
    val phone: String = "",
    val permissions: String = "",
    val biometricEnabled: Boolean = false,
    val hasBiometricEnrolled: Boolean = false,
    val serverUrl: String = BuildConfig.API_BASE_URL
) {
    val isLoggedIn: Boolean get() = accessToken.isNotBlank() && organizationId.isNotBlank()
    val bearerToken: String get() = "Bearer $accessToken"
    val isRemoteSession: Boolean get() = accessToken.isNotBlank() && !accessToken.startsWith("local-")

    fun hasPermission(perm: String): Boolean {
        if (role == "owner") return true
        if (role != "staff") return false
        return permissions.split(",").map { it.trim() }.contains(perm)
    }
}

class SessionStore(private val context: Context) {
    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val USER_ID = stringPreferencesKey("user_id")
        val ORG_ID = stringPreferencesKey("organization_id")
        val FULL_NAME = stringPreferencesKey("full_name")
        val ROLE = stringPreferencesKey("role")
        val PHONE = stringPreferencesKey("phone")
        val PERMISSIONS = stringPreferencesKey("permissions")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val SERVER_URL = stringPreferencesKey("server_url")
        val INSTALL_ID = stringPreferencesKey("install_id")
        val INSTALL_REPORTED = booleanPreferencesKey("install_reported")
        val LAST_NOTIFIED_UPDATE_CODE = intPreferencesKey("last_notified_update_code")
        val BIOMETRIC_VAULT = stringPreferencesKey("biometric_vault")
    }

    val sessionFlow: Flow<UserSession> = context.dataStore.data.map { prefs ->
        val storedUrl = prefs[Keys.SERVER_URL].orEmpty()
        val effectiveUrl = sanitizeServerUrl(storedUrl)
        UserSession(
            accessToken = prefs[Keys.ACCESS_TOKEN].orEmpty(),
            userId = prefs[Keys.USER_ID].orEmpty(),
            organizationId = prefs[Keys.ORG_ID].orEmpty(),
            fullName = prefs[Keys.FULL_NAME].orEmpty(),
            role = prefs[Keys.ROLE].orEmpty(),
            phone = prefs[Keys.PHONE].orEmpty(),
            permissions = prefs[Keys.PERMISSIONS].orEmpty(),
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            hasBiometricEnrolled = !prefs[Keys.BIOMETRIC_VAULT].isNullOrBlank(),
            serverUrl = effectiveUrl
        )
    }

    suspend fun saveSession(
        token: String,
        userId: String,
        organizationId: String,
        fullName: String,
        role: String,
        phone: String,
        permissions: String = ""
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = token
            prefs[Keys.USER_ID] = userId
            prefs[Keys.ORG_ID] = organizationId
            prefs[Keys.FULL_NAME] = fullName
            prefs[Keys.ROLE] = role
            prefs[Keys.PHONE] = phone
            prefs[Keys.PERMISSIONS] = permissions
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_ENABLED] = enabled
            if (!enabled) {
                prefs.remove(Keys.BIOMETRIC_VAULT)
            }
        }
    }

    suspend fun saveBiometricCredentials(creds: BiometricCredentials) {
        val encrypted = runCatching { BiometricVault.encrypt(creds) }.getOrNull() ?: return
        context.dataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_VAULT] = encrypted
        }
    }

    suspend fun loadBiometricCredentials(): BiometricCredentials? {
        val raw = context.dataStore.data.first()[Keys.BIOMETRIC_VAULT].orEmpty()
        return BiometricVault.decrypt(raw)
    }

    suspend fun setServerUrl(url: String) {
        val normalized = ApiClient.normalizeBaseUrl(url)
        if (normalized.isBlank()) {
            throw BusinessException("Địa chỉ máy chủ không được để trống.")
        }
        if (BuildConfig.ENFORCE_HTTPS && !ApiClient.isHttpsUrl(normalized)) {
            throw BusinessException("Bản phát hành yêu cầu địa chỉ máy chủ HTTPS (https://...).")
        }
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = normalized
        }
    }

    suspend fun getOrCreateInstallId(): String {
        val deterministic = deterministicInstallIdFromDevice()
        val current = context.dataStore.data.first()[Keys.INSTALL_ID].orEmpty()
        if (deterministic != null) {
            if (current != deterministic) {
                context.dataStore.edit { prefs -> prefs[Keys.INSTALL_ID] = deterministic }
            }
            return deterministic
        }
        if (current.isNotBlank()) return current
        val created = UUID.randomUUID().toString()
        context.dataStore.edit { prefs ->
            prefs[Keys.INSTALL_ID] = created
        }
        return created
    }

    private fun deterministicInstallIdFromDevice(): String? {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()
        if (raw.isBlank() || raw == "9774d56d682e549c") return null
        val digest = MessageDigest.getInstance("SHA-256").digest("nhptro:$raw".toByteArray(Charsets.UTF_8))
        return UUID.nameUUIDFromBytes(digest).toString()
    }

    suspend fun consumeFirstInstallFlag(): Boolean {
        val reported = context.dataStore.data.first()[Keys.INSTALL_REPORTED] ?: false
        if (reported) return false
        context.dataStore.edit { prefs ->
            prefs[Keys.INSTALL_REPORTED] = true
        }
        return true
    }

    suspend fun getLastNotifiedUpdateCode(): Int {
        return context.dataStore.data.first()[Keys.LAST_NOTIFIED_UPDATE_CODE] ?: 0
    }

    suspend fun setLastNotifiedUpdateCode(versionCode: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_NOTIFIED_UPDATE_CODE] = versionCode
        }
    }

    suspend fun clear() {
        context.dataStore.edit { prefs ->
            val bio = prefs[Keys.BIOMETRIC_ENABLED] ?: false
            val server = sanitizeServerUrl(prefs[Keys.SERVER_URL].orEmpty())
            val installId = prefs[Keys.INSTALL_ID].orEmpty()
            val installReported = prefs[Keys.INSTALL_REPORTED] ?: false
            val vault = prefs[Keys.BIOMETRIC_VAULT].orEmpty()
            prefs.clear()
            prefs[Keys.BIOMETRIC_ENABLED] = bio
            prefs[Keys.SERVER_URL] = server
            if (installId.isNotBlank()) prefs[Keys.INSTALL_ID] = installId
            prefs[Keys.INSTALL_REPORTED] = installReported
            if (bio && vault.isNotBlank()) prefs[Keys.BIOMETRIC_VAULT] = vault
        }
    }

    private fun sanitizeServerUrl(stored: String): String {
        val normalized = ApiClient.normalizeBaseUrl(stored)
        val defaultUrl = ApiClient.normalizeBaseUrl(BuildConfig.API_BASE_URL)
        if (normalized.isBlank()) return BuildConfig.API_BASE_URL
        val isLegacyLocal = normalized.startsWith("http://10.0.2.2") || normalized.startsWith("http://127.0.0.1")
        val defaultIsRemote = defaultUrl.isNotBlank() &&
            !defaultUrl.startsWith("http://10.0.2.2") &&
            !defaultUrl.startsWith("http://127.0.0.1")
        if (isLegacyLocal && defaultIsRemote) {
            return BuildConfig.API_BASE_URL
        }
        if (BuildConfig.ENFORCE_HTTPS && !ApiClient.isHttpsUrl(normalized)) {
            return BuildConfig.API_BASE_URL
        }
        return normalized
    }
}
