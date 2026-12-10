package com.example.sicrcb.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.models.ActualizarMultaRequest
import com.example.sicrcb.data.remote.models.ActualizarTipoMultaRequest
import com.example.sicrcb.data.remote.models.ApartamentoDto
import com.example.sicrcb.data.remote.models.CrearMultaRequest
import com.example.sicrcb.data.remote.models.CrearTipoMultaRequest
import com.example.sicrcb.data.remote.models.MultaDto
import com.example.sicrcb.data.remote.models.TipoMultaDto
import com.example.sicrcb.data.repository.ArchivoAdjunto
import com.example.sicrcb.data.repository.MultasRepository
import com.example.sicrcb.data.repository.leerArchivoAdjuntoDesdeUri
import com.example.sicrcb.data.repository.validarArchivoAdjunto
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.ui.screens.descargarYAbrirPdf
import com.example.sicrcb.ui.screens.esErrorNoAutorizado
import com.example.sicrcb.ui.screens.extraerMensajeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MultasCrearFormState(
    val visible: Boolean = false,
    val nombre: String = "",
    val descripcion: String = "",
    val evidencia: String = "",
    val tipoSeleccionado: TipoMultaDto? = null,
    val aptoSeleccionado: ApartamentoDto? = null,
    val formError: String? = null
)

data class MultasEditarFormState(
    val multa: MultaDto? = null,
    val nombre: String = "",
    val descripcion: String = "",
    val evidencia: String = "",
    val tipoSeleccionado: TipoMultaDto? = null,
    val aptoSeleccionado: ApartamentoDto? = null,
    val error: String? = null
) {
    val visible: Boolean get() = multa != null
}

data class TiposMultaCatalogoState(
    val dialogoVisible: Boolean = false,
    val formVisible: Boolean = false,
    val editando: TipoMultaDto? = null,
    val numero: String = "",
    val descripcion: String = "",
    val valor: String = "",
    val estado: String = "Activa",
    val error: String? = null
)

sealed interface MultasUiState {
    data object Loading : MultasUiState

