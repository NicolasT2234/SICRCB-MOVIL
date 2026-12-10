package com.example.sicrcb

import android.content.Context
import android.content.ContextWrapper
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.models.ActualizarPqrsRequest
import com.example.sicrcb.data.remote.models.ApartamentoDto
import com.example.sicrcb.data.remote.models.CrearPqrsRequest
import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.remote.models.PqrsDto
import com.example.sicrcb.data.repository.ArchivoAdjunto
import com.example.sicrcb.data.repository.MAX_BYTES_ADJUNTO
import com.example.sicrcb.data.repository.PqrsRepository
import com.example.sicrcb.data.session.SessionEvent
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.viewmodel.PqrsUiState
import com.example.sicrcb.viewmodel.PqrsViewModel
import com.example.sicrcb.viewmodel.puedeEditarPqrs
import com.example.sicrcb.viewmodel.validarDescripcionPqrs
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
import sun.misc.Unsafe
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PqrsViewModelTest {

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

    private class TestContext : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
    }

    private fun crearContextoYTokenManagerStub(): Pair<Context, TokenManager> {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as Unsafe
        val ctx = unsafe.allocateInstance(TestContext::class.java) as Context
        val tm = unsafe.allocateInstance(TokenManager::class.java) as TokenManager
        return ctx to tm
    }

    private class FakePqrsRepository : PqrsRepository {
        var pqrsLoader: suspend (Boolean) -> List<PqrsDto> = { emptyList() }
        var miAptoLoader: suspend () -> MiApartamentoDto? = {
            MiApartamentoDto(idApartamento = 25, numeroApartamento = 402, interior = "2", bloque = "C")
        }
        var aptosLoader: suspend () -> List<ApartamentoDto> = {
            listOf(
                ApartamentoDto(id = 10, numero = 101, bloque = "A", interior = "1"),
                ApartamentoDto(id = 11, numero = 202, bloque = "B", interior = "2")
            )
        }
        var crearHandler: suspend (CrearPqrsRequest) -> OperacionResponse = {
            OperacionResponse(message = "PQR radicada exitosamente", id = 77)
        }
        var crearConEvidenciaHandler: suspend (CrearPqrsRequest, ArchivoAdjunto?) -> OperacionResponse = { req, _ ->
            crearHandler(req)
        }
        var actualizarHandler: suspend (Int, ActualizarPqrsRequest) -> OperacionResponse = { id, _ ->
            OperacionResponse(message = "PQR actualizada exitosamente", id = id)
        }
        var eliminarHandler: suspend (Int) -> OperacionResponse = { id ->
            OperacionResponse(message = "PQR eliminada exitosamente", id = id)
        }

        var listarCalls = 0
        var miAptoCalls = 0
        var aptosCalls = 0
        val createdRequests = mutableListOf<CrearPqrsRequest>()
        val createdConEvidenciaRequests = mutableListOf<Pair<CrearPqrsRequest, ArchivoAdjunto?>>()
        val updatedRequests = mutableListOf<Pair<Int, ActualizarPqrsRequest>>()
        val deletedIds = mutableListOf<Int>()

        override suspend fun listarPqrs(esAdmin: Boolean): List<PqrsDto> {
            listarCalls++
            return pqrsLoader(esAdmin)
        }

        override suspend fun obtenerMiApartamento(): MiApartamentoDto? {
            miAptoCalls++
            return miAptoLoader()
        }

        override suspend fun listarApartamentos(): List<ApartamentoDto> {
            aptosCalls++
            return aptosLoader()
        }

        override suspend fun crearPqrs(request: CrearPqrsRequest): OperacionResponse {
            createdRequests.add(request)
            return crearHandler(request)
        }

        override suspend fun crearPqrsConEvidencia(
            request: CrearPqrsRequest,
            evidencia: ArchivoAdjunto?
        ): OperacionResponse {
            createdRequests.add(request)
            createdConEvidenciaRequests.add(request to evidencia)
            return crearConEvidenciaHandler(request, evidencia)
        }

        override suspend fun actualizarPqrs(id: Int, request: ActualizarPqrsRequest): OperacionResponse {
            updatedRequests.add(id to request)
            return actualizarHandler(id, request)
        }

        override suspend fun eliminarPqrs(id: Int): OperacionResponse {
            deletedIds.add(id)
            return eliminarHandler(id)
        }
    }

    private fun pqrMuestra(
        id: Int = 1,
        tipo: String = "Petición",
        estado: String = "Pendiente",
        descripcion: String = "Revisión de luminaria en pasillo",
        bloque: String? = "A",
        numero: Int? = 101,
        nombreUsuario: String = "Carlos",
        apellidoUsuario: String = "Ruiz"
    ) = PqrsDto(
        id = id,
        descripcion = descripcion,
        fechaCreacion = "2026-12-08T10:00:00",
        estado = estado,
        tipo = tipo,
        nombreUsuario = nombreUsuario,
        apellidoUsuario = apellidoUsuario,
        bloque = bloque,
        numero = numero,
        interior = "1"
    )

    @Test
    fun cargaAdminConsolidaDuplicadosYResidenteCargaMiApartamento() = runTest {
        val repo = FakePqrsRepository().apply {
            pqrsLoader = { esAdmin ->
                if (esAdmin) {
                    listOf(
                        pqrMuestra(id = 5, tipo = "Queja", estado = "Pendiente", bloque = "A", numero = 101),
                        pqrMuestra(id = 5, tipo = "Queja", estado = "Pendiente", bloque = "B", numero = 202),
                        pqrMuestra(id = 6, tipo = "Sugerencia", estado = "Resuelta", bloque = "C", numero = 303)
                    )
                } else {
                    listOf(pqrMuestra(id = 10, tipo = "Reclamo", estado = "En proceso"))
                }
            }
        }

        val vmAdmin = PqrsViewModel(repo, esAdmin = true)
        vmAdmin.cargar()
        val okAdmin = vmAdmin.uiState.value as PqrsUiState.Success
        assertEquals(2, okAdmin.totalPqrs)
        assertEquals(1, okAdmin.pendientesCount)
        assertEquals(1, okAdmin.resueltasCount)
        val consolidada = okAdmin.listaPqrs.first { it.idSeguro == 5 }
        assertTrue(consolidada.ubicacionTexto.contains("Bloque A"))
        assertTrue(consolidada.ubicacionTexto.contains("Bloque B"))
        assertEquals(1, repo.aptosCalls)
        assertEquals(0, repo.miAptoCalls)

        val vmResidente = PqrsViewModel(repo, esAdmin = false)
        vmResidente.cargar()
        val okRes = vmResidente.uiState.value as PqrsUiState.Success
        assertEquals(1, okRes.totalPqrs)
        assertEquals(1, okRes.enProcesoCount)
        assertEquals(25, okRes.miApartamento?.idApartamento)
        assertEquals(1, repo.miAptoCalls)
    }

    @Test
    fun estadoEmptyErrorDeRedYReintento() = runTest {
        var modo = "error"
        val repo = FakePqrsRepository().apply {
            pqrsLoader = {
                when (modo) {
                    "error" -> throw IOException("Timeout")
                    "vacio" -> emptyList()
                    else -> listOf(pqrMuestra(id = 1))
                }
            }
        }
        val vm = PqrsViewModel(repo, esAdmin = false)
        assertEquals(PqrsUiState.Loading, vm.uiState.value)

        vm.cargar()
        val err = vm.uiState.value as PqrsUiState.Error
        assertFalse(err.isUnauthorized)
        assertTrue(err.message.contains("conexión", ignoreCase = true))

        modo = "vacio"
        vm.reintentar()
        val empty = vm.uiState.value as PqrsUiState.Empty
        assertEquals(25, empty.miApartamento?.idApartamento)

        modo = "datos"
        vm.cargar(forzar = true)
        assertTrue(vm.uiState.value is PqrsUiState.Success)
    }

    @Test
    fun filtrosTipoEstadoYBusquedaFuncionan() = runTest {
        val repo = FakePqrsRepository().apply {
            pqrsLoader = {
                listOf(
                    pqrMuestra(id = 1, tipo = "Petición", estado = "Pendiente", descripcion = "Certificado residencia"),
                    pqrMuestra(id = 2, tipo = "Queja", estado = "En proceso", descripcion = "Humedad techo garaje"),
                    pqrMuestra(id = 3, tipo = "Queja", estado = "Resuelta", descripcion = "Ruido salón social", nombreUsuario = "Laura")
                )
            }
        }
        val vm = PqrsViewModel(repo, esAdmin = true)
        vm.cargar()

        vm.seleccionarFiltroTipo("Queja")
        vm.seleccionarFiltroEstado("Resuelta")
        vm.cambiarBusqueda("Laura")

        val state = vm.uiState.value as PqrsUiState.Success
        assertEquals(listOf(3), state.pqrsFiltradas.map { it.idSeguro })
    }

    @Test
    fun radicarPqrCambiarEstadoAdminEditarPendienteResidenteYEliminar() = runTest {
        val lista = mutableListOf(
            pqrMuestra(id = 1, tipo = "Petición", estado = "Pendiente", descripcion = "Solicitud inicial"),
            pqrMuestra(id = 2, tipo = "Queja", estado = "En proceso", descripcion = "En trámite")
        )
        val repo = FakePqrsRepository().apply {
            pqrsLoader = { lista.toList() }
        }

        // Residente radica PQR y edita solo PQR Pendiente
        val vmRes = PqrsViewModel(repo, esAdmin = false)
        vmRes.cargar()

        assertNotNull(validarDescripcionPqrs("   ", esEdicion = false))
        assertNotNull(validarDescripcionPqrs("", esEdicion = true))

        vmRes.alternarFormularioCrear()
        vmRes.enviarNuevaPqr() // descripción vacía -> validación preventiva
        assertNotNull((vmRes.uiState.value as PqrsUiState.Success).crearForm.formError)
        assertTrue(repo.createdRequests.isEmpty())

        vmRes.cambiarTipoCrear("Sugerencia")
        vmRes.cambiarDescripcionCrear("  Instalar luminarias LED  ")
        vmRes.enviarNuevaPqr()

        assertEquals(1, repo.createdRequests.size)
        val reqCrear = repo.createdRequests.first()
        assertEquals("Sugerencia", reqCrear.tipo)
        assertEquals("Instalar luminarias LED", reqCrear.descripcion)
        assertEquals(25, reqCrear.idApartamento)
        assertFalse((vmRes.uiState.value as PqrsUiState.Success).crearForm.visible)

        // Permisos de edición residente
        assertTrue(puedeEditarPqrs("Pendiente", esAdmin = false))
        assertFalse(puedeEditarPqrs("En proceso", esAdmin = false))
        assertFalse(puedeEditarPqrs("Pendiente", esAdmin = true))

        val pqrEnProceso = (vmRes.uiState.value as PqrsUiState.Success).listaPqrs.first { it.idSeguro == 2 }
        vmRes.abrirEdicionPqr(pqrEnProceso)
        assertFalse((vmRes.uiState.value as PqrsUiState.Success).editarForm.visible)

        val pqrPendiente = (vmRes.uiState.value as PqrsUiState.Success).listaPqrs.first { it.idSeguro == 1 }
        vmRes.abrirEdicionPqr(pqrPendiente)
        assertTrue((vmRes.uiState.value as PqrsUiState.Success).editarForm.visible)
        vmRes.cambiarTipoEdicion("Reclamo")
        vmRes.cambiarDescripcionEdicion("  Descripción editada  ")
        vmRes.guardarEdicionPqr()

        assertEquals(1, repo.updatedRequests.size)
        val (idEdit, reqEdit) = repo.updatedRequests.first()
        assertEquals(1, idEdit)
        assertEquals("Reclamo", reqEdit.tipo)
        assertEquals("Descripción editada", reqEdit.descripcion)
        assertFalse((vmRes.uiState.value as PqrsUiState.Success).editarForm.visible)

        // Residente no puede cambiar estado ni eliminar
        vmRes.cambiarEstadoPqr(pqrPendiente, "Resuelta")
        vmRes.solicitarEliminarPqr(pqrPendiente)
        assertNull((vmRes.uiState.value as PqrsUiState.Success).pendienteEliminar)
        assertEquals(1, repo.updatedRequests.size)

        // Admin radica para apto seleccionado, cambia estado y elimina
        val vmAdmin = PqrsViewModel(repo, esAdmin = true)
        vmAdmin.cargar()
        vmAdmin.alternarFormularioCrear()
        vmAdmin.seleccionarApartamentoAdminCrear(ApartamentoDto(id = 11, numero = 202, bloque = "B"))
        vmAdmin.cambiarDescripcionCrear("Radicado administrativo")
        vmAdmin.enviarNuevaPqr()
        assertEquals(11, repo.createdRequests.last().idApartamento)

        vmAdmin.cambiarEstadoPqr(pqrPendiente, "Resuelta")
        assertEquals(1 to ActualizarPqrsRequest(estado = "Resuelta"), repo.updatedRequests.last())

        vmAdmin.solicitarEliminarPqr(pqrEnProceso)
        assertEquals(2, (vmAdmin.uiState.value as PqrsUiState.Success).pendienteEliminar?.idSeguro)
        vmAdmin.confirmarEliminarPqr(2)
        assertEquals(listOf(2), repo.deletedIds)
        assertNull((vmAdmin.uiState.value as PqrsUiState.Success).pendienteEliminar)
    }

    @Test
    fun descargaPdfAdminYResidenteUsaPdfDownloaderFake() = runTest {
        val (ctx, tm) = crearContextoYTokenManagerStub()
        val descargas = mutableListOf<Pair<String, String>>()
        var errorRetornado: String? = null

        val repo = FakePqrsRepository().apply {
            pqrsLoader = { listOf(pqrMuestra(id = 42)) }
        }
        val vmAdmin = PqrsViewModel(
            repository = repo,
            esAdmin = true,
            pdfDownloader = { _, _, endpoint, archivo ->
                descargas.add(endpoint to archivo)
                errorRetornado
            }
        )
        vmAdmin.cargar()
        vmAdmin.descargarInformeAdminPdf(ctx, tm)
        assertEquals("reportes/admin/pqrs-pdf" to "informe_pqrs.pdf", descargas.last())
        assertFalse((vmAdmin.uiState.value as PqrsUiState.Success).feedbackIsError)

        val vmResidente = PqrsViewModel(
            repository = repo,
            esAdmin = false,
            pdfDownloader = { _, _, endpoint, archivo ->
                descargas.add(endpoint to archivo)
                errorRetornado
            }
        )
        vmResidente.cargar()
        errorRetornado = "Fallo de descarga PDF"
        vmResidente.descargarRadicadoPdf(ctx, tm, 42)
        assertEquals("reportes/residente/comprobante-pqr-pdf/42" to "radicado_pqr_42.pdf", descargas.last())
        val stateErr = vmResidente.uiState.value as PqrsUiState.Success
        assertTrue(stateErr.feedbackIsError)
        assertEquals("Fallo de descarga PDF", stateErr.feedbackMessage)
    }

    @Test
    fun errorHttp401CancelaJobsYNotificaSessionEventBus() = runTest {
        val (ctx, tm) = crearContextoYTokenManagerStub()
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        val pdfGate = CompletableDeferred<String?>()
        var pdfCancelada = false
        var unauthorizedMsg: String? = null
        var llamadas = 0

        val repo = FakePqrsRepository().apply {
            pqrsLoader = {
                llamadas++
                if (llamadas == 1) {
                    listOf(pqrMuestra(id = 1))
                } else {
                    throw HttpException(
                        Response.error<Any>(
                            401,
                            """{"error":"Token expirado en PQRS"}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                    )
                }
            }
        }

        val vm = PqrsViewModel(
            repository = repo,
            esAdmin = true,
            onUnauthorized = { unauthorizedMsg = it },
            pdfDownloader = { _, _, _, _ ->
                try {
                    pdfGate.await()
                } catch (e: CancellationException) {
                    pdfCancelada = true
                    throw e
                }
            }
        )
        vm.cargar()
        vm.descargarInformeAdminPdf(ctx, tm)
        vm.cargar(forzar = true)

        assertTrue(pdfCancelada)
        val err = vm.uiState.value as PqrsUiState.Error
        assertTrue(err.isUnauthorized)
        assertEquals("Token expirado en PQRS", err.message)
        assertEquals("Token expirado en PQRS", unauthorizedMsg)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Token expirado en PQRS"
            }
        )

        val llamadasAntes = repo.listarCalls
        vm.cargar(forzar = false)
        assertEquals(llamadasAntes, repo.listarCalls)

        vm.limpiarAlCerrarSesion()
        assertEquals(PqrsUiState.Loading, vm.uiState.value)

        collectorJob.cancel()
    }

    @Test
    fun validarEvidenciaAdjuntaYRadicarPqrsConEvidenciaMultipartYError401() = runTest {
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        var unauthorizedMsg: String? = null
        val repo = FakePqrsRepository().apply {
            pqrsLoader = { listOf(pqrMuestra(id = 1)) }
        }
        val vm = PqrsViewModel(
            repository = repo,
            esAdmin = false,
            onUnauthorized = { unauthorizedMsg = it }
        )
        vm.cargar()
        vm.alternarFormularioCrear()

        // Archivo > 5 MB rechazado con error
        val archivoGrande = ArchivoAdjunto(
            bytes = ByteArray(MAX_BYTES_ADJUNTO + 1) { 1 },
            nombre = "foto_pesada.jpg",
            mimeType = "image/jpeg"
        )
        vm.establecerEvidenciaAdjunta(archivoGrande)
        val formTrasGrande = (vm.uiState.value as PqrsUiState.Success).crearForm
        assertNull(formTrasGrande.evidenciaAdjunta)
        assertTrue(formTrasGrande.adjuntoError!!.contains("5 MB"))

        // MIME/extensión inválida (.exe / application/octet-stream) rechazada con error
        val archivoInvalido = ArchivoAdjunto(
            bytes = byteArrayOf(1, 2, 3, 4),
            nombre = "script.exe",
            mimeType = "application/octet-stream"
        )
        vm.establecerEvidenciaAdjunta(archivoInvalido)
        val formTrasInvalido = (vm.uiState.value as PqrsUiState.Success).crearForm
        assertNull(formTrasInvalido.evidenciaAdjunta)
        assertTrue(formTrasInvalido.adjuntoError!!.contains("Formato no permitido"))

        // JPG, PNG y PDF <= 5 MB aceptados
        val jpgValido = ArchivoAdjunto(byteArrayOf(1, 2, 3), "evidencia.jpg", "image/jpeg")
        vm.establecerEvidenciaAdjunta(jpgValido)
        assertEquals(jpgValido, (vm.uiState.value as PqrsUiState.Success).crearForm.evidenciaAdjunta)
        assertNull((vm.uiState.value as PqrsUiState.Success).crearForm.adjuntoError)

        val pngValido = ArchivoAdjunto(byteArrayOf(4, 5, 6), "captura.png", "image/png")
        vm.establecerEvidenciaAdjunta(pngValido)
        assertEquals(pngValido, (vm.uiState.value as PqrsUiState.Success).crearForm.evidenciaAdjunta)

        val pdfValido = ArchivoAdjunto(byteArrayOf(7, 8, 9), "soporte.pdf", "application/pdf")
        vm.establecerEvidenciaAdjunta(pdfValido)
        val formConPdf = (vm.uiState.value as PqrsUiState.Success).crearForm
        assertEquals(pdfValido, formConPdf.evidenciaAdjunta)
        assertNull(formConPdf.adjuntoError)

        // Radicación exitosa con evidencia y reseteo de formulario
        vm.cambiarTipoCrear("Queja")
        vm.cambiarDescripcionCrear("Filtración en sótano con soporte adjunto")
        vm.enviarNuevaPqr()

        assertEquals(1, repo.createdConEvidenciaRequests.size)
        val (reqEnviada, evidenciaEnviada) = repo.createdConEvidenciaRequests.first()
        assertEquals("Queja", reqEnviada.tipo)
        assertEquals("Filtración en sótano con soporte adjunto", reqEnviada.descripcion)
        assertEquals(pdfValido, evidenciaEnviada)

        val trasExito = vm.uiState.value as PqrsUiState.Success
        assertFalse(trasExito.crearForm.visible)
        assertEquals("", trasExito.crearForm.descripcion)
        assertNull(trasExito.crearForm.evidenciaAdjunta)
        assertNull(trasExito.crearForm.adjuntoError)
        assertFalse(trasExito.feedbackIsError)

        // Manejo HTTP 401 al radicar PQRS con evidencia
        repo.crearConEvidenciaHandler = { _, _ ->
            throw HttpException(
                Response.error<Any>(
                    401,
                    """{"error":"Sesión expirada al adjuntar evidencia PQRS"}"""
                        .toResponseBody("application/json".toMediaType())
                )
            )
        }
        vm.alternarFormularioCrear()
        vm.cambiarDescripcionCrear("Nueva solicitud con adjunto")
        vm.establecerEvidenciaAdjunta(jpgValido)
        vm.enviarNuevaPqr()

        val err401 = vm.uiState.value as PqrsUiState.Error
        assertTrue(err401.isUnauthorized)
        assertEquals("Sesión expirada al adjuntar evidencia PQRS", err401.message)
        assertEquals("Sesión expirada al adjuntar evidencia PQRS", unauthorizedMsg)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Sesión expirada al adjuntar evidencia PQRS"
            }
        )

        collectorJob.cancel()
    }
}
