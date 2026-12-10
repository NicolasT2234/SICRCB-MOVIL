package com.example.sicrcb.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.remote.models.NotificacionResidenteDto
import com.example.sicrcb.data.repository.DashboardRepository
import com.example.sicrcb.data.repository.ResidenteDashboardUiModel
import com.example.sicrcb.data.repository.filtrarNotificacionesResidente
import com.example.sicrcb.data.repository.mapResidenteDashboardUiModel
import com.example.sicrcb.ui.screens.esErrorNoAutorizado
import com.example.sicrcb.ui.screens.extraerMensajeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ResidenteDashboardUiState {
    data object Loading : ResidenteDashboardUiState

    data class Success(
        val model: ResidenteDashboardUiModel,
        val soloUrgentes: Boolean = false,
        val isRefreshing: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : ResidenteDashboardUiState {
        val notificacionesFiltradas: List<NotificacionResidenteDto>
            get() = filtrarNotificacionesResidente(model.notificaciones, soloUrgentes)
    }

    data class Empty(
        val nombrePropietario: String,
        val apartamento: String,
        val alDia: Boolean,
        val isRefreshing: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : ResidenteDashboardUiState

    data class Error(
        val message: String,
        val isUnauthorized: Boolean = false
    ) : ResidenteDashboardUiState
}

class ResidenteDashboardViewModel(
    private val repository: DashboardRepository,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow<ResidenteDashboardUiState>(ResidenteDashboardUiState.Loading)
    val uiState: StateFlow<ResidenteDashboardUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var downloadJob: Job? = null
    private var loadRequestId = 0L
    private var downloadRequestId = 0L

    fun cargar(forzar: Boolean = false) {
        val actual = _uiState.value
        if (!forzar && actual is ResidenteDashboardUiState.Success) return
        if (!forzar && actual is ResidenteDashboardUiState.Error && actual.isUnauthorized) return
        if (!forzar && loadJob?.isActive == true) return

        loadJob?.cancel()
        val requestId = ++loadRequestId
        _uiState.value = when (actual) {
            is ResidenteDashboardUiState.Success -> actual.copy(
                isRefreshing = true,
                feedbackMessage = if (actual.descargandoPdf) actual.feedbackMessage else null
            )
            is ResidenteDashboardUiState.Empty -> actual.copy(
                isRefreshing = true,
                feedbackMessage = if (actual.descargandoPdf) actual.feedbackMessage else null
            )
            else -> ResidenteDashboardUiState.Loading
        }

        loadJob = viewModelScope.launch {
            try {
                val respuesta = repository.obtenerDashboardResidente()
                if (requestId != loadRequestId) return@launch
                val mapped = mapResidenteDashboardUiModel(respuesta)
                val estadoActual = _uiState.value
                val soloUrgentesActual = (estadoActual as? ResidenteDashboardUiState.Success)?.soloUrgentes ?: false
                val descargandoActual = (estadoActual as? ResidenteDashboardUiState.Success)?.descargandoPdf
                    ?: (estadoActual as? ResidenteDashboardUiState.Empty)?.descargandoPdf
                    ?: false
                val feedbackActual = (estadoActual as? ResidenteDashboardUiState.Success)?.feedbackMessage
                    ?: (estadoActual as? ResidenteDashboardUiState.Empty)?.feedbackMessage
                val feedbackIsErrorActual = (estadoActual as? ResidenteDashboardUiState.Success)?.feedbackIsError
                    ?: (estadoActual as? ResidenteDashboardUiState.Empty)?.feedbackIsError
                    ?: false

                _uiState.value = if (mapped.estaVacio) {
                    ResidenteDashboardUiState.Empty(
                        nombrePropietario = mapped.nombrePropietario,
                        apartamento = mapped.apartamento,
                        alDia = mapped.alDia,
                        descargandoPdf = descargandoActual,
                        feedbackMessage = feedbackActual,
                        feedbackIsError = feedbackIsErrorActual
                    )
                } else {
                    ResidenteDashboardUiState.Success(
                        model = mapped,
                        soloUrgentes = soloUrgentesActual,
                        descargandoPdf = descargandoActual,
                        feedbackMessage = feedbackActual,
                        feedbackIsError = feedbackIsErrorActual
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != loadRequestId) return@launch
                val msg = extraerMensajeError(e)
                val unauthorized = esErrorNoAutorizado(e)
                if (unauthorized) {
                    downloadRequestId++
                    downloadJob?.cancel()
                    downloadJob = null
                }
                _uiState.value = ResidenteDashboardUiState.Error(
                    message = msg,
                    isUnauthorized = unauthorized
                )
                if (unauthorized) {
                    onUnauthorized(msg)
                }
            }
        }
    }

    fun reintentar() {
        cargar(forzar = true)
    }

    fun alternarSoloUrgentes(soloUrgentes: Boolean) {
        val actual = _uiState.value
        if (actual is ResidenteDashboardUiState.Success && actual.soloUrgentes != soloUrgentes) {
            _uiState.value = actual.copy(soloUrgentes = soloUrgentes)
        }
    }

    fun descargarReporte(
        descarga: suspend () -> String?,
        nombreArchivo: String
    ) {
        val actual = _uiState.value
        val descargandoActualmente = (actual as? ResidenteDashboardUiState.Success)?.descargandoPdf
            ?: (actual as? ResidenteDashboardUiState.Empty)?.descargandoPdf
            ?: false
        if (descargandoActualmente) return

        _uiState.value = when (actual) {
            is ResidenteDashboardUiState.Success -> actual.copy(descargandoPdf = true, feedbackMessage = null)
            is ResidenteDashboardUiState.Empty -> actual.copy(descargandoPdf = true, feedbackMessage = null)
            else -> return
        }

        val requestId = ++downloadRequestId
        downloadJob = viewModelScope.launch {
            val error = try {
                descarga()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != downloadRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    val msg = extraerMensajeError(e)
                    loadRequestId++
                    loadJob?.cancel()
                    loadJob = null
                    _uiState.value = ResidenteDashboardUiState.Error(
                        message = msg,
                        isUnauthorized = true
                    )
                    onUnauthorized(msg)
                    return@launch
                }
                extraerMensajeError(e)
            }

            if (requestId != downloadRequestId) return@launch
            val esErr = error != null
            val mensajeFeedback = error ?: "Reporte descargado y abierto: $nombreArchivo"
            _uiState.value = when (val estadoActual = _uiState.value) {
                is ResidenteDashboardUiState.Success -> estadoActual.copy(
                    descargandoPdf = false,
                    feedbackMessage = mensajeFeedback,
                    feedbackIsError = esErr
                )
                is ResidenteDashboardUiState.Empty -> estadoActual.copy(
                    descargandoPdf = false,
                    feedbackMessage = mensajeFeedback,
                    feedbackIsError = esErr
                )
                else -> estadoActual
            }
        }
    }

    fun limpiarFeedback() {
        _uiState.value = when (val actual = _uiState.value) {
            is ResidenteDashboardUiState.Success -> actual.copy(feedbackMessage = null)
            is ResidenteDashboardUiState.Empty -> actual.copy(feedbackMessage = null)
            else -> actual
        }
    }

    fun limpiarAlCerrarSesion() {
        loadRequestId++
        loadJob?.cancel()
        loadJob = null
        downloadRequestId++
        downloadJob?.cancel()
        downloadJob = null
        _uiState.value = ResidenteDashboardUiState.Loading
    }
}

class ResidenteDashboardViewModelFactory(
    private val repository: DashboardRepository,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ResidenteDashboardViewModel(repository, onUnauthorized) as T
    }
}
