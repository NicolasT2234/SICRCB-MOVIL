package com.example.sicrcb.data.session

import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.models.UserData
import kotlinx.coroutines.flow.first

interface SessionStore {
    suspend fun preload()
    suspend fun loadUser(): UserData?
    suspend fun saveSession(user: UserData, token: String?)
    suspend fun clearSession()
}

class TokenManagerSessionStore(
    private val tokenManager: TokenManager
) : SessionStore {

    override suspend fun preload() {
        tokenManager.preload()
    }

    override suspend fun loadUser(): UserData? {
        val savedToken = tokenManager.getToken()
        val savedRole = tokenManager.userRole.first()
        if (savedToken.isNullOrBlank() || savedRole.isNullOrBlank()) {
            return null
        }
        val savedName = tokenManager.userName.first().orEmpty()
        val savedEmail = tokenManager.userEmail.first().orEmpty()
        val savedId = tokenManager.userId.first()?.toIntOrNull() ?: 0
        val partes = savedName.split(" ", limit = 2)
        return UserData(
            id = savedId,
            email = savedEmail,
            rol = savedRole,
            nombre = partes.getOrNull(0) ?: "Usuario",
            apellido = partes.getOrNull(1) ?: ""
        )
    }

    override suspend fun saveSession(user: UserData, token: String?) {
        token?.takeIf { it.isNotBlank() }?.let { tokenManager.saveToken(it) }
        tokenManager.saveUserSession(
            userId = user.idSeguro,
            nombreCompleto = user.nombreCompleto,
            email = user.emailSeguro,
            rol = user.rolSeguro
        )
    }

    override suspend fun clearSession() {
        tokenManager.clearToken()
    }
}
