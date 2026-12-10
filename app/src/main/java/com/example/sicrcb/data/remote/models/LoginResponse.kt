package com.example.sicrcb.data.remote.models

import com.google.gson.annotations.SerializedName

/**
 * Respuesta de POST /api/auth/login en sicrcb-api-gateway.
 * Todos los campos son anulables con getters seguros para evitar NullPointerException en Gson.
 */
data class LoginResponse(
    @SerializedName("user") val user: UserData? = null,
    @SerializedName("token") val token: String? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("error") val error: String? = null
)

data class UserData(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("email") val email: String? = "",
    @SerializedName("rol") val rol: String? = "Residente",
    @SerializedName("nombre") val nombre: String? = "",
    @SerializedName("apellido") val apellido: String? = ""
) {
    val idSeguro: Int
        get() = id ?: 0

    val emailSeguro: String
        get() = email ?: ""

    val rolSeguro: String
        get() = rol?.takeIf { it.isNotBlank() } ?: "Residente"

    val nombreSeguro: String
        get() = nombre ?: ""

    val apellidoSeguro: String
        get() = apellido ?: ""

    val nombreCompleto: String
        get() = "${nombre ?: ""} ${apellido ?: ""}".trim().ifEmpty { emailSeguro.ifEmpty { "Usuario SICRCB" } }

    val esAdministrador: Boolean
        get() = rolSeguro.contains("Admin", ignoreCase = true)
}