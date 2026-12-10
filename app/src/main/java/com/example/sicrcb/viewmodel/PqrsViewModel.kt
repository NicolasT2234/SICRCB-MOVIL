package com.example.sicrcb.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.models.ActualizarPqrsRequest
import com.example.sicrcb.data.remote.models.ApartamentoDto
import com.example.sicrcb.data.remote.models.CrearPqrsRequest
import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.PqrsDto
import com.example.sicrcb.data.remote.models.consolidarPqrsDuplicadas
import com.example.sicrcb.data.repository.ArchivoAdjunto
import com.example.sicrcb.data.repository.PqrsRepository
import com.example.sicrcb.data.repository.leerArchivoAdjuntoDesdeUri
import com.example.sicrcb.data.repository.validarArchivoAdjunto
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.ui.screens.descargarYAbrirPdf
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

val TIPOS_PQRS_OPCIONES = listOf("Petición", "Queja", "Reclamo", "Sugerencia")

data class PqrsCrearFormState(
    val visible: Boolean = false,
    val tipo: String = "Petición",
    val descripcion: String = "",
    val aptoSeleccionadoAdmin: ApartamentoDto? = null,
    val evidenciaAdjunta: ArchivoAdjunto? = null,
    val cargandoAdjunto: Boolean = false,
    val adjuntoError: String? = null,
    val formError: String? = null
)

data class PqrsEditarFormState(
    val pqr: PqrsDto? = null,
    val tipo: String = "Petición",
    val descripcion: String = "",
    val error: String? = null
) {
    val visible: Boolean get() = pqr != null
}

sealed interface PqrsUiState {
    data object Loading : PqrsUiState

