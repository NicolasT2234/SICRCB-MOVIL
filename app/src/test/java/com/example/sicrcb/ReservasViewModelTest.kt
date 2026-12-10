package com.example.sicrcb

import com.example.sicrcb.data.remote.models.ActualizarAlquilerRequest
import com.example.sicrcb.data.remote.models.ActualizarConfiguracionAlquilerRequest
import com.example.sicrcb.data.remote.models.AlquilerDto
import com.example.sicrcb.data.remote.models.ConfiguracionAlquilerDto
import com.example.sicrcb.data.remote.models.CrearAlquilerRequest
import com.example.sicrcb.data.remote.models.FranjaOcupacionDto
import com.example.sicrcb.data.remote.models.OcupacionAlquilerDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.remote.models.ReservaOcupacionDiaDto
import com.example.sicrcb.data.repository.ArchivoAdjunto
import com.example.sicrcb.data.repository.MAX_BYTES_ADJUNTO
import com.example.sicrcb.data.repository.ReservasRepository
import com.example.sicrcb.data.session.SessionEvent
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.viewmodel.ReservasUiState
import com.example.sicrcb.viewmodel.ReservasViewModel
import com.example.sicrcb.viewmodel.calcularCostoEstimadoReserva
import com.example.sicrcb.viewmodel.calcularDisponibilidadFranjas
import com.example.sicrcb.viewmodel.filtrarReservas
import com.example.sicrcb.viewmodel.puedeCancelarReserva
import com.example.sicrcb.viewmodel.puedeReprogramarReserva
import com.example.sicrcb.viewmodel.validarFormularioReserva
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
class ReservasViewModelTest {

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

    private class FakeReservasRepository : ReservasRepository {
        var configLoader: suspend () -> ConfiguracionAlquilerDto = {
            ConfiguracionAlquilerDto(valorHoraSalon = 50000.0, valorHoraSillas = 20000.0, totalSillas = 120)
        }
        var reservasLoader: suspend (Boolean) -> List<AlquilerDto> = { emptyList() }
        var ocupacionLoader: suspend (String, Int?) -> OcupacionAlquilerDto = { fecha, _ ->
            OcupacionAlquilerDto(
                fecha = fecha,
                totalSillas = 120,
                reservasDelDia = emptyList(),
                franjas = (10 until 19).map { h ->
                    FranjaOcupacionDto(
                        hora = h,
                        inicio = "%02d:00".format(h),
                        fin = "%02d:00".format(h + 1),
                        ocupado = false,
                        salonOcupado = false,
                        sillasOcupadas = 0,
                        sillasDisponibles = 120
                    )
                }
            )
        }
        var crearHandler: suspend (CrearAlquilerRequest) -> OperacionResponse = {
            OperacionResponse(message = "Alquiler creado exitosamente", id = 100)
        }
        var reprogramarHandler: suspend (Int, ActualizarAlquilerRequest) -> OperacionResponse = { id, _ ->
            OperacionResponse(message = "Reserva reprogramada exitosamente", id = id)
        }
        var estadoHandler: suspend (Int, String) -> OperacionResponse = { id, _ ->
            OperacionResponse(message = "Estado actualizado exitosamente", id = id)
        }
        var cancelarHandler: suspend (Int) -> OperacionResponse = { id ->
            OperacionResponse(message = "Reserva cancelada exitosamente", id = id)
        }
        var configUpdater: suspend (ActualizarConfiguracionAlquilerRequest) -> OperacionResponse = {
            OperacionResponse(message = "Tarifas e inventario actualizados con éxito")
        }
        var subirComprobanteHandler: suspend (Int, ArchivoAdjunto) -> OperacionResponse = { id, adjunto ->
            OperacionResponse(
                message = "Comprobante de reserva cargado",
                id = id,
                comprobanteUrl = "https://cdn.sicrcb.local/alquileres/$id/${adjunto.nombre}"
            )
        }

