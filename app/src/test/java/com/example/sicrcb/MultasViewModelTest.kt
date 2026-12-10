package com.example.sicrcb

import android.content.Context
import android.content.ContextWrapper
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.models.ActualizarMultaRequest
import com.example.sicrcb.data.remote.models.ActualizarTipoMultaRequest
import com.example.sicrcb.data.remote.models.ApartamentoDto
import com.example.sicrcb.data.remote.models.CrearMultaRequest
import com.example.sicrcb.data.remote.models.CrearTipoMultaRequest
import com.example.sicrcb.data.remote.models.MultaDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.remote.models.TipoMultaDto
import com.example.sicrcb.data.repository.ArchivoAdjunto
import com.example.sicrcb.data.repository.MAX_BYTES_ADJUNTO
import com.example.sicrcb.data.repository.MultasRepository
import com.example.sicrcb.data.session.SessionEvent
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.viewmodel.MultasUiState
import com.example.sicrcb.viewmodel.MultasViewModel
import com.example.sicrcb.viewmodel.filtrarMultas
import com.example.sicrcb.viewmodel.validarEdicionMulta
import com.example.sicrcb.viewmodel.validarNuevaMulta
import com.example.sicrcb.viewmodel.validarTipoMulta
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
class MultasViewModelTest {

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

    private class FakeMultasRepository : MultasRepository {
        var multasLoader: suspend (Boolean) -> List<MultaDto> = { emptyList() }
        var tiposLoader: suspend () -> List<TipoMultaDto> = {
            listOf(
                TipoMultaDto(id = 1, numero = "T-01", descripcion = "Ruido nocturno", valor = 120000.0, estado = "Activa"),
                TipoMultaDto(id = 2, numero = "T-02", descripcion = "Mascota sin correa", valor = 80000.0, estado = "Inactiva")
            )
        }
        var aptosLoader: suspend () -> List<ApartamentoDto> = {
            listOf(
                ApartamentoDto(id = 10, numero = 101, bloque = "A", interior = "1"),
                ApartamentoDto(id = 11, numero = 202, bloque = "B", interior = "2")
            )
        }
        var crearMultaHandler: suspend (CrearMultaRequest) -> OperacionResponse = {
            OperacionResponse(message = "Multa registrada exitosamente", id = 99)
        }
        var actualizarMultaHandler: suspend (Int, ActualizarMultaRequest) -> OperacionResponse = { id, _ ->
            OperacionResponse(message = "Multa actualizada exitosamente", id = id)
        }
        var eliminarMultaHandler: suspend (Int) -> OperacionResponse = { id ->
            OperacionResponse(message = "Multa eliminada exitosamente", id = id)
        }
        var crearTipoHandler: suspend (CrearTipoMultaRequest) -> OperacionResponse = {
            OperacionResponse(message = "Tipo de multa creado", id = 3)
        }
        var actualizarTipoHandler: suspend (Int, ActualizarTipoMultaRequest) -> OperacionResponse = { id, _ ->
            OperacionResponse(message = "Tipo de multa actualizado", id = id)
        }
        var subirComprobanteHandler: suspend (Int, ArchivoAdjunto) -> OperacionResponse = { id, _ ->
            OperacionResponse(
                message = "Comprobante cargado exitosamente",
                id = id,
                comprobanteUrl = "https://cdn.sicrcb.local/multas/$id/comprobante.jpg"
            )
        }

        var listarMultasCalls = 0
        var listarAptosCalls = 0
        val createdMultas = mutableListOf<CrearMultaRequest>()
        val updatedMultas = mutableListOf<Pair<Int, ActualizarMultaRequest>>()
        val deletedMultas = mutableListOf<Int>()
        val createdTipos = mutableListOf<CrearTipoMultaRequest>()
        val updatedTipos = mutableListOf<Pair<Int, ActualizarTipoMultaRequest>>()
        val subirComprobanteCalls = mutableListOf<Pair<Int, ArchivoAdjunto>>()

