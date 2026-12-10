package com.example.sicrcb

import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.remote.models.RestablecerPasswordRequest
import com.example.sicrcb.data.remote.models.SolicitarRecuperacionRequest
import com.example.sicrcb.ui.screens.esErrorDeEnlaceRecuperacion
import com.example.sicrcb.ui.screens.extractResetToken
import com.example.sicrcb.ui.screens.extraerMensajeError
import com.example.sicrcb.ui.screens.parseBackendErrorBody
import com.example.sicrcb.ui.screens.validarEmailRecuperacion
import com.example.sicrcb.ui.screens.validarNuevaPasswordRecuperacion
import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

class PasswordRecoveryTest {

    private val gson = Gson()
    private val jsonMediaType = "application/json".toMediaType()

    @Test
    fun extractResetTokenDesdeUrlCompletaYConParametros() {
        assertEquals(
            "abc.def.ghi",
            extractResetToken("https://sicrcb.dpdns.org/restablecer-password?token=abc.def.ghi")
        )
        assertEquals(
            "xyz123",
            extractResetToken("https://sicrcb.dpdns.org/restablecer-password?origen=email&token=xyz123&exp=30#top")
        )
    }

    @Test
    fun extractResetTokenDecodificaUrlEncodingYRechazaUrlSinToken() {
        assertEquals(
            "abc+def/123=",
            extractResetToken("https://sicrcb.dpdns.org/restablecer-password?token=abc%2Bdef%2F123%3D")
        )
        assertNull(extractResetToken("https://sicrcb.dpdns.org/restablecer-password"))
        assertNull(extractResetToken("https://sicrcb.dpdns.org/restablecer-password?foo=bar"))
        assertNull(extractResetToken("/restablecer-password?token="))
    }

    @Test
    fun extractResetTokenParcialManualYConEspacios() {
        assertEquals("tok_manual_1", extractResetToken("token=tok_manual_1&foo=bar#sec"))
        assertEquals("jwt.token.manual", extractResetToken("  jwt.token.manual  "))
        assertNull(extractResetToken(null))
        assertNull(extractResetToken("   "))
        assertNull(extractResetToken("token con espacios"))
    }

    @Test
    fun validarEmailRecuperacionCasos() {
        assertEquals("Ingresa tu correo electrónico", validarEmailRecuperacion(""))
        assertEquals("Ingresa tu correo electrónico", validarEmailRecuperacion("   "))
        assertNotNull(validarEmailRecuperacion("correo_invalido"))
        assertNotNull(validarEmailRecuperacion("usuario@dominio"))
        assertNull(validarEmailRecuperacion("  residente@sicrcb.com  "))
    }

    @Test
    fun validarNuevaPasswordRecuperacionCasos() {
        assertNotNull(validarNuevaPasswordRecuperacion("", ""))
        assertNotNull(validarNuevaPasswordRecuperacion("      ", "      "))
        assertNotNull(validarNuevaPasswordRecuperacion(" 123456", " 123456"))
        assertNotNull(validarNuevaPasswordRecuperacion("123456 ", "123456 "))
        assertNotNull(validarNuevaPasswordRecuperacion("12345", "12345"))
        assertNotNull(validarNuevaPasswordRecuperacion("123456", "654321"))
        assertNull(validarNuevaPasswordRecuperacion("ClaveSegura123", "ClaveSegura123"))
    }

