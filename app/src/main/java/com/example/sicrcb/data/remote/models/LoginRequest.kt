package com.example.sicrcb.data.remote.models

import com.google.gson.annotations.SerializedName

/**
 * Cuerpo de petición para POST /api/auth/login en sicrcb-api-gateway
 */
data class LoginRequest(
    @SerializedName("email") val email: String,
    @SerializedName("contraseña") val contraseña: String
)