        override suspend fun listarMultas(esAdmin: Boolean): List<MultaDto> {
            listarMultasCalls++
            return multasLoader(esAdmin)
        }

        override suspend fun listarTiposMulta(): List<TipoMultaDto> = tiposLoader()

        override suspend fun listarApartamentos(): List<ApartamentoDto> {
            listarAptosCalls++
            return aptosLoader()
        }

        override suspend fun crearMulta(request: CrearMultaRequest): OperacionResponse {
            createdMultas.add(request)
            return crearMultaHandler(request)
        }

        override suspend fun actualizarMulta(id: Int, request: ActualizarMultaRequest): OperacionResponse {
            updatedMultas.add(id to request)
            return actualizarMultaHandler(id, request)
        }

        override suspend fun eliminarMulta(id: Int): OperacionResponse {
            deletedMultas.add(id)
            return eliminarMultaHandler(id)
        }

        override suspend fun crearTipoMulta(request: CrearTipoMultaRequest): OperacionResponse {
            createdTipos.add(request)
            return crearTipoHandler(request)
        }

        override suspend fun actualizarTipoMulta(id: Int, request: ActualizarTipoMultaRequest): OperacionResponse {
            updatedTipos.add(id to request)
            return actualizarTipoHandler(id, request)
        }

        override suspend fun subirComprobanteMulta(id: Int, comprobante: ArchivoAdjunto): OperacionResponse {
            subirComprobanteCalls.add(id to comprobante)
            return subirComprobanteHandler(id, comprobante)
        }
    }

    private fun multaMuestra(
        id: Int = 1,
        nombre: String = "Ruido excesivo",
        descripcion: String = "Música alta después de medianoche",
        estado: String = "Pendiente",
        monto: Double = 120000.0,
        bloque: String = "A",
        aptoNum: Int = 101,
        idApartamento: Int = 10,
        idTipoMulta: Int = 1
    ) = MultaDto(
        id = id,
        numero = id,
        nombre = nombre,
        descripcion = descripcion,
        estado = estado,
        bloque = bloque,
        interior = "1",
        numeroApartamento = aptoNum,
        monto = monto,
        evidencia = "Acta #12",
        idApartamento = idApartamento,
        idTipoMulta = idTipoMulta
    )

    @Test
    fun cargaAdminYResidenteEstadoEmptyErrorYReintento() = runTest {
        var modo = "error"
        val repo = FakeMultasRepository().apply {
            multasLoader = { esAdmin ->
                when (modo) {
                    "error" -> throw IOException("Sin internet")
                    "vacio" -> emptyList()
                    else -> if (esAdmin) {
                        listOf(
                            multaMuestra(id = 1, estado = "Pendiente", monto = 120000.0),
                            multaMuestra(id = 2, nombre = "Basura", estado = "Resuelta", monto = 80000.0)
                        )
                    } else {
                        listOf(multaMuestra(id = 1, estado = "Pendiente", monto = 120000.0))
                    }
                }
            }
        }

        // Residente: error -> reintentar (Empty) -> forzar (Success) sin cargar apartamentos admin
        val vmResidente = MultasViewModel(repo, esAdmin = false)
        assertEquals(MultasUiState.Loading, vmResidente.uiState.value)

        vmResidente.cargar()
        val err = vmResidente.uiState.value as MultasUiState.Error
        assertFalse(err.isUnauthorized)
        assertTrue(err.message.contains("conexión", ignoreCase = true))

        modo = "vacio"
        vmResidente.reintentar()
        val emptyState = vmResidente.uiState.value as MultasUiState.Empty
        assertFalse(emptyState.esAdmin)
        assertEquals(2, emptyState.tiposMulta.size)
        assertEquals(0, repo.listarAptosCalls)

        modo = "datos"
        vmResidente.cargar(forzar = true)
        val okResidente = vmResidente.uiState.value as MultasUiState.Success
        assertEquals(1, okResidente.totalMultas)
        assertEquals(120000.0, okResidente.saldoPendiente, 0.01)
        assertEquals(0, repo.listarAptosCalls)

        // Admin: carga multas, tipos y apartamentos
        val vmAdmin = MultasViewModel(repo, esAdmin = true)
        vmAdmin.cargar()
        val okAdmin = vmAdmin.uiState.value as MultasUiState.Success
        assertTrue(okAdmin.esAdmin)
        assertEquals(2, okAdmin.totalMultas)
        assertEquals(1, okAdmin.pendientesCount)
        assertEquals(1, okAdmin.resueltasCount)
        assertEquals(200000.0, okAdmin.montoTotal, 0.01)
        assertEquals(120000.0, okAdmin.saldoPendiente, 0.01)
        assertEquals(2, okAdmin.apartamentos.size)
        assertEquals(1, repo.listarAptosCalls)
    }

