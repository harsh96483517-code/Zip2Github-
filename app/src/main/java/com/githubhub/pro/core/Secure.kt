package com.githubhub.pro.core

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** Tokens live only in Keystore-backed EncryptedSharedPreferences. Never logged. */
class TokenStore(ctx: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        ctx, "hub_secure",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    private val ser = MapSerializer(String.serializer(), String.serializer())
    private fun all(): Map<String, String> =
        runCatching { Json.decodeFromString(ser, prefs.getString("tokens", "{}")!!) }.getOrDefault(emptyMap())

    fun logins(): List<String> = all().keys.toList()
    fun token(login: String): String? = all()[login]
    var active: String?
        get() = prefs.getString("active", null)?.takeIf { it in all() }
        set(v) { prefs.edit().putString("active", v).apply() }
    fun activeToken(): String? = active?.let { token(it) }

    fun save(login: String, token: String) {
        prefs.edit().putString("tokens", Json.encodeToString(ser, all() + (login to token))).apply()
        active = login
    }
    fun remove(login: String) {
        val m = all() - login
        prefs.edit().putString("tokens", Json.encodeToString(ser, m)).apply()
        if (active == login || active == null) active = m.keys.firstOrNull()
    }
}
