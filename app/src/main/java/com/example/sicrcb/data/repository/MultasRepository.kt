package com.example.sicrcb.data.repository

import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.ActualizarMultaRequest
import com.example.sicrcb.data.remote.models.ActualizarTipoMultaRequest
import com.example.sicrcb.data.remote.models.ApartamentoDto
import com.example.sicrcb.data.remote.models.CrearMultaRequest
import com.example.sicrcb.data.remote.models.CrearTipoMultaRequest
import com.example.sicrcb.data.remote.models.MultaDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.remote.models.TipoMultaDto

interface MultasRepository {
    suspend fun listarMultas(esAdmin: Boolean): List<MultaDto>
    suspend fun listarTiposMulta(): List<TipoMultaDto>
    suspend fun listarApartamentos(): List<ApartamentoDto>
    suspend fun crearMulta(request: CrearMultaRequest): OperacionResponse
    suspend fun actualizarMulta(id: Int, request: ActualizarMultaRequest): OperacionResponse
    suspend fun eliminarMulta(id: Int): OperacionResponse
    suspend fun crearTipoMulta(request: CrearTipoMultaRequest): OperacionResponse
    suspend fun actualizarTipoMulta(id: Int, request: ActualizarTipoMultaRequest): OperacionResponse
    suspend fun subirComprobanteMulta(id: Int, comprobante: ArchivoAdjunto): OperacionResponse {
        throw UnsupportedOperationException("subirComprobanteMulta no implementado")
    }
}

class RemoteMultasRepository(
    private val apiService: ApiService
) : MultasRepository {

    override suspend fun listarMultas(esAdmin: Boolean): List<MultaDto> {
        return if (esAdmin) {
            apiService.listarTodasMultas()
        } else {
            apiService.listarMisMultas()
        }
    }

    override suspend fun listarTiposMulta(): List<TipoMultaDto> {
        return apiService.listarTiposMulta()
    }

    override suspend fun listarApartamentos(): List<ApartamentoDto> {
        return apiService.listarApartamentos()
    }

    override suspend fun crearMulta(request: CrearMultaRequest): OperacionResponse {
        return apiService.crearMulta(request)
    }

    override suspend fun actualizarMulta(id: Int, request: ActualizarMultaRequest): OperacionResponse {
        return apiService.actualizarMulta(id = id, request = request)
    }

    override suspend fun eliminarMulta(id: Int): OperacionResponse {
        return apiService.eliminarMulta(id = id)
    }

    override suspend fun crearTipoMulta(request: CrearTipoMultaRequest): OperacionResponse {
        return apiService.crearTipoMulta(request)
    }

    override suspend fun actualizarTipoMulta(id: Int, request: ActualizarTipoMultaRequest): OperacionResponse {
        return apiService.actualizarTipoMulta(id = id, request = request)
    }

    override suspend fun subirComprobanteMulta(id: Int, comprobante: ArchivoAdjunto): OperacionResponse {
        return apiService.subirComprobanteMulta(
            id = id,
            comprobante = construirMultipartAdjunto("comprobante", comprobante)
        )
    }
}
