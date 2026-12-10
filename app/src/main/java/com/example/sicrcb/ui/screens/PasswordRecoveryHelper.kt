package com.example.sicrcb.ui.screens

import com.google.gson.Gson
import com.google.gson.JsonElement
import java.net.URI
import java.net.URLDecoder

private val ERROR_BODY_GSON = Gson()

private val EMAIL_RECUPERACION_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

/**
 * Valida el correo ingresado en el paso 1 de recuperación de contraseña.
 * Devuelve null si es válido o el mensaje de error a mostrar.
 */
fun validarEmailRecuperacion(email: String): String? {
    val limpio = email.trim()
    if (limpio.isEmpty()) {
        return "Ingresa tu correo electrónico"
    }
    if (!EMAIL_RECUPERACION_REGEX.matches(limpio)) {
        return "Ingresa un correo electrónico válido."
    }
    return null
}

private fun decodeTokenValue(value: String): String? {
    val decoded = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    return decoded.trim().takeIf { it.isNotEmpty() }
}

private fun extractTokenFromQuery(query: String?): String? {
    if (query.isNullOrBlank()) return null
    for (param in query.split("&")) {
        val separatorIndex = param.indexOf('=')
        if (separatorIndex <= 0) continue
        val key = param.substring(0, separatorIndex).trim()
        if (key == "token") {
            val rawValue = param.substring(separatorIndex + 1).substringBefore("#")
            return decodeTokenValue(rawValue)
        }
    }
    return null
}

/**
 * Extrae el token de recuperación desde un deep link completo, un fragmento de query
 * `token=...`, o un token plano ingresado manualmente.
 */
fun extractResetToken(rawInput: String?): String? {
    val raw = rawInput?.trim().orEmpty()
    if (raw.isEmpty()) return null

    if (raw.contains("://") || raw.startsWith("/")) {
        val uriQuery = runCatching { URI(raw).rawQuery }.getOrNull()
        val fromUri = extractTokenFromQuery(uriQuery)
        if (fromUri != null) return fromUri

        if (raw.contains("?")) {
            val fallbackQuery = raw.substringAfter("?").substringBefore("#")
            return extractTokenFromQuery(fallbackQuery)
        }
        return null
    }

    if (raw.contains("token=")) {
        val rawValue = raw.substringAfter("token=").substringBefore("&").substringBefore("#")
        return decodeTokenValue(rawValue)
    }

    if (raw.any { it.isWhitespace() }) {
        return null
    }
    return raw
}

/**
 * Valida la nueva contraseña y su confirmación en el paso 2 de recuperación.
 * Rechaza espacios extremos para evitar inconsistencias con el `.trim()` del login.
 */
fun validarNuevaPasswordRecuperacion(nueva: String, confirmar: String): String? {
    if (nueva.isBlank()) {
        return "Ingresa la nueva contraseña."
    }
    if (nueva != nueva.trim()) {
        return "La contraseña no puede tener espacios al inicio o al final."
    }
    if (nueva.length < 6) {
        return "La nueva contraseña debe tener mínimo 6 caracteres."
    }
    if (nueva != confirmar) {
        return "Las contraseñas no coinciden."
    }
    return null
}

/**
 * Parsea respuestas de error del backend en formato `{ "error": "..." }`,
 * `{ "errors": [{ "msg": "..." }] }`, `{ "message": "..." }` o `{ "mensaje": "..." }`.
 */
fun parseBackendErrorBody(errorBody: String?): String? {
    if (errorBody.isNullOrBlank()) return null
    val element = runCatching { ERROR_BODY_GSON.fromJson(errorBody, JsonElement::class.java) }.getOrNull()
        ?: return null
    if (!element.isJsonObject) return null
    val obj = element.asJsonObject

    fun readNonBlankString(memberName: String): String? {
        if (!obj.has(memberName)) return null
        val member = obj.get(memberName)
        if (member == null || member.isJsonNull || !member.isJsonPrimitive) return null
        return member.asString.trim().takeIf { it.isNotEmpty() }
    }

    readNonBlankString("error")?.let { return it }

    if (obj.has("errors")) {
        val errorsElement = obj.get("errors")
        if (errorsElement != null && errorsElement.isJsonArray) {
            val messages = errorsElement.asJsonArray
                .mapNotNull { item ->
                    if (item != null && item.isJsonObject) {
                        val msgEl = item.asJsonObject.get("msg")
                        if (msgEl != null && !msgEl.isJsonNull && msgEl.isJsonPrimitive) {
                            msgEl.asString.trim().takeIf { it.isNotEmpty() }
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                }
                .distinct()
            if (messages.isNotEmpty()) {
                return messages.joinToString("\n")
            }
        }
    }

    readNonBlankString("message")?.let { return it }
    readNonBlankString("mensaje")?.let { return it }

    return null
}

/**
 * Determina si el mensaje de error del backend indica que el token o enlace de
 * recuperación expiró o es inválido, para ofrecer solicitar un nuevo enlace.
 */
fun esErrorDeEnlaceRecuperacion(mensajeError: String?): Boolean {
    val texto = mensajeError?.trim()?.lowercase().orEmpty()
    if (texto.isEmpty()) return false
    return listOf(
        "token",
        "enlace",
        "expir",
        "vencid",
        "inválid",
        "invalid",
        "caduc",
        "utilizad",
        "usado"
    ).any { texto.contains(it) }
}