        val ocupacionCalls = mutableListOf<Pair<String, Int?>>()
        val createdRequests = mutableListOf<CrearAlquilerRequest>()
        val updatedRequests = mutableListOf<Pair<Int, ActualizarAlquilerRequest>>()
        val cancelledIds = mutableListOf<Int>()
        val subirComprobanteCalls = mutableListOf<Pair<Int, ArchivoAdjunto>>()
        var listarCalls = 0

        override suspend fun obtenerConfiguracion(): ConfiguracionAlquilerDto = configLoader()

        override suspend fun consultarOcupacion(fecha: String, excludeId: Int?): OcupacionAlquilerDto {
            ocupacionCalls.add(fecha to excludeId)
            return ocupacionLoader(fecha, excludeId)
        }

        override suspend fun listarReservas(esAdmin: Boolean): List<AlquilerDto> {
            listarCalls++
            return reservasLoader(esAdmin)
        }

        override suspend fun crearReserva(request: CrearAlquilerRequest): OperacionResponse {
            createdRequests.add(request)
            return crearHandler(request)
        }

        override suspend fun reprogramarReserva(id: Int, request: ActualizarAlquilerRequest): OperacionResponse {
            updatedRequests.add(id to request)
            return reprogramarHandler(id, request)
        }

        override suspend fun cambiarEstadoReserva(id: Int, estado: String): OperacionResponse =
            estadoHandler(id, estado)

        override suspend fun cancelarReserva(id: Int): OperacionResponse {
            cancelledIds.add(id)
            return cancelarHandler(id)
        }

        override suspend fun actualizarConfiguracion(request: ActualizarConfiguracionAlquilerRequest): OperacionResponse =
            configUpdater(request)

        override suspend fun subirComprobanteReserva(id: Int, comprobante: ArchivoAdjunto): OperacionResponse {
            subirComprobanteCalls.add(id to comprobante)
            return subirComprobanteHandler(id, comprobante)
        }
    }

    private fun reservaMuestra(
        id: Int = 1,
        descripcion: String = "Asamblea bloque A",
        horaInicio: String = "2026-12-25 11:00:00",
        horaFin: String = "2026-12-25 13:00:00",
        tipo: String = "salon",
        sillas: Int = 0,
        estado: String = "Reservado"
    ) = AlquilerDto(
        id = id,
        descripcion = descripcion,
        horaInicio = horaInicio,
        horaFin = horaFin,
        valorHora = 50000.0,
        estado = estado,
        idSalonComunal = if (tipo == "sillas") null else 1,
        cantidadSillasAlquiladas = sillas,
        tipoAlquiler = tipo
    )

    private fun ocupacionConSalonYSillas(fecha: String = "2026-12-25"): OcupacionAlquilerDto {
        val reservaSalon = ReservaOcupacionDiaDto(
            id = 10,
            idSalonComunal = 1,
            horaInicio = "11:00",
            horaFin = "13:00",
            descripcion = "Grado",
            estado = "Confirmado",
            cantidadSillas = 0,
            tipoAlquiler = "salon"
        )
        val reservaSillas = ReservaOcupacionDiaDto(
            id = 11,
            idSalonComunal = null,
            horaInicio = "14:00",
            horaFin = "16:00",
            descripcion = "Sillas reunión",
            estado = "Reservado",
            cantidadSillas = 80,
            tipoAlquiler = "sillas"
        )
        val franjas = (10 until 19).map { h ->
            val salonBusy = h in 11..12
            val sillasBusy = if (h in 14..15) 80 else 0
            FranjaOcupacionDto(
                hora = h,
                inicio = "%02d:00".format(h),
                fin = "%02d:00".format(h + 1),
                ocupado = salonBusy,
                salonOcupado = salonBusy,
                sillasOcupadas = sillasBusy,
                sillasDisponibles = 120 - sillasBusy
            )
        }
        return OcupacionAlquilerDto(
            fecha = fecha,
            reservasDelDia = listOf(reservaSalon, reservaSillas),
            franjas = franjas,
            totalSillas = 120
        )
    }

