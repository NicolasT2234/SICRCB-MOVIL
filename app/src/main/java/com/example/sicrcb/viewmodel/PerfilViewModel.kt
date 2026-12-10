package com.example.sicrcb.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.PerfilUsuarioDto
import com.example.sicrcb.data.repository.PerfilRepository
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.ui.screens.REGEX_SOLO_LETRAS
import com.example.sicrcb.ui.screens.esErrorNoAutorizado
import com.example.sicrcb.ui.screens.extraerMensajeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

private const val MAX_LONGITUD_NOMBRE_PERFIL = 50
private const val MIN_LONGITUD_PASSWORD = 6

fun validarDatosPerfil(nombres: String, apellidos: String): String? {
    val nombresLimpios = nombres.trim()
    val apellidosLimpios = apellidos.trim()

    if (nombresLimpios.isEmpty()) {
        return "Los nombres son obligatorios."
    }
    if (nombresLimpios.length > MAX_LONGITUD_NOMBRE_PERFIL) {
        return "Los nombres no pueden superar los $MAX_LONGITUD_NOMBRE_PERFIL caracteres."
    }
    if (!REGEX_SOLO_LETRAS.matches(nombresLimpios)) {
        return "Los nombres solo admiten letras y espacios."
    }

    if (apellidosLimpios.isEmpty()) {
        return "Los apellidos son obligatorios."
    }
    if (apellidosLimpios.length > MAX_LONGITUD_NOMBRE_PERFIL) {
        return "Los apellidos no pueden superar los $MAX_LONGITUD_NOMBRE_PERFIL caracteres."
    }
    if (!REGEX_SOLO_LETRAS.matches(apellidosLimpios)) {
        return "Los apellidos solo admiten letras y espacios."
    }

    return null
}

fun validarCambioPassword(
    passwordActual: String,
    nuevaPassword: String,
    confirmarPassword: String
): String? {
    val actualLimpia = passwordActual.trim()
    val nuevaLimpia = nuevaPassword.trim()

    if (actualLimpia.isEmpty()) {
        return "Ingresa tu contraseña actual."
    }
    if (nuevaLimpia.length < MIN_LONGITUD_PASSWORD) {
        return "La nueva contraseña debe tener mínimo $MIN_LONGITUD_PASSWORD caracteres."
    }
    if (nuevaLimpia == actualLimpia) {
        return "La nueva contraseña debe ser diferente a la actual."
    }
    if (nuevaPassword != confirmarPassword) {
        return "Las contraseñas no coinciden."
    }

    return null
}

sealed interface PerfilUiState {
    data object Loading : PerfilUiState

    data class Success(
        val perfil: PerfilUsuarioDto,
        val apartamento: MiApartamentoDto? = null,
        val nombresInput: String = "",
        val apellidosInput: String = "",
        val passwordActualInput: String = "",
        val nuevaPasswordInput: String = "",
        val confirmarPasswordInput: String = "",
        val isRefreshing: Boolean = false,
        val guardandoDatos: Boolean = false,
        val cambiandoPassword: Boolean = false,
        val feedbackDatos: String? = null,
        val feedbackDatosIsError: Boolean = false,
        val feedbackPassword: String? = null,
        val feedbackPasswordIsError: Boolean = false
    ) : PerfilUiState

    data object Empty : PerfilUiState

    data class Error(
        val message: String,
        val isUnauthorized: Boolean = false
    ) : PerfilUiState
}

