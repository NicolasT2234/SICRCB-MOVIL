package com.example.sicrcb.data.repository

import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.ActualizarPqrsRequest
import com.example.sicrcb.data.remote.models.ApartamentoDto
import com.example.sicrcb.data.remote.models.CrearPqrsRequest
import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.remote.models.PqrsDto
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody

interface PqrsRepository {
    suspend fun listarPqrs(esAdmin: Boolean): List<PqrsDto>
    suspend fun obtenerMiApartamento(): MiApartamentoDto?
    suspend fun listarApartamentos(): List<ApartamentoDto>
    suspend fun crearPqrs(request: CrearPqrsRequest): OperacionResponse
    suspend fun crearPqrsConEvidencia(
        request: CrearPqrsRequest,
        evidencia: ArchivoAdjunto?
    ): OperacionResponse = crearPqrs(request)
    suspend fun actualizarPqrs(id: Int, request: ActualizarPqrsRequest): OperacionResponse
    suspend fun eliminarPqrs(id: Int): OperacionResponse
}

class RemotePqrsRepository(
    private val apiService: ApiService
) : PqrsRepository {

    override suspend fun listarPqrs(esAdmin: Boolean): List<PqrsDto> {
        return if (esAdmin) {
            apiService.listarTodasPqrs()
        } else {
            apiService.listarMisPqrs()
        }
    }

    override suspend fun obtenerMiApartamento(): MiApartamentoDto? {
        return apiService.obtenerMiApartamentoPqrs().apartamento
    }

    override suspend fun listarApartamentos(): List<ApartamentoDto> {
        return apiService.listarApartamentos()
    }

    override suspend fun crearPqrs(request: CrearPqrsRequest): OperacionResponse {
        return apiService.crearPqrs(request)
    }

    override suspend fun crearPqrsConEvidencia(
        request: CrearPqrsRequest,
        evidencia: ArchivoAdjunto?
    ): OperacionResponse {
        if (evidencia == null) {
            return apiService.crearPqrs(request)
        }
        val textMediaType = "text/plain".toMediaTypeOrNull()
        val descripcionBody = request.descripcion.toRequestBody(textMediaType)
        val tipoBody = request.tipo.toRequestBody(textMediaType)
        val idApartamentoBody = request.idApartamento?.toString()?.toRequestBody(textMediaType)
        val evidenciaPart = construirMultipartAdjunto("evidencia", evidencia)
        return apiService.crearPqrsMultipart(
            descripcion = descripcionBody,
            tipo = tipoBody,
            idApartamento = idApartamentoBody,
            evidencia = evidenciaPart
        )
    }

    override suspend fun actualizarPqrs(id: Int, request: ActualizarPqrsRequest): OperacionResponse {
        return apiService.actualizarPqrs(id = id, request = request)
    }

    override suspend fun eliminarPqrs(id: Int): OperacionResponse {
        return apiService.eliminarPqrs(id = id)
    }
}
