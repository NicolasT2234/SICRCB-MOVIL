package com.example.sicrcb.data.repository

import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.ActividadRecienteDto
import com.example.sicrcb.data.remote.models.AlquilerDto
import com.example.sicrcb.data.remote.models.DashboardAdminResponse
import com.example.sicrcb.data.remote.models.DashboardResidenteResponse
import com.example.sicrcb.data.remote.models.NoticiaDto
import com.example.sicrcb.data.remote.models.NotificacionResidenteDto

interface DashboardRepository {
    suspend fun obtenerDashboardAdmin(): DashboardAdminResponse
    suspend fun obtenerDashboardResidente(): DashboardResidenteResponse
    suspend fun cerrarSesionRemota()
}

class RemoteDashboardRepository(
    private val apiService: ApiService
) : DashboardRepository {

    override suspend fun obtenerDashboardAdmin(): DashboardAdminResponse {
        return apiService.obtenerEstadisticasAdmin()
    }

    override suspend fun obtenerDashboardResidente(): DashboardResidenteResponse {
        return apiService.obtenerDashboardResidente()
    }

    override suspend fun cerrarSesionRemota() {
        runCatching { apiService.logout() }
    }
}

data class AdminDashboardUiModel(
    val alquileresActivos: Int,
    val multasPendientes: Int,
    val pqrsPendientes: Int,
    val totalPropietarios: Int,
    val apiOk: Boolean,
    val dbOk: Boolean,
    val latenciaMs: Int,
    val actividadReciente: List<ActividadRecienteDto>,
    val estaVacio: Boolean
)

data class ResidenteDashboardUiModel(
    val nombrePropietario: String,
    val apartamento: String,
    val alDia: Boolean,
    val multasPendientes: Int,
    val multasResueltas: Int,
    val reservasActivas: Int,
    val pqrsActivas: Int,
    val noticiasActivas: Int,
    val notificaciones: List<NotificacionResidenteDto>,
    val proximasReservas: List<AlquilerDto>,
    val ultimasNoticias: List<NoticiaDto>,
    val estaVacio: Boolean
)

fun mapAdminDashboardUiModel(response: DashboardAdminResponse): AdminDashboardUiModel {
    val metricas = response.metricasSeguras
    val sistema = response.sistemaSeguro
    val actividad = response.actividadSegura
    val sinIndicadores = metricas.alquileresActivosSeguro == 0 &&
        metricas.multasPendientesSeguro == 0 &&
        metricas.pqrsPendientesSeguro == 0 &&
        metricas.totalPropietariosSeguro == 0 &&
        actividad.isEmpty()

    return AdminDashboardUiModel(
        alquileresActivos = metricas.alquileresActivosSeguro,
        multasPendientes = metricas.multasPendientesSeguro,
        pqrsPendientes = metricas.pqrsPendientesSeguro,
        totalPropietarios = metricas.totalPropietariosSeguro,
        apiOk = sistema.apiOkSeguro,
        dbOk = sistema.dbOkSeguro,
        latenciaMs = sistema.latenciaSegura,
        actividadReciente = actividad,
        estaVacio = sinIndicadores
    )
}

fun mapResidenteDashboardUiModel(response: DashboardResidenteResponse): ResidenteDashboardUiModel {
    val prop = response.propietarioSeguro
    val metricas = response.metricasSeguras
    val notificaciones = response.notificacionesSeguras
    val reservas = response.reservasSeguras
    val noticias = response.noticiasSeguras
    val sinMovimientos = metricas.multasPendientesSeguro == 0 &&
        metricas.reservasActivasSeguro == 0 &&
        metricas.pqrsActivasSeguro == 0 &&
        metricas.noticiasActivasSeguro == 0 &&
        notificaciones.isEmpty() &&
        reservas.isEmpty() &&
        noticias.isEmpty()

    return ResidenteDashboardUiModel(
        nombrePropietario = prop.nombreSeguro,
        apartamento = prop.apartamentoSeguro,
        alDia = prop.alDiaSeguro,
        multasPendientes = metricas.multasPendientesSeguro,
        multasResueltas = metricas.multasResueltasSeguro,
        reservasActivas = metricas.reservasActivasSeguro,
        pqrsActivas = metricas.pqrsActivasSeguro,
        noticiasActivas = metricas.noticiasActivasSeguro,
        notificaciones = notificaciones,
        proximasReservas = reservas,
        ultimasNoticias = noticias,
        estaVacio = sinMovimientos
    )
}

fun filtrarActividadAdmin(
    actividad: List<ActividadRecienteDto>,
    filtro: String
): List<ActividadRecienteDto> {
    val clave = filtro.trim().lowercase()
    if (clave.isEmpty() || clave == "todos") return actividad
    return actividad.filter { item ->
        val tipo = item.tipoSeguro.lowercase()
        val titulo = item.tituloSeguro.lowercase()
        when (clave) {
            "multas" -> tipo.contains("multa") || titulo.contains("multa") || titulo.contains("sanción")
            "pqrs" -> tipo.contains("pqr") || titulo.contains("pqr")
            "alquileres" -> tipo.contains("alquiler") || tipo.contains("reserva") ||
                titulo.contains("alquiler") || titulo.contains("reserva")
            "usuarios" -> tipo.contains("usuario") || tipo.contains("residente") ||
                tipo.contains("propietario") || titulo.contains("usuario")
            else -> tipo.contains(clave) || titulo.contains(clave)
        }
    }
}

fun filtrarNotificacionesResidente(
    notificaciones: List<NotificacionResidenteDto>,
    soloUrgentes: Boolean
): List<NotificacionResidenteDto> {
    if (!soloUrgentes) return notificaciones
    return notificaciones.filter { it.urgenciaSegura.equals("urgente", ignoreCase = true) }
}