    @Test
    fun cargaExitosaVaciaYErrorConReintento() = runTest {
        var modo = "error"
        val repo = FakeReservasRepository().apply {
            reservasLoader = {
                when (modo) {
                    "error" -> throw IOException("Sin red")
                    "vacio" -> emptyList()
                    else -> listOf(
                        reservaMuestra(id = 1, estado = "Reservado"),
                        reservaMuestra(id = 2, descripcion = "Boda", estado = "Confirmado")
                    )
                }
            }
        }
        val vm = ReservasViewModel(repo, esAdmin = false, fechaHoyProvider = { "2026-12-20" })
        assertEquals(ReservasUiState.Loading, vm.uiState.value)

        vm.cargar()
        val err = vm.uiState.value as ReservasUiState.Error
        assertFalse(err.isUnauthorized)
        assertTrue(err.message.contains("conexión", ignoreCase = true))

        modo = "vacio"
        vm.reintentar()
        assertTrue(vm.uiState.value is ReservasUiState.Empty)

        modo = "datos"
        vm.cargar(forzar = true)
        val ok = vm.uiState.value as ReservasUiState.Success
        assertEquals(2, ok.totalReservas)
        assertEquals(1, ok.reservasConfirmadas)
        assertEquals(1, ok.reservasPendientes)

        vm.seleccionarFiltro("Confirmado")
        vm.cambiarBusqueda("Boda")
        val filtrado = vm.uiState.value as ReservasUiState.Success
        assertEquals(1, filtrado.reservasFiltradas.size)
        assertEquals("Boda", filtrado.reservasFiltradas.first().descripcionSegura)
    }

    @Test
    fun calcularDisponibilidadFranjasDiferenciaSalonSillasAmbosYReprogramacion() {
        val ocupacion = ocupacionConSalonYSillas("2026-12-25")
        val config = ConfiguracionAlquilerDto(totalSillas = 120)

        // 1. Tipo salon: bloqueado en 11-12 y 12-13; 14-15 (solo sillas) NO bloquea salon
        val franjasSalon = calcularDisponibilidadFranjas(
            fecha = "2026-12-25",
            ocupacionDia = ocupacion,
            reservasLocales = emptyList(),
            config = config,
            tipoAlquiler = "salon",
            cantidadSillasSolicitadas = 0
        ).associateBy { it.hora }
        assertTrue(franjasSalon[11]!!.bloqueadaParaTipo)
        assertTrue(franjasSalon[12]!!.bloqueadaParaTipo)
        assertFalse(franjasSalon[13]!!.bloqueadaParaTipo) // Contigua 13:00-14:00 libre
        assertFalse(franjasSalon[14]!!.bloqueadaParaTipo) // Solo sillas no bloquea salón

        // 2. Tipo sillas: 40 sillas caben en 14-16 (80+40=120), 41 sillas bloquea en 14-16
        val franjas40 = calcularDisponibilidadFranjas(
            fecha = "2026-12-25",
            ocupacionDia = ocupacion,
            reservasLocales = emptyList(),
            config = config,
            tipoAlquiler = "sillas",
            cantidadSillasSolicitadas = 40
        ).associateBy { it.hora }
        assertFalse(franjas40[14]!!.bloqueadaParaTipo)
        assertFalse(franjas40[11]!!.bloqueadaParaTipo) // Salón ocupado no bloquea sillas si hay stock

        val franjas41 = calcularDisponibilidadFranjas(
            fecha = "2026-12-25",
            ocupacionDia = ocupacion,
            reservasLocales = emptyList(),
            config = config,
            tipoAlquiler = "sillas",
            cantidadSillasSolicitadas = 41
        ).associateBy { it.hora }
        assertTrue(franjas41[14]!!.bloqueadaParaTipo)
        assertTrue(franjas41[14]!!.motivoBloqueo!!.contains("40 sillas"))

        // 3. Tipo ambos: bloquea tanto si salón ocupado (11-12) como si faltan sillas (14-15 con 41)
        val franjasAmbos = calcularDisponibilidadFranjas(
            fecha = "2026-12-25",
            ocupacionDia = ocupacion,
            reservasLocales = emptyList(),
            config = config,
            tipoAlquiler = "ambos",
            cantidadSillasSolicitadas = 41
        ).associateBy { it.hora }
        assertTrue(franjasAmbos[11]!!.bloqueadaParaTipo)
        assertTrue(franjasAmbos[14]!!.bloqueadaParaTipo)
        assertFalse(franjasAmbos[16]!!.bloqueadaParaTipo)

        // 4. Reprogramación excluye la propia reserva (id = 10 en 11-13)
        val franjasEditando10 = calcularDisponibilidadFranjas(
            fecha = "2026-12-25",
            ocupacionDia = ocupacion,
            reservasLocales = emptyList(),
            config = config,
            tipoAlquiler = "salon",
            cantidadSillasSolicitadas = 0,
            editingReservaId = 10
        ).associateBy { it.hora }
        assertFalse(franjasEditando10[11]!!.bloqueadaParaTipo)
        assertFalse(franjasEditando10[12]!!.bloqueadaParaTipo)

        // 5. Reservas Cancelado y Rechazado en fallback local no bloquean
        val franjasInactivas = calcularDisponibilidadFranjas(
            fecha = "2026-12-26",
            ocupacionDia = null,
            reservasLocales = listOf(
                reservaMuestra(id = 30, horaInicio = "2026-12-26 11:00:00", horaFin = "2026-12-26 13:00:00", estado = "Cancelado"),
                reservaMuestra(id = 31, horaInicio = "2026-12-26 13:00:00", horaFin = "2026-12-26 15:00:00", estado = "Rechazado")
            ),
            config = config,
            tipoAlquiler = "salon",
            cantidadSillasSolicitadas = 0
        ).associateBy { it.hora }
        assertFalse(franjasInactivas[11]!!.bloqueadaParaTipo)
        assertFalse(franjasInactivas[13]!!.bloqueadaParaTipo)
    }

