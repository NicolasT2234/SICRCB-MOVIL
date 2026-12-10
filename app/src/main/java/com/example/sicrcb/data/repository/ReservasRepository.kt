package com.example.sicrcb.data.repository

import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.ActualizarAlquilerRequest
import com.example.sicrcb.data.remote.models.ActualizarConfiguracionAlquilerRequest
import com.example.sicrcb.data.remote.models.ActualizarEstadoAlquilerRequest
import com.example.sicrcb.data.remote.models.AlquilerDto
import com.example.sicrcb.data.remote.models.ConfiguracionAlquilerDto
import com.example.sicrcb.data.remote.models.CrearAlquilerRequest
import com.example.sicrcb.data.remote.models.OcupacionAlquilerDto
import com.example.sicrcb.data.remote.models.OperacionResponse

interface ReservasRepository {
    suspend fun obtenerConfiguracion(): ConfiguracionAlquilerDto
    suspend fun consultarOcupacion(fecha: String, excludeId: Int? = null): OcupacionAlquilerDto
    suspend fun listarReservas(esAdmin: Boolean): List<AlquilerDto>
    suspend fun crearReserva(request: CrearAlquilerRequest): OperacionResponse
    suspend fun reprogramarReserva(id: Int, request: ActualizarAlquilerRequest): OperacionResponse
    suspend fun cambiarEstadoReserva(id: Int, estado: String): OperacionResponse
    suspend fun cancelarReserva(id: Int): OperacionResponse
    suspend fun actualizarConfiguracion(request: ActualizarConfiguracionAlquilerRequest): OperacionResponse
    suspend fun subirComprobanteReserva(id: Int, comprobante: ArchivoAdjunto): OperacionResponse {
        throw UnsupportedOperationException("subirComprobanteReserva no implementado")
    }
}

class RemoteReservasRepository(
    private val apiService: ApiService
) : ReservasRepository {

    override suspend fun obtenerConfiguracion(): ConfiguracionAlquilerDto {
        return apiService.obtenerConfiguracionAlquiler()
    }

    override suspend fun consultarOcupacion(fecha: String, excludeId: Int?): OcupacionAlquilerDto {
        return apiService.consultarOcupacionAlquiler(fecha = fecha, excludeId = excludeId)
    }

    override suspend fun listarReservas(esAdmin: Boolean): List<AlquilerDto> {
        return if (esAdmin) {
            apiService.listarTodosAlquileres()
        } else {
            apiService.listarMisAlquileres()
        }
    }

    override suspend fun crearReserva(request: CrearAlquilerRequest): OperacionResponse {
        return apiService.crearAlquiler(request)
    }

    override suspend fun reprogramarReserva(id: Int, request: ActualizarAlquilerRequest): OperacionResponse {
        return apiService.actualizarAlquiler(id = id, request = request)
    }

    override suspend fun cambiarEstadoReserva(id: Int, estado: String): OperacionResponse {
        return apiService.actualizarEstadoAlquiler(
            id = id,
            request = ActualizarEstadoAlquilerRequest(estado = estado)
        )
    }

    override suspend fun cancelarReserva(id: Int): OperacionResponse {
        return apiService.cancelarAlquiler(id = id)
    }

    override suspend fun actualizarConfiguracion(request: ActualizarConfiguracionAlquilerRequest): OperacionResponse {
        return apiService.actualizarConfiguracionAlquiler(request)
    }

    override suspend fun subirComprobanteReserva(id: Int, comprobante: ArchivoAdjunto): OperacionResponse {
        return apiService.subirComprobanteAlquiler(
            id = id,
            comprobante = construirMultipartAdjunto("comprobante", comprobante)
        )
    }
}