    @Test
    fun filtrosEstadoBusquedaYPestanaManualFuncionan() = runTest {
        val lista = listOf(
            multaMuestra(id = 1, nombre = "Ruido nocturno", estado = "Pendiente", bloque = "A", aptoNum = 101),
            multaMuestra(id = 2, nombre = "Parqueadero indebido", estado = "Resuelta", bloque = "B", aptoNum = 202),
            multaMuestra(id = 3, nombre = "Mascota sin bozal", estado = "Pendiente", bloque = "C", aptoNum = 303)
        )
        val repo = FakeMultasRepository().apply {
            multasLoader = { lista }
        }
        val vm = MultasViewModel(repo, esAdmin = false)
        vm.cargar()

        vm.seleccionarFiltro("Pendiente")
        vm.cambiarBusqueda("Bozal")
        val filtrada = vm.uiState.value as MultasUiState.Success
        assertEquals("Pendiente", filtrada.filtroEstado)
        assertEquals("Bozal", filtrada.busqueda)
        assertEquals(listOf(3), filtrada.multasFiltradas.map { it.idSeguro })

        // Pestaña manual para residente
        assertEquals("sanciones", filtrada.pestanaResidente)
        vm.seleccionarPestanaResidente("manual")
        assertEquals("manual", (vm.uiState.value as MultasUiState.Success).pestanaResidente)
        vm.seleccionarPestanaResidente("otra")
        assertEquals("sanciones", (vm.uiState.value as MultasUiState.Success).pestanaResidente)

        // Helper puro filtrarMultas por ubicación
        assertEquals(listOf(2), filtrarMultas(lista, "Todas", "Apto 202").map { it.idSeguro })

        // Admin ignora cambiar pestaña residente
        val vmAdmin = MultasViewModel(repo, esAdmin = true)
        vmAdmin.cargar()
        vmAdmin.seleccionarPestanaResidente("manual")
        assertEquals("sanciones", (vmAdmin.uiState.value as MultasUiState.Success).pestanaResidente)
    }