class PerfilViewModel(
    private val repository: PerfilRepository,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow<PerfilUiState>(PerfilUiState.Loading)
    val uiState: StateFlow<PerfilUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var datosJob: Job? = null
    private var passwordJob: Job? = null
    private var loadRequestId = 0L
    private var datosRequestId = 0L
    private var passwordRequestId = 0L

    fun cargar(forzar: Boolean = false) {
        val actual = _uiState.value
        if (!forzar && actual is PerfilUiState.Success) return
        if (!forzar && actual is PerfilUiState.Error && actual.isUnauthorized) return
        if (!forzar && loadJob?.isActive == true) return

        loadJob?.cancel()
        val requestId = ++loadRequestId
        _uiState.update { estadoActual ->
            when (estadoActual) {
                is PerfilUiState.Success -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackDatos = if (forzar && !estadoActual.guardandoDatos) null else estadoActual.feedbackDatos,
                    feedbackDatosIsError = if (forzar && !estadoActual.guardandoDatos) false else estadoActual.feedbackDatosIsError,
                    feedbackPassword = if (forzar && !estadoActual.cambiandoPassword) null else estadoActual.feedbackPassword,
                    feedbackPasswordIsError = if (forzar && !estadoActual.cambiandoPassword) false else estadoActual.feedbackPasswordIsError
                )
                else -> PerfilUiState.Loading
            }
        }

        loadJob = viewModelScope.launch {
            try {
                val (perfil, apartamento) = supervisorScope {
                    val perfilAsync = async { repository.obtenerMiPerfil() }
                    val aptoAsync = async { repository.obtenerMiApartamento() }
                    perfilAsync.await() to aptoAsync.await()
                }
                coroutineContext.ensureActive()
                if (requestId != loadRequestId) return@launch

                val perfilVacio = perfil.idSeguro == 0 &&
                    perfil.emailSeguro.isBlank() &&
                    perfil.nombresSeguro.isBlank() &&
                    perfil.apellidosSeguro.isBlank()

                if (perfilVacio) {
                    _uiState.value = PerfilUiState.Empty
                } else {
                    _uiState.update { estadoActual ->
                        val previo = estadoActual as? PerfilUiState.Success
                        PerfilUiState.Success(
                            perfil = perfil,
                            apartamento = apartamento,
                            nombresInput = perfil.nombresSeguro,
                            apellidosInput = perfil.apellidosSeguro,
                            passwordActualInput = previo?.passwordActualInput ?: "",
                            nuevaPasswordInput = previo?.nuevaPasswordInput ?: "",
                            confirmarPasswordInput = previo?.confirmarPasswordInput ?: "",
                            isRefreshing = false,
                            guardandoDatos = previo?.guardandoDatos ?: false,
                            cambiandoPassword = previo?.cambiandoPassword ?: false,
                            feedbackDatos = previo?.feedbackDatos,
                            feedbackDatosIsError = previo?.feedbackDatosIsError ?: false,
                            feedbackPassword = previo?.feedbackPassword,
                            feedbackPasswordIsError = previo?.feedbackPasswordIsError ?: false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != loadRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(e)
                } else {
                    _uiState.value = PerfilUiState.Error(
                        message = extraerMensajeError(e),
                        isUnauthorized = false
                    )
                }
            }
        }
    }

    fun reintentar() {
        cargar(forzar = true)
    }

    fun cambiarNombres(valor: String) {
        _uiState.update { actual ->
            if (actual is PerfilUiState.Success) {
                actual.copy(
                    nombresInput = valor,
                    feedbackDatos = null,
                    feedbackDatosIsError = false
                )
            } else {
                actual
            }
        }
    }

    fun cambiarApellidos(valor: String) {
        _uiState.update { actual ->
            if (actual is PerfilUiState.Success) {
                actual.copy(
                    apellidosInput = valor,
                    feedbackDatos = null,
                    feedbackDatosIsError = false
                )
            } else {
                actual
            }
        }
    }

    fun cambiarPasswordActual(valor: String) {
        _uiState.update { actual ->
            if (actual is PerfilUiState.Success) {
                actual.copy(
                    passwordActualInput = valor,
                    feedbackPassword = null,
                    feedbackPasswordIsError = false
                )
            } else {
                actual
            }
        }
    }

    fun cambiarNuevaPassword(valor: String) {
        _uiState.update { actual ->
            if (actual is PerfilUiState.Success) {
                actual.copy(
                    nuevaPasswordInput = valor,
                    feedbackPassword = null,
                    feedbackPasswordIsError = false
                )
            } else {
                actual
            }
        }
    }

    fun cambiarConfirmarPassword(valor: String) {
        _uiState.update { actual ->
            if (actual is PerfilUiState.Success) {
                actual.copy(
                    confirmarPasswordInput = valor,
                    feedbackPassword = null,
                    feedbackPasswordIsError = false
                )
            } else {
                actual
            }
        }
    }

    fun limpiarFeedbackDatos() {
        _uiState.update { actual ->
            if (actual is PerfilUiState.Success) {
                actual.copy(feedbackDatos = null, feedbackDatosIsError = false)
            } else {
                actual
            }
        }
    }

    fun limpiarFeedbackPassword() {
        _uiState.update { actual ->
            if (actual is PerfilUiState.Success) {
                actual.copy(feedbackPassword = null, feedbackPasswordIsError = false)
            } else {
                actual
            }
        }
    }

    fun guardarDatosBasicos(onProfileUpdated: (PerfilUsuarioDto) -> Unit = {}) {
        val actual = _uiState.value as? PerfilUiState.Success ?: return
        if (actual.guardandoDatos || datosJob?.isActive == true) return

        val errorValidacion = validarDatosPerfil(actual.nombresInput, actual.apellidosInput)
        if (errorValidacion != null) {
            _uiState.update { estado ->
                if (estado is PerfilUiState.Success) {
                    estado.copy(
                        feedbackDatos = errorValidacion,
                        feedbackDatosIsError = true
                    )
                } else {
                    estado
                }
            }
            return
        }

        val nombresEnviar = actual.nombresInput.trim()
        val apellidosEnviar = actual.apellidosInput.trim()
        _uiState.update { estado ->
            if (estado is PerfilUiState.Success) {
                estado.copy(
                    guardandoDatos = true,
                    feedbackDatos = null,
                    feedbackDatosIsError = false
                )
            } else {
                estado
            }
        }

        val requestId = ++datosRequestId
        datosJob = viewModelScope.launch {
            try {
                val actualizado = repository.actualizarDatosBasicos(nombresEnviar, apellidosEnviar)
                coroutineContext.ensureActive()
                if (requestId != datosRequestId) return@launch

                _uiState.update { estado ->
                    if (estado is PerfilUiState.Success) {
                        estado.copy(
                            perfil = actualizado,
                            nombresInput = actualizado.nombresSeguro.ifBlank { nombresEnviar },
                            apellidosInput = actualizado.apellidosSeguro.ifBlank { apellidosEnviar },
                            guardandoDatos = false,
                            feedbackDatos = "Datos básicos actualizados correctamente.",
                            feedbackDatosIsError = false
                        )
                    } else {
                        estado
                    }
                }
                onProfileUpdated(actualizado)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != datosRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(e)
                    return@launch
                }
                _uiState.update { estado ->
                    if (estado is PerfilUiState.Success) {
                        estado.copy(
                            guardandoDatos = false,
                            feedbackDatos = extraerMensajeError(e),
                            feedbackDatosIsError = true
                        )
                    } else {
                        estado
                    }
                }
            }
        }
    }

    fun cambiarPassword() {
        val actual = _uiState.value as? PerfilUiState.Success ?: return
        if (actual.cambiandoPassword || passwordJob?.isActive == true) return

        val errorValidacion = validarCambioPassword(
            passwordActual = actual.passwordActualInput,
            nuevaPassword = actual.nuevaPasswordInput,
            confirmarPassword = actual.confirmarPasswordInput
        )
        if (errorValidacion != null) {
            _uiState.update { estado ->
                if (estado is PerfilUiState.Success) {
                    estado.copy(
                        feedbackPassword = errorValidacion,
                        feedbackPasswordIsError = true
                    )
                } else {
                    estado
                }
            }
            return
        }

        val actualEnviar = actual.passwordActualInput.trim()
        val nuevaEnviar = actual.nuevaPasswordInput.trim()
        _uiState.update { estado ->
            if (estado is PerfilUiState.Success) {
                estado.copy(
                    cambiandoPassword = true,
                    feedbackPassword = null,
                    feedbackPasswordIsError = false
                )
            } else {
                estado
            }
        }

        val requestId = ++passwordRequestId
        passwordJob = viewModelScope.launch {
            try {
                val respuesta = repository.cambiarPassword(actualEnviar, nuevaEnviar)
                coroutineContext.ensureActive()
                if (requestId != passwordRequestId) return@launch

                val errorRespuesta = respuesta.errorSeguro
                if (errorRespuesta != null) {
                    _uiState.update { estado ->
                        if (estado is PerfilUiState.Success) {
                            estado.copy(
                                cambiandoPassword = false,
                                feedbackPassword = errorRespuesta,
                                feedbackPasswordIsError = true
                            )
                        } else {
                            estado
                        }
                    }
                } else {
                    _uiState.update { estado ->
                        if (estado is PerfilUiState.Success) {
                            estado.copy(
                                passwordActualInput = "",
                                nuevaPasswordInput = "",
                                confirmarPasswordInput = "",
                                cambiandoPassword = false,
                                feedbackPassword = respuesta.textoMensaje,
                                feedbackPasswordIsError = false
                            )
                        } else {
                            estado
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != passwordRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(e)
                    return@launch
                }
                _uiState.update { estado ->
                    if (estado is PerfilUiState.Success) {
                        estado.copy(
                            cambiandoPassword = false,
                            feedbackPassword = extraerMensajeError(e),
                            feedbackPasswordIsError = true
                        )
                    } else {
                        estado
                    }
                }
            }
        }
    }

    fun limpiarAlCerrarSesion() {
        cancelarJobsActivos()
        _uiState.value = PerfilUiState.Loading
    }

    private fun cancelarJobsActivos() {
        loadRequestId++
        datosRequestId++
        passwordRequestId++
        loadJob?.cancel()
        loadJob = null
        datosJob?.cancel()
        datosJob = null
        passwordJob?.cancel()
        passwordJob = null
    }

    private fun manejarNoAutorizado(e: Throwable) {
        cancelarJobsActivos()
        val msg = extraerMensajeError(e)
        _uiState.value = PerfilUiState.Error(
            message = msg,
            isUnauthorized = true
        )
        SessionEventBus.notifySessionExpired(msg)
        onUnauthorized(msg)
    }
}

class PerfilViewModelFactory(
    private val repository: PerfilRepository,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PerfilViewModel::class.java)) {
            return PerfilViewModel(repository, onUnauthorized) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
