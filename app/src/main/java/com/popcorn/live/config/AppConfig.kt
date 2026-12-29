package com.popcorn.live.config

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

data class XtreamConnectionConfig(
    val baseUrl: String,
    val username: String,
    val password: String,
) {
    val isValid: Boolean
        get() = baseUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    fun normalized(): XtreamConnectionConfig =
        copy(
            baseUrl = baseUrl.trim().trimEnd('/'),
            username = username.trim(),
            password = password.trim(),
        )
}

interface XtreamConnectionConfigRepository {
    val config: StateFlow<XtreamConnectionConfig?>

    suspend fun save(config: XtreamConnectionConfig)
}

internal fun XtreamConnectionConfig.accountKey(): String =
    MessageDigest.getInstance("SHA-256")
        .digest("${baseUrl.length}:$baseUrl$username".toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

class SharedPreferencesXtreamConnectionConfigRepository(
    context: Context,
) : XtreamConnectionConfigRepository {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val _config = MutableStateFlow(readConfig())
    private var legacyAccountKey = preferences.getString(KEY_LEGACY_ACCOUNT, null)
        ?: _config.value?.accountKey()

    override val config: StateFlow<XtreamConnectionConfig?> = _config.asStateFlow()

    internal fun databaseSuffix(config: XtreamConnectionConfig): String {
        val key = config.accountKey()
        return if (legacyAccountKey == null || legacyAccountKey == key) "" else "-$key"
    }

    override suspend fun save(config: XtreamConnectionConfig) {
        val normalizedConfig = config.normalized()
        require(normalizedConfig.isValid) {
            "Xtream connection config must contain a base URL, username, and password."
        }

        val legacyKey = legacyAccountKey ?: normalizedConfig.accountKey()
        val saved = preferences.edit()
            .putString(KEY_BASE_URL, normalizedConfig.baseUrl)
            .putString(KEY_USERNAME, normalizedConfig.username)
            .putString(KEY_PASSWORD, normalizedConfig.password)
            .putString(KEY_LEGACY_ACCOUNT, legacyKey)
            .commit()
        check(saved)
        legacyAccountKey = legacyKey
        _config.value = normalizedConfig
    }

    internal fun clearConnection() {
        // Older installations may still identify the original Room files only by the current login.
        val saved = preferences.edit()
            .putString(KEY_LEGACY_ACCOUNT, legacyAccountKey)
            .remove(KEY_BASE_URL)
            .remove(KEY_USERNAME)
            .remove(KEY_PASSWORD)
            .commit()
        check(saved)
        _config.value = null
    }

    private fun readConfig(): XtreamConnectionConfig? {
        val config = XtreamConnectionConfig(
            baseUrl = preferences.getString(KEY_BASE_URL, null).orEmpty(),
            username = preferences.getString(KEY_USERNAME, null).orEmpty(),
            password = preferences.getString(KEY_PASSWORD, null).orEmpty(),
        ).normalized()

        return config.takeIf(XtreamConnectionConfig::isValid)
    }

    private companion object {
        const val PREFERENCES_NAME = "popcorn_xtream_config"
        const val KEY_BASE_URL = "base_url"
        const val KEY_USERNAME = "username"
        const val KEY_PASSWORD = "password"
        const val KEY_LEGACY_ACCOUNT = "legacy_account"
    }
}
