package com.example.sicrcb.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.remote.models.UserData
import com.example.sicrcb.data.repository.DashboardRepository
import com.example.sicrcb.data.session.SessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SessionUiState {
    data object Checking : SessionUiState
    data class Unauthenticated(
        val bannerMessage: String? = null,
        val isError: Boolean = false
    ) : SessionUiState
    data class Authenticated(
        val user: UserData,
        val initialRoute: String
    ) : SessionUiState
}

fun rutaInicialParaRol(user: UserData, moduloSolicitado: String?): String {
    return when (moduloSolicitado?.trim()?.lowercase()) {
        "multas" -> "multas"
        "reservas" -> "reservas"
        "pqrs" -> "pqrs"
        "noticias" -> "noticias"
        "usuarios" -> if (user.esAdministrador) "usuarios" else "dashboard"
        else -> "dashboard"
    }
}

class SessionViewModel(
    private val sessionStore: SessionStore,
    private val dashboardRepository: DashboardRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<SessionUiState>(SessionUiState.Checking)
    val uiState: StateFlow<SessionUiState> = _uiState.asStateFlow()

    fun restoreSession(moduloSolicitado: String? = null) {
        viewModelScope.launch {
            try {
                sessionStore.preload()
                val user = sessionStore.loadUser()
                _uiState.value = if (user != null) {
                    SessionUiState.Authenticated(
                        user = user,
                        initialRoute = rutaInicialParaRol(user, moduloSolicitado)
                    )
                } else {
                    SessionUiState.Unauthenticated()
                }
            } catch (_: Exception) {
                _uiState.value = SessionUiState.Unauthenticated()
            }
        }
    }

    fun onLoginSuccess(user: UserData, moduloSolicitado: String? = null) {
        _uiState.value = SessionUiState.Authenticated(
            user = user,
            initialRoute = rutaInicialParaRol(user, moduloSolicitado)
        )
    }

    fun onUserUpdated(user: UserData) {
        val current = _uiState.value
        if (current is SessionUiState.Authenticated) {
            _uiState.value = current.copy(user = user)
        }
    }

    fun logout() {
        viewModelScope.launch {
            runCatching { dashboardRepository.cerrarSesionRemota() }
            runCatching { sessionStore.clearSession() }
            _uiState.value = SessionUiState.Unauthenticated()
        }
    }

    fun onSessionExpired(message: String = "Tu sesión expiró. Inicia sesión nuevamente.") {
        if (_uiState.value is SessionUiState.Unauthenticated) return
        viewModelScope.launch {
            runCatching { sessionStore.clearSession() }
            _uiState.value = SessionUiState.Unauthenticated(
                bannerMessage = message,
                isError = true
            )
        }
    }

    fun clearBanner() {
        val current = _uiState.value
        if (current is SessionUiState.Unauthenticated && current.bannerMessage != null) {
            _uiState.value = SessionUiState.Unauthenticated()
        }
    }
}

class SessionViewModelFactory(
    private val sessionStore: SessionStore,
    private val dashboardRepository: DashboardRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SessionViewModel(sessionStore, dashboardRepository) as T
    }
}