    @Test
    fun crearEditarResolverYEliminarMultaComoAdmin() = runTest {
        val listaActual = mutableListOf(multaMuestra(id = 1, estado = "Pendiente"))
        val repo = FakeMultasRepository().apply {
            multasLoader = { listaActual.toList() }
        }
        val vm = MultasViewModel(repo, esAdmin = true)
        vm.cargar()

        // Validaciones puras
        assertNotNull(validarNuevaMulta("", "desc", 1, 10))
        assertNotNull(validarEdicionMulta("motivo", ""))

        // Crear multa: primero falla validación preventiva si motivo vacío
        vm.alternarFormularioCrear()
        vm.guardarNuevaMulta()
        val conErrorCrear = vm.uiState.value as MultasUiState.Success
        assertNotNull(conErrorCrear.crearForm.formError)
        assertTrue(conErrorCrear.feedbackIsError)
        assertTrue(repo.createdMultas.isEmpty())

        // Crear multa válida
        vm.cambiarNombreCrear("  Daño zona común  ")
        vm.cambiarDescripcionCrear("  Vidrio roto en portería  ")
        vm.cambiarEvidenciaCrear("  Video cámara 2  ")
        vm.seleccionarTipoCrear(TipoMultaDto(id = 2, numero = "T-02", descripcion = "Daños", valor = 80000.0))
        vm.seleccionarApartamentoCrear(ApartamentoDto(id = 11, numero = 202, bloque = "B"))
        vm.guardarNuevaMulta()

        assertEquals(1, repo.createdMultas.size)
        val reqCrear = repo.createdMultas.first()
        assertEquals("Daño zona común", reqCrear.nombre)
        assertEquals("Vidrio roto en portería", reqCrear.descripcion)
        assertEquals("Video cámara 2", reqCrear.evidencia)
        assertEquals(2, reqCrear.idTipoMulta)
        assertEquals(11, reqCrear.idApartamento)
        val postCrear = vm.uiState.value as MultasUiState.Success
        assertFalse(postCrear.crearForm.visible)
        assertEquals("Multa registrada exitosamente", postCrear.feedbackMessage)
        assertFalse(postCrear.feedbackIsError)

        // Editar multa
        val multa = postCrear.multas.first()
        vm.abrirEdicionMulta(multa)
        assertTrue((vm.uiState.value as MultasUiState.Success).editarForm.visible)
        vm.cambiarNombreEdicion("Ruido corregido")
        vm.cambiarDescripcionEdicion("Descripción actualizada")
        vm.cambiarEvidenciaEdicion("")
        vm.guardarEdicionMulta()

        assertEquals(1, repo.updatedMultas.size)
        val (idEdit, reqEdit) = repo.updatedMultas.first()
        assertEquals(1, idEdit)
        assertEquals("Ruido corregido", reqEdit.nombre)
        assertEquals("Sin evidencia adjunta", reqEdit.evidencia)
        assertFalse((vm.uiState.value as MultasUiState.Success).editarForm.visible)

        // Resolver multa
        vm.marcarMultaResuelta(multa)
        assertEquals(2, repo.updatedMultas.size)
        assertEquals("Resuelta", repo.updatedMultas.last().second.estado)

        // Eliminar multa
        vm.solicitarEliminarMulta(multa)
        assertEquals(1, (vm.uiState.value as MultasUiState.Success).pendienteEliminar?.idSeguro)
        vm.confirmarEliminarMulta(1)
        assertEquals(listOf(1), repo.deletedMultas)
        assertNull((vm.uiState.value as MultasUiState.Success).pendienteEliminar)
    }

