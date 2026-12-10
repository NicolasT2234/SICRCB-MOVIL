package com.example.sicrcb.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.remote.models.ActividadRecienteDto
import com.example.sicrcb.data.repository.AdminDashboardUiModel
import com.example.sicrcb.data.repository.DashboardRepository
import com.example.sicrcb.data.repository.filtrarActividadAdmin
import com.example.sicrcb.data.repository.mapAdminDashboardUiModel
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

sealed interface AdminDashboardUiState {
    data object Loading : AdminDashboardUiState

    data class Success(
        val model: AdminDashboardUiModel,
        val filtroActividad: String = "Todos",
        val isRefreshing: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : AdminDashboardUiState {
        val actividadFiltrada: List<ActividadRecienteDto>
            get() = filtrarActividadAdmin(model.actividadReciente, filtroActividad)
    }

    data class Empty(
        val apiOk: Boolean,
        val dbOk: Boolean,
        val latenciaMs: Int,
        val isRefreshing: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : AdminDashboardUiState

    data class Error(
        val message: String,
        val isUnauthorized: Boolean = false
    ) : AdminDashboardUiState
}

class AdminDashboardViewModel(
    private val repository: DashboardRepository,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow<AdminDashboardUiState>(AdminDashboardUiState.Loading)
    val uiState: StateFlow<AdminDashboardUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var pdfJob: Job? = null
    private var loadRequestId = 0L
    private var pdfRequestId = 0L

    fun cargar(forzar: Boolean = false) {
        val actual = _uiState.value
        if (!forzar && actual is AdminDashboardUiState.Success) return
        if (!forzar && actual is AdminDashboardUiState.Error && actual.isUnauthorized) return
        if (!forzar && loadJob?.isActive == true) return

        loadJob?.cancel()
        val requestId = ++loadRequestId
        _uiState.update { estadoActual ->
            when (estadoActual) {
                is AdminDashboardUiState.Success -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (forzar && !estadoActual.descargandoPdf) null else estadoActual.feedbackMessage
                )
                is AdminDashboardUiState.Empty -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (forzar && !estadoActual.descargandoPdf) null else estadoActual.feedbackMessage
                )
                else -> AdminDashboardUiState.Loading
            }
        }

        loadJob = viewModelScope.launch {
            try {
                val respuesta = repository.obtenerDashboardAdmin()
                coroutineContext.ensureActive()
                if (requestId != loadRequestId) return@launch
                val mapped = mapAdminDashboardUiModel(respuesta)
                _uiState.update { estadoActual ->
                    val filtroPrevio = (estadoActual as? AdminDashboardUiState.Success)?.filtroActividad ?: "Todos"
                    val descargandoActual = (estadoActual as? AdminDashboardUiState.Success)?.descargandoPdf
                        ?: (estadoActual as? AdminDashboardUiState.Empty)?.descargandoPdf
                        ?: false
                    val feedbackMsgActual = when (estadoActual) {
                        is AdminDashboardUiState.Success -> estadoActual.feedbackMessage
                        is AdminDashboardUiState.Empty -> estadoActual.feedbackMessage
                        else -> null
                    }
                    val feedbackErrActual = when (estadoActual) {
                        is AdminDashboardUiState.Success -> estadoActual.feedbackIsError
                        is AdminDashboardUiState.Empty -> estadoActual.feedbackIsError
                        else -> false
                    }
                    if (mapped.estaVacio) {
                        AdminDashboardUiState.Empty(
                            apiOk = mapped.apiOk,
                            dbOk = mapped.dbOk,
                            latenciaMs = mapped.latenciaMs,
                            descargandoPdf = descargandoActual,
                            feedbackMessage = feedbackMsgActual,
                            feedbackIsError = feedbackErrActual
                        )
                    } else {
                        AdminDashboardUiState.Success(
                            model = mapped,
                            filtroActividad = filtroPrevio,
                            descargandoPdf = descargandoActual,
                            feedbackMessage = feedbackMsgActual,
                            feedbackIsError = feedbackErrActual
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != loadRequestId) return@launch
                val msg = extraerMensajeError(e)
                val unauthorized = esErrorNoAutorizado(e)
                if (unauthorized) {
                    pdfRequestId++
                    pdfJob?.cancel()
                    pdfJob = null
                }
                _uiState.value = AdminDashboardUiState.Error(
                    message = msg,
                    isUnauthorized = unauthorized
                )
                if (unauthorized) {
                    SessionEventBus.notifySessionExpired(msg)
                    onUnauthorized(msg)
                }
            }
        }
    }

    fun reintentar() {
        cargar(forzar = true)
    }

    fun seleccionarFiltroActividad(filtro: String) {
        val filtroSeguro = filtro.trim().ifBlank { "Todos" }
        _uiState.update { actual ->
            if (actual is AdminDashboardUiState.Success) {
                actual.copy(filtroActividad = filtroSeguro)
            } else {
                actual
            }
        }
    }

    fun descargarReporte(
        descarga: suspend () -> String?,
        nombreArchivo: String
    ) {
        val actual = _uiState.value
        val descargandoActualmente = (actual as? AdminDashboardUiState.Success)?.descargandoPdf
            ?: (actual as? AdminDashboardUiState.Empty)?.descargandoPdf
            ?: false
        val estadoSoportado = actual is AdminDashboardUiState.Success || actual is AdminDashboardUiState.Empty
        if (!estadoSoportado || descargandoActualmente || pdfJob?.isActive == true) return

        _uiState.update { estadoActual ->
            when (estadoActual) {
                is AdminDashboardUiState.Success -> estadoActual.copy(
                    descargandoPdf = true,
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                is AdminDashboardUiState.Empty -> estadoActual.copy(
                    descargandoPdf = true,
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                else -> estadoActual
            }
        }

        val requestId = ++pdfRequestId
        pdfJob = viewModelScope.launch {
            val error = try {
                descarga()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != pdfRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    val msg = extraerMensajeError(e)
                    loadRequestId++
                    loadJob?.cancel()
                    loadJob = null
                    _uiState.value = AdminDashboardUiState.Error(
                        message = msg,
                        isUnauthorized = true
                    )
                    SessionEventBus.notifySessionExpired(msg)
                    onUnauthorized(msg)
                    return@launch
                }
                extraerMensajeError(e)
            }
            if (!isActive || requestId != pdfRequestId) return@launch
            val esErr = error != null
            val mensajeFeedback = error ?: "Reporte descargado y abierto: $nombreArchivo"
            _uiState.update { estadoActual ->
                when (estadoActual) {
                    is AdminDashboardUiState.Success -> estadoActual.copy(
                        descargandoPdf = false,
                        feedbackMessage = mensajeFeedback,
                        feedbackIsError = esErr
                    )
                    is AdminDashboardUiState.Empty -> estadoActual.copy(
                        descargandoPdf = false,
                        feedbackMessage = mensajeFeedback,
                        feedbackIsError = esErr
                    )
                    else -> estadoActual
                }
            }
        }
    }

    fun limpiarFeedback() {
        _uiState.update { actual ->
            when (actual) {
                is AdminDashboardUiState.Success -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                is AdminDashboardUiState.Empty -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                else -> actual
            }
        }
    }

    fun limpiarAlCerrarSesion() {
        loadRequestId++
        pdfRequestId++
        loadJob?.cancel()
        loadJob = null
        pdfJob?.cancel()
        pdfJob = null
        _uiState.value = AdminDashboardUiState.Loading
    }
}

class AdminDashboardViewModelFactory(
    private val repository: DashboardRepository,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AdminDashboardViewModel::class.java)) {
            return AdminDashboardViewModel(repository, onUnauthorized) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