    data class Success(
        val multas: List<MultaDto>,
        val tiposMulta: List<TipoMultaDto> = emptyList(),
        val apartamentos: List<ApartamentoDto> = emptyList(),
        val esAdmin: Boolean = false,
        val filtroEstado: String = "Todas",
        val busqueda: String = "",
        val pestanaResidente: String = "sanciones",
        val crearForm: MultasCrearFormState = MultasCrearFormState(),
        val editarForm: MultasEditarFormState = MultasEditarFormState(),
        val catalogoTipos: TiposMultaCatalogoState = TiposMultaCatalogoState(),
        val pendienteEliminar: MultaDto? = null,
        val subiendoComprobanteMultaId: Int? = null,
        val imagenZoomUrl: String? = null,
        val isRefreshing: Boolean = false,
        val guardando: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : MultasUiState {
        val multasFiltradas: List<MultaDto>
            get() = filtrarMultas(multas, filtroEstado, busqueda)

        val totalMultas: Int
            get() = multas.size

        val activasCount: Int
            get() = multas.count { !it.estadoSeguro.equals("Resuelta", ignoreCase = true) }

        val montoTotal: Double
            get() = multas.sumOf { it.montoSeguro }

        val saldoPendiente: Double
            get() = multas
                .filter { it.estadoSeguro.equals("Pendiente", ignoreCase = true) }
                .sumOf { it.montoSeguro }

        val pendientesCount: Int
            get() = multas.count { it.estadoSeguro.equals("Pendiente", ignoreCase = true) }

        val resueltasCount: Int
            get() = multas.count {
                it.estadoSeguro.equals("Resuelta", ignoreCase = true) ||
                    it.estadoSeguro.equals("Pagada", ignoreCase = true)
            }
    }

    data class Empty(
        val tiposMulta: List<TipoMultaDto> = emptyList(),
        val apartamentos: List<ApartamentoDto> = emptyList(),
        val esAdmin: Boolean = false,
        val pestanaResidente: String = "sanciones",
        val crearForm: MultasCrearFormState = MultasCrearFormState(),
        val catalogoTipos: TiposMultaCatalogoState = TiposMultaCatalogoState(),
        val isRefreshing: Boolean = false,
        val guardando: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : MultasUiState

    data class Error(
        val message: String,
        val isUnauthorized: Boolean = false
    ) : MultasUiState
}

fun filtrarMultas(
    multas: List<MultaDto>,
    filtroEstado: String,
    busqueda: String
): List<MultaDto> {
    val filtroNorm = filtroEstado.trim().ifBlank { "Todas" }
    val query = busqueda.trim()
    return multas
        .filter { filtroNorm.equals("Todas", ignoreCase = true) || it.estadoSeguro.equals(filtroNorm, ignoreCase = true) }
        .filter { multa ->
            query.isBlank() ||
                multa.nombreSeguro.contains(query, ignoreCase = true) ||
                multa.descripcionSegura.contains(query, ignoreCase = true) ||
                multa.ubicacionTexto.contains(query, ignoreCase = true)
        }
}

fun validarNuevaMulta(
    nombre: String,
    descripcion: String,
    tipoId: Int?,
    apartamentoId: Int?
): String? {
    if (nombre.isBlank() || descripcion.isBlank() || tipoId == null || apartamentoId == null) {
        return "Completa el motivo, descripción, tipo de multa y apartamento."
    }
    return null
}

fun validarEdicionMulta(nombre: String, descripcion: String): String? {
    if (nombre.isBlank() || descripcion.isBlank()) {
        return "El motivo y la descripción no pueden estar vacíos."
    }
    return null
}

fun validarTipoMulta(
    numero: String,
    descripcion: String,
    valorTexto: String
): String? {
    val valor = valorTexto.trim().toDoubleOrNull()
    if (numero.isBlank() || descripcion.isBlank() || valor == null || valor < 0) {
        return "Completa número, descripción y un valor válido (>= 0)."
    }
    return null
}

class MultasViewModel(
    private val repository: MultasRepository,
    private val esAdmin: Boolean,
    private val onUnauthorized: (String) -> Unit = {},
    private val pdfDownloader: suspend (Context, TokenManager, String, String) -> String? = ::descargarYAbrirPdf
) : ViewModel() {

    private val _uiState = MutableStateFlow<MultasUiState>(MultasUiState.Loading)
    val uiState: StateFlow<MultasUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var tiposJob: Job? = null
    private var mutationJob: Job? = null
    private var pdfJob: Job? = null

    private var loadRequestId = 0L
    private var tiposRequestId = 0L
    private var mutationRequestId = 0L
    private var pdfRequestId = 0L

    fun cargar(forzar: Boolean = false) {
        cargarInterno(forzar = forzar, preservarFeedback = false)
    }

    fun reintentar() {
        cargarInterno(forzar = true, preservarFeedback = false)
    }

    private fun cargarInterno(forzar: Boolean, preservarFeedback: Boolean) {
        val actual = _uiState.value
        if (!forzar && (actual is MultasUiState.Success || actual is MultasUiState.Empty)) return
        if (!forzar && actual is MultasUiState.Error && actual.isUnauthorized) return
        if (!forzar && loadJob?.isActive == true) return

        loadJob?.cancel()
        val requestId = ++loadRequestId

        _uiState.update { estadoActual ->
            when (estadoActual) {
                is MultasUiState.Success -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackMessage else null,
                    feedbackIsError = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackIsError else false
                )
                is MultasUiState.Empty -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackMessage else null,
                    feedbackIsError = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackIsError else false
                )
                else -> MultasUiState.Loading
            }
        }

        loadJob = viewModelScope.launch {
            try {
                val respuesta = repository.listarMultas(esAdmin)
                coroutineContext.ensureActive()

                val tiposObtenidos = try {
                    repository.listarTiposMulta()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (esErrorNoAutorizado(e)) throw e
                    obtenerTiposActuales()
                }
                coroutineContext.ensureActive()

                val aptosObtenidos = if (esAdmin) {
                    try {
                        repository.listarApartamentos()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (esErrorNoAutorizado(e)) throw e
                        obtenerApartamentosActuales()
                    }
                } else {
                    emptyList()
                }
                coroutineContext.ensureActive()
                if (!isActive || requestId != loadRequestId) return@launch

                val multasUnicas = respuesta.distinctBy { item ->
                    if (item.idSeguro > 0) "id_${item.idSeguro}" else "obj_${System.identityHashCode(item)}"
                }

                _uiState.update { estadoActual ->
                    val filtroPrevio = (estadoActual as? MultasUiState.Success)?.filtroEstado ?: "Todas"
                    val busquedaPrevia = (estadoActual as? MultasUiState.Success)?.busqueda ?: ""
                    val pestanaPrevia = when (estadoActual) {
                        is MultasUiState.Success -> estadoActual.pestanaResidente
                        is MultasUiState.Empty -> estadoActual.pestanaResidente
                        else -> "sanciones"
                    }
                    val crearPrevio = extraerCrearForm(estadoActual)
                    val crearActualizado = crearPrevio.copy(
                        tipoSeleccionado = crearPrevio.tipoSeleccionado
                            ?.let { sel -> tiposObtenidos.firstOrNull { it.idSeguro == sel.idSeguro } ?: sel }
                            ?: tiposObtenidos.firstOrNull(),
                        aptoSeleccionado = crearPrevio.aptoSeleccionado
                            ?.let { sel -> aptosObtenidos.firstOrNull { it.idSeguro == sel.idSeguro } ?: sel }
                            ?: aptosObtenidos.firstOrNull()
                    )
                    val editarPrevio = (estadoActual as? MultasUiState.Success)?.editarForm ?: MultasEditarFormState()
                    val catalogoPrevio = extraerCatalogoTipos(estadoActual)
                    val pendientePrevio = (estadoActual as? MultasUiState.Success)?.pendienteEliminar
                    val subiendoComprobantePrevio = (estadoActual as? MultasUiState.Success)?.subiendoComprobanteMultaId
                    val zoomPrevio = (estadoActual as? MultasUiState.Success)?.imagenZoomUrl
                    val guardandoActual = when (estadoActual) {
                        is MultasUiState.Success -> estadoActual.guardando
                        is MultasUiState.Empty -> estadoActual.guardando
                        else -> false
                    }
                    val descargandoActual = when (estadoActual) {
                        is MultasUiState.Success -> estadoActual.descargandoPdf
                        is MultasUiState.Empty -> estadoActual.descargandoPdf
                        else -> false
                    }
                    val feedbackMsg = when (estadoActual) {
                        is MultasUiState.Success -> estadoActual.feedbackMessage
                        is MultasUiState.Empty -> estadoActual.feedbackMessage
                        else -> null
                    }
                    val feedbackErr = when (estadoActual) {
                        is MultasUiState.Success -> estadoActual.feedbackIsError
                        is MultasUiState.Empty -> estadoActual.feedbackIsError
                        else -> false
                    }

                    if (multasUnicas.isEmpty()) {
                        MultasUiState.Empty(
                            tiposMulta = tiposObtenidos,
                            apartamentos = aptosObtenidos,
                            esAdmin = esAdmin,
                            pestanaResidente = pestanaPrevia,
                            crearForm = crearActualizado,
                            catalogoTipos = catalogoPrevio,
                            isRefreshing = false,
                            guardando = guardandoActual,
                            descargandoPdf = descargandoActual,
                            feedbackMessage = feedbackMsg,
                            feedbackIsError = feedbackErr
                        )
                    } else {
                        MultasUiState.Success(
                            multas = multasUnicas,
                            tiposMulta = tiposObtenidos,
                            apartamentos = aptosObtenidos,
                            esAdmin = esAdmin,
                            filtroEstado = filtroPrevio,
                            busqueda = busquedaPrevia,
                            pestanaResidente = pestanaPrevia,
                            crearForm = crearActualizado,
                            editarForm = editarPrevio,
                            catalogoTipos = catalogoPrevio,
                            pendienteEliminar = pendientePrevio,
                            subiendoComprobanteMultaId = subiendoComprobantePrevio,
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
                _uiState.value = MultasUiState.Error(
                    message = extraerMensajeError(e),
                    isUnauthorized = false
                )
            }
        }
    }

    fun seleccionarFiltro(filtro: String) {
        val seguro = filtro.trim().ifBlank { "Todas" }
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) actual.copy(filtroEstado = seguro) else actual
        }
    }

    fun cambiarBusqueda(query: String) {
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) actual.copy(busqueda = query) else actual
        }
    }

    fun seleccionarPestanaResidente(pestana: String) {
        if (esAdmin) return
        val segura = if (pestana == "manual") "manual" else "sanciones"
        _uiState.update { actual ->
            when (actual) {
                is MultasUiState.Success -> actual.copy(pestanaResidente = segura)
                is MultasUiState.Empty -> actual.copy(pestanaResidente = segura)
                else -> actual
            }
        }
    }

    fun alternarFormularioCrear() {
        if (!esAdmin) return
        val tipos = obtenerTiposActuales()
        val aptos = obtenerApartamentosActuales()
        actualizarCrearForm { form ->
            val nuevoVisible = !form.visible
            form.copy(
                visible = nuevoVisible,
                tipoSeleccionado = form.tipoSeleccionado ?: tipos.firstOrNull(),
                aptoSeleccionado = form.aptoSeleccionado ?: aptos.firstOrNull(),
                formError = null
            )
        }
    }

    fun cerrarFormularioCrear() {
        actualizarCrearForm { form ->
            form.copy(
                visible = false,
                formError = null
            )
        }
    }

    fun cambiarNombreCrear(valor: String) {
        actualizarCrearForm { it.copy(nombre = valor, formError = null) }
    }

    fun cambiarDescripcionCrear(valor: String) {
        actualizarCrearForm { it.copy(descripcion = valor, formError = null) }
    }

    fun cambiarEvidenciaCrear(valor: String) {
        actualizarCrearForm { it.copy(evidencia = valor, formError = null) }
    }

    fun seleccionarTipoCrear(tipo: TipoMultaDto) {
        actualizarCrearForm { it.copy(tipoSeleccionado = tipo, formError = null) }
    }

    fun seleccionarApartamentoCrear(apto: ApartamentoDto) {
        actualizarCrearForm { it.copy(aptoSeleccionado = apto, formError = null) }
    }

    fun guardarNuevaMulta() {
        if (!esAdmin) return
        val actual = _uiState.value
        val guardando = when (actual) {
            is MultasUiState.Success -> actual.guardando
            is MultasUiState.Empty -> actual.guardando
            else -> return
        }
        if (guardando) return

        val form = extraerCrearForm(actual)
        val tipoSel = form.tipoSeleccionado
        val aptoSel = form.aptoSeleccionado
        val error = validarNuevaMulta(
            nombre = form.nombre,
            descripcion = form.descripcion,
            tipoId = tipoSel?.idSeguro,
            apartamentoId = aptoSel?.idSeguro
        )
        if (error != null || tipoSel == null || aptoSel == null) {
            val msg = error ?: "Completa el motivo, descripción, tipo de multa y apartamento."
            actualizarCrearForm { it.copy(formError = msg) }
            establecerFeedback(msg, isError = true)
            return
        }

        actualizarGuardando(true)
        actualizarCrearForm { it.copy(formError = null) }
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.crearMulta(
                    CrearMultaRequest(
                        nombre = form.nombre.trim(),
                        descripcion = form.descripcion.trim(),
                        idTipoMulta = tipoSel.idSeguro,
                        idApartamento = aptoSel.idSeguro,
                        evidencia = form.evidencia.trim().ifBlank { "Sin evidencia adjunta" }
                    )
                )
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                actualizarCrearForm {
                    it.copy(
                        visible = false,
                        nombre = "",
                        descripcion = "",
                        evidencia = "",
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

    fun abrirEdicionMulta(multa: MultaDto) {
        if (!esAdmin) return
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) {
                val tipoInicial = actual.tiposMulta.firstOrNull { it.idSeguro == multa.idTipoMulta }
                    ?: actual.crearForm.tipoSeleccionado
                    ?: actual.tiposMulta.firstOrNull()
                val aptoInicial = actual.apartamentos.firstOrNull { it.idSeguro == multa.idApartamento }
                    ?: actual.crearForm.aptoSeleccionado
                    ?: actual.apartamentos.firstOrNull()
                actual.copy(
                    editarForm = MultasEditarFormState(
                        multa = multa,
                        nombre = multa.nombre ?: "",
                        descripcion = multa.descripcion ?: "",
                        evidencia = multa.evidencia ?: "",
                        tipoSeleccionado = tipoInicial,
                        aptoSeleccionado = aptoInicial,
                        error = null
                    )
                )
            } else {
                actual
            }
        }
    }

    fun cerrarEdicionMulta() {
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) {
                actual.copy(editarForm = MultasEditarFormState())
            } else {
                actual
            }
        }
    }

    fun cambiarNombreEdicion(valor: String) {
        actualizarEditarForm { it.copy(nombre = valor, error = null) }
    }

    fun cambiarDescripcionEdicion(valor: String) {
        actualizarEditarForm { it.copy(descripcion = valor, error = null) }
    }

    fun cambiarEvidenciaEdicion(valor: String) {
        actualizarEditarForm { it.copy(evidencia = valor, error = null) }
    }

    fun seleccionarTipoEdicion(tipo: TipoMultaDto) {
        actualizarEditarForm { it.copy(tipoSeleccionado = tipo, error = null) }
    }

    fun seleccionarApartamentoEdicion(apto: ApartamentoDto) {
        actualizarEditarForm { it.copy(aptoSeleccionado = apto, error = null) }
    }

    fun guardarEdicionMulta() {
        if (!esAdmin) return
        val actual = _uiState.value as? MultasUiState.Success ?: return
        if (actual.guardando) return
        val form = actual.editarForm
        val multa = form.multa ?: return

        val error = validarEdicionMulta(form.nombre, form.descripcion)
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
                val res = repository.actualizarMulta(
                    multa.idSeguro,
                    ActualizarMultaRequest(
                        nombre = form.nombre.trim(),
                        descripcion = form.descripcion.trim(),
                        idTipoMulta = form.tipoSeleccionado?.idSeguro,
                        idApartamento = form.aptoSeleccionado?.idSeguro,
                        evidencia = form.evidencia.trim().ifBlank { "Sin evidencia adjunta" }
                    )
                )
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                cerrarEdicionMulta()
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

    fun marcarMultaResuelta(multa: MultaDto) {
        if (!esAdmin || multa.idSeguro <= 0) return
        val actual = _uiState.value
        val guardando = (actual as? MultasUiState.Success)?.guardando ?: return
        if (guardando) return

        actualizarGuardando(true)
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.actualizarMulta(
                    multa.idSeguro,
                    ActualizarMultaRequest(estado = "Resuelta")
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

    fun solicitarEliminarMulta(multa: MultaDto) {
        if (!esAdmin) return
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) actual.copy(pendienteEliminar = multa) else actual
        }
    }

    fun descartarEliminarMulta() {
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) actual.copy(pendienteEliminar = null) else actual
        }
    }

    fun confirmarEliminarMulta(multaId: Int) {
        if (!esAdmin || multaId <= 0) return
        val actual = _uiState.value as? MultasUiState.Success ?: return
        if (actual.guardando) return

        _uiState.update {
            if (it is MultasUiState.Success) it.copy(pendienteEliminar = null, guardando = true) else it
        }
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.eliminarMulta(multaId)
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

    fun subirComprobanteDesdeUri(appContext: Context, multaId: Int, uri: Uri) {
        val actual = _uiState.value as? MultasUiState.Success ?: return
        if (multaId <= 0 || actual.guardando || actual.subiendoComprobanteMultaId != null) return

        val safeContext = appContext.applicationContext ?: appContext
        actualizarSubiendoComprobante(multaId)
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            val lectura = try {
                leerArchivoAdjuntoDesdeUri(safeContext, uri)
            } catch (e: CancellationException) {
                throw e
            }
            if (!isActive || requestId != mutationRequestId) return@launch
            lectura.fold(
                onSuccess = { adjunto ->
                    ejecutarSubidaComprobanteInterna(multaId, adjunto, requestId)
                },
                onFailure = { err ->
                    actualizarSubiendoComprobante(null)
                    establecerFeedback(
                        err.message ?: "No se pudo leer el comprobante seleccionado.",
                        isError = true
                    )
                }
            )
        }
    }

    fun subirComprobante(multaId: Int, comprobante: ArchivoAdjunto) {
        val actual = _uiState.value as? MultasUiState.Success ?: return
        if (multaId <= 0 || actual.guardando || actual.subiendoComprobanteMultaId != null) return

        val error = validarArchivoAdjunto(
            nombre = comprobante.nombre,
            mimeType = comprobante.mimeType,
            tamanioBytes = comprobante.bytes.size
        )
        if (error != null) {
            establecerFeedback(error, isError = true)
            return
        }

        actualizarSubiendoComprobante(multaId)
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            ejecutarSubidaComprobanteInterna(multaId, comprobante, requestId)
        }
    }

    private suspend fun CoroutineScope.ejecutarSubidaComprobanteInterna(
        multaId: Int,
        comprobante: ArchivoAdjunto,
        requestId: Long
    ) {
        try {
            val res = repository.subirComprobanteMulta(multaId, comprobante)
            if (!isActive || requestId != mutationRequestId) return
            actualizarSubiendoComprobante(null)
            establecerFeedback(res.textoMensaje, isError = false)
            cargarInterno(forzar = true, preservarFeedback = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isActive || requestId != mutationRequestId) return
            if (esErrorNoAutorizado(e)) {
                manejarNoAutorizado(extraerMensajeError(e))
                return
            }
            actualizarSubiendoComprobante(null)
            establecerFeedback(extraerMensajeError(e), isError = true)
        }
    }

    fun abrirZoomComprobante(url: String) {
        if (url.isBlank()) return
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) actual.copy(imagenZoomUrl = url) else actual
        }
    }

    fun cerrarZoomComprobante() {
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) actual.copy(imagenZoomUrl = null) else actual
        }
    }

    fun abrirDialogoTipos() {
        if (!esAdmin) return
        actualizarCatalogoTipos { it.copy(dialogoVisible = true, formVisible = false, error = null) }
    }

    fun cerrarDialogoTipos() {
        actualizarCatalogoTipos { TiposMultaCatalogoState(dialogoVisible = false) }
    }

    fun abrirFormularioTipo(tipo: TipoMultaDto?) {
        if (!esAdmin) return
        actualizarCatalogoTipos {
            it.copy(
                dialogoVisible = true,
                formVisible = true,
                editando = tipo,
                numero = tipo?.numeroSeguro ?: "",
                descripcion = tipo?.descripcionSegura ?: "",
                valor = if (tipo != null) tipo.valorSeguro.toLong().toString() else "",
                estado = tipo?.estado?.takeIf { est -> est.isNotBlank() } ?: "Activa",
                error = null
            )
        }
    }

    fun cerrarFormularioTipo() {
        actualizarCatalogoTipos { it.copy(formVisible = false, editando = null, error = null) }
    }

    fun cambiarTipoNumero(valor: String) {
        actualizarCatalogoTipos { it.copy(numero = valor, error = null) }
    }

    fun cambiarTipoDescripcion(valor: String) {
        actualizarCatalogoTipos { it.copy(descripcion = valor, error = null) }
    }

    fun cambiarTipoValor(valor: String) {
        actualizarCatalogoTipos { it.copy(valor = valor, error = null) }
    }

    fun cambiarTipoEstado(estado: String) {
        actualizarCatalogoTipos { it.copy(estado = estado, error = null) }
    }

    fun guardarTipoMulta() {
        if (!esAdmin) return
        val actual = _uiState.value
        val guardando = when (actual) {
            is MultasUiState.Success -> actual.guardando
            is MultasUiState.Empty -> actual.guardando
            else -> return
        }
        if (guardando) return

        val catalogo = extraerCatalogoTipos(actual)
        val error = validarTipoMulta(catalogo.numero, catalogo.descripcion, catalogo.valor)
        if (error != null) {
            actualizarCatalogoTipos { it.copy(error = error) }
            return
        }
        val numero = catalogo.numero.trim()
        val descripcion = catalogo.descripcion.trim()
        val valor = catalogo.valor.trim().toDouble()
        val editando = catalogo.editando

        actualizarGuardando(true)
        actualizarCatalogoTipos { it.copy(error = null) }
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = if (editando != null) {
                    repository.actualizarTipoMulta(
                        editando.idSeguro,
                        ActualizarTipoMultaRequest(
                            numero = numero,
                            descripcion = descripcion,
                            valor = valor,
                            estado = catalogo.estado
                        )
                    )
                } else {
                    repository.crearTipoMulta(
                        CrearTipoMultaRequest(
                            numero = numero,
                            descripcion = descripcion,
                            valor = valor,
                            estado = catalogo.estado
                        )
                    )
                }
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                actualizarCatalogoTipos { it.copy(formVisible = false, editando = null, error = null) }
                establecerFeedback(res.textoMensaje, isError = false)
                recargarTipos()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != mutationRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                    return@launch
                }
                actualizarGuardando(false)
                actualizarCatalogoTipos { it.copy(error = extraerMensajeError(e)) }
            }
        }
    }

    fun alternarEstadoTipo(tipo: TipoMultaDto) {
        if (!esAdmin) return
        val actual = _uiState.value
        val guardando = when (actual) {
            is MultasUiState.Success -> actual.guardando
            is MultasUiState.Empty -> actual.guardando
            else -> return
        }
        if (guardando) return

        val nuevoEstado = if (tipo.estado.equals("Activa", ignoreCase = true)) "Inactiva" else "Activa"
        actualizarGuardando(true)
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.actualizarTipoMulta(
                    tipo.idSeguro,
                    ActualizarTipoMultaRequest(estado = nuevoEstado)
                )
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                establecerFeedback(res.textoMensaje, isError = false)
                recargarTipos()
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

    private fun recargarTipos() {
        tiposJob?.cancel()
        val requestId = ++tiposRequestId
        tiposJob = viewModelScope.launch {
            try {
                val tipos = repository.listarTiposMulta()
                coroutineContext.ensureActive()
                if (!isActive || requestId != tiposRequestId) return@launch
                _uiState.update { estado ->
                    when (estado) {
                        is MultasUiState.Success -> estado.copy(
                            tiposMulta = tipos,
                            crearForm = estado.crearForm.copy(
                                tipoSeleccionado = estado.crearForm.tipoSeleccionado
                                    ?.let { sel -> tipos.firstOrNull { it.idSeguro == sel.idSeguro } ?: sel }
                                    ?: tipos.firstOrNull()
                            )
                        )
                        is MultasUiState.Empty -> estado.copy(
                            tiposMulta = tipos,
                            crearForm = estado.crearForm.copy(
                                tipoSeleccionado = estado.crearForm.tipoSeleccionado
                                    ?.let { sel -> tipos.firstOrNull { it.idSeguro == sel.idSeguro } ?: sel }
                                    ?: tipos.firstOrNull()
                            )
                        )
                        else -> estado
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != tiposRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                }
            }
        }
    }

    fun descargarCarteraPdf(appContext: Context, tokenManager: TokenManager) {
        if (!esAdmin) return
        ejecutarDescargaPdf(
            appContext = appContext,
            tokenManager = tokenManager,
            endpointRelativo = "reportes/admin/multas-pdf",
            nombreArchivo = "reporte_cartera_multas.pdf"
        )
    }

    fun descargarPazYSalvoPdf(appContext: Context, tokenManager: TokenManager) {
        ejecutarDescargaPdf(
            appContext = appContext,
            tokenManager = tokenManager,
            endpointRelativo = "reportes/residente/paz-y-salvo-pdf",
            nombreArchivo = "paz_y_salvo.pdf"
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
            is MultasUiState.Success -> actual.descargandoPdf
            is MultasUiState.Empty -> actual.descargandoPdf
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
                    is MultasUiState.Success -> estado.copy(
                        descargandoPdf = false,
                        feedbackMessage = mensajeFeedback,
                        feedbackIsError = esErr
                    )
                    is MultasUiState.Empty -> estado.copy(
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
                is MultasUiState.Success -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                is MultasUiState.Empty -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                else -> actual
            }
        }
    }

    fun limpiarAlCerrarSesion() {
        cancelarTodosLosJobs()
        _uiState.value = MultasUiState.Loading
    }

    private fun manejarNoAutorizado(msg: String) {
        cancelarTodosLosJobs()
        _uiState.value = MultasUiState.Error(message = msg, isUnauthorized = true)
        SessionEventBus.notifySessionExpired(msg)
        onUnauthorized(msg)
    }

    private fun cancelarTodosLosJobs() {
        loadRequestId++
        tiposRequestId++
        mutationRequestId++
        pdfRequestId++
        loadJob?.cancel()
        loadJob = null
        tiposJob?.cancel()
        tiposJob = null
        mutationJob?.cancel()
        mutationJob = null
        pdfJob?.cancel()
        pdfJob = null
    }

    private fun obtenerTiposActuales(): List<TipoMultaDto> {
        return when (val actual = _uiState.value) {
            is MultasUiState.Success -> actual.tiposMulta
            is MultasUiState.Empty -> actual.tiposMulta
            else -> emptyList()
        }
    }

    private fun obtenerApartamentosActuales(): List<ApartamentoDto> {
        return when (val actual = _uiState.value) {
            is MultasUiState.Success -> actual.apartamentos
            is MultasUiState.Empty -> actual.apartamentos
            else -> emptyList()
        }
    }

    private fun extraerCrearForm(estado: MultasUiState): MultasCrearFormState {
        return when (estado) {
            is MultasUiState.Success -> estado.crearForm
            is MultasUiState.Empty -> estado.crearForm
            else -> MultasCrearFormState()
        }
    }

    private fun extraerCatalogoTipos(estado: MultasUiState): TiposMultaCatalogoState {
        return when (estado) {
            is MultasUiState.Success -> estado.catalogoTipos
            is MultasUiState.Empty -> estado.catalogoTipos
            else -> TiposMultaCatalogoState()
        }
    }

    private fun actualizarCrearForm(transform: (MultasCrearFormState) -> MultasCrearFormState) {
        _uiState.update { actual ->
            when (actual) {
                is MultasUiState.Success -> actual.copy(crearForm = transform(actual.crearForm))
                is MultasUiState.Empty -> actual.copy(crearForm = transform(actual.crearForm))
                else -> actual
            }
        }
    }

    private fun actualizarEditarForm(transform: (MultasEditarFormState) -> MultasEditarFormState) {
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) {
                actual.copy(editarForm = transform(actual.editarForm))
            } else {
                actual
            }
        }
    }

    private fun actualizarCatalogoTipos(transform: (TiposMultaCatalogoState) -> TiposMultaCatalogoState) {
        _uiState.update { actual ->
            when (actual) {
                is MultasUiState.Success -> actual.copy(catalogoTipos = transform(actual.catalogoTipos))
                is MultasUiState.Empty -> actual.copy(catalogoTipos = transform(actual.catalogoTipos))
                else -> actual
            }
        }
    }

    private fun actualizarGuardando(valor: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is MultasUiState.Success -> actual.copy(guardando = valor)
                is MultasUiState.Empty -> actual.copy(guardando = valor)
                else -> actual
            }
        }
    }

    private fun actualizarSubiendoComprobante(multaId: Int?) {
        _uiState.update { actual ->
            if (actual is MultasUiState.Success) {
                actual.copy(subiendoComprobanteMultaId = multaId)
            } else {
                actual
            }
        }
    }

    private fun actualizarDescargandoPdf(valor: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is MultasUiState.Success -> actual.copy(
                    descargandoPdf = valor,
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                is MultasUiState.Empty -> actual.copy(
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
                is MultasUiState.Success -> actual.copy(
                    feedbackMessage = message,
                    feedbackIsError = isError
                )
                is MultasUiState.Empty -> actual.copy(
                    feedbackMessage = message,
                    feedbackIsError = isError
                )
                else -> actual
            }
        }
    }
}

class MultasViewModelFactory(
    private val repository: MultasRepository,
    private val esAdmin: Boolean,
    private val onUnauthorized: (String) -> Unit = {},
    private val pdfDownloader: suspend (Context, TokenManager, String, String) -> String? = ::descargarYAbrirPdf
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MultasViewModel::class.java)) {
            return MultasViewModel(repository, esAdmin, onUnauthorized, pdfDownloader) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