    @Test
    fun crearEditarYAlternarTipoDeMultaComoAdmin() = runTest {
        val tipos = mutableListOf(
            TipoMultaDto(id = 1, numero = "T-01", descripcion = "Ruido", valor = 100000.0, estado = "Activa")
        )
        val repo = FakeMultasRepository().apply {
            multasLoader = { emptyList() }
            tiposLoader = { tipos.toList() }
            crearTipoHandler = { req ->
                tipos.add(TipoMultaDto(id = 2, numero = req.numero, descripcion = req.descripcion, valor = req.valor, estado = req.estado))
                OperacionResponse(message = "Tipo creado")
            }
            actualizarTipoHandler = { id, req ->
                val idx = tipos.indexOfFirst { it.idSeguro == id }
                if (idx >= 0) {
                    val prev = tipos[idx]
                    tipos[idx] = prev.copy(
                        numero = req.numero ?: prev.numero,
                        descripcion = req.descripcion ?: prev.descripcion,
                        valor = req.valor ?: prev.valor,
                        estado = req.estado ?: prev.estado
                    )
                }
                OperacionResponse(message = "Tipo actualizado")
            }
        }
        val vm = MultasViewModel(repo, esAdmin = true)
        vm.cargar()

        assertNotNull(validarTipoMulta("", "desc", "100"))
        assertNotNull(validarTipoMulta("T-1", "desc", "-5"))
        assertNull(validarTipoMulta("T-1", "desc", "0"))

        vm.abrirDialogoTipos()
        assertTrue((vm.uiState.value as MultasUiState.Empty).catalogoTipos.dialogoVisible)

        // Crear nuevo tipo con valor inválido primero
        vm.abrirFormularioTipo(null)
        vm.cambiarTipoNumero("T-02")
        vm.cambiarTipoDescripcion("Basura")
        vm.cambiarTipoValor("no-num")
        vm.guardarTipoMulta()
        assertNotNull((vm.uiState.value as MultasUiState.Empty).catalogoTipos.error)
        assertTrue(repo.createdTipos.isEmpty())

        // Crear válido
        vm.cambiarTipoValor("55000")
        vm.guardarTipoMulta()
        assertEquals(1, repo.createdTipos.size)
        assertEquals(55000.0, repo.createdTipos.first().valor, 0.01)
        assertEquals(2, (vm.uiState.value as MultasUiState.Empty).tiposMulta.size)

        // Editar tipo existente
        val tipoExistente = (vm.uiState.value as MultasUiState.Empty).tiposMulta.first()
        vm.abrirFormularioTipo(tipoExistente)
        vm.cambiarTipoDescripcion("Ruido extremo")
        vm.cambiarTipoValor("150000")
        vm.guardarTipoMulta()
        assertEquals(1, repo.updatedTipos.size)
        assertEquals("Ruido extremo", repo.updatedTipos.first().second.descripcion)

        // Alternar estado Activa -> Inactiva
        vm.alternarEstadoTipo(tipoExistente)
        assertEquals(2, repo.updatedTipos.size)
        assertEquals("Inactiva", repo.updatedTipos.last().second.estado)
        assertEquals("Inactiva", (vm.uiState.value as MultasUiState.Empty).tiposMulta.first().estado)
    }

    @Test
    fun descargaPdfAdminYResidenteUsaPdfDownloaderFake() = runTest {
        val (ctx, tm) = crearContextoYTokenManagerStub()
        val descargas = mutableListOf<Pair<String, String>>()
        var errorSimulado: String? = null

        val repo = FakeMultasRepository().apply {
            multasLoader = { listOf(multaMuestra(id = 1)) }
        }

        val vmAdmin = MultasViewModel(
            repository = repo,
            esAdmin = true,
            pdfDownloader = { _, _, endpoint, archivo ->
                descargas.add(endpoint to archivo)
                errorSimulado
            }
        )
        vmAdmin.cargar()
        vmAdmin.descargarCarteraPdf(ctx, tm)

        assertEquals(listOf("reportes/admin/multas-pdf" to "reporte_cartera_multas.pdf"), descargas)
        val okAdmin = vmAdmin.uiState.value as MultasUiState.Success
        assertFalse(okAdmin.descargandoPdf)
        assertFalse(okAdmin.feedbackIsError)
        assertTrue(okAdmin.feedbackMessage!!.contains("reporte_cartera_multas.pdf"))

        // Residente descarga paz y salvo (también cuando falla descarga)
        val vmResidente = MultasViewModel(
            repository = repo,
            esAdmin = false,
            pdfDownloader = { _, _, endpoint, archivo ->
                descargas.add(endpoint to archivo)
                errorSimulado
            }
        )
        vmResidente.cargar()
        errorSimulado = "No se pudo abrir el visor PDF"
        vmResidente.descargarPazYSalvoPdf(ctx, tm)

        assertEquals("reportes/residente/paz-y-salvo-pdf" to "paz_y_salvo.pdf", descargas.last())
        val errRes = vmResidente.uiState.value as MultasUiState.Success
        assertFalse(errRes.descargandoPdf)
        assertTrue(errRes.feedbackIsError)
        assertEquals("No se pudo abrir el visor PDF", errRes.feedbackMessage)
    }

