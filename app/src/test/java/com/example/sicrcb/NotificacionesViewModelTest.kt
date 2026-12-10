package com.example.sicrcb

import com.example.sicrcb.data.remote.models.NotificacionItemDto
import com.example.sicrcb.data.remote.models.NotificacionesCentroResponse
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.repository.NotificacionesRepository
import com.example.sicrcb.data.session.SessionEvent
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.viewmodel.NotificacionesUiState
import com.example.sicrcb.viewmodel.NotificacionesViewModel
import com.example.sicrcb.viewmodel.resolverRutaModuloNotificacion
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
class NotificacionesViewModelTest {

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

    private class FakeNotificacionesRepository : NotificacionesRepository {
        var listarHandler: suspend () -> NotificacionesCentroResponse = {
            NotificacionesCentroResponse(notificaciones = emptyList(), noLeidas = 0)
        }
        var marcarLeidaHandler: suspend (Int) -> OperacionResponse = {
            OperacionResponse(message = "Notificación marcada como leída")
        }
        var marcarTodasHandler: suspend () -> OperacionResponse = {
            OperacionResponse(message = "Todas las notificaciones fueron marcadas como leídas.")
        }

        var listarCalls = 0
        val marcadasIds = mutableListOf<Int>()
        var marcarTodasCalls = 0

        override suspend fun listarNotificaciones(): NotificacionesCentroResponse {
            listarCalls++
            return listarHandler()
        }

        override suspend fun marcarLeida(id: Int): OperacionResponse {
            marcadasIds.add(id)
            return marcarLeidaHandler(id)
        }

        override suspend fun marcarTodasLeidas(): OperacionResponse {
            marcarTodasCalls++
            return marcarTodasHandler()
        }
    }

    private fun notificacionMuestra(
        id: Int,
        modulo: String = "pqrs",
        leida: Boolean = false,
        titulo: String = "Actualización #$id",
        mensaje: String = "Detalle de notificación $id"
    ) = NotificacionItemDto(
        id = id,
        tipo = "actualizacion",
        modulo = modulo,
        referenciaId = id * 10,
        titulo = titulo,
        mensaje = mensaje,
        leida = leida,
        fechaCreacion = "2026-12-09T10:00:00"
    )

    @Test
    fun cargaExitosaActualizaNoLeidasCountYEstadoEmpty() = runTest {
        val repo = FakeNotificacionesRepository().apply {
            listarHandler = {
                NotificacionesCentroResponse(
                    notificaciones = listOf(
                        notificacionMuestra(id = 1, modulo = "pqrs", leida = false),
                        notificacionMuestra(id = 2, modulo = "multas", leida = false),
                        notificacionMuestra(id = 3, modulo = "reservas", leida = true)
                    ),
                    noLeidas = 2
                )
            }
        }

        val vm = NotificacionesViewModel(repo)
        assertEquals(NotificacionesUiState.Loading, vm.uiState.value)
        assertEquals(0, vm.noLeidasCount.value)

        vm.cargar()
        val ok = vm.uiState.value as NotificacionesUiState.Success
        assertEquals(3, ok.notificaciones.size)
        assertEquals(2, ok.noLeidas)
        assertEquals(2, vm.noLeidasCount.value)

        // Sin forzar, no recarga cuando ya está en Success
        vm.cargar(forzar = false)
        assertEquals(1, repo.listarCalls)

        // Estado Empty mantiene noLeidasCount en 0 incluso si backend enviara un conteo distinto
        repo.listarHandler = {
            NotificacionesCentroResponse(notificaciones = emptyList(), noLeidas = 4)
        }
        vm.cargar(forzar = true)
        assertTrue(vm.uiState.value is NotificacionesUiState.Empty)
        assertEquals(0, vm.noLeidasCount.value)
    }

    @Test
    fun errorDeRedYReintentarExitoso() = runTest {
        var modo = "error"
        val repo = FakeNotificacionesRepository().apply {
            listarHandler = {
                if (modo == "error") {
                    throw IOException("Sin conexión")
                } else {
                    NotificacionesCentroResponse(
                        notificaciones = listOf(notificacionMuestra(id = 10, leida = false)),
                        noLeidas = 1
                    )
                }
            }
        }

        val vm = NotificacionesViewModel(repo)
        vm.cargar()

        val err = vm.uiState.value as NotificacionesUiState.Error
        assertFalse(err.isUnauthorized)
        assertTrue(err.message.contains("conexión", ignoreCase = true))
        assertEquals(0, vm.noLeidasCount.value)

        modo = "datos"
        vm.reintentar()

        val ok = vm.uiState.value as NotificacionesUiState.Success
        assertEquals(1, ok.notificaciones.size)
        assertEquals(1, vm.noLeidasCount.value)
    }

