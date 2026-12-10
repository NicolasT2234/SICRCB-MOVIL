package com.example.sicrcb.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.dataStore by preferencesDataStore(name = "user_prefs")

class TokenManager private constructor(context: Context) {

    private val appContext = context.applicationContext

    companion object {
        private val TOKEN_KEY = stringPreferencesKey("auth_token")
        private val ROLE_KEY = stringPreferencesKey("user_role")
        private val NAME_KEY = stringPreferencesKey("user_name")
        private val EMAIL_KEY = stringPreferencesKey("user_email")
        private val USER_ID_KEY = stringPreferencesKey("user_id")

        @Volatile
        private var INSTANCE: TokenManager? = null

        fun getInstance(context: Context): TokenManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TokenManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var tokenLoadedFromStore = false

    fun updateCachedTokenSync(token: String?) {
        cachedToken = token?.takeIf { it.isNotBlank() }
        tokenLoadedFromStore = true
    }

    suspend fun preload() {
        if (tokenLoadedFromStore) return
        val stored = runCatching {
            appContext.dataStore.data.map { it[TOKEN_KEY] }.first()
        }.getOrNull()
        cachedToken = stored?.takeIf { it.isNotBlank() }
        tokenLoadedFromStore = true
    }

    suspend fun saveToken(token: String) {
        updateCachedTokenSync(token)
        appContext.dataStore.edit { prefs ->
            prefs[TOKEN_KEY] = token
        }
    }

    suspend fun saveUserSession(
        userId: Int,
        nombreCompleto: String,
        email: String,
        rol: String
    ) {
        appContext.dataStore.edit { prefs ->
            prefs[USER_ID_KEY] = userId.toString()
            prefs[NAME_KEY] = nombreCompleto
            prefs[EMAIL_KEY] = email
            prefs[ROLE_KEY] = rol
        }
    }

    val token: Flow<String?> = appContext.dataStore.data.map { prefs ->
        prefs[TOKEN_KEY]?.takeIf { it.isNotBlank() }.also {
            cachedToken = it
            tokenLoadedFromStore = true
        }
    }

    val userRole: Flow<String?> = appContext.dataStore.data.map { it[ROLE_KEY] }
    val userName: Flow<String?> = appContext.dataStore.data.map { it[NAME_KEY] }
    val userEmail: Flow<String?> = appContext.dataStore.data.map { it[EMAIL_KEY] }
    val userId: Flow<String?> = appContext.dataStore.data.map { it[USER_ID_KEY] }

    suspend fun getToken(): String? {
        if (!tokenLoadedFromStore) {
            preload()
        }
        return cachedToken
    }

    fun getCurrentToken(): String? {
        if (tokenLoadedFromStore) return cachedToken
        return runCatching {
            runBlocking(Dispatchers.IO) {
                appContext.dataStore.data.map { it[TOKEN_KEY] }.first()
                    ?.takeIf { it.isNotBlank() }
                    .also {
                        cachedToken = it
                        tokenLoadedFromStore = true
                    }
            }
        }.getOrNull()
    }

    suspend fun clearToken() {
        cachedToken = null
        tokenLoadedFromStore = true
        appContext.dataStore.edit { prefs ->
            prefs.remove(TOKEN_KEY)
            prefs.remove(ROLE_KEY)
            prefs.remove(NAME_KEY)
            prefs.remove(EMAIL_KEY)
            prefs.remove(USER_ID_KEY)
        }
    }

    suspend fun clearSession() = clearToken()
}