    @Test
    fun validarFormularioYCostoPreventivoCubrenCasosBorde() {
        val franjas = calcularDisponibilidadFranjas(
            fecha = "2026-12-25",
            ocupacionDia = ocupacionConSalonYSillas("2026-12-25"),
            reservasLocales = emptyList(),
            config = ConfiguracionAlquilerDto(totalSillas = 120),
            tipoAlquiler = "salon",
            cantidadSillasSolicitadas = 0
        )

        // Fecha pasada
        assertNotNull(
            validarFormularioReserva(
                descripcion = "Evento",
                fecha = "2026-12-19",
                horaInicio = "10:00",
                horaFin = "11:00",
                tipoAlquiler = "salon",
                cantidadSillas = 0,
                franjasDisponibilidad = franjas,
                fechaHoy = "2026-12-20"
            )
        )

        // Fuera de rango 10:00-19:00 o fin <= inicio
        assertNotNull(
            validarFormularioReserva("Evento", "2026-12-25", "09:00", "11:00", "salon", 0, franjas, 120, "2026-12-20")
        )
        assertNotNull(
            validarFormularioReserva("Evento", "2026-12-25", "13:00", "13:00", "salon", 0, franjas, 120, "2026-12-20")
        )

        // Sillas <= 0 o > inventario
        assertNotNull(
            validarFormularioReserva("Sillas", "2026-12-25", "10:00", "11:00", "sillas", 0, franjas, 120, "2026-12-20")
        )
        assertNotNull(
            validarFormularioReserva("Sillas", "2026-12-25", "10:00", "11:00", "sillas", 150, franjas, 120, "2026-12-20")
        )

        // Franja ocupada
        val errOcupado = validarFormularioReserva(
            "Evento", "2026-12-25", "11:00", "13:00", "salon", 0, franjas, 120, "2026-12-20"
        )
        assertNotNull(errOcupado)
        assertTrue(errOcupado!!.contains("11:00-12:00"))

        // Contiguo permitido (13:00-14:00)
        assertNull(
            validarFormularioReserva("Evento", "2026-12-25", "13:00", "14:00", "salon", 0, franjas, 120, "2026-12-20")
        )

        // Cálculo de costo estimado
        val cfg = ConfiguracionAlquilerDto(valorHoraSalon = 50000.0, valorHoraSillas = 1000.0, totalSillas = 120)
        assertEquals(100000.0, calcularCostoEstimadoReserva("10:00", "12:00", "salon", 0, cfg)!!, 0.01)
        assertEquals(140000.0, calcularCostoEstimadoReserva("10:00", "12:00", "ambos", 20, cfg)!!, 0.01)
    }

