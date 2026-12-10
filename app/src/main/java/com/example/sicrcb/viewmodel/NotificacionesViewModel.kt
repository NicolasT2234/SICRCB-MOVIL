package com.example.sicrcb.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.remote.models.NotificacionItemDto
import com.example.sicrcb.data.repository.NotificacionesRepository
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.ui.screens.esErrorNoAutorizado
import com.example.sicrcb.ui.screens.extraerMensajeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface NotificacionesUiState {
    data object Loading : NotificacionesUiState

    data class Success(
        val notificaciones: List<NotificacionItemDto>,
        val noLeidas: Int,
        val filtroSoloNoLeidas: Boolean = false,
        val isRefreshing: Boolean = false,
        val procesandoId: Int? = null,
        val procesandoTodas: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : NotificacionesUiState {
        val notificacionesFiltradas: List<NotificacionItemDto>
            get() = if (filtroSoloNoLeidas) {
                notificaciones.filter { !it.leidaSegura }
            } else {
                notificaciones
            }
    }

    data class Empty(
        val isRefreshing: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : NotificacionesUiState

    data class Error(
        val message: String,
        val isUnauthorized: Boolean = false
    ) : NotificacionesUiState
}

fun resolverRutaModuloNotificacion(modulo: String?): String? {
    return when (modulo?.trim()?.lowercase()) {
        "reservas", "alquileres", "alquiler" -> "reservas"
        "pqrs", "pqr" -> "pqrs"
        "multas", "multa" -> "multas"
        else -> null
    }
}

class NotificacionesViewModel(
    private val repository: NotificacionesRepository,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow<NotificacionesUiState>(NotificacionesUiState.Loading)
    val uiState: StateFlow<NotificacionesUiState> = _uiState.asStateFlow()

    private val _noLeidasCount = MutableStateFlow(0)
    val noLeidasCount: StateFlow<Int> = _noLeidasCount.asStateFlow()

    private var loadJob: Job? = null
    private var actionJob: Job? = null
    private var loadRequestId = 0L
    private var actionRequestId = 0L

    fun cargar(forzar: Boolean = false) {
        val actual = _uiState.value
        if (!forzar && (actual is NotificacionesUiState.Success || actual is NotificacionesUiState.Empty)) return
        if (!forzar && actual is NotificacionesUiState.Error && actual.isUnauthorized) return
        if (!forzar && loadJob?.isActive == true) return

        loadJob?.cancel()
        val requestId = ++loadRequestId

        _uiState.update { estadoActual ->
            when (estadoActual) {
                is NotificacionesUiState.Success -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (estadoActual.procesandoId != null || estadoActual.procesandoTodas) {
                        estadoActual.feedbackMessage
                    } else {
                        null
                    },
                    feedbackIsError = if (estadoActual.procesandoId != null || estadoActual.procesandoTodas) {
                        estadoActual.feedbackIsError
                    } else {
                        false
                    }
                )
                is NotificacionesUiState.Empty -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                else -> NotificacionesUiState.Loading
            }
        }

        loadJob = viewModelScope.launch {
            try {
                val respuesta = repository.listarNotificaciones()
                coroutineContext.ensureActive()
                if (requestId != loadRequestId) return@launch

                val lista = respuesta.notificacionesSeguras
                val noLeidas = if (lista.isEmpty()) {
                    0
                } else {
                    (respuesta.noLeidas ?: lista.count { !it.leidaSegura }).coerceAtLeast(0)
                }

                _noLeidasCount.value = noLeidas

                val estadoPrevio = _uiState.value as? NotificacionesUiState.Success
                _uiState.value = if (lista.isEmpty()) {
                    NotificacionesUiState.Empty(isRefreshing = false)
                } else {
                    NotificacionesUiState.Success(
                        notificaciones = lista,
                        noLeidas = noLeidas,
                        filtroSoloNoLeidas = estadoPrevio?.filtroSoloNoLeidas ?: false,
                        isRefreshing = false,
                        procesandoId = estadoPrevio?.procesandoId,
                        procesandoTodas = estadoPrevio?.procesandoTodas ?: false,
                        feedbackMessage = estadoPrevio?.feedbackMessage,
                        feedbackIsError = estadoPrevio?.feedbackIsError ?: false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != loadRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(e)
                } else {
                    _uiState.value = NotificacionesUiState.Error(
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

    fun alternarSoloNoLeidas(soloNoLeidas: Boolean) {
        val actual = _uiState.value
        if (actual is NotificacionesUiState.Success && actual.filtroSoloNoLeidas != soloNoLeidas) {
            _uiState.value = actual.copy(filtroSoloNoLeidas = soloNoLeidas)
        }
    }

    fun marcarLeida(id: Int) {
        val actual = _uiState.value
        if (actual !is NotificacionesUiState.Success) return
        if (actual.procesandoId != null || actual.procesandoTodas) return
        val objetivo = actual.notificaciones.firstOrNull { it.idSeguro == id }
        if (objetivo != null && objetivo.leidaSegura) return

        actionJob?.cancel()
        val requestId = ++actionRequestId
        _uiState.value = actual.copy(
            procesandoId = id,
            feedbackMessage = null,
            feedbackIsError = false
        )

        actionJob = viewModelScope.launch {
            try {
                val res = repository.marcarLeida(id)
                coroutineContext.ensureActive()
                if (requestId != actionRequestId) return@launch

                val errorBackend = res.errorSeguro
                if (errorBackend != null) {
                    _uiState.update { estado ->
                        if (estado is NotificacionesUiState.Success) {
                            estado.copy(
                                procesandoId = null,
                                feedbackMessage = errorBackend,
                                feedbackIsError = true
                            )
                        } else {
                            estado
                        }
                    }
                    return@launch
                }

                var nuevoNoLeidas: Int? = null
                _uiState.update { estado ->
                    if (estado is NotificacionesUiState.Success) {
                        val actualizado = estado.notificaciones.map { item ->
                            if (item.idSeguro == id) item.copy(leida = true) else item
                        }
                        val conteo = (res.noLeidas ?: actualizado.count { !it.leidaSegura }).coerceAtLeast(0)
                        nuevoNoLeidas = conteo
                        estado.copy(
                            notificaciones = actualizado,
                            noLeidas = conteo,
                            procesandoId = null,
                            feedbackMessage = null,
                            feedbackIsError = false
                        )
                    } else {
                        estado
                    }
                }
                nuevoNoLeidas?.let { _noLeidasCount.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != actionRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(e)
                } else {
                    _uiState.update { estado ->
                        if (estado is NotificacionesUiState.Success) {
                            estado.copy(
                                procesandoId = null,
                                feedbackMessage = extraerMensajeError(e),
                                feedbackIsError = true
                            )
                        } else {
                            estado
                        }
                    }
                }
            }
        }
    }

    fun marcarTodasLeidas() {
        val actual = _uiState.value
        if (actual !is NotificacionesUiState.Success) return
        if (actual.procesandoId != null || actual.procesandoTodas) return

        actionJob?.cancel()
        val requestId = ++actionRequestId
        _uiState.value = actual.copy(
            procesandoTodas = true,
            feedbackMessage = null,
            feedbackIsError = false
        )

        actionJob = viewModelScope.launch {
            try {
                val res = repository.marcarTodasLeidas()
                coroutineContext.ensureActive()
                if (requestId != actionRequestId) return@launch

                val errorBackend = res.errorSeguro
                if (errorBackend != null) {
                    _uiState.update { estado ->
                        if (estado is NotificacionesUiState.Success) {
                            estado.copy(
                                procesandoTodas = false,
                                feedbackMessage = errorBackend,
                                feedbackIsError = true
                            )
                        } else {
                            estado
                        }
                    }
                    return@launch
                }

                val mensajeExito = res.message?.takeIf { it.isNotBlank() }
                    ?: res.mensaje?.takeIf { it.isNotBlank() }
                    ?: "Todas las notificaciones fueron marcadas como leídas."

                _uiState.update { estado ->
                    if (estado is NotificacionesUiState.Success) {
                        val actualizadas = estado.notificaciones.map { it.copy(leida = true) }
                        estado.copy(
                            notificaciones = actualizadas,
                            noLeidas = 0,
                            procesandoTodas = false,
                            feedbackMessage = mensajeExito,
                            feedbackIsError = false
                        )
                    } else {
                        estado
                    }
                }
                _noLeidasCount.value = 0
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != actionRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(e)
                } else {
                    _uiState.update { estado ->
                        if (estado is NotificacionesUiState.Success) {
                            estado.copy(
                                procesandoTodas = false,
                                feedbackMessage = extraerMensajeError(e),
                                feedbackIsError = true
                            )
                        } else {
                            estado
                        }
                    }
                }
            }
        }
    }

    fun limpiarFeedback() {
        _uiState.update { actual ->
            when (actual) {
                is NotificacionesUiState.Success -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                is NotificacionesUiState.Empty -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                else -> actual
            }
        }
    }

    fun limpiarAlCerrarSesion() {
        cancelarJobsActivos()
        _noLeidasCount.value = 0
        _uiState.value = NotificacionesUiState.Loading
    }

    private fun cancelarJobsActivos() {
        loadRequestId++
        actionRequestId++
        loadJob?.cancel()
        loadJob = null
        actionJob?.cancel()
        actionJob = null
    }

    private fun manejarNoAutorizado(e: Throwable) {
        cancelarJobsActivos()
        _noLeidasCount.value = 0
        val msg = extraerMensajeError(e)
        _uiState.value = NotificacionesUiState.Error(
            message = msg,
            isUnauthorized = true
        )
        SessionEventBus.notifySessionExpired(msg)
        onUnauthorized(msg)
    }
}

class NotificacionesViewModelFactory(
    private val repository: NotificacionesRepository,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NotificacionesViewModel::class.java)) {
            return NotificacionesViewModel(repository, onUnauthorized) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
