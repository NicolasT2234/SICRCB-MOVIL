package com.example.sicrcb.data.repository

import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.ActualizarPerfilRequest
import com.example.sicrcb.data.remote.models.CambiarPasswordRequest
import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.remote.models.PerfilUsuarioDto
import com.example.sicrcb.ui.screens.esErrorNoAutorizado
import kotlinx.coroutines.CancellationException

interface PerfilRepository {
    suspend fun obtenerMiPerfil(): PerfilUsuarioDto
    suspend fun obtenerMiApartamento(): MiApartamentoDto?
    suspend fun actualizarDatosBasicos(nombres: String, apellidos: String): PerfilUsuarioDto
    suspend fun cambiarPassword(passwordActual: String, nuevaPassword: String): OperacionResponse
}

class RemotePerfilRepository(
    private val apiService: ApiService
) : PerfilRepository {

    override suspend fun obtenerMiPerfil(): PerfilUsuarioDto {
        return apiService.obtenerMiPerfil()
    }

    override suspend fun obtenerMiApartamento(): MiApartamentoDto? {
        return try {
            apiService.obtenerMiApartamentoPqrs().apartamento
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (esErrorNoAutorizado(e)) {
                throw e
            }
            null
        }
    }

    override suspend fun actualizarDatosBasicos(
        nombres: String,
        apellidos: String
    ): PerfilUsuarioDto {
        return apiService.actualizarMiPerfil(
            ActualizarPerfilRequest(
                nombres = nombres.trim(),
                apellidos = apellidos.trim(),
                contraseña = null
            )
        )
    }

    override suspend fun cambiarPassword(
        passwordActual: String,
        nuevaPassword: String
    ): OperacionResponse {
        return apiService.cambiarMiPassword(
            CambiarPasswordRequest(
                passwordActual = passwordActual,
                nuevaPassword = nuevaPassword
            )
        )
    }
}