    @Test
    fun crearReservaConExitoYValidacionPreventivaEnViewModel() = runTest {
        val repo = FakeReservasRepository()
        val vm = ReservasViewModel(repo, esAdmin = false, fechaHoyProvider = { "2026-12-20" })
        vm.cargar()

        vm.abrirFormularioCrear()
        vm.cambiarFecha("2026-12-25")
        vm.cambiarTipoAlquiler("ambos")
        vm.cambiarCantidadSillas("30")
        vm.reiniciarSeleccionHoraria()
        vm.alternarBloqueHora(13)
        vm.alternarBloqueHora(14)

        // Intento con descripción vacía -> validación preventiva sin llamar repo
        vm.guardarReserva()
        val conError = vm.uiState.value as ReservasUiState.Empty
        assertNotNull(conError.form.formError)
        assertTrue(conError.feedbackIsError)
        assertTrue(repo.createdRequests.isEmpty())

        // Descripción válida -> POST exitoso
        vm.cambiarDescripcion("Cumpleaños familiar")
        vm.guardarReserva()

        assertEquals(1, repo.createdRequests.size)
        val req = repo.createdRequests.first()
        assertEquals("Cumpleaños familiar", req.descripcion)
        assertEquals("2026-12-25T13:00:00", req.horaInicio)
        assertEquals("2026-12-25T15:00:00", req.horaFin)
        assertEquals("ambos", req.tipoAlquiler)
        assertEquals(30, req.cantidadSillas)

        val finalState = vm.uiState.value as ReservasUiState.Empty
        assertFalse(finalState.form.visible)
        assertFalse(finalState.feedbackIsError)
        assertEquals("Alquiler creado exitosamente", finalState.feedbackMessage)
    }