    @Test
    fun cancelacionSeguraYLimpiarAlCerrarSesion() = runTest {
        val gate = CompletableDeferred<List<MultaDto>>()
        var primeraCancelada = false
        var llamada = 0
        val repo = FakeMultasRepository().apply {
            multasLoader = {
                llamada++
                if (llamada == 1) {
                    try {
                        gate.await()
                    } catch (e: CancellationException) {
                        primeraCancelada = true
                        throw e
                    }
                } else {
                    listOf(multaMuestra(id = 9, nombre = "Multa reciente"))
                }
            }
        }
        val vm = MultasViewModel(repo, esAdmin = true)
        vm.cargar()
        vm.cargar(forzar = true) // Cancela la carga anterior y conserva la nueva

        assertTrue(primeraCancelada)
        val ok = vm.uiState.value as MultasUiState.Success
        assertEquals(listOf(9), ok.multas.map { it.idSeguro })

        vm.limpiarAlCerrarSesion()
        assertEquals(MultasUiState.Loading, vm.uiState.value)
    }

    @Test
    fun errorHttp401CancelaJobsNotificaSessionEventBusYLlamaOnUnauthorized() = runTest {
        val (ctx, tm) = crearContextoYTokenManagerStub()
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        val pdfGate = CompletableDeferred<String?>()
        var pdfCancelada = false
        var unauthorizedMsg: String? = null
        var llamadas = 0

        val repo = FakeMultasRepository().apply {
            multasLoader = {
                llamadas++
                if (llamadas == 1) {
                    listOf(multaMuestra(id = 1))
                } else {
                    throw HttpException(
                        Response.error<Any>(
                            401,
                            """{"error":"Sesión vencida en multas"}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                    )
                }
            }
        }

        val vm = MultasViewModel(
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
        vm.descargarCarteraPdf(ctx, tm) // Deja pdfJob suspendido en pdfGate
        vm.cargar(forzar = true)        // Dispara 401 -> cancela pdfJob y notifica

        assertTrue(pdfCancelada)
        val err = vm.uiState.value as MultasUiState.Error
        assertTrue(err.isUnauthorized)
        assertEquals("Sesión vencida en multas", err.message)
        assertEquals("Sesión vencida en multas", unauthorizedMsg)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Sesión vencida en multas"
            }
        )

        // No debe reintentar cargar(forzar = false) después de 401
        val llamadasAntes = repo.listarMultasCalls
        vm.cargar(forzar = false)
        assertEquals(llamadasAntes, repo.listarMultasCalls)

        collectorJob.cancel()
    }

    @Test
    fun subirComprobanteValidaArchivoRecargaListaManejaRedY401() = runTest {
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        var comprobanteUrlActual: String? = null
        var unauthorizedMsg: String? = null
        val repo = FakeMultasRepository().apply {
            multasLoader = {
                listOf(
                    multaMuestra(id = 7, estado = "Pendiente").copy(
                        comprobanteUrl = comprobanteUrlActual
                    )
                )
            }
            subirComprobanteHandler = { id, adjunto ->
                comprobanteUrlActual = "https://cdn.sicrcb.local/multas/$id/${adjunto.nombre}"
                OperacionResponse(
                    message = "Comprobante de pago subido",
                    id = id,
                    comprobanteUrl = comprobanteUrlActual
                )
            }
        }

        val vm = MultasViewModel(
            repository = repo,
            esAdmin = false,
            onUnauthorized = { unauthorizedMsg = it }
        )
        vm.cargar()

        // Rechazo preventivo > 5 MB sin llamar al repositorio
        val grande = ArchivoAdjunto(
            bytes = ByteArray(MAX_BYTES_ADJUNTO + 1) { 2 },
            nombre = "comprobante_enorme.jpg",
            mimeType = "image/jpeg"
        )
        vm.subirComprobante(7, grande)
        val errGrande = vm.uiState.value as MultasUiState.Success
        assertTrue(repo.subirComprobanteCalls.isEmpty())
        assertTrue(errGrande.feedbackIsError)
        assertTrue(errGrande.feedbackMessage!!.contains("5 MB"))
        assertNull(errGrande.subiendoComprobanteMultaId)

        // Rechazo preventivo MIME inválido sin llamar al repositorio
        val mimeInvalido = ArchivoAdjunto(
            bytes = byteArrayOf(1, 2, 3),
            nombre = "malware.exe",
            mimeType = "application/octet-stream"
        )
        vm.subirComprobante(7, mimeInvalido)
        val errMime = vm.uiState.value as MultasUiState.Success
        assertTrue(repo.subirComprobanteCalls.isEmpty())
        assertTrue(errMime.feedbackIsError)
        assertTrue(errMime.feedbackMessage!!.contains("Formato no permitido"))
        assertNull(errMime.subiendoComprobanteMultaId)

        // Éxito con JPG <= 5 MB: recarga lista y muestra feedback éxito
        val listarAntesJpg = repo.listarMultasCalls
        val jpg = ArchivoAdjunto(byteArrayOf(1, 2, 3, 4), "pago.jpg", "image/jpeg")
        vm.subirComprobante(7, jpg)

        assertEquals(1, repo.subirComprobanteCalls.size)
        assertEquals(7 to jpg, repo.subirComprobanteCalls.last())
        assertEquals(listarAntesJpg + 1, repo.listarMultasCalls)
        val trasJpg = vm.uiState.value as MultasUiState.Success
        assertNull(trasJpg.subiendoComprobanteMultaId)
        assertFalse(trasJpg.feedbackIsError)
        assertEquals("Comprobante de pago subido", trasJpg.feedbackMessage)
        assertEquals("https://cdn.sicrcb.local/multas/7/pago.jpg", trasJpg.multas.first().comprobanteUrl)

        // Éxito con PDF <= 5 MB
        val listarAntesPdf = repo.listarMultasCalls
        val pdf = ArchivoAdjunto(byteArrayOf(5, 6, 7, 8), "recibo.pdf", "application/pdf")
        vm.subirComprobante(7, pdf)
        assertEquals(2, repo.subirComprobanteCalls.size)
        assertEquals(listarAntesPdf + 1, repo.listarMultasCalls)
        val trasPdf = vm.uiState.value as MultasUiState.Success
        assertFalse(trasPdf.feedbackIsError)
        assertEquals("https://cdn.sicrcb.local/multas/7/recibo.pdf", trasPdf.multas.first().comprobanteUrl)

        // Error de red al subir comprobante: mantiene lista y muestra feedback error
        repo.subirComprobanteHandler = { _, _ -> throw IOException("Error de red") }
        vm.subirComprobante(7, jpg)
        val errRed = vm.uiState.value as MultasUiState.Success
        assertEquals(1, errRed.multas.size)
        assertNull(errRed.subiendoComprobanteMultaId)
        assertTrue(errRed.feedbackIsError)
        assertTrue(errRed.feedbackMessage!!.contains("conexión", ignoreCase = true))

        // HTTP 401 al subir comprobante -> SessionEventBus + isUnauthorized = true
        repo.subirComprobanteHandler = { _, _ ->
            throw HttpException(
                Response.error<Any>(
                    401,
                    """{"error":"Sesión expirada subiendo comprobante de multa"}"""
                        .toResponseBody("application/json".toMediaType())
                )
            )
        }
        vm.subirComprobante(7, pdf)
        val err401 = vm.uiState.value as MultasUiState.Error
        assertTrue(err401.isUnauthorized)
        assertEquals("Sesión expirada subiendo comprobante de multa", err401.message)
        assertEquals("Sesión expirada subiendo comprobante de multa", unauthorizedMsg)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Sesión expirada subiendo comprobante de multa"
            }
        )

        collectorJob.cancel()
    }
}