    @Test
    fun parseBackendErrorBodyYExtraerMensajeErrorCubrenAmbosFormatos() {
        val bodyValidacionUno = """{"errors":[{"msg":"El correo es obligatorio"}]}"""
        val exc400Validacion = HttpException(
            Response.error<Any>(400, bodyValidacionUno.toResponseBody(jsonMediaType))
        )
        assertEquals("El correo es obligatorio", extraerMensajeError(exc400Validacion))

        val bodyValidacionMultiple = """{
            "errors":[
                {"msg":"Token requerido"},
                {"msg":"La contraseña debe tener mínimo 6 caracteres"}
            ]
        }"""
        val exc400Multiple = HttpException(
            Response.error<Any>(400, bodyValidacionMultiple.toResponseBody(jsonMediaType))
        )
        assertEquals(
            "Token requerido\nLa contraseña debe tener mínimo 6 caracteres",
            extraerMensajeError(exc400Multiple)
        )

        val exc404 = HttpException(
            Response.error<Any>(404, """{"error":"Token inválido o expirado"}""".toResponseBody(jsonMediaType))
        )
        assertEquals("Token inválido o expirado", extraerMensajeError(exc404))

        val exc500 = HttpException(
            Response.error<Any>(500, """{"error":"Error interno al restablecer"}""".toResponseBody(jsonMediaType))
        )
        assertEquals("Error interno al restablecer", extraerMensajeError(exc500))
    }

    @Test
    fun extraerMensajeErrorManejaErrorNullOVacioYErroresDeRedSinPuerto5000() {
        val excErrorNullConErrors = HttpException(
            Response.error<Any>(
                400,
                """{"error":null,"errors":[{"msg":"La nuevaPassword debe tener al menos 6 caracteres"}]}"""
                    .toResponseBody(jsonMediaType)
            )
        )
        val msgNull = extraerMensajeError(excErrorNullConErrors)
        assertFalse(msgNull.equals("null", ignoreCase = true))
        assertEquals("La nuevaPassword debe tener al menos 6 caracteres", msgNull)

        val excErrorVacio = HttpException(
            Response.error<Any>(404, """{"error":""}""".toResponseBody(jsonMediaType))
        )
        assertEquals("Error del servidor (Código 404)", extraerMensajeError(excErrorVacio))
        assertNull(parseBackendErrorBody("""{"error":"   "}"""))

        val msgIo = extraerMensajeError(IOException("Connection reset"))
        assertTrue(msgIo.contains("conexión", ignoreCase = true))
        assertFalse(msgIo.contains("5000"))

        val msgTimeout = extraerMensajeError(SocketTimeoutException("timeout"))
        assertTrue(msgTimeout.contains("conexión", ignoreCase = true))
        assertFalse(msgTimeout.contains("5000"))

        assertEquals("algo inesperado", extraerMensajeError(RuntimeException("algo inesperado")))
    }

    @Test
    fun operacionResponseErrorSeguroYSerializacionDtos() {
        assertEquals("Token expirado", OperacionResponse(error = "  Token expirado  ").errorSeguro)
        assertNull(OperacionResponse(error = "   ").errorSeguro)
        assertNull(OperacionResponse(error = null).errorSeguro)

        val req1Json = gson.fromJson(
            gson.toJson(SolicitarRecuperacionRequest("usuario@sicrcb.org")),
            JsonObject::class.java
        )
        assertEquals("usuario@sicrcb.org", req1Json.get("email").asString)

        val req2Json = gson.fromJson(
            gson.toJson(RestablecerPasswordRequest(token = "jwt123", nuevaPassword = "Password123")),
            JsonObject::class.java
        )
        assertEquals("jwt123", req2Json.get("token").asString)
        assertEquals("Password123", req2Json.get("nuevaPassword").asString)
    }

    @Test
    fun esErrorDeEnlaceRecuperacionDetectaTokensOEnlacesExpiradosEInvalidos() {
        assertTrue(esErrorDeEnlaceRecuperacion("Token inválido o expirado"))
        assertTrue(esErrorDeEnlaceRecuperacion("El enlace ya fue utilizado o ha caducado"))
        assertTrue(esErrorDeEnlaceRecuperacion("JWT expired"))
        assertTrue(esErrorDeEnlaceRecuperacion("El código de recuperación está vencido"))

        assertFalse(esErrorDeEnlaceRecuperacion(null))
        assertFalse(esErrorDeEnlaceRecuperacion("   "))
        assertFalse(esErrorDeEnlaceRecuperacion("La nueva contraseña debe tener mínimo 6 caracteres"))
        assertFalse(esErrorDeEnlaceRecuperacion("No hay conexión con el servidor"))
    }
}