    @Test
    fun conflicto409ExponeMensajeDelServidorYRefrescaOcupacionYLista() = runTest {
        val repo = FakeReservasRepository().apply {
            reservasLoader = { listOf(reservaMuestra(id = 1)) }
            crearHandler = {
                throw HttpException(
                    Response.error<Any>(
                        409,
                        """{"error":"El horario de 13:00 a 15:00 ya se encuentra reservado por otro usuario."}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                )
            }
        }
        val vm = ReservasViewModel(repo, esAdmin = false, fechaHoyProvider = { "2026-12-20" })
        vm.cargar()
        val listarAntes = repo.listarCalls

        vm.abrirFormularioCrear()
        vm.cambiarFecha("2026-12-25")
        val ocupacionAntes = repo.ocupacionCalls.size

        vm.cambiarDescripcion("Reunión urgente")
        vm.reiniciarSeleccionHoraria()
        vm.alternarBloqueHora(13)
        vm.alternarBloqueHora(14)
        vm.guardarReserva()

        val state = vm.uiState.value as ReservasUiState.Success
        assertTrue(state.feedbackIsError)
        assertEquals(
            "El horario de 13:00 a 15:00 ya se encuentra reservado por otro usuario.",
            state.feedbackMessage
        )
        assertEquals(state.feedbackMessage, state.form.formError)
        assertTrue(state.form.visible)
        assertEquals(ocupacionAntes + 1, repo.ocupacionCalls.size)
        assertEquals(listarAntes + 1, repo.listarCalls)
    }

    @Test
    fun reprogramarReservaPasaExcludeIdYEnviaPutSinAutoChoque() = runTest {
        val reserva = reservaMuestra(
            id = 10,
            descripcion = "Reunión inicial",
            horaInicio = "2026-12-25 11:00:00",
            horaFin = "2026-12-25 13:00:00",
            tipo = "salon",
            estado = "Reservado"
        )
        val repo = FakeReservasRepository().apply {
            reservasLoader = { listOf(reserva) }
            ocupacionLoader = { fecha, _ -> ocupacionConSalonYSillas(fecha) }
        }
        val vm = ReservasViewModel(repo, esAdmin = false, fechaHoyProvider = { "2026-12-20" })
        vm.cargar()

        vm.abrirFormularioReprogramar(reserva)
        assertEquals("2026-12-25" to 10, repo.ocupacionCalls.last())

        val formEdit = (vm.uiState.value as ReservasUiState.Success).form
        assertTrue(formEdit.visible)
        assertEquals(10, formEdit.editingReservaId)
        assertEquals("11:00", formEdit.horaInicio)
        assertEquals("13:00", formEdit.horaFin)

        // La propia franja 11-12 y 12-13 NO aparece bloqueada mientras edita id=10
        assertFalse(formEdit.franjasPorHora[11]!!.bloqueadaParaTipo)
        assertFalse(formEdit.franjasPorHora[12]!!.bloqueadaParaTipo)

        vm.cambiarDescripcion("Reunión movida")
        vm.reiniciarSeleccionHoraria()
        vm.alternarBloqueHora(16)
        vm.alternarBloqueHora(17)
        vm.guardarReserva()

        assertEquals(1, repo.updatedRequests.size)
        val (idPut, bodyPut) = repo.updatedRequests.first()
        assertEquals(10, idPut)
        assertEquals("Reunión movida", bodyPut.descripcion)
        assertEquals("2026-12-25T16:00:00", bodyPut.horaInicio)
        assertEquals("2026-12-25T18:00:00", bodyPut.horaFin)
        assertEquals("salon", bodyPut.tipoAlquiler)
        assertNull(bodyPut.estado)

        val trasPut = vm.uiState.value as ReservasUiState.Success
        assertFalse(trasPut.form.visible)
        assertFalse(trasPut.feedbackIsError)
        assertEquals("Reserva reprogramada exitosamente", trasPut.feedbackMessage)
    }

    @Test
    fun reglasDePermisosYCancelacionPorRolYEstado() = runTest {
        // Reglas puras de visibilidad/permiso
        assertTrue(puedeReprogramarReserva("Reservado", esAdmin = false))
        assertFalse(puedeReprogramarReserva("Confirmado", esAdmin = false))
        assertFalse(puedeReprogramarReserva("Cancelado", esAdmin = false))
        assertFalse(puedeReprogramarReserva("Rechazado", esAdmin = false))

        assertTrue(puedeReprogramarReserva("Reservado", esAdmin = true))
        assertTrue(puedeReprogramarReserva("Confirmado", esAdmin = true))
        assertFalse(puedeReprogramarReserva("Cancelado", esAdmin = true))
        assertFalse(puedeReprogramarReserva("Rechazado", esAdmin = true))

        assertTrue(puedeCancelarReserva("Reservado", esAdmin = false))
        assertFalse(puedeCancelarReserva("Confirmado", esAdmin = false))
        assertFalse(puedeCancelarReserva("Cancelado", esAdmin = false))
        assertFalse(puedeCancelarReserva("Rechazado", esAdmin = false))

        assertTrue(puedeCancelarReserva("Reservado", esAdmin = true))
        assertTrue(puedeCancelarReserva("Confirmado", esAdmin = true))
        assertFalse(puedeCancelarReserva("Cancelado", esAdmin = true))
        assertFalse(puedeCancelarReserva("Rechazado", esAdmin = true))

        val reservada = reservaMuestra(id = 7, estado = "Reservado")
        val confirmada = reservaMuestra(id = 8, estado = "Confirmado")
        val repo = FakeReservasRepository().apply {
            reservasLoader = { listOf(reservada, confirmada) }
        }
        val vmResidente = ReservasViewModel(repo, esAdmin = false, fechaHoyProvider = { "2026-12-20" })
        vmResidente.cargar()

        // Residente no puede abrir diálogo de cancelación sobre Confirmado
        vmResidente.solicitarCancelarReserva(confirmada)
        assertNull((vmResidente.uiState.value as ReservasUiState.Success).pendienteCancelar)

        // Residente sí puede solicitar y confirmar cancelación sobre Reservado
        vmResidente.solicitarCancelarReserva(reservada)
        assertEquals(7, (vmResidente.uiState.value as ReservasUiState.Success).pendienteCancelar?.idSeguro)

        vmResidente.cancelarReserva(7)
        assertEquals(listOf(7), repo.cancelledIds)
        val postCancel = vmResidente.uiState.value as ReservasUiState.Success
        assertNull(postCancel.pendienteCancelar)
        assertFalse(postCancel.feedbackIsError)
        assertEquals("Reserva cancelada exitosamente", postCancel.feedbackMessage)

        // Filtro Admin
        val filtradasAdmin = filtrarReservas(listOf(reservada, confirmada), "aprobadas", "", esAdmin = true)
        assertEquals(listOf(8), filtradasAdmin.map { it.idSeguro })
    }

    @Test
    fun errorHttp401CancelaJobsActivosLimpiaEstadoYNotificaSessionEventBus() = runTest {
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        val ocupacionGate = CompletableDeferred<OcupacionAlquilerDto>()
        var ocupacionCancelada = false
        var unauthorizedCallbackMsg: String? = null
        var listarIntento = 0

        val repo = FakeReservasRepository().apply {
            reservasLoader = {
                listarIntento++
                if (listarIntento == 1) {
                    listOf(reservaMuestra(id = 1))
                } else {
                    throw HttpException(
                        Response.error<Any>(
                            401,
                            """{"error":"Token expirado en reservas"}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                    )
                }
            }
            ocupacionLoader = { _, _ ->
                try {
                    ocupacionGate.await()
                } catch (e: CancellationException) {
                    ocupacionCancelada = true
                    throw e
                }
            }
        }

        val vm = ReservasViewModel(
            repository = repo,
            esAdmin = false,
            onUnauthorized = { unauthorizedCallbackMsg = it },
            fechaHoyProvider = { "2026-12-20" }
        )

        vm.cargar()
        vm.abrirFormularioCrear() // Deja ocupacionJob suspendido en ocupacionGate
        vm.cargar(forzar = true)  // Dispara 401 -> debe cancelar ocupacionJob y notificar

        assertTrue(ocupacionCancelada)
        val err = vm.uiState.value as ReservasUiState.Error
        assertTrue(err.isUnauthorized)
        assertEquals("Token expirado en reservas", err.message)
        assertEquals("Token expirado en reservas", unauthorizedCallbackMsg)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Token expirado en reservas"
            }
        )

        // No debe reintentar cargar(forzar = false) después de 401
        val intentosAntes = repo.listarCalls
        vm.cargar(forzar = false)
        assertEquals(intentosAntes, repo.listarCalls)

        collectorJob.cancel()
    }

    @Test
    fun subirComprobanteReservaActivaRechazaInactivasYArchivoInvalidoYManeja401() = runTest {
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        var unauthorizedMsg: String? = null
        val comprobantesPorId = mutableMapOf<Int, String?>()
        val repo = FakeReservasRepository().apply {
            reservasLoader = {
                listOf(
                    reservaMuestra(id = 1, estado = "Reservado").copy(comprobanteUrl = comprobantesPorId[1]),
                    reservaMuestra(id = 2, estado = "Confirmado").copy(comprobanteUrl = comprobantesPorId[2]),
                    reservaMuestra(id = 3, estado = "Cancelado"),
                    reservaMuestra(id = 4, estado = "Rechazado")
                )
            }
            subirComprobanteHandler = { id, adjunto ->
                val url = "https://cdn.sicrcb.local/alquileres/$id/${adjunto.nombre}"
                comprobantesPorId[id] = url
                OperacionResponse(message = "Comprobante de reserva subido", id = id, comprobanteUrl = url)
            }
        }

        val vm = ReservasViewModel(
            repository = repo,
            esAdmin = false,
            onUnauthorized = { unauthorizedMsg = it },
            fechaHoyProvider = { "2026-12-20" }
        )
        vm.cargar()

        val jpgValido = ArchivoAdjunto(byteArrayOf(1, 2, 3), "transferencia.jpg", "image/jpeg")
        val pdfValido = ArchivoAdjunto(byteArrayOf(4, 5, 6), "comprobante.pdf", "application/pdf")

        // Rechazo preventivo si la reserva está Cancelado o Rechazado (sin llamar al repositorio)
        vm.subirComprobante(3, jpgValido)
        val trasCancelado = vm.uiState.value as ReservasUiState.Success
        assertTrue(repo.subirComprobanteCalls.isEmpty())
        assertTrue(trasCancelado.feedbackIsError)
        assertNull(trasCancelado.subiendoComprobanteReservaId)

        vm.subirComprobante(4, jpgValido)
        val trasRechazado = vm.uiState.value as ReservasUiState.Success
        assertTrue(repo.subirComprobanteCalls.isEmpty())
        assertTrue(trasRechazado.feedbackIsError)
        assertNull(trasRechazado.subiendoComprobanteReservaId)

        // Rechazo preventivo > 5 MB y MIME inválido (sin llamar al repositorio)
        val grande = ArchivoAdjunto(
            bytes = ByteArray(MAX_BYTES_ADJUNTO + 1) { 1 },
            nombre = "pesado.pdf",
            mimeType = "application/pdf"
        )
        vm.subirComprobante(1, grande)
        val trasGrande = vm.uiState.value as ReservasUiState.Success
        assertTrue(repo.subirComprobanteCalls.isEmpty())
        assertTrue(trasGrande.feedbackIsError)
        assertTrue(trasGrande.feedbackMessage!!.contains("5 MB"))

        val exeInvalido = ArchivoAdjunto(
            bytes = byteArrayOf(1, 2, 3),
            nombre = "archivo.exe",
            mimeType = "application/octet-stream"
        )
        vm.subirComprobante(2, exeInvalido)
        val trasInvalido = vm.uiState.value as ReservasUiState.Success
        assertTrue(repo.subirComprobanteCalls.isEmpty())
        assertTrue(trasInvalido.feedbackIsError)
        assertTrue(trasInvalido.feedbackMessage!!.contains("Formato no permitido"))

        // Éxito en reserva Reservado (id = 1) y Confirmado (id = 2)
        val listarAntes1 = repo.listarCalls
        vm.subirComprobante(1, jpgValido)
        assertEquals(1 to jpgValido, repo.subirComprobanteCalls.last())
        assertEquals(listarAntes1 + 1, repo.listarCalls)
        val trasReserva1 = vm.uiState.value as ReservasUiState.Success
        assertNull(trasReserva1.subiendoComprobanteReservaId)
        assertFalse(trasReserva1.feedbackIsError)
        assertEquals("Comprobante de reserva subido", trasReserva1.feedbackMessage)
        assertEquals(
            "https://cdn.sicrcb.local/alquileres/1/transferencia.jpg",
            trasReserva1.reservas.first { it.idSeguro == 1 }.comprobanteUrl
        )

        val listarAntes2 = repo.listarCalls
        vm.subirComprobante(2, pdfValido)
        assertEquals(2 to pdfValido, repo.subirComprobanteCalls.last())
        assertEquals(listarAntes2 + 1, repo.listarCalls)
        val trasReserva2 = vm.uiState.value as ReservasUiState.Success
        assertNull(trasReserva2.subiendoComprobanteReservaId)
        assertFalse(trasReserva2.feedbackIsError)
        assertEquals(
            "https://cdn.sicrcb.local/alquileres/2/comprobante.pdf",
            trasReserva2.reservas.first { it.idSeguro == 2 }.comprobanteUrl
        )

        // Manejo HTTP 401 al subir comprobante
        repo.subirComprobanteHandler = { _, _ ->
            throw HttpException(
                Response.error<Any>(
                    401,
                    """{"error":"Sesión expirada subiendo comprobante de reserva"}"""
                        .toResponseBody("application/json".toMediaType())
                )
            )
        }
        vm.subirComprobante(1, pdfValido)
        val err401 = vm.uiState.value as ReservasUiState.Error
        assertTrue(err401.isUnauthorized)
        assertEquals("Sesión expirada subiendo comprobante de reserva", err401.message)
        assertEquals("Sesión expirada subiendo comprobante de reserva", unauthorizedMsg)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Sesión expirada subiendo comprobante de reserva"
            }
        )

        collectorJob.cancel()
    }
}
