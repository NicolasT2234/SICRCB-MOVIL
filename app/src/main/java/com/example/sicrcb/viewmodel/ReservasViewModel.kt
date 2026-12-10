package com.example.sicrcb.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.models.ActualizarAlquilerRequest
import com.example.sicrcb.data.remote.models.ActualizarConfiguracionAlquilerRequest
import com.example.sicrcb.data.remote.models.AlquilerDto
import com.example.sicrcb.data.remote.models.ConfiguracionAlquilerDto
import com.example.sicrcb.data.remote.models.CrearAlquilerRequest
import com.example.sicrcb.data.remote.models.FranjaOcupacionDto
import com.example.sicrcb.data.remote.models.OcupacionAlquilerDto
import com.example.sicrcb.data.remote.models.ReservaOcupacionDiaDto
import com.example.sicrcb.data.repository.ArchivoAdjunto
import com.example.sicrcb.data.repository.ReservasRepository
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
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val HORA_INICIO_RESERVAS = 10
const val HORA_FIN_RESERVAS = 19

private val REGEX_FECHA_ISO = Regex("^\\d{4}-\\d{2}-\\d{2}$")

data class FranjaDisponibilidad(
    val hora: Int,
    val inicio: String,
    val fin: String,
    val salonOcupado: Boolean,
    val sillasOcupadas: Int,
    val sillasDisponibles: Int,
    val bloqueadaParaTipo: Boolean,
    val motivoBloqueo: String? = null
)

data class ReservasFormState(
    val visible: Boolean = false,
    val editingReservaId: Int? = null,
    val fecha: String = "",
    val horaInicio: String = "",
    val horaFin: String = "",
    val slotsSeleccionados: Set<Int> = emptySet(),
    val descripcion: String = "",
    val tipoAlquiler: String = "salon",
    val cantidadSillas: String = "0",
    val cargandoOcupacion: Boolean = false,
    val ocupacionDia: OcupacionAlquilerDto? = null,
    val franjas: List<FranjaDisponibilidad> = emptyList(),
    val formError: String? = null
) {
    val esEdicion: Boolean get() = editingReservaId != null
    val cantidadSillasInt: Int get() = cantidadSillas.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val franjasPorHora: Map<Int, FranjaDisponibilidad> get() = franjas.associateBy { it.hora }
    val horasBloqueadas: Set<Int> get() = franjas.filter { it.bloqueadaParaTipo }.map { it.hora }.toSet()
}

data class TarifasFormState(
    val visible: Boolean = false,
    val valorHoraSalon: String = "50000",
    val valorHoraSillas: String = "20000",
    val totalSillas: String = "120",
    val error: String? = null
)

sealed interface ReservasUiState {
    data object Loading : ReservasUiState

