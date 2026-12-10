package com.example.sicrcb

import com.example.sicrcb.data.remote.models.AlquilerDto
import com.example.sicrcb.data.remote.models.DashboardAdminResponse
import com.example.sicrcb.data.remote.models.DashboardMetricasResidenteDto
import com.example.sicrcb.data.remote.models.DashboardPropietarioDto
import com.example.sicrcb.data.remote.models.DashboardResidenteResponse
import com.example.sicrcb.data.remote.models.NoticiaDto
import com.example.sicrcb.data.remote.models.NotificacionResidenteDto
import com.example.sicrcb.data.repository.DashboardRepository
import com.example.sicrcb.viewmodel.ResidenteDashboardUiState
import com.example.sicrcb.viewmodel.ResidenteDashboardViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ResidenteDashboardViewModelTest {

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

    private class FakeResidenteRepository(
        var loader: suspend () -> DashboardResidenteResponse
    ) : DashboardRepository {
        override suspend fun obtenerDashboardAdmin(): DashboardAdminResponse = DashboardAdminResponse()
        override suspend fun obtenerDashboardResidente(): DashboardResidenteResponse = loader()
        override suspend fun cerrarSesionRemota() = Unit
    }

    private fun respuestaResidenteConDatos() = DashboardResidenteResponse(
        propietario = DashboardPropietarioDto(
            nombre = "Ana Torres",
            apartamento = "Bloque 2 · Apto 304",
            alDia = true
        ),
        metricas = DashboardMetricasResidenteDto(
            multasPendientes = 1,
            multasResueltas = 2,
            reservasActivas = 1,
            noticiasActivas = 2,
            pqrsActivas = 1
        ),
        notificaciones = listOf(
            NotificacionResidenteDto(id = "n1", urgencia = "urgente", titulo = "Corte de agua", fecha = "2026-12-08"),
            NotificacionResidenteDto(id = "n2", urgencia = "info", titulo = "Asamblea general", fecha = "2026-12-07")
        ),
        proximasReservas = listOf(
            AlquilerDto(id = 12, descripcion = "Salón comunal", tipoAlquiler = "salon", estado = "Confirmado")
        ),
        ultimasNoticias = listOf(
            NoticiaDto(id = 20, titulo = "Jornada de reciclaje", fechaPublicacion = "2026-12-06")
        )
    )

    @Test
    fun cargaExitosaYFiltroUrgentesFuncionan() = runTest {
        val repo = FakeResidenteRepository { respuestaResidenteConDatos() }
        val vm = ResidenteDashboardViewModel(repo)

        assertEquals(ResidenteDashboardUiState.Loading, vm.uiState.value)

        vm.cargar()
        val state = vm.uiState.value as ResidenteDashboardUiState.Success
        assertEquals("Ana Torres", state.model.nombrePropietario)
        assertEquals(2, state.notificacionesFiltradas.size)

        vm.alternarSoloUrgentes(true)
        val filtradas = vm.uiState.value as ResidenteDashboardUiState.Success
        assertTrue(filtradas.soloUrgentes)
        assertEquals(1, filtradas.notificacionesFiltradas.size)
        assertEquals("Corte de agua", filtradas.notificacionesFiltradas.first().tituloSegura)
    }

    @Test
    fun respuestaVaciaEmiteEstadoEmpty() = runTest {
        val repo = FakeResidenteRepository {
            DashboardResidenteResponse(
                propietario = DashboardPropietarioDto("Carlos Gómez", "Apto 101", true),
                metricas = DashboardMetricasResidenteDto(0, 0, 0, 0, 0),
                notificaciones = emptyList(),
                proximasReservas = emptyList(),
                ultimasNoticias = emptyList()
            )
        }
        val vm = ResidenteDashboardViewModel(repo)

        vm.cargar()
        val state = vm.uiState.value as ResidenteDashboardUiState.Empty
        assertEquals("Carlos Gómez", state.nombrePropietario)
        assertEquals("Apto 101", state.apartamento)
        assertTrue(state.alDia)
    }

    @Test
    fun errorDeRedYReintentoExitoso() = runTest {
        var intentos = 0
        val repo = FakeResidenteRepository {
            intentos++
            if (intentos == 1) throw IOException("Timeout")
            respuestaResidenteConDatos()
        }
        val vm = ResidenteDashboardViewModel(repo)

        vm.cargar()
        val err = vm.uiState.value as ResidenteDashboardUiState.Error
        assertFalse(err.isUnauthorized)
        assertTrue(err.message.contains("conexión", ignoreCase = true))

        vm.reintentar()
        val ok = vm.uiState.value as ResidenteDashboardUiState.Success
        assertEquals("Ana Torres", ok.model.nombrePropietario)
    }

    @Test
    fun errorHttp401DisparaOnUnauthorizedYError500() = runTest {
        var unauthorizedMsg: String? = null
        val repo401 = FakeResidenteRepository {
            throw HttpException(
                Response.error<Any>(
                    401,
                    """{"error":"Sesión inválida"}""".toResponseBody("application/json".toMediaType())
                )
            )
        }
        val vm401 = ResidenteDashboardViewModel(repo401, onUnauthorized = { unauthorizedMsg = it })
        vm401.cargar()

        val err401 = vm401.uiState.value as ResidenteDashboardUiState.Error
        assertTrue(err401.isUnauthorized)
        assertEquals("Sesión inválida", unauthorizedMsg)

        val repo500 = FakeResidenteRepository {
            throw HttpException(
                Response.error<Any>(503, "".toResponseBody("application/json".toMediaType()))
            )
        }
        val vm500 = ResidenteDashboardViewModel(repo500)
        vm500.cargar()
        val err500 = vm500.uiState.value as ResidenteDashboardUiState.Error
        assertFalse(err500.isUnauthorized)
        assertTrue(err500.message.contains("503"))
    }

    @Test
    fun descargaPazYSalvoYLimpiarAlCerrarSesion() = runTest {
        val repo = FakeResidenteRepository { respuestaResidenteConDatos() }
        val vm = ResidenteDashboardViewModel(repo)
        vm.cargar()

        vm.descargarReporte(descarga = { null }, nombreArchivo = "paz_y_salvo.pdf")
        val ok = vm.uiState.value as ResidenteDashboardUiState.Success
        assertFalse(ok.feedbackIsError)
        assertTrue(ok.feedbackMessage!!.contains("paz_y_salvo.pdf"))

        vm.limpiarFeedback()
        assertNull((vm.uiState.value as ResidenteDashboardUiState.Success).feedbackMessage)

        vm.limpiarAlCerrarSesion()
        assertEquals(ResidenteDashboardUiState.Loading, vm.uiState.value)
    }

    @Test
    fun refreshEnCursoPreservaFiltroUrgentesYEstadoDescarga() = runTest {
        var llamadas = 0
        val refreshGate = CompletableDeferred<DashboardResidenteResponse>()
        val descargaGate = CompletableDeferred<String?>()
        val repo = FakeResidenteRepository {
            llamadas++
            if (llamadas == 1) respuestaResidenteConDatos() else refreshGate.await()
        }
        val vm = ResidenteDashboardViewModel(repo)

        vm.cargar()
        assertFalse((vm.uiState.value as ResidenteDashboardUiState.Success).soloUrgentes)

        vm.cargar(forzar = true)
        assertTrue((vm.uiState.value as ResidenteDashboardUiState.Success).isRefreshing)

        vm.alternarSoloUrgentes(true)
        vm.descargarReporte(descarga = { descargaGate.await() }, nombreArchivo = "paz_y_salvo.pdf")
        val enProgreso = vm.uiState.value as ResidenteDashboardUiState.Success
        assertTrue(enProgreso.soloUrgentes)
        assertTrue(enProgreso.descargandoPdf)

        val respuestaActualizada = respuestaResidenteConDatos().copy(
            metricas = DashboardMetricasResidenteDto(
                multasPendientes = 0,
                multasResueltas = 3,
                reservasActivas = 2,
                noticiasActivas = 1,
                pqrsActivas = 0
            )
        )
        refreshGate.complete(respuestaActualizada)

        val trasRefresh = vm.uiState.value as ResidenteDashboardUiState.Success
        assertFalse(trasRefresh.isRefreshing)
        assertEquals(2, trasRefresh.model.reservasActivas)
        assertTrue(trasRefresh.soloUrgentes)
        assertTrue(trasRefresh.descargandoPdf)
        assertEquals(1, trasRefresh.notificacionesFiltradas.size)

        descargaGate.complete(null)
        val trasDescarga = vm.uiState.value as ResidenteDashboardUiState.Success
        assertFalse(trasDescarga.descargandoPdf)
        assertFalse(trasDescarga.feedbackIsError)
        assertTrue(trasDescarga.soloUrgentes)
    }

    @Test
    fun cargarSinForzarNoInterrumpeCargaActivaNiReintentaTras401() = runTest {
        var llamadas = 0
        val cargaInicialGate = CompletableDeferred<DashboardResidenteResponse>()
        val repo = FakeResidenteRepository {
            llamadas++
            if (llamadas == 1) cargaInicialGate.await() else respuestaResidenteConDatos()
        }
        val vm = ResidenteDashboardViewModel(repo)

        vm.cargar(forzar = false)
        vm.cargar(forzar = false)
        assertEquals(1, llamadas)
        assertEquals(ResidenteDashboardUiState.Loading, vm.uiState.value)

        cargaInicialGate.complete(respuestaResidenteConDatos())
        assertTrue(vm.uiState.value is ResidenteDashboardUiState.Success)

        var llamadas401 = 0
        var avisos401 = 0
        val repo401 = FakeResidenteRepository {
            llamadas401++
            throw HttpException(
                Response.error<Any>(
                    401,
                    """{"error":"Sesión expirada"}""".toResponseBody("application/json".toMediaType())
                )
            )
        }
        val vm401 = ResidenteDashboardViewModel(repo401, onUnauthorized = { avisos401++ })

        vm401.cargar(forzar = false)
        val err401 = vm401.uiState.value as ResidenteDashboardUiState.Error
        assertTrue(err401.isUnauthorized)
        assertEquals(1, llamadas401)
        assertEquals(1, avisos401)

        vm401.cargar(forzar = false)
        assertEquals(1, llamadas401)
        assertEquals(1, avisos401)
        assertTrue((vm401.uiState.value as ResidenteDashboardUiState.Error).isUnauthorized)
    }

    @Test
    fun descargaPdfAnte401LimpiaEstadoSinDatosResidualesYNotifica() = runTest {
        var unauthorizedMsg: String? = null
        val refreshGate = CompletableDeferred<DashboardResidenteResponse>()
        var llamadas = 0
        val repo = FakeResidenteRepository {
            llamadas++
            if (llamadas == 1) respuestaResidenteConDatos() else refreshGate.await()
        }
        val vm = ResidenteDashboardViewModel(repo, onUnauthorized = { unauthorizedMsg = it })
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
            nombreArchivo = "paz_y_salvo.pdf"
        )

        val estado = vm.uiState.value as ResidenteDashboardUiState.Error
        assertTrue(estado.isUnauthorized)
        assertEquals("Token expirado en PDF", estado.message)
        assertEquals("Token expirado en PDF", unauthorizedMsg)

        // Si el refresh previo completara después, no debe sobrescribir el Error 401
        refreshGate.complete(respuestaResidenteConDatos())
        assertTrue(vm.uiState.value is ResidenteDashboardUiState.Error)
    }

    @Test
    fun error401EnCargaCancelaDescargaPdfActivaYLimpiaEstado() = runTest {
        var llamadas = 0
        var descargaCancelada = false
        var unauthorizedMsg: String? = null
        val descargaGate = CompletableDeferred<String?>()
        val repo = FakeResidenteRepository {
            llamadas++
            if (llamadas == 1) {
                respuestaResidenteConDatos()
            } else {
                throw HttpException(
                    Response.error<Any>(
                        401,
                        """{"error":"Sesión revocada"}""".toResponseBody("application/json".toMediaType())
                    )
                )
            }
        }
        val vm = ResidenteDashboardViewModel(repo, onUnauthorized = { unauthorizedMsg = it })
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
            nombreArchivo = "paz_y_salvo.pdf"
        )

        vm.cargar(forzar = true)

        assertTrue(descargaCancelada)
        val estado = vm.uiState.value as ResidenteDashboardUiState.Error
        assertTrue(estado.isUnauthorized)
        assertEquals("Sesión revocada", estado.message)
        assertEquals("Sesión revocada", unauthorizedMsg)
    }
}