    data class Success(
        val listaPqrs: List<PqrsDto>,
        val miApartamento: MiApartamentoDto? = null,
        val apartamentosAdmin: List<ApartamentoDto> = emptyList(),
        val esAdmin: Boolean = false,
        val filtroEstado: String = "Todas",
        val filtroTipo: String = "Todos",
        val busqueda: String = "",
        val crearForm: PqrsCrearFormState = PqrsCrearFormState(),
        val editarForm: PqrsEditarFormState = PqrsEditarFormState(),
        val pendienteEliminar: PqrsDto? = null,
        val imagenZoomUrl: String? = null,
        val isRefreshing: Boolean = false,
        val guardando: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : PqrsUiState {
        val pqrsFiltradas: List<PqrsDto>
            get() = filtrarPqrs(listaPqrs, filtroEstado, filtroTipo, busqueda)

        val totalPqrs: Int
            get() = listaPqrs.size

        val pendientesCount: Int
            get() = listaPqrs.count { it.estadoSeguro.equals("Pendiente", ignoreCase = true) }

        val enProcesoCount: Int
            get() = listaPqrs.count { it.estadoSeguro.equals("En proceso", ignoreCase = true) }

        val resueltasCount: Int
            get() = listaPqrs.count { it.estadoSeguro.equals("Resuelta", ignoreCase = true) }
    }

    data class Empty(
        val miApartamento: MiApartamentoDto? = null,
        val apartamentosAdmin: List<ApartamentoDto> = emptyList(),
        val esAdmin: Boolean = false,
        val crearForm: PqrsCrearFormState = PqrsCrearFormState(),
        val isRefreshing: Boolean = false,
        val guardando: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : PqrsUiState

    data class Error(
        val message: String,
        val isUnauthorized: Boolean = false
    ) : PqrsUiState
}

fun filtrarPqrs(
    lista: List<PqrsDto>,
    filtroEstado: String,
    filtroTipo: String,
    busqueda: String
): List<PqrsDto> {
    val estadoNorm = filtroEstado.trim().ifBlank { "Todas" }
    val tipoNorm = filtroTipo.trim().ifBlank { "Todos" }
    val query = busqueda.trim()
    return lista
        .filter { estadoNorm.equals("Todas", ignoreCase = true) || it.estadoSeguro.equals(estadoNorm, ignoreCase = true) }
        .filter { tipoNorm.equals("Todos", ignoreCase = true) || it.tipoSeguro.equals(tipoNorm, ignoreCase = true) }
        .filter { pqr ->
            query.isBlank() ||
                pqr.descripcionSegura.contains(query, ignoreCase = true) ||
                pqr.ubicacionTexto.contains(query, ignoreCase = true) ||
                pqr.autorTexto.contains(query, ignoreCase = true) ||
                pqr.tipoSeguro.contains(query, ignoreCase = true) ||
                pqr.idSeguro.toString().contains(query)
        }
}

fun puedeEditarPqrs(estado: String?, esAdmin: Boolean): Boolean {
    if (esAdmin) return false
    return (estado ?: "Pendiente").trim().equals("Pendiente", ignoreCase = true)
}

fun validarDescripcionPqrs(descripcion: String, esEdicion: Boolean = false): String? {
    if (descripcion.isBlank()) {
        return if (esEdicion) {
            "La descripción de la PQR no puede estar vacía."
        } else {
            "Por favor escribe la descripción de la PQR."
        }
    }
    return null
}

class PqrsViewModel(
    private val repository: PqrsRepository,
    private val esAdmin: Boolean,
    private val onUnauthorized: (String) -> Unit = {},
    private val pdfDownloader: suspend (Context, TokenManager, String, String) -> String? = ::descargarYAbrirPdf
) : ViewModel() {

    private val _uiState = MutableStateFlow<PqrsUiState>(PqrsUiState.Loading)
    val uiState: StateFlow<PqrsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var mutationJob: Job? = null
    private var pdfJob: Job? = null
    private var adjuntoJob: Job? = null

    private var loadRequestId = 0L
    private var mutationRequestId = 0L
    private var pdfRequestId = 0L
    private var adjuntoRequestId = 0L

    fun cargar(forzar: Boolean = false) {
        cargarInterno(forzar = forzar, preservarFeedback = false)
    }

    fun reintentar() {
        cargarInterno(forzar = true, preservarFeedback = false)
    }

    private fun cargarInterno(forzar: Boolean, preservarFeedback: Boolean) {
        val actual = _uiState.value
        if (!forzar && (actual is PqrsUiState.Success || actual is PqrsUiState.Empty)) return
        if (!forzar && actual is PqrsUiState.Error && actual.isUnauthorized) return
        if (!forzar && loadJob?.isActive == true) return

        loadJob?.cancel()
        val requestId = ++loadRequestId

        _uiState.update { estadoActual ->
            when (estadoActual) {
                is PqrsUiState.Success -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackMessage else null,
                    feedbackIsError = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackIsError else false
                )
                is PqrsUiState.Empty -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackMessage else null,
                    feedbackIsError = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackIsError else false
                )
                else -> PqrsUiState.Loading
            }
        }

        loadJob = viewModelScope.launch {
            try {
                val miApartamentoObtenido = if (!esAdmin) {
                    try {
                        repository.obtenerMiApartamento()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (esErrorNoAutorizado(e)) throw e
                        obtenerMiApartamentoActual()
                    }
                } else {
                    null
                }
                coroutineContext.ensureActive()

                val aptosAdminObtenidos = if (esAdmin) {
                    try {
                        repository.listarApartamentos()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (esErrorNoAutorizado(e)) throw e
                        obtenerApartamentosAdminActuales()
                    }
                } else {
                    emptyList()
                }
                coroutineContext.ensureActive()

                val crudas = repository.listarPqrs(esAdmin)
                coroutineContext.ensureActive()
                if (!isActive || requestId != loadRequestId) return@launch

                val consolidadas = consolidarPqrsDuplicadas(crudas)

                _uiState.update { estadoActual ->
                    val filtroEstadoPrevio = (estadoActual as? PqrsUiState.Success)?.filtroEstado ?: "Todas"
                    val filtroTipoPrevio = (estadoActual as? PqrsUiState.Success)?.filtroTipo ?: "Todos"
                    val busquedaPrevia = (estadoActual as? PqrsUiState.Success)?.busqueda ?: ""
                    val crearPrevio = extraerCrearForm(estadoActual)
                    val crearActualizado = crearPrevio.copy(
                        aptoSeleccionadoAdmin = crearPrevio.aptoSeleccionadoAdmin
                            ?.let { sel -> aptosAdminObtenidos.firstOrNull { it.idSeguro == sel.idSeguro } ?: sel }
                            ?: aptosAdminObtenidos.firstOrNull()
                    )
                    val editarPrevio = (estadoActual as? PqrsUiState.Success)?.editarForm ?: PqrsEditarFormState()
                    val pendientePrevio = (estadoActual as? PqrsUiState.Success)?.pendienteEliminar
                    val zoomPrevio = (estadoActual as? PqrsUiState.Success)?.imagenZoomUrl
                    val guardandoActual = when (estadoActual) {
                        is PqrsUiState.Success -> estadoActual.guardando
                        is PqrsUiState.Empty -> estadoActual.guardando
                        else -> false
                    }
                    val descargandoActual = when (estadoActual) {
                        is PqrsUiState.Success -> estadoActual.descargandoPdf
                        is PqrsUiState.Empty -> estadoActual.descargandoPdf
                        else -> false
                    }
                    val feedbackMsg = when (estadoActual) {
                        is PqrsUiState.Success -> estadoActual.feedbackMessage
                        is PqrsUiState.Empty -> estadoActual.feedbackMessage
                        else -> null
                    }
                    val feedbackErr = when (estadoActual) {
                        is PqrsUiState.Success -> estadoActual.feedbackIsError
                        is PqrsUiState.Empty -> estadoActual.feedbackIsError
                        else -> false
                    }

                    if (consolidadas.isEmpty()) {
                        PqrsUiState.Empty(
                            miApartamento = miApartamentoObtenido,
                            apartamentosAdmin = aptosAdminObtenidos,
                            esAdmin = esAdmin,
                            crearForm = crearActualizado,
                            isRefreshing = false,
                            guardando = guardandoActual,
                            descargandoPdf = descargandoActual,
                            feedbackMessage = feedbackMsg,
                            feedbackIsError = feedbackErr
                        )
                    } else {
                        PqrsUiState.Success(
                            listaPqrs = consolidadas,
                            miApartamento = miApartamentoObtenido,
                            apartamentosAdmin = aptosAdminObtenidos,
                            esAdmin = esAdmin,
                            filtroEstado = filtroEstadoPrevio,
                            filtroTipo = filtroTipoPrevio,
                            busqueda = busquedaPrevia,
                            crearForm = crearActualizado,
                            editarForm = editarPrevio,
                            pendienteEliminar = pendientePrevio,
                            imagenZoomUrl = zoomPrevio,
                            isRefreshing = false,
                            guardando = guardandoActual,
                            descargandoPdf = descargandoActual,
                            feedbackMessage = feedbackMsg,
                            feedbackIsError = feedbackErr
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != loadRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                    return@launch
                }
                _uiState.value = PqrsUiState.Error(
                    message = extraerMensajeError(e),
                    isUnauthorized = false
                )
            }
        }
    }

    fun seleccionarFiltroEstado(filtro: String) {
        val seguro = filtro.trim().ifBlank { "Todas" }
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) actual.copy(filtroEstado = seguro) else actual
        }
    }