    data class Success(
        val reservas: List<AlquilerDto>,
        val config: ConfiguracionAlquilerDto = ConfiguracionAlquilerDto(),
        val esAdmin: Boolean = false,
        val filtroEstado: String = "Todas",
        val busqueda: String = "",
        val form: ReservasFormState = ReservasFormState(),
        val tarifas: TarifasFormState = TarifasFormState(),
        val pendienteCancelar: AlquilerDto? = null,
        val subiendoComprobanteReservaId: Int? = null,
        val imagenZoomUrl: String? = null,
        val isRefreshing: Boolean = false,
        val guardando: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : ReservasUiState {
        val reservasFiltradas: List<AlquilerDto>
            get() = filtrarReservas(reservas, filtroEstado, busqueda, esAdmin)

        val totalReservas: Int
            get() = reservas.size

        val reservasConfirmadas: Int
            get() = reservas.count { it.estadoSeguro.equals("Confirmado", ignoreCase = true) }

        val reservasPendientes: Int
            get() = reservas.count { it.estadoSeguro.equals("Reservado", ignoreCase = true) }
    }

    data class Empty(
        val config: ConfiguracionAlquilerDto = ConfiguracionAlquilerDto(),
        val esAdmin: Boolean = false,
        val form: ReservasFormState = ReservasFormState(),
        val tarifas: TarifasFormState = TarifasFormState(),
        val isRefreshing: Boolean = false,
        val guardando: Boolean = false,
        val descargandoPdf: Boolean = false,
        val feedbackMessage: String? = null,
        val feedbackIsError: Boolean = false
    ) : ReservasUiState

    data class Error(
        val message: String,
        val isUnauthorized: Boolean = false
    ) : ReservasUiState
}

fun fechaHoyIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

fun esFechaIsoValida(fecha: String): Boolean {
    val limpia = fecha.trim()
    if (!REGEX_FECHA_ISO.matches(limpia)) return false
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    return runCatching { sdf.parse(limpia) != null }.getOrDefault(false)
}

fun esEstadoReservaActiva(estado: String?): Boolean {
    val norm = (estado ?: "Reservado").trim().lowercase()
    return norm != "cancelado" && norm != "cancelada" && norm != "rechazado" && norm != "rechazada"
}

fun puedeReprogramarReserva(estado: String?, esAdmin: Boolean): Boolean {
    val norm = (estado ?: "Reservado").trim().lowercase()
    return if (esAdmin) {
        norm == "reservado" || norm == "confirmado"
    } else {
        norm == "reservado"
    }
}

fun puedeCancelarReserva(estado: String?, esAdmin: Boolean): Boolean {
    val norm = (estado ?: "Reservado").trim().lowercase()
    return if (esAdmin) {
        norm != "cancelado" && norm != "cancelada" && norm != "rechazado" && norm != "rechazada"
    } else {
        norm == "reservado"
    }
}

fun extraerFechaIso(valor: String?): String = (valor ?: "").trim().take(10)

fun extraerMinutosHora(valor: String?): Int? {
    if (valor.isNullOrBlank()) return null
    val limpio = valor.trim()
    val hhmm = when {
        limpio.contains("T") -> limpio.substringAfter("T").take(5)
        limpio.contains(" ") && limpio.length >= 16 -> limpio.substringAfter(" ").take(5)
        else -> limpio.take(5)
    }
    val partes = hhmm.split(":")
    if (partes.size < 2) return null
    val h = partes[0].toIntOrNull() ?: return null
    val m = partes[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

private fun intervaloCubreHora(inicioRaw: String?, finRaw: String?, hora: Int): Boolean {
    val iniMin = extraerMinutosHora(inicioRaw) ?: return false
    var finMin = extraerMinutosHora(finRaw)
    if (finMin == null || finMin <= iniMin) {
        finMin = (iniMin + 60).coerceAtMost(HORA_FIN_RESERVAS * 60)
    }
    val bloqueIni = hora * 60
    val bloqueFin = (hora + 1) * 60
    return bloqueIni < finMin && bloqueFin > iniMin
}

private fun reservaOcupacionCubreHora(reserva: ReservaOcupacionDiaDto, hora: Int): Boolean {
    val ini = reserva.horaInicio?.takeIf { it.isNotBlank() } ?: reserva.fechaHoraInicio
    val fin = reserva.horaFin?.takeIf { it.isNotBlank() } ?: reserva.fechaHoraFin
    return intervaloCubreHora(ini, fin, hora)
}

fun calcularDisponibilidadFranjas(
    fecha: String,
    ocupacionDia: OcupacionAlquilerDto?,
    reservasLocales: List<AlquilerDto>,
    config: ConfiguracionAlquilerDto?,
    tipoAlquiler: String,
    cantidadSillasSolicitadas: Int,
    editingReservaId: Int? = null
): List<FranjaDisponibilidad> {
    val fechaNorm = fecha.trim().take(10)
    val tipoNorm = normalizarTipoAlquiler(tipoAlquiler)
    val totalSillas = (ocupacionDia?.totalSillasSeguro ?: config?.inventarioSillasSeguro ?: 120).coerceAtLeast(0)
    val sillasReq = if (tipoNorm == "sillas" || tipoNorm == "ambos") {
        cantidadSillasSolicitadas.coerceAtLeast(1)
    } else {
        0
    }

    val franjasApi = ocupacionDia?.franjasSeguras.orEmpty().associateBy { it.horaSegura }
    val reservasDiaApi = ocupacionDia?.reservasSeguras.orEmpty()
    val editingEnReservasDia = editingReservaId?.let { id ->
        reservasDiaApi.firstOrNull { it.idSeguro == id }
    }

    val localesDelDia = reservasLocales.filter { alq ->
        alq.idSeguro != editingReservaId &&
            esEstadoReservaActiva(alq.estadoSeguro) &&
            extraerFechaIso(alq.horaInicioSegura) == fechaNorm
    }

    return (HORA_INICIO_RESERVAS until HORA_FIN_RESERVAS).map { hora ->
        val franjaApi: FranjaOcupacionDto? = franjasApi[hora]
        val salonOcupado: Boolean
        val sillasOcupadas: Int
        val sillasDisponibles: Int

        when {
            franjaApi != null -> {
                val sillasOcupBase = franjaApi.sillasOcupadas
                    ?: franjaApi.sillasDisponibles?.let { (totalSillas - it).coerceAtLeast(0) }
                    ?: 0
                if (editingEnReservasDia != null && reservaOcupacionCubreHora(editingEnReservasDia, hora)) {
                    val tipoEdit = editingEnReservasDia.tipoAlquilerSeguro
                    val editUsaSalon = tipoEdit == "salon" || tipoEdit == "ambos"
                    val editSillas = if (tipoEdit == "sillas" || tipoEdit == "ambos") {
                        editingEnReservasDia.sillasSeguras
                    } else {
                        0
                    }
                    val otrasActivasEnHora = reservasDiaApi.filter {
                        it.idSeguro != editingReservaId &&
                            esEstadoReservaActiva(it.estadoSeguro) &&
                            reservaOcupacionCubreHora(it, hora)
                    }
                    salonOcupado = if (editUsaSalon) {
                        otrasActivasEnHora.any {
                            val t = it.tipoAlquilerSeguro
                            t == "salon" || t == "ambos"
                        }
                    } else {
                        franjaApi.salonOcupadoSeguro
                    }
                    sillasOcupadas = (sillasOcupBase - editSillas).coerceAtLeast(0)
                    sillasDisponibles = (totalSillas - sillasOcupadas).coerceAtLeast(0)
                } else {
                    salonOcupado = franjaApi.salonOcupadoSeguro
                    sillasOcupadas = sillasOcupBase.coerceAtLeast(0)
                    sillasDisponibles = (franjaApi.sillasDisponibles ?: (totalSillas - sillasOcupadas))
                        .coerceAtLeast(0)
                }
            }

            reservasDiaApi.isNotEmpty() -> {
                val activasEnHora = reservasDiaApi.filter {
                    it.idSeguro != editingReservaId &&
                        esEstadoReservaActiva(it.estadoSeguro) &&
                        reservaOcupacionCubreHora(it, hora)
                }
                salonOcupado = activasEnHora.any {
                    val t = it.tipoAlquilerSeguro
                    t == "salon" || t == "ambos"
                }
                sillasOcupadas = activasEnHora.sumOf {
                    val t = it.tipoAlquilerSeguro
                    if (t == "sillas" || t == "ambos") it.sillasSeguras else 0
                }
                sillasDisponibles = (totalSillas - sillasOcupadas).coerceAtLeast(0)
            }

            ocupacionDia == null && localesDelDia.isNotEmpty() -> {
                val activasLocales = localesDelDia.filter {
                    intervaloCubreHora(it.horaInicioSegura, it.horaFinSegura, hora)
                }
                salonOcupado = activasLocales.any {
                    val t = it.tipoAlquilerSeguro.trim().lowercase()
                    t == "salon" || t == "ambos"
                }
                sillasOcupadas = activasLocales.sumOf {
                    val t = it.tipoAlquilerSeguro.trim().lowercase()
                    if (t == "sillas" || t == "ambos") it.sillasSeguras else 0
                }
                sillasDisponibles = (totalSillas - sillasOcupadas).coerceAtLeast(0)
            }

            else -> {
                salonOcupado = false
                sillasOcupadas = 0
                sillasDisponibles = totalSillas
            }
        }

        val faltaSillas = sillasDisponibles < sillasReq
        val bloqueada = when (tipoNorm) {
            "salon" -> salonOcupado
            "sillas" -> faltaSillas
            "ambos" -> salonOcupado || faltaSillas
            else -> salonOcupado
        }
        val motivo = if (!bloqueada) {
            null
        } else {
            val textoSillas = if (sillasDisponibles == 0) {
                "Sin sillas libres"
            } else {
                "Solo $sillasDisponibles sillas libres"
            }
            when (tipoNorm) {
                "salon" -> "Salón ocupado"
                "sillas" -> textoSillas
                "ambos" -> when {
                    salonOcupado && faltaSillas -> "Salón ocupado · $textoSillas"
                    salonOcupado -> "Salón ocupado"
                    else -> textoSillas
                }
                else -> "Ocupado"
            }
        }

        FranjaDisponibilidad(
            hora = hora,
            inicio = franjaApi?.inicioSeguro ?: "%02d:00".format(hora),
            fin = franjaApi?.finSeguro ?: "%02d:00".format(hora + 1),
            salonOcupado = salonOcupado,
            sillasOcupadas = sillasOcupadas,
            sillasDisponibles = sillasDisponibles,
            bloqueadaParaTipo = bloqueada,
            motivoBloqueo = motivo
        )
    }
}

fun validarFormularioReserva(
    descripcion: String,
    fecha: String,
    horaInicio: String,
    horaFin: String,
    tipoAlquiler: String,
    cantidadSillas: Int,
    franjasDisponibilidad: List<FranjaDisponibilidad>,
    totalSillasInventario: Int = 120,
    fechaHoy: String = fechaHoyIso()
): String? {
    if (descripcion.trim().isBlank()) {
        return "Ingresa el motivo o descripción de la reserva."
    }
    val fechaTrim = fecha.trim()
    if (!esFechaIsoValida(fechaTrim)) {
        return "Selecciona una fecha válida (AAAA-MM-DD)."
    }
    if (fechaTrim < fechaHoy) {
        return "No es posible agendar ni reprogramar en una fecha pasada."
    }
    val inicioMin = extraerMinutosHora(horaInicio)
    val finMin = extraerMinutosHora(horaFin)
    if (inicioMin == null || finMin == null) {
        return "Selecciona una franja horaria disponible (10:00 a 19:00)."
    }
    if (inicioMin < HORA_INICIO_RESERVAS * 60 || finMin > HORA_FIN_RESERVAS * 60 || finMin <= inicioMin) {
        return "Horario no permitido: el servicio opera de 10:00 a 19:00 y la hora de fin debe ser posterior al inicio."
    }

    val tipoNorm = normalizarTipoAlquiler(tipoAlquiler)
    if (tipoNorm == "sillas" || tipoNorm == "ambos") {
        if (cantidadSillas <= 0) {
            return "Ingresa una cantidad de sillas mayor a 0."
        }
        if (totalSillasInventario > 0 && cantidadSillas > totalSillasInventario) {
            return "La cantidad solicitada ($cantidadSillas) supera el inventario disponible ($totalSillasInventario sillas)."
        }
    }

    val hIniSel = inicioMin / 60
    val hFinSel = (finMin + 59) / 60
    val franjasPorHora = franjasDisponibilidad.associateBy { it.hora }
    for (h in hIniSel until hFinSel) {
        val franja = franjasPorHora[h]
        if (franja != null && franja.bloqueadaParaTipo) {
            val detalle = franja.motivoBloqueo ?: "ocupada"
            return "No es posible confirmar: la franja ${franja.inicio}-${franja.fin} no está disponible ($detalle)."
        }
    }
    return null
}

fun calcularCostoEstimadoReserva(
    horaInicio: String,
    horaFin: String,
    tipoAlquiler: String,
    cantidadSillas: Int,
    config: ConfiguracionAlquilerDto?
): Double? {
    val inicioMin = extraerMinutosHora(horaInicio) ?: return null
    val finMin = extraerMinutosHora(horaFin) ?: return null
    if (finMin <= inicioMin || inicioMin < HORA_INICIO_RESERVAS * 60 || finMin > HORA_FIN_RESERVAS * 60) {
        return null
    }
    val horas = (finMin - inicioMin) / 60.0
    val cfg = config ?: ConfiguracionAlquilerDto()
    val tipoNorm = normalizarTipoAlquiler(tipoAlquiler)
    var total = 0.0
    if (tipoNorm == "salon" || tipoNorm == "ambos") {
        total += horas * cfg.salonHoraSeguro
    }
    if (tipoNorm == "sillas" || tipoNorm == "ambos") {
        total += cantidadSillas.coerceAtLeast(0) * horas * cfg.sillasHoraSeguro
    }
    return total
}

fun filtrarReservas(
    reservas: List<AlquilerDto>,
    filtroEstado: String,
    busqueda: String,
    esAdmin: Boolean
): List<AlquilerDto> {
    val filtroNorm = filtroEstado.trim()
    val query = busqueda.trim()

    fun coincideEstado(estado: String): Boolean {
        if (filtroNorm.isEmpty() || filtroNorm.equals("Todas", ignoreCase = true)) return true
        return if (esAdmin) {
            when (filtroNorm.lowercase()) {
                "pendientes" -> estado.equals("Reservado", ignoreCase = true)
                "aprobadas" -> estado.equals("Confirmado", ignoreCase = true)
                "rechazadas" -> estado.equals("Rechazado", ignoreCase = true)
                "canceladas" -> estado.equals("Cancelado", ignoreCase = true)
                else -> estado.equals(filtroNorm, ignoreCase = true)
            }
        } else {
            estado.equals(filtroNorm, ignoreCase = true)
        }
    }

    return reservas
        .filter { coincideEstado(it.estadoSeguro) }
        .filter { item ->
            query.isEmpty() ||
                item.descripcionSegura.contains(query, ignoreCase = true) ||
                item.tipoAlquilerSeguro.contains(query, ignoreCase = true) ||
                item.residenteTexto.contains(query, ignoreCase = true) ||
                item.estadoSeguro.contains(query, ignoreCase = true) ||
                item.idSeguro.toString().contains(query)
        }
}

private fun normalizarTipoAlquiler(tipo: String?): String {
    return when (tipo?.trim()?.lowercase()) {
        "sillas" -> "sillas"
        "ambos" -> "ambos"
        else -> "salon"
    }
}

class ReservasViewModel(
    private val repository: ReservasRepository,
    private val esAdmin: Boolean,
    private val onUnauthorized: (String) -> Unit = {},
    private val fechaHoyProvider: () -> String = { fechaHoyIso() }
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReservasUiState>(ReservasUiState.Loading)
    val uiState: StateFlow<ReservasUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var ocupacionJob: Job? = null
    private var mutationJob: Job? = null
    private var pdfJob: Job? = null

    private var loadRequestId = 0L
    private var ocupacionRequestId = 0L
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
        if (!forzar && (actual is ReservasUiState.Success || actual is ReservasUiState.Empty)) return
        if (!forzar && actual is ReservasUiState.Error && actual.isUnauthorized) return
        if (!forzar && loadJob?.isActive == true) return

        loadJob?.cancel()
        val requestId = ++loadRequestId

        _uiState.update { estadoActual ->
            when (estadoActual) {
                is ReservasUiState.Success -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackMessage else null,
                    feedbackIsError = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackIsError else false
                )
                is ReservasUiState.Empty -> estadoActual.copy(
                    isRefreshing = true,
                    feedbackMessage = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackMessage else null,
                    feedbackIsError = if (preservarFeedback || estadoActual.descargandoPdf) estadoActual.feedbackIsError else false
                )
                else -> ReservasUiState.Loading
            }
        }

        loadJob = viewModelScope.launch {
            try {
                val configPrevio = obtenerConfigActual()
                val configObtenido = try {
                    repository.obtenerConfiguracion()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (esErrorNoAutorizado(e)) throw e
                    configPrevio
                }
                coroutineContext.ensureActive()

                val listaRaw = repository.listarReservas(esAdmin)
                coroutineContext.ensureActive()
                if (!isActive || requestId != loadRequestId) return@launch

                val reservasUnicas = listaRaw.distinctBy { item ->
                    if (item.idSeguro > 0) "id_${item.idSeguro}" else "obj_${System.identityHashCode(item)}"
                }

                _uiState.update { estadoActual ->
                    val filtroPrevio = (estadoActual as? ReservasUiState.Success)?.filtroEstado ?: "Todas"
                    val busquedaPrevia = (estadoActual as? ReservasUiState.Success)?.busqueda ?: ""
                    val formPrevio = extraerForm(estadoActual)
                    val tarifasPrevias = extraerTarifas(estadoActual)
                    val pendientePrevio = (estadoActual as? ReservasUiState.Success)?.pendienteCancelar
                    val subiendoComprobantePrevio = (estadoActual as? ReservasUiState.Success)?.subiendoComprobanteReservaId
                    val zoomPrevio = (estadoActual as? ReservasUiState.Success)?.imagenZoomUrl
                    val guardandoActual = when (estadoActual) {
                        is ReservasUiState.Success -> estadoActual.guardando
                        is ReservasUiState.Empty -> estadoActual.guardando
                        else -> false
                    }
                    val descargandoActual = when (estadoActual) {
                        is ReservasUiState.Success -> estadoActual.descargandoPdf
                        is ReservasUiState.Empty -> estadoActual.descargandoPdf
                        else -> false
                    }
                    val feedbackMsg = when (estadoActual) {
                        is ReservasUiState.Success -> estadoActual.feedbackMessage
                        is ReservasUiState.Empty -> estadoActual.feedbackMessage
                        else -> null
                    }
                    val feedbackErr = when (estadoActual) {
                        is ReservasUiState.Success -> estadoActual.feedbackIsError
                        is ReservasUiState.Empty -> estadoActual.feedbackIsError
                        else -> false
                    }

                    val formActualizado = if (formPrevio.visible) {
                        recalcularFranjasForm(
                            form = formPrevio,
                            reservasLocales = reservasUnicas,
                            config = configObtenido
                        )
                    } else {
                        formPrevio
                    }

                    if (reservasUnicas.isEmpty()) {
                        ReservasUiState.Empty(
                            config = configObtenido,
                            esAdmin = esAdmin,
                            form = formActualizado,
                            tarifas = tarifasPrevias,
                            isRefreshing = false,
                            guardando = guardandoActual,
                            descargandoPdf = descargandoActual,
                            feedbackMessage = feedbackMsg,
                            feedbackIsError = feedbackErr
                        )
                    } else {
                        ReservasUiState.Success(
                            reservas = reservasUnicas,
                            config = configObtenido,
                            esAdmin = esAdmin,
                            filtroEstado = filtroPrevio,
                            busqueda = busquedaPrevia,
                            form = formActualizado,
                            tarifas = tarifasPrevias,
                            pendienteCancelar = pendientePrevio,
                            subiendoComprobanteReservaId = subiendoComprobantePrevio,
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
                val msg = extraerMensajeError(e)
                _uiState.value = ReservasUiState.Error(message = msg, isUnauthorized = false)
            }
        }
    }

    fun seleccionarFiltro(filtro: String) {
        val seguro = filtro.trim().ifBlank { "Todas" }
        _uiState.update { actual ->
            if (actual is ReservasUiState.Success) {
                actual.copy(filtroEstado = seguro)
            } else {
                actual
            }
        }
    }

    fun cambiarBusqueda(query: String) {
        _uiState.update { actual ->
            if (actual is ReservasUiState.Success) {
                actual.copy(busqueda = query)
            } else {
                actual
            }
        }
    }

    fun abrirFormularioCrear() {
        val hoy = fechaHoyProvider()
        val config = obtenerConfigActual()
        val reservas = obtenerReservasActuales()
        val nuevoForm = recalcularFranjasForm(
            form = ReservasFormState(
                visible = true,
                editingReservaId = null,
                fecha = hoy,
                horaInicio = "",
                horaFin = "",
                slotsSeleccionados = emptySet(),
                descripcion = "",
                tipoAlquiler = "salon",
                cantidadSillas = "0",
                cargandoOcupacion = true,
                ocupacionDia = null,
                formError = null
            ),
            reservasLocales = reservas,
            config = config
        )
        actualizarForm { nuevoForm }
        limpiarMensaje()
        consultarOcupacionInterna(fecha = hoy, excludeId = null, autoseleccionarSiInvalido = true)
    }

    fun abrirFormularioReprogramar(reserva: AlquilerDto) {
        if (!puedeReprogramarReserva(reserva.estadoSeguro, esAdmin)) return
        val hoy = fechaHoyProvider()
        val config = obtenerConfigActual()
        val reservas = obtenerReservasActuales()
        val fechaReserva = extraerFechaIso(reserva.horaInicioSegura).takeIf { esFechaIsoValida(it) } ?: hoy
        val tipo = normalizarTipoAlquiler(reserva.tipoAlquilerSeguro)
        val sillasStr = if (tipo == "salon") "0" else reserva.sillasSeguras.coerceAtLeast(1).toString()

        val iniMin = extraerMinutosHora(reserva.horaInicioSegura)
        val finMin = extraerMinutosHora(reserva.horaFinSegura)
        val (slots, hIni, hFin) = if (
            iniMin != null && finMin != null &&
            finMin > iniMin &&
            iniMin >= HORA_INICIO_RESERVAS * 60 &&
            finMin <= HORA_FIN_RESERVAS * 60
        ) {
            val hIniIdx = iniMin / 60
            val hFinIdx = (finMin + 59) / 60
            val rango = (hIniIdx until hFinIdx).filter { it in HORA_INICIO_RESERVAS until HORA_FIN_RESERVAS }.toSet()
            Triple(
                rango,
                "%02d:%02d".format(iniMin / 60, iniMin % 60),
                "%02d:%02d".format(finMin / 60, finMin % 60)
            )
        } else {
            Triple(emptySet(), "", "")
        }

        val nuevoForm = recalcularFranjasForm(
            form = ReservasFormState(
                visible = true,
                editingReservaId = reserva.idSeguro,
                fecha = fechaReserva,
                horaInicio = hIni,
                horaFin = hFin,
                slotsSeleccionados = slots,
                descripcion = reserva.descripcion?.trim().orEmpty(),
                tipoAlquiler = tipo,
                cantidadSillas = sillasStr,
                cargandoOcupacion = true,
                ocupacionDia = null,
                formError = null
            ),
            reservasLocales = reservas,
            config = config
        )
        actualizarForm { nuevoForm }
        limpiarMensaje()
        consultarOcupacionInterna(
            fecha = fechaReserva,
            excludeId = reserva.idSeguro,
            autoseleccionarSiInvalido = false
        )
    }

    fun cerrarFormulario() {
        ocupacionRequestId++
        ocupacionJob?.cancel()
        ocupacionJob = null
        actualizarForm {
            ReservasFormState(visible = false)
        }
    }

    fun cambiarFecha(nuevaFecha: String) {
        val limpia = nuevaFecha.trim()
        val config = obtenerConfigActual()
        val reservas = obtenerReservasActuales()
        var excludeId: Int? = null
        actualizarForm { actual ->
            excludeId = actual.editingReservaId
            recalcularFranjasForm(
                form = actual.copy(
                    fecha = limpia,
                    cargandoOcupacion = limpia.isNotBlank(),
                    ocupacionDia = null,
                    formError = null
                ),
                reservasLocales = reservas,
                config = config
            )
        }
        if (esFechaIsoValida(limpia)) {
            consultarOcupacionInterna(
                fecha = limpia,
                excludeId = excludeId,
                autoseleccionarSiInvalido = true
            )
        }
    }

    fun cambiarDescripcion(valor: String) {
        actualizarForm { it.copy(descripcion = valor, formError = null) }
    }

    fun cambiarTipoAlquiler(nuevoTipo: String) {
        val tipoNorm = normalizarTipoAlquiler(nuevoTipo)
        val config = obtenerConfigActual()
        val reservas = obtenerReservasActuales()
        actualizarForm { actual ->
            val sillasActualizadas = when {
                tipoNorm == "salon" -> "0"
                actual.cantidadSillas.isBlank() || actual.cantidadSillas == "0" -> "1"
                else -> actual.cantidadSillas
            }
            recalcularFranjasForm(
                form = actual.copy(
                    tipoAlquiler = tipoNorm,
                    cantidadSillas = sillasActualizadas,
                    formError = null
                ),
                reservasLocales = reservas,
                config = config
            )
        }
    }

    fun cambiarCantidadSillas(valor: String) {
        val soloDigitos = valor.filter { it.isDigit() }
        val config = obtenerConfigActual()
        val reservas = obtenerReservasActuales()
        actualizarForm { actual ->
            recalcularFranjasForm(
                form = actual.copy(
                    cantidadSillas = soloDigitos,
                    formError = null
                ),
                reservasLocales = reservas,
                config = config
            )
        }
    }

    fun reiniciarSeleccionHoraria() {
        actualizarForm {
            it.copy(
                slotsSeleccionados = emptySet(),
                horaInicio = "",
                horaFin = "",
                formError = null
            )
        }
    }

    fun alternarBloqueHora(hora: Int) {
        if (hora !in HORA_INICIO_RESERVAS until HORA_FIN_RESERVAS) return
        val formActual = extraerForm(_uiState.value)
        val franjasPorHora = formActual.franjasPorHora
        val franja = franjasPorHora[hora]
        if (franja != null && franja.bloqueadaParaTipo) {
            val motivo = franja.motivoBloqueo ?: "ocupada"
            val msg = "La franja ${franja.inicio}-${franja.fin} no está disponible ($motivo)."
            actualizarForm { it.copy(formError = msg) }
            return
        }

        val actuales = formActual.slotsSeleccionados
        if (actuales.isEmpty()) {
            actualizarForm {
                it.copy(
                    slotsSeleccionados = setOf(hora),
                    horaInicio = "%02d:00".format(hora),
                    horaFin = "%02d:00".format(hora + 1),
                    formError = null
                )
            }
            return
        }

        val minActual = actuales.min()
        if (actuales.size == 1 && minActual == hora) {
            reiniciarSeleccionHoraria()
            return
        }

        if (hora >= minActual) {
            val rango = (minActual..hora).toSet()
            val bloqueConflicto = rango.firstOrNull { h -> franjasPorHora[h]?.bloqueadaParaTipo == true }
            if (bloqueConflicto != null) {
                val franjaConflicto = franjasPorHora[bloqueConflicto]
                val etiqueta = franjaConflicto?.let { "${it.inicio}-${it.fin}" } ?: "$bloqueConflicto:00-${bloqueConflicto + 1}:00"
                val motivo = franjaConflicto?.motivoBloqueo ?: "ocupada"
                actualizarForm {
                    it.copy(
                        formError = "El rango seleccionado incluye la franja $etiqueta ($motivo). Selecciona horas consecutivas disponibles."
                    )
                }
                return
            }
            actualizarForm {
                it.copy(
                    slotsSeleccionados = rango,
                    horaInicio = "%02d:00".format(minActual),
                    horaFin = "%02d:00".format(hora + 1),
                    formError = null
                )
            }
        } else {
            actualizarForm {
                it.copy(
                    slotsSeleccionados = setOf(hora),
                    horaInicio = "%02d:00".format(hora),
                    horaFin = "%02d:00".format(hora + 1),
                    formError = null
                )
            }
        }
    }

    fun guardarReserva() {
        val estadoActual = _uiState.value
        val guardando = when (estadoActual) {
            is ReservasUiState.Success -> estadoActual.guardando
            is ReservasUiState.Empty -> estadoActual.guardando
            else -> return
        }
        if (guardando) return

        val form = extraerForm(estadoActual)
        val config = obtenerConfigActual()
        val reservas = obtenerReservasActuales()
        val formConFranjas = recalcularFranjasForm(form, reservas, config)
        val totalSillas = (formConFranjas.ocupacionDia?.totalSillasSeguro ?: config.inventarioSillasSeguro)
            .coerceAtLeast(0)

        val errorValidacion = validarFormularioReserva(
            descripcion = formConFranjas.descripcion,
            fecha = formConFranjas.fecha,
            horaInicio = formConFranjas.horaInicio,
            horaFin = formConFranjas.horaFin,
            tipoAlquiler = formConFranjas.tipoAlquiler,
            cantidadSillas = formConFranjas.cantidadSillasInt,
            franjasDisponibilidad = formConFranjas.franjas,
            totalSillasInventario = totalSillas,
            fechaHoy = fechaHoyProvider()
        )
        if (errorValidacion != null) {
            actualizarForm { formConFranjas.copy(formError = errorValidacion) }
            establecerFeedback(errorValidacion, isError = true)
            return
        }

        val fechaTrim = formConFranjas.fecha.trim()
        val inicioIso = "${fechaTrim}T${formConFranjas.horaInicio.trim()}:00"
        val finIso = "${fechaTrim}T${formConFranjas.horaFin.trim()}:00"
        val tipoNorm = normalizarTipoAlquiler(formConFranjas.tipoAlquiler)
        val sillasPayload = if (tipoNorm == "salon") 0 else formConFranjas.cantidadSillasInt
        val editingId = formConFranjas.editingReservaId

        actualizarGuardando(true)
        actualizarForm { formConFranjas.copy(formError = null) }

        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = if (editingId == null) {
                    repository.crearReserva(
                        CrearAlquilerRequest(
                            descripcion = formConFranjas.descripcion.trim(),
                            horaInicio = inicioIso,
                            horaFin = finIso,
                            tipoAlquiler = tipoNorm,
                            cantidadSillas = sillasPayload
                        )
                    )
                } else {
                    repository.reprogramarReserva(
                        id = editingId,
                        request = ActualizarAlquilerRequest(
                            descripcion = formConFranjas.descripcion.trim(),
                            horaInicio = inicioIso,
                            horaFin = finIso,
                            tipoAlquiler = tipoNorm,
                            cantidadSillas = sillasPayload,
                            estado = null
                        )
                    )
                }

                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                actualizarForm { ReservasFormState(visible = false) }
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

                if (e is HttpException && e.code() == 409) {
                    consultarOcupacionInterna(
                        fecha = fechaTrim,
                        excludeId = editingId,
                        autoseleccionarSiInvalido = false
                    )
                    cargarInterno(forzar = true, preservarFeedback = true)
                }
            }
        }
    }

    fun solicitarCancelarReserva(reserva: AlquilerDto) {
        if (!puedeCancelarReserva(reserva.estadoSeguro, esAdmin)) return
        _uiState.update { actual ->
            if (actual is ReservasUiState.Success) {
                actual.copy(pendienteCancelar = reserva)
            } else {
                actual
            }
        }
    }

    fun descartarCancelarReserva() {
        _uiState.update { actual ->
            if (actual is ReservasUiState.Success) {
                actual.copy(pendienteCancelar = null)
            } else {
                actual
            }
        }
    }

    fun cancelarReserva(reservaId: Int) {
        val estadoActual = _uiState.value
        val guardando = when (estadoActual) {
            is ReservasUiState.Success -> estadoActual.guardando
            is ReservasUiState.Empty -> estadoActual.guardando
            else -> return
        }
        if (guardando || reservaId <= 0) return

        _uiState.update { actual ->
            when (actual) {
                is ReservasUiState.Success -> actual.copy(pendienteCancelar = null, guardando = true)
                is ReservasUiState.Empty -> actual.copy(guardando = true)
                else -> actual
            }
        }

        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.cancelarReserva(reservaId)
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                establecerFeedback(res.textoMensaje, isError = false)
                cargarInterno(forzar = true, preservarFeedback = true)
                refrescarOcupacionSiFormularioAbierto()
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

    fun cambiarEstadoReserva(reservaId: Int, nuevoEstado: String) {
        if (!esAdmin || reservaId <= 0) return
        val estadoActual = _uiState.value
        val guardando = when (estadoActual) {
            is ReservasUiState.Success -> estadoActual.guardando
            is ReservasUiState.Empty -> estadoActual.guardando
            else -> return
        }
        if (guardando) return

        actualizarGuardando(true)
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.cambiarEstadoReserva(reservaId, nuevoEstado)
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                establecerFeedback(res.textoMensaje, isError = false)
                cargarInterno(forzar = true, preservarFeedback = true)
                refrescarOcupacionSiFormularioAbierto()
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
                establecerFeedback(msg, isError = true)
                if (e is HttpException && e.code() == 409) {
                    cargarInterno(forzar = true, preservarFeedback = true)
                    refrescarOcupacionSiFormularioAbierto()
                }
            }
        }
    }

    fun subirComprobanteDesdeUri(appContext: Context, reservaId: Int, uri: Uri) {
        val actual = _uiState.value as? ReservasUiState.Success ?: return
        if (reservaId <= 0 || actual.guardando || actual.subiendoComprobanteReservaId != null) return
        val reserva = actual.reservas.firstOrNull { it.idSeguro == reservaId }
        if (reserva == null || !esEstadoReservaActiva(reserva.estadoSeguro)) {
            establecerFeedback(
                "No es posible adjuntar comprobante a una reserva inexistente, cancelada o rechazada.",
                isError = true
            )
            return
        }

        val safeContext = appContext.applicationContext ?: appContext
        actualizarSubiendoComprobante(reservaId)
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
                    ejecutarSubidaComprobanteInterna(reservaId, adjunto, requestId)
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

    fun subirComprobante(reservaId: Int, comprobante: ArchivoAdjunto) {
        val actual = _uiState.value as? ReservasUiState.Success ?: return
        if (reservaId <= 0 || actual.guardando || actual.subiendoComprobanteReservaId != null) return
        val reserva = actual.reservas.firstOrNull { it.idSeguro == reservaId }
        if (reserva == null || !esEstadoReservaActiva(reserva.estadoSeguro)) {
            establecerFeedback(
                "No es posible adjuntar comprobante a una reserva inexistente, cancelada o rechazada.",
                isError = true
            )
            return
        }

        val error = validarArchivoAdjunto(
            nombre = comprobante.nombre,
            mimeType = comprobante.mimeType,
            tamanioBytes = comprobante.bytes.size
        )
        if (error != null) {
            establecerFeedback(error, isError = true)
            return
        }

        actualizarSubiendoComprobante(reservaId)
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            ejecutarSubidaComprobanteInterna(reservaId, comprobante, requestId)
        }
    }

    private suspend fun CoroutineScope.ejecutarSubidaComprobanteInterna(
        reservaId: Int,
        comprobante: ArchivoAdjunto,
        requestId: Long
    ) {
        try {
            val res = repository.subirComprobanteReserva(reservaId, comprobante)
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
            if (actual is ReservasUiState.Success) actual.copy(imagenZoomUrl = url) else actual
        }
    }

    fun cerrarZoomComprobante() {
        _uiState.update { actual ->
            if (actual is ReservasUiState.Success) actual.copy(imagenZoomUrl = null) else actual
        }
    }

    fun abrirEditorTarifas() {
        if (!esAdmin) return
        val cfg = obtenerConfigActual()
        actualizarTarifas {
            TarifasFormState(
                visible = true,
                valorHoraSalon = cfg.salonHoraSeguro.toInt().toString(),
                valorHoraSillas = cfg.sillasHoraSeguro.toInt().toString(),
                totalSillas = cfg.inventarioSillasSeguro.toString(),
                error = null
            )
        }
    }

    fun cerrarEditorTarifas() {
        actualizarTarifas { it.copy(visible = false, error = null) }
    }

    fun cambiarTarifaSalon(valor: String) {
        val digitos = valor.filter { it.isDigit() }
        actualizarTarifas { it.copy(valorHoraSalon = digitos, error = null) }
    }

    fun cambiarTarifaSillas(valor: String) {
        val digitos = valor.filter { it.isDigit() }
        actualizarTarifas { it.copy(valorHoraSillas = digitos, error = null) }
    }

    fun cambiarTotalSillas(valor: String) {
        val digitos = valor.filter { it.isDigit() }
        actualizarTarifas { it.copy(totalSillas = digitos, error = null) }
    }

    fun guardarTarifas() {
        if (!esAdmin) return
        val estadoActual = _uiState.value
        val guardando = when (estadoActual) {
            is ReservasUiState.Success -> estadoActual.guardando
            is ReservasUiState.Empty -> estadoActual.guardando
            else -> return
        }
        if (guardando) return

        val tarifas = extraerTarifas(estadoActual)
        val salon = tarifas.valorHoraSalon.trim().toIntOrNull()
        val sillas = tarifas.valorHoraSillas.trim().toIntOrNull()
        val total = tarifas.totalSillas.trim().toIntOrNull()
        if (salon == null || sillas == null || total == null || salon < 0 || sillas < 0 || total < 0) {
            val msg = "Ingresa valores numéricos válidos (mayores o iguales a 0) para tarifas e inventario."
            actualizarTarifas { it.copy(error = msg) }
            establecerFeedback(msg, isError = true)
            return
        }

        actualizarGuardando(true)
        val requestId = ++mutationRequestId
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            try {
                val res = repository.actualizarConfiguracion(
                    ActualizarConfiguracionAlquilerRequest(
                        valorHoraSalon = salon,
                        valorHoraSillas = sillas,
                        totalSillas = total
                    )
                )
                if (!isActive || requestId != mutationRequestId) return@launch
                actualizarGuardando(false)
                actualizarTarifas { it.copy(visible = false, error = null) }
                establecerFeedback(res.textoMensaje, isError = false)
                cargarInterno(forzar = true, preservarFeedback = true)
                refrescarOcupacionSiFormularioAbierto()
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
                actualizarTarifas { it.copy(error = msg) }
                establecerFeedback(msg, isError = true)
            }
        }
    }

