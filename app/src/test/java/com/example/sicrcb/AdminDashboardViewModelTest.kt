package com.example.sicrcb

import com.example.sicrcb.data.remote.models.ActividadRecienteDto
import com.example.sicrcb.data.remote.models.DashboardAdminResponse
import com.example.sicrcb.data.remote.models.DashboardMetricasAdminDto
import com.example.sicrcb.data.remote.models.DashboardResidenteResponse
import com.example.sicrcb.data.remote.models.SistemaEstadoDto
import com.example.sicrcb.data.repository.DashboardRepository
import com.example.sicrcb.viewmodel.AdminDashboardUiState
import com.example.sicrcb.viewmodel.AdminDashboardViewModel
import com.example.sicrcb.data.session.SessionEvent
import com.example.sicrcb.data.session.SessionEventBus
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
class AdminDashboardViewModelTest {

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

    private class FakeAdminRepository(
        var loader: suspend () -> DashboardAdminResponse
    ) : DashboardRepository {
        override suspend fun obtenerDashboardAdmin(): DashboardAdminResponse = loader()
        override suspend fun obtenerDashboardResidente(): DashboardResidenteResponse =
            DashboardResidenteResponse()
        override suspend fun cerrarSesionRemota() = Unit
    }

    private fun respuestaAdminConDatos() = DashboardAdminResponse(
        metricas = DashboardMetricasAdminDto(
            pqrsPendientes = 4,
            multasPendientes = 2,
            alquileresActivos = 3,
            totalPropietarios = 45
        ),
        actividadReciente = listOf(
            ActividadRecienteDto(id = "1", tipo = "multa", titulo = "Multa por ruido", fecha = "2026-12-08"),
            ActividadRecienteDto(id = "2", tipo = "pqr", titulo = "PQR mantenimiento", fecha = "2026-12-07"),
            ActividadRecienteDto(id = "3", tipo = "alquiler", titulo = "Reserva salón", fecha = "2026-12-06"),
            ActividadRecienteDto(id = "4", tipo = "usuario", titulo = "Nuevo residente", fecha = "2026-12-05")
        ),
        sistema = SistemaEstadoDto(apiOk = true, dbOk = true, dbLatencyMs = 12)
    )

    @Test
    fun cargaExitosaYFiltrosDeActividadFuncionan() = runTest {
        val repo = FakeAdminRepository { respuestaAdminConDatos() }
        val vm = AdminDashboardViewModel(repo)

        assertEquals(AdminDashboardUiState.Loading, vm.uiState.value)

        vm.cargar()

        val state = vm.uiState.value as AdminDashboardUiState.Success
        assertEquals(2, state.model.multasPendientes)
        assertEquals(4, state.model.pqrsPendientes)
        assertEquals(3, state.model.alquileresActivos)
        assertEquals(45, state.model.totalPropietarios)
        assertEquals(4, state.actividadFiltrada.size)

        vm.seleccionarFiltroActividad("Multas")
        val filtradoMultas = vm.uiState.value as AdminDashboardUiState.Success
        assertEquals("Multas", filtradoMultas.filtroActividad)
        assertEquals(1, filtradoMultas.actividadFiltrada.size)
        assertEquals("Multa por ruido", filtradoMultas.actividadFiltrada.first().tituloSeguro)

        vm.seleccionarFiltroActividad("PQRS")
        val filtradoPqrs = vm.uiState.value as AdminDashboardUiState.Success
        assertEquals(1, filtradoPqrs.actividadFiltrada.size)
        assertEquals("PQR mantenimiento", filtradoPqrs.actividadFiltrada.first().tituloSeguro)
    }

    @Test
    fun respuestaVaciaEmiteEstadoEmpty() = runTest {
        val repo = FakeAdminRepository {
            DashboardAdminResponse(
                metricas = DashboardMetricasAdminDto(0, 0, 0, 0),
                actividadReciente = emptyList(),
                sistema = SistemaEstadoDto(apiOk = true, dbOk = true, dbLatencyMs = 8)
            )
        }
        val vm = AdminDashboardViewModel(repo)

        vm.cargar()

        val state = vm.uiState.value as AdminDashboardUiState.Empty
        assertTrue(state.apiOk)
        assertTrue(state.dbOk)
        assertEquals(8, state.latenciaMs)
    }