    @Test
    fun filtroSoloNoLeidasMarcarLeidaYMarcarTodasLeidas() = runTest {
        val repo = FakeNotificacionesRepository().apply {
            listarHandler = {
                NotificacionesCentroResponse(
                    notificaciones = listOf(
                        notificacionMuestra(id = 10, modulo = "reservas", leida = false),
                        notificacionMuestra(id = 11, modulo = "multas", leida = false),
                        notificacionMuestra(id = 12, modulo = "pqrs", leida = true)
                    ),
                    noLeidas = 2
                )
            }
            marcarLeidaHandler = {
                OperacionResponse(message = "Marcada", noLeidas = 1)
            }
        }

        val vm = NotificacionesViewModel(repo)
        vm.cargar()

        // Filtro alternarSoloNoLeidas(true / false)
        vm.alternarSoloNoLeidas(true)
        val soloNoLeidas = vm.uiState.value as NotificacionesUiState.Success
        assertTrue(soloNoLeidas.filtroSoloNoLeidas)
        assertEquals(listOf(10, 11), soloNoLeidas.notificacionesFiltradas.map { it.idSeguro })

        vm.alternarSoloNoLeidas(false)
        val todas = vm.uiState.value as NotificacionesUiState.Success
        assertFalse(todas.filtroSoloNoLeidas)
        assertEquals(listOf(10, 11, 12), todas.notificacionesFiltradas.map { it.idSeguro })

        // marcarLeida(10) actualiza el ítem y decrementa noLeidasCount
        vm.marcarLeida(10)
        assertEquals(listOf(10), repo.marcadasIds)
        val trasUna = vm.uiState.value as NotificacionesUiState.Success
        assertTrue(trasUna.notificaciones.first { it.idSeguro == 10 }.leidaSegura)
        assertFalse(trasUna.notificaciones.first { it.idSeguro == 11 }.leidaSegura)
        assertEquals(1, trasUna.noLeidas)
        assertEquals(1, vm.noLeidasCount.value)
        assertNull(trasUna.procesandoId)

        // Reintentar marcarLeida sobre un ítem ya leído no llama al repositorio
        vm.marcarLeida(10)
        assertEquals(listOf(10), repo.marcadasIds)

        // marcarTodasLeidas() deja todas leídas y noLeidasCount == 0
        vm.marcarTodasLeidas()
        assertEquals(1, repo.marcarTodasCalls)
        val trasTodas = vm.uiState.value as NotificacionesUiState.Success
        assertTrue(trasTodas.notificaciones.all { it.leidaSegura })
        assertEquals(0, trasTodas.noLeidas)
        assertEquals(0, vm.noLeidasCount.value)
        assertFalse(trasTodas.procesandoTodas)
        assertFalse(trasTodas.feedbackIsError)
        assertEquals("Todas las notificaciones fueron marcadas como leídas.", trasTodas.feedbackMessage)

        vm.limpiarFeedback()
        assertNull((vm.uiState.value as NotificacionesUiState.Success).feedbackMessage)
    }

    @Test
    fun resolverRutaModuloNotificacionMapeaModulosYDesconocido() {
        assertEquals("reservas", resolverRutaModuloNotificacion("reservas"))
        assertEquals("reservas", resolverRutaModuloNotificacion("  ALQUILERES "))
        assertEquals("reservas", resolverRutaModuloNotificacion("alquiler"))
        assertEquals("pqrs", resolverRutaModuloNotificacion("pqrs"))
        assertEquals("pqrs", resolverRutaModuloNotificacion("PQR"))
        assertEquals("multas", resolverRutaModuloNotificacion("multas"))
        assertEquals("multas", resolverRutaModuloNotificacion("Multa"))
        assertNull(resolverRutaModuloNotificacion("noticias"))
        assertNull(resolverRutaModuloNotificacion(""))
        assertNull(resolverRutaModuloNotificacion(null))
    }

    @Test
    fun errorHttp401NotificaSessionEventBusYLimpiarAlCerrarSesionReseteaEstado() = runTest {
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        var unauthorizedMsg: String? = null
        var llamadas = 0
        val repo = FakeNotificacionesRepository().apply {
            listarHandler = {
                llamadas++
                if (llamadas == 1) {
                    NotificacionesCentroResponse(
                        notificaciones = listOf(notificacionMuestra(id = 1, leida = false)),
                        noLeidas = 1
                    )
                } else {
                    throw HttpException(
                        Response.error<Any>(
                            401,
                            """{"error":"Token expirado en notificaciones"}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                    )
                }
            }
        }

        val vm = NotificacionesViewModel(
            repository = repo,
            onUnauthorized = { unauthorizedMsg = it }
        )

        vm.cargar()
        assertEquals(1, vm.noLeidasCount.value)

        // limpiarAlCerrarSesion() limpia estado y conteo
        vm.limpiarAlCerrarSesion()
        assertEquals(NotificacionesUiState.Loading, vm.uiState.value)
        assertEquals(0, vm.noLeidasCount.value)

        // Segundo intento dispara 401
        vm.cargar(forzar = true)
        val err = vm.uiState.value as NotificacionesUiState.Error
        assertTrue(err.isUnauthorized)
        assertEquals("Token expirado en notificaciones", err.message)
        assertEquals("Token expirado en notificaciones", unauthorizedMsg)
        assertEquals(0, vm.noLeidasCount.value)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Token expirado en notificaciones"
            }
        )

        // No recarga sin forzar tras 401
        val llamadasAntes = repo.listarCalls
        vm.cargar(forzar = false)
        assertEquals(llamadasAntes, repo.listarCalls)

        collectorJob.cancel()
    }
}