    fun descargarComprobantePdf(
        appContext: Context,
        tokenManager: TokenManager,
        reservaId: Int
    ) {
        val safeContext = appContext.applicationContext ?: appContext
        val nombre = "comprobante_reserva_$reservaId.pdf"
        descargarComprobantePdf(reservaId = reservaId) {
            descargarYAbrirPdf(
                context = safeContext,
                tokenManager = tokenManager,
                endpointRelativo = "reportes/residente/comprobante-reserva-pdf/$reservaId",
                nombreArchivo = nombre
            )
        }
    }

    fun descargarComprobantePdf(
        reservaId: Int,
        descarga: suspend () -> String?
    ) {
        val nombre = "comprobante_reserva_$reservaId.pdf"
        ejecutarDescargaPdf(nombreArchivo = nombre, descarga = descarga)
    }

    fun descargarReporteAdminPdf(
        appContext: Context,
        tokenManager: TokenManager
    ) {
        if (!esAdmin) return
        val safeContext = appContext.applicationContext ?: appContext
        val nombre = "reporte_alquileres.pdf"
        descargarReporteAdminPdf {
            descargarYAbrirPdf(
                context = safeContext,
                tokenManager = tokenManager,
                endpointRelativo = "reportes/admin/alquileres-pdf",
                nombreArchivo = nombre
            )
        }
    }

