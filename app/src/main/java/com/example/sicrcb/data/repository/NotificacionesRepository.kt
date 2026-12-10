package com.example.sicrcb.data.repository

import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.NotificacionesCentroResponse
import com.example.sicrcb.data.remote.models.OperacionResponse

interface NotificacionesRepository {
    suspend fun listarNotificaciones(): NotificacionesCentroResponse
    suspend fun marcarLeida(id: Int): OperacionResponse
    suspend fun marcarTodasLeidas(): OperacionResponse
}

class RemoteNotificacionesRepository(
    private val apiService: ApiService
) : NotificacionesRepository {

    override suspend fun listarNotificaciones(): NotificacionesCentroResponse {
        return apiService.listarNotificaciones()
    }

    override suspend fun marcarLeida(id: Int): OperacionResponse {
        return apiService.marcarNotificacionLeida(id)
    }

    override suspend fun marcarTodasLeidas(): OperacionResponse {
        return apiService.marcarTodasNotificacionesLeidas()
    }
}