    fun seleccionarFiltroTipo(tipo: String) {
        val seguro = tipo.trim().ifBlank { "Todos" }
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) actual.copy(filtroTipo = seguro) else actual
        }
    }

    fun cambiarBusqueda(query: String) {
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) actual.copy(busqueda = query) else actual
        }
    }

    fun alternarFormularioCrear() {
        val aptos = obtenerApartamentosAdminActuales()
        actualizarCrearForm { form ->
            form.copy(
                visible = !form.visible,
                aptoSeleccionadoAdmin = form.aptoSeleccionadoAdmin ?: aptos.firstOrNull(),
                formError = null
            )
        }
    }

    fun cerrarFormularioCrear() {
        adjuntoRequestId++
        adjuntoJob?.cancel()
        adjuntoJob = null
        actualizarCrearForm {
            it.copy(
                visible = false,
                cargandoAdjunto = false,
                adjuntoError = null,
                formError = null
            )
        }
    }

    fun cambiarTipoCrear(tipo: String) {
        actualizarCrearForm { it.copy(tipo = tipo, formError = null) }
    }

    fun cambiarDescripcionCrear(descripcion: String) {
        actualizarCrearForm { it.copy(descripcion = descripcion, formError = null) }
    }

    fun seleccionarApartamentoAdminCrear(apto: ApartamentoDto) {
        if (!esAdmin) return
        actualizarCrearForm { it.copy(aptoSeleccionadoAdmin = apto, formError = null) }
    }

    fun seleccionarEvidenciaDesdeUri(appContext: Context, uri: Uri) {
        val safeContext = appContext.applicationContext ?: appContext
        adjuntoJob?.cancel()
        val requestId = ++adjuntoRequestId
        actualizarCrearForm { it.copy(cargandoAdjunto = true, adjuntoError = null) }
        adjuntoJob = viewModelScope.launch {
            val resultado = try {
                leerArchivoAdjuntoDesdeUri(safeContext, uri)
            } catch (e: CancellationException) {
                throw e
            }
            if (!isActive || requestId != adjuntoRequestId) return@launch
            resultado.fold(
                onSuccess = { adjunto ->
                    actualizarCrearForm {
                        it.copy(
                            evidenciaAdjunta = adjunto,
                            cargandoAdjunto = false,
                            adjuntoError = null
                        )
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "No se pudo leer el archivo seleccionado."
                    actualizarCrearForm {
                        it.copy(
                            cargandoAdjunto = false,
                            adjuntoError = msg
                        )
                    }
                }
            )
        }
    }

    fun establecerEvidenciaAdjunta(adjunto: ArchivoAdjunto) {
        val error = validarArchivoAdjunto(
            nombre = adjunto.nombre,
            mimeType = adjunto.mimeType,
            tamanioBytes = adjunto.bytes.size
        )
        if (error != null) {
            actualizarCrearForm { it.copy(cargandoAdjunto = false, adjuntoError = error) }
            return
        }
        actualizarCrearForm {
            it.copy(
                evidenciaAdjunta = adjunto,
                cargandoAdjunto = false,
                adjuntoError = null
            )
        }
    }

    fun quitarEvidenciaAdjunta() {
        adjuntoRequestId++
        adjuntoJob?.cancel()
        adjuntoJob = null
        actualizarCrearForm {
            it.copy(
                evidenciaAdjunta = null,
                cargandoAdjunto = false,
                adjuntoError = null
            )
        }
    }

    fun abrirZoomEvidencia(url: String) {
        if (url.isBlank()) return
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) actual.copy(imagenZoomUrl = url) else actual
        }
    }

    fun cerrarZoomEvidencia() {
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) actual.copy(imagenZoomUrl = null) else actual
        }
    }

    fun guardarNuevaPqrs() {
        enviarNuevaPqr()
    }

    fun enviarNuevaPqr() {
        val actual = _uiState.value
        val guardando = when (actual) {
            is PqrsUiState.Success -> actual.guardando
            is PqrsUiState.Empty -> actual.guardando
            else -> return
        }
        val form = extraerCrearForm(actual)
        if (guardando || form.cargandoAdjunto) return

        val error = validarDescripcionPqrs(form.descripcion, esEdicion = false)
        if (error != null) {
            actualizarCrearForm { it.copy(formError = error) }
            establecerFeedback(error, isError = true)
            return
        }

        val idAptoEnviar = if (esAdmin) {
            form.aptoSeleccionadoAdmin?.idSeguro
        } else {
            obtenerMiApartamentoActual()?.idApartamento
        }

        actualizarGuardando(true)
        actualizarCrearForm { it.copy(formError = null, adjuntoError = null) }
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.crearPqrsConEvidencia(
                    request = CrearPqrsRequest(
                        descripcion = form.descripcion.trim(),
                        tipo = form.tipo,
                        idApartamento = idAptoEnviar
                    ),
                    evidencia = form.evidenciaAdjunta
                )
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                actualizarCrearForm {
                    it.copy(
                        visible = false,
                        descripcion = "",
                        evidenciaAdjunta = null,
                        cargandoAdjunto = false,
                        adjuntoError = null,
                        formError = null
                    )
                }
                establecerFeedback(res.textoMensaje, isError = false)
                cargarInterno(forzar = true, preservarFeedback = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != mutationRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                    return@launch
                }
                val msg = extraerMensajeError(e)
                actualizarGuardando(false)
                actualizarCrearForm { it.copy(formError = msg) }
                establecerFeedback(msg, isError = true)
            }
        }
    }

    fun cambiarEstadoPqr(pqr: PqrsDto, nuevoEstado: String) {
        if (!esAdmin || pqr.idSeguro <= 0) return
        val actual = _uiState.value as? PqrsUiState.Success ?: return
        if (actual.guardando) return

        actualizarGuardando(true)
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.actualizarPqrs(
                    pqr.idSeguro,
                    ActualizarPqrsRequest(estado = nuevoEstado)
                )
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                establecerFeedback(res.textoMensaje, isError = false)
                cargarInterno(forzar = true, preservarFeedback = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != mutationRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                    return@launch
                }
                actualizarGuardando(false)
                establecerFeedback(extraerMensajeError(e), isError = true)
            }
        }
    }

    fun abrirEdicionPqr(pqr: PqrsDto) {
        if (!puedeEditarPqrs(pqr.estadoSeguro, esAdmin)) return
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) {
                actual.copy(
                    editarForm = PqrsEditarFormState(
                        pqr = pqr,
                        tipo = pqr.tipoSeguro,
                        descripcion = pqr.descripcionSegura,
                        error = null
                    )
                )
            } else {
                actual
            }
        }
    }

    fun cerrarEdicionPqr() {
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) {
                actual.copy(editarForm = PqrsEditarFormState())
            } else {
                actual
            }
        }
    }

    fun cambiarTipoEdicion(tipo: String) {
        actualizarEditarForm { it.copy(tipo = tipo, error = null) }
    }

    fun cambiarDescripcionEdicion(descripcion: String) {
        actualizarEditarForm { it.copy(descripcion = descripcion, error = null) }
    }

    fun guardarEdicionPqr() {
        if (esAdmin) return
        val actual = _uiState.value as? PqrsUiState.Success ?: return
        if (actual.guardando) return
        val form = actual.editarForm
        val pqr = form.pqr ?: return
        if (!puedeEditarPqrs(pqr.estadoSeguro, esAdmin)) return

        val error = validarDescripcionPqrs(form.descripcion, esEdicion = true)
        if (error != null) {
            actualizarEditarForm { it.copy(error = error) }
            return
        }

        actualizarGuardando(true)
        actualizarEditarForm { it.copy(error = null) }
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.actualizarPqrs(
                    pqr.idSeguro,
                    ActualizarPqrsRequest(
                        descripcion = form.descripcion.trim(),
                        tipo = form.tipo
                    )
                )
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                cerrarEdicionPqr()
                establecerFeedback(res.textoMensaje, isError = false)
                cargarInterno(forzar = true, preservarFeedback = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != mutationRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                    return@launch
                }
                actualizarGuardando(false)
                actualizarEditarForm { it.copy(error = extraerMensajeError(e)) }
            }
        }
    }

    fun solicitarEliminarPqr(pqr: PqrsDto) {
        if (!esAdmin) return
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) actual.copy(pendienteEliminar = pqr) else actual
        }
    }

    fun descartarEliminarPqr() {
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) actual.copy(pendienteEliminar = null) else actual
        }
    }

    fun confirmarEliminarPqr(pqrId: Int) {
        if (!esAdmin || pqrId <= 0) return
        val actual = _uiState.value as? PqrsUiState.Success ?: return
        if (actual.guardando) return

        _uiState.update {
            if (it is PqrsUiState.Success) it.copy(pendienteEliminar = null, guardando = true) else it
        }
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.eliminarPqrs(pqrId)
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                establecerFeedback(res.textoMensaje, isError = false)
                cargarInterno(forzar = true, preservarFeedback = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != mutationRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                    return@launch
                }
                actualizarGuardando(false)
                establecerFeedback(extraerMensajeError(e), isError = true)
            }
        }
    }

    fun descargarInformeAdminPdf(appContext: Context, tokenManager: TokenManager) {
        if (!esAdmin) return
        ejecutarDescargaPdf(
            appContext = appContext,
            tokenManager = tokenManager,
            endpointRelativo = "reportes/admin/pqrs-pdf",
            nombreArchivo = "informe_pqrs.pdf"
        )
    }

    fun descargarRadicadoPdf(appContext: Context, tokenManager: TokenManager, pqrId: Int) {
        if (pqrId <= 0) return
        ejecutarDescargaPdf(
            appContext = appContext,
            tokenManager = tokenManager,
            endpointRelativo = "reportes/residente/comprobante-pqr-pdf/$pqrId",
            nombreArchivo = "radicado_pqr_${pqrId}.pdf"
        )
    }

    private fun ejecutarDescargaPdf(
        appContext: Context,
        tokenManager: TokenManager,
        endpointRelativo: String,
        nombreArchivo: String
    ) {
        val actual = _uiState.value
        val descargandoActualmente = when (actual) {
            is PqrsUiState.Success -> actual.descargandoPdf
            is PqrsUiState.Empty -> actual.descargandoPdf
            else -> return
        }
        if (descargandoActualmente || pdfJob?.isActive == true) return

        val safeContext = appContext.applicationContext ?: appContext
        actualizarDescargandoPdf(true)
        val requestId = ++pdfRequestId
        pdfJob = viewModelScope.launch {
            val error = try {
                pdfDownloader(safeContext, tokenManager, endpointRelativo, nombreArchivo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != pdfRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                    return@launch
                }
                extraerMensajeError(e)
            }
            if (!isActive || requestId != pdfRequestId) return@launch
            val esErr = error != null
            val mensajeFeedback = error ?: "Reporte descargado y abierto: $nombreArchivo"
            _uiState.update { estado ->
                when (estado) {
                    is PqrsUiState.Success -> estado.copy(
                        descargandoPdf = false,
                        feedbackMessage = mensajeFeedback,
                        feedbackIsError = esErr
                    )
                    is PqrsUiState.Empty -> estado.copy(
                        descargandoPdf = false,
                        feedbackMessage = mensajeFeedback,
                        feedbackIsError = esErr
                    )
                    else -> estado
                }
            }
        }
    }

    fun limpiarMensaje() {
        _uiState.update { actual ->
            when (actual) {
                is PqrsUiState.Success -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                is PqrsUiState.Empty -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                else -> actual
            }
        }
    }

    fun limpiarAlCerrarSesion() {
        cancelarTodosLosJobs()
        _uiState.value = PqrsUiState.Loading
    }

    private fun manejarNoAutorizado(msg: String) {
        cancelarTodosLosJobs()
        _uiState.value = PqrsUiState.Error(message = msg, isUnauthorized = true)
        SessionEventBus.notifySessionExpired(msg)
        onUnauthorized(msg)
    }

    private fun cancelarTodosLosJobs() {
        loadRequestId++
        mutationRequestId++
        pdfRequestId++
        adjuntoRequestId++
        loadJob?.cancel()
        loadJob = null
        mutationJob?.cancel()
        mutationJob = null
        pdfJob?.cancel()
        pdfJob = null
        adjuntoJob?.cancel()
        adjuntoJob = null
    }

    private fun obtenerMiApartamentoActual(): MiApartamentoDto? {
        return when (val actual = _uiState.value) {
            is PqrsUiState.Success -> actual.miApartamento
            is PqrsUiState.Empty -> actual.miApartamento
            else -> null
        }
    }

    private fun obtenerApartamentosAdminActuales(): List<ApartamentoDto> {
        return when (val actual = _uiState.value) {
            is PqrsUiState.Success -> actual.apartamentosAdmin
            is PqrsUiState.Empty -> actual.apartamentosAdmin
            else -> emptyList()
        }
    }

    private fun extraerCrearForm(estado: PqrsUiState): PqrsCrearFormState {
        return when (estado) {
            is PqrsUiState.Success -> estado.crearForm
            is PqrsUiState.Empty -> estado.crearForm
            else -> PqrsCrearFormState()
        }
    }

    private fun actualizarCrearForm(transform: (PqrsCrearFormState) -> PqrsCrearFormState) {
        _uiState.update { actual ->
            when (actual) {
                is PqrsUiState.Success -> actual.copy(crearForm = transform(actual.crearForm))
                is PqrsUiState.Empty -> actual.copy(crearForm = transform(actual.crearForm))
                else -> actual
            }
        }
    }

    private fun actualizarEditarForm(transform: (PqrsEditarFormState) -> PqrsEditarFormState) {
        _uiState.update { actual ->
            if (actual is PqrsUiState.Success) {
                actual.copy(editarForm = transform(actual.editarForm))
            } else {
                actual
            }
        }
    }

    private fun actualizarGuardando(valor: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is PqrsUiState.Success -> actual.copy(guardando = valor)
                is PqrsUiState.Empty -> actual.copy(guardando = valor)
                else -> actual
            }
        }
    }

    private fun actualizarDescargandoPdf(valor: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is PqrsUiState.Success -> actual.copy(
                    descargandoPdf = valor,
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                is PqrsUiState.Empty -> actual.copy(
                    descargandoPdf = valor,
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                else -> actual
            }
        }
    }

    private fun establecerFeedback(message: String, isError: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is PqrsUiState.Success -> actual.copy(feedbackMessage = message, feedbackIsError = isError)
                is PqrsUiState.Empty -> actual.copy(feedbackMessage = message, feedbackIsError = isError)
                else -> actual
            }
        }
    }
}

class PqrsViewModelFactory(
    private val repository: PqrsRepository,
    private val esAdmin: Boolean,
    private val onUnauthorized: (String) -> Unit = {},
    private val pdfDownloader: suspend (Context, TokenManager, String, String) -> String? = ::descargarYAbrirPdf
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PqrsViewModel::class.java)) {
            return PqrsViewModel(repository, esAdmin, onUnauthorized, pdfDownloader) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
