package com.example.sicrcb.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.remote.models.NoticiaDto
import com.example.sicrcb.data.repository.ImagenNoticiaAdjunta
import com.example.sicrcb.data.repository.NoticiasRepository
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.ui.screens.esErrorNoAutorizado
import com.example.sicrcb.ui.screens.extraerMensajeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val MAX_BYTES_IMAGEN_NOTICIA = 5 * 1024 * 1024

data class NoticiasFormState(
    val visible: Boolean = false,
    val editingNoticia: NoticiaDto? = null,
    val descripcion: String = "",
    val imagenUri: Uri? = null,
    val imagenBytes: ByteArray? = null,
    val imagenNombre: String? = null,
    val imagenMime: String? = null,
    val formError: String? = null
) {
    val esEdicion: Boolean get() = editingNoticia != null
    val previewModel: Any? get() = imagenUri?.toString() ?: editingNoticia?.urlImagenCompleta

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NoticiasFormState) return false
        return visible == other.visible &&
            editingNoticia == other.editingNoticia &&
            descripcion == other.descripcion &&
            imagenUri == other.imagenUri &&
            (imagenBytes?.contentEquals(other.imagenBytes ?: return false) ?: (other.imagenBytes == null)) &&
            imagenNombre == other.imagenNombre &&
            imagenMime == other.imagenMime &&
            formError == other.formError
    }

    override fun hashCode(): Int {
        var result = visible.hashCode()
        result = 31 * result + (editingNoticia?.hashCode() ?: 0)
        result = 31 * result + descripcion.hashCode()
        result = 31 * result + (imagenUri?.hashCode() ?: 0)
        result = 31 * result + (imagenBytes?.contentHashCode() ?: 0)
        result = 31 * result + (imagenNombre?.hashCode() ?: 0)
        result = 31 * result + (imagenMime?.hashCode() ?: 0)
        result = 31 * result + (formError?.hashCode() ?: 0)
        return result
    }
}

sealed interface NoticiasUiState {
    data object Loading : NoticiasUiState

