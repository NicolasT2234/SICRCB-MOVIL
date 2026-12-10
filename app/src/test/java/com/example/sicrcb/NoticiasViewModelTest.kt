package com.example.sicrcb

import com.example.sicrcb.data.remote.models.NoticiaDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.repository.ImagenNoticiaAdjunta
import com.example.sicrcb.data.repository.NoticiasRepository
import com.example.sicrcb.data.session.SessionEvent
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.viewmodel.MAX_BYTES_IMAGEN_NOTICIA
import com.example.sicrcb.viewmodel.NoticiasUiState
import com.example.sicrcb.viewmodel.NoticiasViewModel
import com.example.sicrcb.viewmodel.validarDescripcionNoticia
import com.example.sicrcb.viewmodel.validarTamanoImagenNoticia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class NoticiasViewModelTest {

    @get:Rule
    val mainDispatcherRule = object : TestWatcher() {
        private val dispatcher = UnconfinedTestDispatcher()
        override fun starting(description: Description) {
            Dispatchers.setMain(dispatcher)
        }

        override fun finished(description: Description) {
            Dispatchers.resetMain()
        }
    }

    private class FakeNoticiasRepository : NoticiasRepository {
        var todasLoader: suspend () -> List<NoticiaDto> = { emptyList() }
        var destacadasLoader: suspend () -> List<NoticiaDto> = { emptyList() }
        var crearHandler: suspend (String, String, ImagenNoticiaAdjunta?) -> OperacionResponse = { _, _, _ ->
            OperacionResponse(message = "Comunicado publicado", id = 50)
        }
        var actualizarHandler: suspend (Int, String, String, ImagenNoticiaAdjunta?) -> OperacionResponse = { id, _, _, _ ->
            OperacionResponse(message = "Comunicado actualizado", id = id)
        }
        var eliminarHandler: suspend (Int) -> OperacionResponse = { id ->
            OperacionResponse(message = "Comunicado eliminado", id = id)
        }

        var todasCalls = 0
        var destacadasCalls = 0
        val createdCalls = mutableListOf<Triple<String, String, ImagenNoticiaAdjunta?>>()
        val updatedCalls = mutableListOf<Pair<Int, Triple<String, String, ImagenNoticiaAdjunta?>>>()
        val deletedIds = mutableListOf<Int>()

        override suspend fun listarTodasNoticias(): List<NoticiaDto> {
            todasCalls++
            return todasLoader()
        }

        override suspend fun listarNoticiasDestacadas(): List<NoticiaDto> {
            destacadasCalls++
            return destacadasLoader()
        }

        override suspend fun crearNoticia(
            descripcion: String,
            fechaPublicacion: String,
            imagen: ImagenNoticiaAdjunta?
        ): OperacionResponse {
            createdCalls.add(Triple(descripcion, fechaPublicacion, imagen))
            return crearHandler(descripcion, fechaPublicacion, imagen)
        }

        override suspend fun actualizarNoticia(
            id: Int,
            descripcion: String,
            fechaPublicacion: String,
            imagen: ImagenNoticiaAdjunta?
        ): OperacionResponse {
            updatedCalls.add(id to Triple(descripcion, fechaPublicacion, imagen))
            return actualizarHandler(id, descripcion, fechaPublicacion, imagen)
        }

        override suspend fun eliminarNoticia(id: Int): OperacionResponse {
            deletedIds.add(id)
            return eliminarHandler(id)
        }
    }

    private fun noticiaMuestra(
        id: Int = 1,
        titulo: String? = "Asamblea general",
        descripcion: String = "Convocatoria ordinaria en salón comunal",
        fecha: String = "2026-12-08T09:00:00",
        archivoUrl: String? = "/uploads/noticias/asamblea.jpg"
    ) = NoticiaDto(
        id = id,
        titulo = titulo,
        contenido = descripcion,
        descripcion = descripcion,
        fechaPublicacion = fecha,
        archivoUrl = archivoUrl
    )

    @Test
    fun cargaAdminConFallbackADestacadasYResidenteSoloDestacadas() = runTest {
        val repo = FakeNoticiasRepository().apply {
            todasLoader = { throw IOException("Endpoint /noticias/todas no disponible") }
            destacadasLoader = {
                listOf(
                    noticiaMuestra(id = 1, fecha = "2026-12-05T10:00:00", archivoUrl = "/uploads/a.jpg"),
                    noticiaMuestra(id = 2, fecha = "2026-11-20T10:00:00", archivoUrl = null)
                )
            }
        }

        val vmAdmin = NoticiasViewModel(
            repository = repo,
            esAdmin = true,
            inicioMesProvider = { "2026-12-01" }
        )
        vmAdmin.cargar()

        assertEquals(1, repo.todasCalls)
        assertEquals(1, repo.destacadasCalls)
        val okAdmin = vmAdmin.uiState.value as NoticiasUiState.Success
        assertTrue(okAdmin.esAdmin)
        assertEquals(2, okAdmin.totalComunicados)
        assertEquals(1, okAdmin.conImagenCount)
        assertEquals(1, okAdmin.esteMesCount)

        val vmResidente = NoticiasViewModel(
            repository = repo,
            esAdmin = false,
            inicioMesProvider = { "2026-12-01" }
        )
        vmResidente.cargar()
        assertEquals(1, repo.todasCalls) // Residente NO llama listarTodasNoticias
        assertEquals(2, repo.destacadasCalls)
        assertFalse((vmResidente.uiState.value as NoticiasUiState.Success).esAdmin)
    }

    @Test
    fun estadoEmptyErrorDeRedReintentoBusquedaYMetricas() = runTest {
        var modo = "error"
        val repo = FakeNoticiasRepository().apply {
            destacadasLoader = {
                when (modo) {
                    "error" -> throw IOException("Sin red")
                    "vacio" -> emptyList()
                    else -> listOf(
                        noticiaMuestra(id = 1, titulo = "Fumigación", descripcion = "Fumigación bloque A", fecha = "2026-12-03T08:00:00", archivoUrl = "/uploads/f.png"),
                        noticiaMuestra(id = 2, titulo = "Agua", descripcion = "Corte de agua programado", fecha = "2026-11-15T08:00:00", archivoUrl = null),
                        noticiaMuestra(id = 3, titulo = "Navidad", descripcion = "Novena comunitaria", fecha = "2026-12-09T18:00:00", archivoUrl = "/uploads/n.jpg")
                    )
                }
            }
        }
        val vm = NoticiasViewModel(
            repository = repo,
            esAdmin = false,
            inicioMesProvider = { "2026-12-01" }
        )
        assertEquals(NoticiasUiState.Loading, vm.uiState.value)

        vm.cargar()
        val err = vm.uiState.value as NoticiasUiState.Error
        assertFalse(err.isUnauthorized)
        assertTrue(err.message.contains("conexión", ignoreCase = true))

        modo = "vacio"
        vm.reintentar()
        assertTrue(vm.uiState.value is NoticiasUiState.Empty)

        modo = "datos"
        vm.cargar(forzar = true)
        val ok = vm.uiState.value as NoticiasUiState.Success
        assertEquals(3, ok.totalComunicados)
        assertEquals(2, ok.conImagenCount)
        assertEquals(2, ok.esteMesCount)

        vm.cambiarBusqueda("agua")
        val filtrado = vm.uiState.value as NoticiasUiState.Success
        assertEquals(listOf(2), filtrado.noticiasFiltradas.map { it.idSeguro })
    }

    @Test
    fun crearEditarEliminarComunicadoYZoomImagen() = runTest {
        val lista = mutableListOf(noticiaMuestra(id = 1, descripcion = "Aviso inicial", archivoUrl = "/uploads/init.jpg"))
        val repo = FakeNoticiasRepository().apply {
            todasLoader = { lista.toList() }
        }
        val vm = NoticiasViewModel(
            repository = repo,
            esAdmin = true,
            inicioMesProvider = { "2026-12-01" },
            fechaPublicacionProvider = { "2026-12-09T12:00:00" }
        )
        vm.cargar()

        assertNotNull(validarDescripcionNoticia("   "))
        assertNull(validarDescripcionNoticia("Texto válido"))

        // Intento con descripción vacía -> validación preventiva
        vm.alternarFormulario()
        vm.guardarNoticia()
        val conError = vm.uiState.value as NoticiasUiState.Success
        assertNotNull(conError.form.formError)
        assertTrue(conError.feedbackIsError)
        assertTrue(repo.createdCalls.isEmpty())

        // Crear comunicado con imagen válida
        val bytesValidos = byteArrayOf(1, 2, 3, 4)
        vm.cambiarDescripcion("  Nueva jornada de reciclaje  ")
        vm.establecerImagenSeleccionada(
            uri = null,
            bytes = bytesValidos,
            nombre = "reciclaje.png",
            mime = "image/png"
        )
        vm.guardarNoticia()

        assertEquals(1, repo.createdCalls.size)
        val (descCreacion, fechaCreacion, imgCreacion) = repo.createdCalls.first()
        assertEquals("Nueva jornada de reciclaje", descCreacion)
        assertEquals("2026-12-09T12:00:00", fechaCreacion)
        assertEquals("reciclaje.png", imgCreacion?.nombre)
        assertEquals("image/png", imgCreacion?.mimeType)
        assertTrue(imgCreacion!!.bytes.contentEquals(bytesValidos))
        assertFalse((vm.uiState.value as NoticiasUiState.Success).form.visible)

        // Editar comunicado
        val existente = (vm.uiState.value as NoticiasUiState.Success).noticias.first()
        vm.abrirEdicion(existente)
        assertTrue((vm.uiState.value as NoticiasUiState.Success).form.esEdicion)
        vm.cambiarDescripcion("Aviso actualizado")
        vm.guardarNoticia()

        assertEquals(1, repo.updatedCalls.size)
        assertEquals(1, repo.updatedCalls.first().first)
        assertEquals("Aviso actualizado", repo.updatedCalls.first().second.first)
        assertNull(repo.updatedCalls.first().second.third)

        // Zoom imagen
        vm.abrirZoomImagen("https://sicrcb.dpdns.org/uploads/init.jpg")
        assertEquals("https://sicrcb.dpdns.org/uploads/init.jpg", (vm.uiState.value as NoticiasUiState.Success).imagenZoom)
        vm.cerrarZoomImagen()
        assertNull((vm.uiState.value as NoticiasUiState.Success).imagenZoom)

        // Eliminar comunicado
        vm.solicitarEliminarNoticia(existente)
        assertEquals(1, (vm.uiState.value as NoticiasUiState.Success).pendienteEliminar?.idSeguro)
        vm.confirmarEliminarNoticia(1)
        assertEquals(listOf(1), repo.deletedIds)
        assertNull((vm.uiState.value as NoticiasUiState.Success).pendienteEliminar)
    }

    @Test
    fun imagenMayor5MbYErrorDeAdjuntoEnBackendSeReportanEnFormulario() = runTest {
        assertNull(validarTamanoImagenNoticia(ByteArray(MAX_BYTES_IMAGEN_NOTICIA)))
        assertNotNull(validarTamanoImagenNoticia(ByteArray(MAX_BYTES_IMAGEN_NOTICIA + 1)))

        val repo = FakeNoticiasRepository().apply {
            todasLoader = { listOf(noticiaMuestra(id = 1)) }
            crearHandler = { _, _, _ ->
                throw HttpException(
                    Response.error<Any>(
                        400,
                        """{"error":"Formato de archivo no permitido"}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                )
            }
        }
        val vm = NoticiasViewModel(repository = repo, esAdmin = true)
        vm.cargar()
        vm.alternarFormulario()

        // Imagen > 5 MB rechazada en cliente
        vm.establecerImagenSeleccionada(
            uri = null,
            bytes = ByteArray(MAX_BYTES_IMAGEN_NOTICIA + 1),
            nombre = "enorme.jpg",
            mime = "image/jpeg"
        )
        val trasExceso = vm.uiState.value as NoticiasUiState.Success
        assertNotNull(trasExceso.form.formError)
        assertTrue(trasExceso.form.formError!!.contains("5 MB"))
        assertTrue(trasExceso.feedbackIsError)
        assertNull(trasExceso.form.imagenBytes)

        // Imagen válida pero backend devuelve 400 por archivo inválido
        vm.cambiarDescripcion("Comunicado con adjunto inválido")
        vm.establecerImagenSeleccionada(
            uri = null,
            bytes = byteArrayOf(9, 8, 7),
            nombre = "archivo.gif",
            mime = "image/gif"
        )
        vm.guardarNoticia()

        val trasBackend400 = vm.uiState.value as NoticiasUiState.Success
        assertFalse(trasBackend400.guardando)
        assertTrue(trasBackend400.feedbackIsError)
        assertEquals("Formato de archivo no permitido", trasBackend400.form.formError)
        assertEquals("Formato de archivo no permitido", trasBackend400.feedbackMessage)
    }

    @Test
    fun errorHttp401EnCargaOMutacionCancelaJobsYNotificaSessionEventBus() = runTest {
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        val loadGate = CompletableDeferred<List<NoticiaDto>>()
        var loadCancelado = false
        var unauthorizedMsg: String? = null
        var llamadas = 0

        val repo = FakeNoticiasRepository().apply {
            todasLoader = {
                llamadas++
                when (llamadas) {
                    1 -> listOf(noticiaMuestra(id = 1))
                    2 -> try {
                        loadGate.await()
                    } catch (e: CancellationException) {
                        loadCancelado = true
                        throw e
                    }
                    else -> throw HttpException(
                        Response.error<Any>(
                            401,
                            """{"error":"Sesión expirada en noticias"}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                    )
                }
            }
        }

        val vm = NoticiasViewModel(
            repository = repo,
            esAdmin = true,
            onUnauthorized = { unauthorizedMsg = it }
        )

        vm.cargar()
        vm.cargar(forzar = true) // Queda suspendida en loadGate
        vm.cargar(forzar = true) // Cancela la anterior y dispara 401 (no hace fallback a destacadas)

        assertTrue(loadCancelado)
        assertEquals(0, repo.destacadasCalls)
        val err = vm.uiState.value as NoticiasUiState.Error
        assertTrue(err.isUnauthorized)
        assertEquals("Sesión expirada en noticias", err.message)
        assertEquals("Sesión expirada en noticias", unauthorizedMsg)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Sesión expirada en noticias"
            }
        )

        val llamadasAntes = repo.todasCalls
        vm.cargar(forzar = false)
        assertEquals(llamadasAntes, repo.todasCalls)

        vm.limpiarAlCerrarSesion()
        assertEquals(NoticiasUiState.Loading, vm.uiState.value)

        collectorJob.cancel()
    }
}