    @Test
    fun errorDeRedYReintentoExitoso() = runTest {
        var intentos = 0
        val repo = FakeAdminRepository {
            intentos++
            if (intentos == 1) throw IOException("Sin internet")
            respuestaAdminConDatos()
        }
        val vm = AdminDashboardViewModel(repo)

        vm.cargar()
        val errorState = vm.uiState.value as AdminDashboardUiState.Error
        assertFalse(errorState.isUnauthorized)
        assertTrue(errorState.message.contains("conexión", ignoreCase = true))

        vm.reintentar()
        val successState = vm.uiState.value as AdminDashboardUiState.Success
        assertEquals(45, successState.model.totalPropietarios)
    }

    @Test
    fun errorHttp401NotificaUnauthorizedYError500MuestraMensaje() = runTest {
        var mensaje401Recibido: String? = null
        val repo401 = FakeAdminRepository {
            throw HttpException(
                Response.error<Any>(
                    401,
                    """{"error":"Token expirado"}""".toResponseBody("application/json".toMediaType())
                )
            )
        }
        val vm401 = AdminDashboardViewModel(repo401, onUnauthorized = { mensaje401Recibido = it })

        vm401.cargar()
        val err401 = vm401.uiState.value as AdminDashboardUiState.Error
        assertTrue(err401.isUnauthorized)
        assertEquals("Token expirado", err401.message)
        assertEquals("Token expirado", mensaje401Recibido)

        val repo500 = FakeAdminRepository {
            throw HttpException(
                Response.error<Any>(500, "".toResponseBody("application/json".toMediaType()))
            )
        }
        val vm500 = AdminDashboardViewModel(repo500)
        vm500.cargar()
        val err500 = vm500.uiState.value as AdminDashboardUiState.Error
        assertFalse(err500.isUnauthorized)
        assertTrue(err500.message.contains("500"))
    }

    @Test
    fun descargaPdfYLimpiarAlCerrarSesion() = runTest {
        val repo = FakeAdminRepository { respuestaAdminConDatos() }
        val vm = AdminDashboardViewModel(repo)
        vm.cargar()

        vm.descargarReporte(descarga = { null }, nombreArchivo = "informe.pdf")
        val okState = vm.uiState.value as AdminDashboardUiState.Success
        assertFalse(okState.descargandoPdf)
        assertFalse(okState.feedbackIsError)
        assertTrue(okState.feedbackMessage!!.contains("informe.pdf"))

        vm.limpiarFeedback()
        assertNull((vm.uiState.value as AdminDashboardUiState.Success).feedbackMessage)

        vm.descargarReporte(descarga = { "Error descargando PDF" }, nombreArchivo = "fallo.pdf")
        val errPdf = vm.uiState.value as AdminDashboardUiState.Success
        assertTrue(errPdf.feedbackIsError)
        assertEquals("Error descargando PDF", errPdf.feedbackMessage)

        vm.limpiarAlCerrarSesion()
        assertEquals(AdminDashboardUiState.Loading, vm.uiState.value)
    }

    @Test
    fun refreshEnCursoPreservaFiltroYEstadoDescarga() = runTest {
        var llamadas = 0
        val refreshGate = CompletableDeferred<DashboardAdminResponse>()
        val descargaGate = CompletableDeferred<String?>()
        val repo = FakeAdminRepository {
            llamadas++
            if (llamadas == 1) respuestaAdminConDatos() else refreshGate.await()
        }
        val vm = AdminDashboardViewModel(repo)

        vm.cargar()
        assertEquals("Todos", (vm.uiState.value as AdminDashboardUiState.Success).filtroActividad)

        vm.cargar(forzar = true)
        assertTrue((vm.uiState.value as AdminDashboardUiState.Success).isRefreshing)

        vm.seleccionarFiltroActividad("PQRS")
        vm.descargarReporte(descarga = { descargaGate.await() }, nombreArchivo = "informe_pqrs.pdf")
        val duranteRefresh = vm.uiState.value as AdminDashboardUiState.Success
        assertEquals("PQRS", duranteRefresh.filtroActividad)
        assertTrue(duranteRefresh.descargandoPdf)

        val respuestaActualizada = respuestaAdminConDatos().copy(
            metricas = DashboardMetricasAdminDto(
                pqrsPendientes = 9,
                multasPendientes = 1,
                alquileresActivos = 2,
                totalPropietarios = 50
            )
        )
        refreshGate.complete(respuestaActualizada)

        val trasRefresh = vm.uiState.value as AdminDashboardUiState.Success
        assertFalse(trasRefresh.isRefreshing)
        assertEquals(50, trasRefresh.model.totalPropietarios)
        assertEquals("PQRS", trasRefresh.filtroActividad)
        assertTrue(trasRefresh.descargandoPdf)
        assertEquals(1, trasRefresh.actividadFiltrada.size)

        descargaGate.complete(null)
        val trasDescarga = vm.uiState.value as AdminDashboardUiState.Success
        assertFalse(trasDescarga.descargandoPdf)
        assertFalse(trasDescarga.feedbackIsError)
        assertEquals("PQRS", trasDescarga.filtroActividad)
    }