    fun descargarReporteAdminPdf(descarga: suspend () -> String?) {
        if (!esAdmin) return
        ejecutarDescargaPdf(nombreArchivo = "reporte_alquileres.pdf", descarga = descarga)
    }

    private fun ejecutarDescargaPdf(
        nombreArchivo: String,
        descarga: suspend () -> String?
    ) {
        val actual = _uiState.value
        val descargandoActualmente = when (actual) {
            is ReservasUiState.Success -> actual.descargandoPdf
            is ReservasUiState.Empty -> actual.descargandoPdf
            else -> return
        }
        if (descargandoActualmente || pdfJob?.isActive == true) return

        actualizarDescargandoPdf(true)
        val requestId = ++pdfRequestId
        pdfJob = viewModelScope.launch {
            val error = try {
                descarga()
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
                    is ReservasUiState.Success -> estado.copy(
                        descargandoPdf = false,
                        feedbackMessage = mensajeFeedback,
                        feedbackIsError = esErr
                    )
                    is ReservasUiState.Empty -> estado.copy(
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
                is ReservasUiState.Success -> actual.copy(
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                is ReservasUiState.Empty -> actual.copy(
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                else -> actual
            }
        }
    }

    fun limpiarAlCerrarSesion() {
        cancelarTodosLosJobs()
        _uiState.value = ReservasUiState.Loading
    }

    private fun refrescarOcupacionSiFormularioAbierto() {
        val form = extraerForm(_uiState.value)
        if (form.visible && esFechaIsoValida(form.fecha)) {
            consultarOcupacionInterna(
                fecha = form.fecha,
                excludeId = form.editingReservaId,
                autoseleccionarSiInvalido = false
            )
        }
    }

    private fun consultarOcupacionInterna(
        fecha: String,
        excludeId: Int?,
        autoseleccionarSiInvalido: Boolean
    ) {
        val fechaTrim = fecha.trim()
        if (fechaTrim.isBlank()) return
        ocupacionJob?.cancel()
        val requestId = ++ocupacionRequestId
        ocupacionJob = viewModelScope.launch {
            try {
                val ocupacion = repository.consultarOcupacion(fecha = fechaTrim, excludeId = excludeId)
                coroutineContext.ensureActive()
                if (!isActive || requestId != ocupacionRequestId) return@launch

                val config = obtenerConfigActual()
                val reservas = obtenerReservasActuales()
                actualizarForm { formActual ->
                    val actualizado = recalcularFranjasForm(
                        form = formActual.copy(
                            cargandoOcupacion = false,
                            ocupacionDia = ocupacion
                        ),
                        reservasLocales = reservas,
                        config = config
                    )
                    if (autoseleccionarSiInvalido) {
                        ajustarSeleccionInicialSiNecesario(actualizado)
                    } else {
                        actualizado
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive || requestId != ocupacionRequestId) return@launch
                if (esErrorNoAutorizado(e)) {
                    manejarNoAutorizado(extraerMensajeError(e))
                    return@launch
                }
                val config = obtenerConfigActual()
                val reservas = obtenerReservasActuales()
                actualizarForm { formActual ->
                    recalcularFranjasForm(
                        form = formActual.copy(
                            cargandoOcupacion = false,
                            ocupacionDia = null
                        ),
                        reservasLocales = reservas,
                        config = config
                    )
                }
            }
        }
    }

    private fun ajustarSeleccionInicialSiNecesario(form: ReservasFormState): ReservasFormState {
        val franjasMap = form.franjasPorHora
        val seleccionValida = form.slotsSeleccionados.isNotEmpty() &&
            form.slotsSeleccionados.all { h -> franjasMap[h]?.bloqueadaParaTipo == false }
        if (seleccionValida) return form

        val primeraLibre = form.franjas.firstOrNull { !it.bloqueadaParaTipo }?.hora
        return if (primeraLibre != null) {
            form.copy(
                slotsSeleccionados = setOf(primeraLibre),
                horaInicio = "%02d:00".format(primeraLibre),
                horaFin = "%02d:00".format(primeraLibre + 1)
            )
        } else {
            form.copy(
                slotsSeleccionados = emptySet(),
                horaInicio = "",
                horaFin = ""
            )
        }
    }

    private fun recalcularFranjasForm(
        form: ReservasFormState,
        reservasLocales: List<AlquilerDto>,
        config: ConfiguracionAlquilerDto
    ): ReservasFormState {
        val franjas = calcularDisponibilidadFranjas(
            fecha = form.fecha,
            ocupacionDia = form.ocupacionDia,
            reservasLocales = reservasLocales,
            config = config,
            tipoAlquiler = form.tipoAlquiler,
            cantidadSillasSolicitadas = form.cantidadSillasInt,
            editingReservaId = form.editingReservaId
        )
        return form.copy(franjas = franjas)
    }

    private fun manejarNoAutorizado(msg: String) {
        cancelarTodosLosJobs()
        _uiState.value = ReservasUiState.Error(
            message = msg,
            isUnauthorized = true
        )
        SessionEventBus.notifySessionExpired(msg)
        onUnauthorized(msg)
    }

    private fun cancelarTodosLosJobs() {
        loadRequestId++
        ocupacionRequestId++
        mutationRequestId++
        pdfRequestId++
        loadJob?.cancel()
        loadJob = null
        ocupacionJob?.cancel()
        ocupacionJob = null
        mutationJob?.cancel()
        mutationJob = null
        pdfJob?.cancel()
        pdfJob = null
    }

    private fun obtenerConfigActual(): ConfiguracionAlquilerDto {
        return when (val actual = _uiState.value) {
            is ReservasUiState.Success -> actual.config
            is ReservasUiState.Empty -> actual.config
            else -> ConfiguracionAlquilerDto()
        }
    }

    private fun obtenerReservasActuales(): List<AlquilerDto> {
        return (_uiState.value as? ReservasUiState.Success)?.reservas ?: emptyList()
    }

    private fun extraerForm(estado: ReservasUiState): ReservasFormState {
        return when (estado) {
            is ReservasUiState.Success -> estado.form
            is ReservasUiState.Empty -> estado.form
            else -> ReservasFormState()
        }
    }

    private fun extraerTarifas(estado: ReservasUiState): TarifasFormState {
        return when (estado) {
            is ReservasUiState.Success -> estado.tarifas
            is ReservasUiState.Empty -> estado.tarifas
            else -> TarifasFormState()
        }
    }

    private fun actualizarForm(transform: (ReservasFormState) -> ReservasFormState) {
        _uiState.update { actual ->
            when (actual) {
                is ReservasUiState.Success -> actual.copy(form = transform(actual.form))
                is ReservasUiState.Empty -> actual.copy(form = transform(actual.form))
                else -> actual
            }
        }
    }

    private fun actualizarTarifas(transform: (TarifasFormState) -> TarifasFormState) {
        _uiState.update { actual ->
            when (actual) {
                is ReservasUiState.Success -> actual.copy(tarifas = transform(actual.tarifas))
                is ReservasUiState.Empty -> actual.copy(tarifas = transform(actual.tarifas))
                else -> actual
            }
        }
    }

    private fun actualizarGuardando(valor: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is ReservasUiState.Success -> actual.copy(guardando = valor)
                is ReservasUiState.Empty -> actual.copy(guardando = valor)
                else -> actual
            }
        }
    }

    private fun actualizarSubiendoComprobante(reservaId: Int?) {
        _uiState.update { actual ->
            if (actual is ReservasUiState.Success) {
                actual.copy(subiendoComprobanteReservaId = reservaId)
            } else {
                actual
            }
        }
    }

    private fun actualizarDescargandoPdf(valor: Boolean) {
        _uiState.update { actual ->
            when (actual) {
                is ReservasUiState.Success -> actual.copy(
                    descargandoPdf = valor,
                    feedbackMessage = null,
                    feedbackIsError = false
                )
                is ReservasUiState.Empty -> actual.copy(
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
                is ReservasUiState.Success -> actual.copy(
                    feedbackMessage = message,
                    feedbackIsError = isError
                )
                is ReservasUiState.Empty -> actual.copy(
                    feedbackMessage = message,
                    feedbackIsError = isError
                )
                else -> actual
            }
        }
    }
}

class ReservasViewModelFactory(
    private val repository: ReservasRepository,
    private val esAdmin: Boolean,
    private val onUnauthorized: (String) -> Unit = {}
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReservasViewModel::class.java)) {
            return ReservasViewModel(repository, esAdmin, onUnauthorized) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