    data class Success(
        val noticias: List<NoticiaDto>,
        val inicioMesActual: String,
        val esAdmin: Boolean = false,
        val busqueda: String = "",
        val form: NoticiasFormState = NoticiasFormState(),
        val pendienteEliminar: NoticiaDto? = null,
        val imagenZoom: String? = null,
        val isRefreshing: Boolean = false,
        val guardando: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : NoticiasUiState {
        val noticiasFiltradas: List<NoticiaDto>
            get() = filtrarNoticias(noticias, busqueda)

        val totalComunicados: Int
            get() = noticias.size

        val conImagenCount: Int
            get() = noticias.count { it.urlImagenCompleta != null }

        val esteMesCount: Int
            get() = noticias.count { it.fechaSegura >= inicioMesActual }
    }

    data class Empty(
        val esAdmin: Boolean = false,
        val form: NoticiasFormState = NoticiasFormState(),
        val isRefreshing: Boolean = false,
        val guardando: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : NoticiasUiState

    data class Error(
        val message: String,
        val isUnauthorized: Boolean = false
    ) : NoticiasUiState
}

fun filtrarNoticias(
    noticias: List<NoticiaDto>,
    busqueda: String
): List<NoticiaDto> {
    val q = busqueda.trim().lowercase()
    if (q.isEmpty()) return noticias
    return noticias.filter {
        it.textoPrincipal.lowercase().contains(q) ||
            (it.titulo ?: "").lowercase().contains(q) ||
            it.fechaSegura.lowercase().contains(q)
    }
}

fun validarDescripcionNoticia(descripcion: String): String? {
    if (descripcion.isBlank()) {
        return "El contenido del comunicado no puede estar vacío."
    }
    return null
}

fun validarTamanoImagenNoticia(bytes: ByteArray): String? {
    if (bytes.size > MAX_BYTES_IMAGEN_NOTICIA) {
        return "La imagen supera el límite máximo de 5 MB."
    }
    return null
}

class NoticiasViewModel(
    private val repository: NoticiasRepository,
    private val esAdmin: Boolean,
    private val onUnauthorized: (String) -> Unit = {},
    private val inicioMesProvider: () -> String = {
        SimpleDateFormat("yyyy-MM-01", Locale.US).format(Date())
    },
    private val fechaPublicacionProvider: () -> String = {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
    }
) : ViewModel() {

    private val _uiState = MutableStateFlow<NoticiasUiState>(NoticiasUiState.Loading)
    val uiState: StateFlow<NoticiasUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var imageJob: Job? = null
    private var mutationJob: Job? = null

    private var loadRequestId = 0L
    private var imageRequestId = 0L
    private var mutationRequestId = 0L

    fun cargar(forzar: Boolean = false) {
        cargarInterno(forzar = forzar, preservarFeedback = false)
    }

    fun reintentar() {
        cargarInterno(forzar = true, preservarFeedback = false)
    }

    private fun cargarInterno(forzar: Boolean, preservarFeedback: Boolean) {
        val actual = _uiState.value
        if (!forzar && (actual is NoticiasUiState.Success || actual is NoticiasUiState.Empty)) return
        if (!forzar && actual is NoticiasUiState.Error && actual.isUnauthorized) return
        if (!forzar && loadJob?.isActive == true) return

        loadJob?.cancel()
        val requestId = ++loadRequestId

        _uiState.update { estadoActual ->
            when (estadoActual) {
                is NoticiasUiState.Success -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (preservarFeedback) estadoActual.feedbackMessage else null,
                    feedbackIsError = if (preservarFeedback) estadoActual.feedbackIsError else false
                )
                is NoticiasUiState.Empty -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (preservarFeedback) estadoActual.feedbackMessage else null,
                    feedbackIsError = if (preservarFeedback) estadoActual.feedbackIsError else false
                )
                else -> NoticiasUiState.Loading
            }
        }

        loadJob = viewModelScope.launch {
            try {
                val respuesta = if (esAdmin) {
                    try {
                        repository.listarTodasNoticias()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (esErrorNoAutorizado(e)) throw e
                        repository.listarNoticiasDestacadas()
                    }
                } else {
                    repository.listarNoticiasDestacadas()
                }
                coroutineContext.ensureActive()
                if (!isActive || requestId != loadRequestId) return@launch

                val noticiasUnicas = respuesta.distinctBy { item ->
                    if (item.idSeguro > 0) "id_${item.idSeguro}" else "obj_${System.identityHashCode(item)}"
                }
                val inicioMes = inicioMesProvider()

                _uiState.update { estadoActual ->
                    val busquedaPrevia = (estadoActual as? NoticiasUiState.Success)?.busqueda ?: ""
                    val formPrevio = extraerForm(estadoActual)
                    val pendientePrevio = (estadoActual as? NoticiasUiState.Success)?.pendienteEliminar
                    val zoomPrevio = (estadoActual as? NoticiasUiState.Success)?.imagenZoom
                    val guardandoActual = when (estadoActual) {
                        is NoticiasUiState.Success -> estadoActual.guardando
                        is NoticiasUiState.Empty -> estadoActual.guardando
                        else -> false
                    }
                    val feedbackMsg = when (estadoActual) {
                        is NoticiasUiState.Success -> estadoActual.feedbackMessage
                        is NoticiasUiState.Empty -> estadoActual.feedbackMessage
                        else -> null
                    }
                    val feedbackErr = when (estadoActual) {
                        is NoticiasUiState.Success -> estadoActual.feedbackIsError
                        is NoticiasUiState.Empty -> estadoActual.feedbackIsError
                        else -> false
                    }

                    if (noticiasUnicas.isEmpty()) {
                        NoticiasUiState.Empty(
                            esAdmin = esAdmin,
                            form = formPrevio,
                            isRefreshing = false,
                            guardando = guardandoActual,
                            feedbackMessage = feedbackMsg,
                            feedbackIsError = feedbackErr
                        )
                    } else {
                        NoticiasUiState.Success(
                            noticias = noticiasUnicas,
                            inicioMesActual = inicioMes,
                            esAdmin = esAdmin,
                            busqueda = busquedaPrevia,
                            form = formPrevio,
                            pendienteEliminar = pendientePrevio,
                            imagenZoom = zoomPrevio,
                            isRefreshing = false,
                            guardando = guardandoActual,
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
                _uiState.value = NoticiasUiState.Error(
                    message = extraerMensajeError(e),
                    isUnauthorized = false
                )
            }
        }
    }

    fun cambiarBusqueda(query: String) {
        _uiState.update { actual ->
            if (actual is NoticiasUiState.Success) actual.copy(busqueda = query) else actual
        }
    }

    fun alternarFormulario() {
        if (!esAdmin) return
        val formActual = extraerForm(_uiState.value)
        if (formActual.visible) {
            cerrarFormulario()
        } else {
            actualizarForm {
                NoticiasFormState(visible = true)
            }
        }
    }

    fun abrirEdicion(noticia: NoticiaDto) {
        if (!esAdmin) return
        imageRequestId++
        imageJob?.cancel()
        imageJob = null
        actualizarForm {
            NoticiasFormState(
                visible = true,
                editingNoticia = noticia,
                descripcion = noticia.descripcion ?: noticia.contenido ?: "",
                imagenUri = null,
                imagenBytes = null,
                imagenNombre = null,
                imagenMime = null,
                formError = null
            )
        }
    }

    fun cerrarFormulario() {
        imageRequestId++
        imageJob?.cancel()
        imageJob = null
        actualizarForm { NoticiasFormState(visible = false) }
    }

    fun cambiarDescripcion(valor: String) {
        actualizarForm { it.copy(descripcion = valor, formError = null) }
    }

    fun limpiarImagen() {
        imageRequestId++
        imageJob?.cancel()
        imageJob = null
        actualizarForm {
            it.copy(
                imagenUri = null,
                imagenBytes = null,
                imagenNombre = null,
                imagenMime = null,
                formError = null
            )
        }
    }

    fun establecerImagenSeleccionada(
        uri: Uri? = null,
        bytes: ByteArray,
        nombre: String,
        mime: String
    ) {
        val error = validarTamanoImagenNoticia(bytes)
        if (error != null) {
            actualizarForm { it.copy(formError = error) }
            establecerFeedback(error, isError = true)
            return
        }
        actualizarForm {
            it.copy(
                imagenUri = uri,
                imagenBytes = bytes,
                imagenNombre = nombre.ifBlank { "imagen.jpg" },
                imagenMime = mime.ifBlank { "image/jpeg" },
                formError = null
            )
        }
        limpiarMensaje()
    }

    fun seleccionarImagenDesdeUri(appContext: Context, uri: Uri?) {
        if (uri == null) return
        val safeContext = appContext.applicationContext ?: appContext
        imageJob?.cancel()
        val requestId = ++imageRequestId
        imageJob = viewModelScope.launch {
            try {
                val leida = withContext(Dispatchers.IO) {
                    val mime = safeContext.contentResolver.getType(uri) ?: "image/jpeg"
                    val nombre = safeContext.contentResolver.query(
                        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    } ?: "imagen_${System.currentTimeMillis()}.jpg"
                    val bytes = safeContext.contentResolver.openInputStream(uri)?.use { stream ->
                        val data = stream.readBytes()
                        if (data.size > MAX_BYTES_IMAGEN_NOTICIA) {
                            throw IllegalArgumentException("La imagen supera el límite máximo de 5 MB.")
                        }
                        data
                    } ?: throw IllegalStateException("No se pudo abrir la imagen seleccionada.")
                    Triple(mime, nombre, bytes)
                }
                coroutineContext.ensureActive()
                if (!isActive || requestId != imageRequestId) return@launch

                establecerImagenSeleccionada(
                    uri = uri,
                    bytes = leida.third,
                    nombre = leida.second,
                    mime = leida.first
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != imageRequestId) return@launch
                val msg = e.message ?: "No se pudo leer la imagen seleccionada."
                actualizarForm { it.copy(formError = msg) }
                establecerFeedback(msg, isError = true)
            }
        }
    }

    fun guardarNoticia() {
        if (!esAdmin) return
        val actual = _uiState.value
        val guardando = when (actual) {
            is NoticiasUiState.Success -> actual.guardando
            is NoticiasUiState.Empty -> actual.guardando
            else -> return
        }
        if (guardando) return

        val form = extraerForm(actual)
        val error = validarDescripcionNoticia(form.descripcion)
        if (error != null) {
            actualizarForm { it.copy(formError = error) }
            establecerFeedback(error, isError = true)
            return
        }

        val imagenAdjunta = form.imagenBytes?.let { bytes ->
            ImagenNoticiaAdjunta(
                bytes = bytes,
                nombre = form.imagenNombre ?: "imagen.jpg",
                mimeType = form.imagenMime ?: "image/jpeg"
            )
        }
        val editando = form.editingNoticia
        val fechaIso = fechaPublicacionProvider()
        val descripcionLimpia = form.descripcion.trim()

        actualizarGuardando(true)
        actualizarForm { it.copy(formError = null) }
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = if (editando != null) {
                    repository.actualizarNoticia(
                        id = editando.idSeguro,
                        descripcion = descripcionLimpia,
                        fechaPublicacion = fechaIso,
                        imagen = imagenAdjunta
                    )
                } else {
                    repository.crearNoticia(
                        descripcion = descripcionLimpia,
                        fechaPublicacion = fechaIso,
                        imagen = imagenAdjunta
                    )
                }
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                cerrarFormulario()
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
                actualizarForm { it.copy(formError = msg) }
                establecerFeedback(msg, isError = true)
            }
        }
    }

    fun solicitarEliminarNoticia(noticia: NoticiaDto) {
        if (!esAdmin) return
        _uiState.update { actual ->
            if (actual is NoticiasUiState.Success) actual.copy(pendienteEliminar = noticia) else actual
        }
    }

    fun descartarEliminarNoticia() {
        _uiState.update { actual ->
            if (actual is NoticiasUiState.Success) actual.copy(pendienteEliminar = null) else actual
        }
    }

    fun confirmarEliminarNoticia(noticiaId: Int) {
        if (!esAdmin || noticiaId <= 0) return
        val actual = _uiState.value as? NoticiasUiState.Success ?: return
        if (actual.guardando) return

        _uiState.update {
            if (it is NoticiasUiState.Success) it.copy(pendienteEliminar = null, guardando = true) else it
        }
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.eliminarNoticia(noticiaId)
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

    fun abrirZoomImagen(url: String) {
        _uiState.update { actual ->
            if (actual is NoticiasUiState.Success) actual.copy(imagenZoom = url) else actual
        }
    }

    fun cerrarZoomImagen() {
        _uiState.update { actual ->
            if (actual is NoticiasUiState.Success) actual.copy(imagenZoom = null) else actual
        }
    }

    fun limpiarMensaje() {
        _uiState.update { actual ->
            when (actual) {
                is NoticiasUiState.Success -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                is NoticiasUiState.Empty -> actual.copy(feedbackMessage = null, feedbackIsError = false)
                else -> actual
            }
        }
    }

    fun limpiarAlCerrarSesion() {
        cancelarTodosLosJobs()
        _uiState.value = NoticiasUiState.Loading
    }

    private fun manejarNoAutorizado(msg: String) {
        cancelarTodosLosJobs()
        _uiState.value = NoticiasUiState.Error(message = msg, isUnauthorized = true)
        SessionEventBus.notifySessionExpired(msg)
        onUnauthorized(msg)
    }

    private fun cancelarTodosLosJobs() {
        loadRequestId++
        imageRequestId++
        mutationRequestId++
        loadJob?.cancel()
        loadJob = null
        imageJob?.cancel()
        imageJob = null
        mutationJob?.cancel()
        mutationJob = null
    }

    private fun extraerForm(estado: NoticiasUiState): NoticiasFormState {
        return when (estado) {
            is NoticiasUiState.Success -> estado.form
            is NoticiasUiState.Empty -> estado.form
            else -> NoticiasFormState()
        }
    }

    private fun actualizarForm(transform: (NoticiasFormState) -> NoticiasFormState) {
        _uiState.update { actual ->
            when (actual) {
                is NoticiasUiState.Success -> actual.copy(form = transform(actual.form))
                is NoticiasUiState.Empty -> actual.copy(form = transform(actual.form))
                else -> actual
            }
        }
    }

    private fun actualizarGuardando(valor: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is NoticiasUiState.Success -> actual.copy(guardando = valor)
                is NoticiasUiState.Empty -> actual.copy(guardando = valor)
                else -> actual
            }
        }
    }

    private fun establecerFeedback(message: String, isError: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is NoticiasUiState.Success -> actual.copy(feedbackMessage = message, feedbackIsError = isError)
                is NoticiasUiState.Empty -> actual.copy(feedbackMessage = message, feedbackIsError = isError)
                else -> actual
            }
        }
    }
}

class NoticiasViewModelFactory(
    private val repository: NoticiasRepository,
    private val esAdmin: Boolean,
    private val onUnauthorized: (String) -> Unit = {},
    private val inicioMesProvider: () -> String = {
        SimpleDateFormat("yyyy-MM-01", Locale.US).format(Date())
    },
    private val fechaPublicacionProvider: () -> String = {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
    }
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NoticiasViewModel::class.java)) {
            return NoticiasViewModel(
                repository = repository,
                esAdmin = esAdmin,
                onUnauthorized = onUnauthorized,
                inicioMesProvider = inicioMesProvider,
                fechaPublicacionProvider = fechaPublicacionProvider
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