    @Test
    fun cargarSinForzarNoInterrumpeCargaActivaNiReintentaTras401() = runTest {
        var llamadas = 0
        val cargaInicialGate = CompletableDeferred<DashboardAdminResponse>()
        val repo = FakeAdminRepository {
            llamadas++
            if (llamadas == 1) cargaInicialGate.await() else respuestaAdminConDatos()
        }
        val vm = AdminDashboardViewModel(repo)

        vm.cargar(forzar = false)
        vm.cargar(forzar = false)
        assertEquals(1, llamadas)
        assertEquals(AdminDashboardUiState.Loading, vm.uiState.value)

        cargaInicialGate.complete(respuestaAdminConDatos())
        assertTrue(vm.uiState.value is AdminDashboardUiState.Success)

        var llamadas401 = 0
        var avisos401 = 0
        val repo401 = FakeAdminRepository {
            llamadas401++
            throw HttpException(
                Response.error<Any>(
                    401,
                    """{"error":"Sesión expirada"}""".toResponseBody("application/json".toMediaType())
                )
            )
        }
        val vm401 = AdminDashboardViewModel(repo401, onUnauthorized = { avisos401++ })

        vm401.cargar(forzar = false)
        val err401 = vm401.uiState.value as AdminDashboardUiState.Error
        assertTrue(err401.isUnauthorized)
        assertEquals(1, llamadas401)
        assertEquals(1, avisos401)

        vm401.cargar(forzar = false)
        assertEquals(1, llamadas401)
        assertEquals(1, avisos401)
        assertTrue((vm401.uiState.value as AdminDashboardUiState.Error).isUnauthorized)
    }

    @Test
    fun descargaPdfAnte401LimpiaEstadoSinDatosResidualesYNotificaSesionExpirada() = runTest {
        var unauthorizedMsg: String? = null
        val eventos = mutableListOf<SessionEvent>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { eventos.add(it) }
        }
        val refreshGate = CompletableDeferred<DashboardAdminResponse>()
        var llamadas = 0
        val repo = FakeAdminRepository {
            llamadas++
            if (llamadas == 1) respuestaAdminConDatos() else refreshGate.await()
        }
        val vm = AdminDashboardViewModel(repo, onUnauthorized = { unauthorizedMsg = it })
        vm.cargar()

        vm.cargar(forzar = true)
        vm.descargarReporte(
            descarga = {
                throw HttpException(
                    Response.error<Any>(
                        401,
                        """{"error":"Token expirado en PDF"}""".toResponseBody("application/json".toMediaType())
                    )
                )
            },
            nombreArchivo = "informe.pdf"
        )

        val estado = vm.uiState.value as AdminDashboardUiState.Error
        assertTrue(estado.isUnauthorized)
        assertEquals("Token expirado en PDF", estado.message)
        assertEquals("Token expirado en PDF", unauthorizedMsg)
        assertTrue(eventos.any { it is SessionEvent.Expired && it.message == "Token expirado en PDF" })

        refreshGate.complete(respuestaAdminConDatos())
        assertTrue(vm.uiState.value is AdminDashboardUiState.Error)
        collector.cancel()
    }

    @Test
    fun error401EnCargaCancelaDescargaPdfActivaYLimpiaEstado() = runTest {
        var llamadas = 0
        var descargaCancelada = false
        var unauthorizedMsg: String? = null
        val descargaGate = CompletableDeferred<String?>()
        val repo = FakeAdminRepository {
            llamadas++
            if (llamadas == 1) {
                respuestaAdminConDatos()
            } else {
                throw HttpException(
                    Response.error<Any>(
                        401,
                        """{"error":"Sesión revocada"}""".toResponseBody("application/json".toMediaType())
                    )
                )
            }
        }
        val vm = AdminDashboardViewModel(repo, onUnauthorized = { unauthorizedMsg = it })
        vm.cargar()

        vm.descargarReporte(
            descarga = {
                try {
                    descargaGate.await()
                } catch (e: CancellationException) {
                    descargaCancelada = true
                    throw e
                }
            },
            nombreArchivo = "informe.pdf"
        )

        vm.cargar(forzar = true)

        assertTrue(descargaCancelada)
        val estado = vm.uiState.value as AdminDashboardUiState.Error
        assertTrue(estado.isUnauthorized)
        assertEquals("Sesión revocada", estado.message)
        assertEquals("Sesión revocada", unauthorizedMsg)
    }
}
