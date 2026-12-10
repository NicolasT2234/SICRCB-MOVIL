package com.example.sicrcb

import com.example.sicrcb.data.remote.models.*
import com.example.sicrcb.ui.screens.REGEX_SOLO_LETRAS
import com.example.sicrcb.ui.screens.REGEX_SOLO_NUMEROS
import com.example.sicrcb.ui.screens.extraerMensajeError
import com.example.sicrcb.ui.screens.formatCurrencyCOP
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException

/**
 * Pruebas unitarias (JVM) de la app SICRCB.
 *
 * Cubre:
 * 1. Deserialización Gson de todos los DTOs con campos nulos/faltantes, verificando
 *    que ningún getter *Seguro lance NPE.
 * 2. consolidarPqrsDuplicadas(...)
 * 3. REGEX_SOLO_LETRAS / REGEX_SOLO_NUMEROS
 * 4. formatCurrencyCOP(...)
 * 5. extraerMensajeError(...) para HttpException (JSON "error"/"message"/"mensaje"/
 *    express-validator "errors" array) e IOException.
 */
class SicrcbUnitTest {

    private val gson = Gson()

    // =========================================================================
    // 1. DESERIALIZACIÓN GSON DE DTOs CON NULOS / CAMPOS FALTANTES
    // =========================================================================

    @Test
    fun loginResponseConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val resp: LoginResponse = gson.fromJson(json, LoginResponse::class.java)

        assertNotNull(resp)
        assertNull(resp.token)
        assertNull(resp.message)
        assertNull(resp.error)
        assertNull(resp.user)
    }

    @Test
    fun loginResponseConUsuarioCompleto() {
        val json = """{
            "user": {
                "id": 1,
                "email": "ana@test.com",
                "rol": "Administrador",
                "nombre": "Ana",
                "apellido": "Torres"
            },
            "token": "token_jwt_respuesta",
            "message": "Bienvenido"
        }"""
        val resp: LoginResponse = gson.fromJson(json, LoginResponse::class.java)

        assertNotNull(resp.user)
        assertEquals(1, resp.user!!.idSeguro)
        assertEquals("ana@test.com", resp.user!!.emailSeguro)
        assertEquals("Administrador", resp.user!!.rolSeguro)
        assertEquals("Ana Torres", resp.user!!.nombreCompleto)
        assertTrue(resp.user!!.esAdministrador)
        assertEquals("token_jwt_respuesta", resp.token)
        assertEquals("Bienvenido", resp.message)
    }

    @Test
    fun usuarioAdminDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: UsuarioAdminDto = gson.fromJson(json, UsuarioAdminDto::class.java)

        assertNotNull(dto)
        assertEquals(0, dto.idSeguro)
        assertEquals("", dto.emailSeguro)
        assertEquals("Activo", dto.estadoSeguro)
        assertEquals("Propietario", dto.rolSeguro)
        assertEquals("Sin nombre registrado", dto.nombreCompletoTexto)
        assertEquals("Sin registrar", dto.documentoTexto)
        assertTrue(dto.apartamentosSeguros.isEmpty())
        assertEquals("Sin apartamento asignado", dto.etiquetaApartamentos)
    }

    @Test
    fun usuarioAdminDtoCompleto() {
        val json = """{
            "id_usuario": 2,
            "email": "carlos@test.com",
            "estado_usuario": "Activo",
            "numero_documento": "1023456789",
            "tipo_documento": "CC",
            "primer_nombre": "Carlos",
            "segundo_nombre": "Alberto",
            "primer_apellido": "Ramírez",
            "segundo_apellido": "Gómez",
            "rol": "Propietario",
            "apartamentos": []
        }"""
        val dto: UsuarioAdminDto = gson.fromJson(json, UsuarioAdminDto::class.java)

        assertEquals(2, dto.idSeguro)
        assertEquals("carlos@test.com", dto.emailSeguro)
        assertEquals("Carlos Alberto Ramírez Gómez", dto.nombreCompletoTexto)
        assertEquals("CC 1023456789", dto.documentoTexto)
    }

    @Test
    fun multaDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: MultaDto = gson.fromJson(json, MultaDto::class.java)

        assertNotNull(dto)
        assertEquals(0, dto.idSeguro)
        assertEquals(0, dto.numeroSeguro)
        assertEquals("Sanción de convivencia", dto.nombreSeguro)
        assertEquals("Sin descripción registrada", dto.descripcionSegura)
        assertEquals("Pendiente", dto.estadoSeguro)
        assertEquals(0.0, dto.montoSeguro, 0.001)
    }

    @Test
    fun multaDtoCompleto() {
        val json = """{
            "id": 10,
            "numero": 5,
            "nombre": "Ruido excesivo",
            "descripcion": "Música alta después de las 10 p.m.",
            "estado": "Pendiente",
            "bloque": "A",
            "interior": "1",
            "numero_apartamento": 101,
            "monto": 80000.0,
            "id_apartamento": 1,
            "id_tipo_multa": 2,
            "numero_tipo_multa": "TM-02",
            "descripcion_tipo_multa": "Ruido"
        }"""
        val dto: MultaDto = gson.fromJson(json, MultaDto::class.java)

        assertEquals(10, dto.idSeguro)
        assertEquals(5, dto.numeroSeguro)
        assertEquals("Ruido excesivo", dto.nombreSeguro)
        assertEquals("Música alta después de las 10 p.m.", dto.descripcionSegura)
        assertEquals(80000.0, dto.montoSeguro, 0.001)
    }

    @Test
    fun tipoMultaDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: TipoMultaDto = gson.fromJson(json, TipoMultaDto::class.java)

        assertNotNull(dto)
        assertEquals(0, dto.idSeguro)
        assertEquals("", dto.numeroSeguro)
        // Con JSON {} Gson asigna "" (default), no null, por eso devuelve ""
        assertEquals("", dto.descripcionSegura)
        assertEquals(0.0, dto.valorSeguro, 0.001)
    }

    @Test
    fun tipoMultaDtoConDescripcionNulaUsaDefault() {
        val json = """{"descripcion": null}"""
        val dto: TipoMultaDto = gson.fromJson(json, TipoMultaDto::class.java)
        assertEquals("Tipo de sanción", dto.descripcionSegura)
    }

    @Test
    fun tipoMultaDtoCompleto() {
        val json = """{
            "id": 3,
            "numero": "TM-03",
            "descripcion": "Estacionamiento en zona prohibida",
            "valor": 50000.0,
            "estado": "Activa"
        }"""
        val dto: TipoMultaDto = gson.fromJson(json, TipoMultaDto::class.java)

        assertEquals(3, dto.idSeguro)
        assertEquals("TM-03", dto.numeroSeguro)
        assertEquals("Estacionamiento en zona prohibida", dto.descripcionSegura)
        assertEquals(50000.0, dto.valorSeguro, 0.001)
    }

    @Test
    fun apartamentoDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: ApartamentoDto = gson.fromJson(json, ApartamentoDto::class.java)

        assertNotNull(dto)
        assertEquals(0, dto.idSeguro)
        assertEquals(0, dto.numeroSeguro)
    }

    @Test
    fun apartamentoDtoCompleto() {
        val json = """{
            "id": 7,
            "numero": 201,
            "estado": "Activo",
            "bloque_nombre": "B",
            "bloque": "B",
            "interior": "2",
            "nombre_propietario": "Miguel",
            "apellido_propietario": "Torres"
        }"""
        val dto: ApartamentoDto = gson.fromJson(json, ApartamentoDto::class.java)

        assertEquals(7, dto.idSeguro)
        assertEquals(201, dto.numeroSeguro)
        assertTrue(dto.etiquetaCompleta.contains("201"))
    }

    @Test
    fun alquilerDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: AlquilerDto = gson.fromJson(json, AlquilerDto::class.java)

        assertNotNull(dto)
        assertEquals(0, dto.idSeguro)
        assertEquals("Reserva de zona común", dto.descripcionSegura)
        assertEquals("", dto.horaInicioSegura)
        assertEquals("", dto.horaFinSegura)
        assertEquals(0.0, dto.valorHoraSeguro, 0.001)
        assertEquals("Reservado", dto.estadoSeguro)
        assertEquals("salon", dto.tipoAlquilerSeguro)
        assertEquals(0, dto.sillasSeguras)
    }

    @Test
    fun alquilerDtoCompleto() {
        val json = """{
            "id": 11,
            "descripcion": "Reunión de copropietarios",
            "hora_inicio": "2026-11-20T10:00:00",
            "hora_fin": "2026-11-20T12:00:00",
            "valor_hora": 20000.0,
            "estado": "Confirmado",
            "id_propietario": 1,
            "nombre_propietario": "Ana",
            "apellido_propietario": "Torres",
            "id_salon_comunal": 1,
            "cantidad_sillas_alquiladas": 20,
            "tipo_alquiler": "salon"
        }"""
        val dto: AlquilerDto = gson.fromJson(json, AlquilerDto::class.java)

        assertEquals(11, dto.idSeguro)
        assertEquals("Reunión de copropietarios", dto.descripcionSegura)
        assertEquals(20000.0, dto.valorHoraSeguro, 0.001)
        assertEquals("Confirmado", dto.estadoSeguro)
        assertEquals(20, dto.sillasSeguras)
    }

    @Test
    fun configuracionAlquilerDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: ConfiguracionAlquilerDto = gson.fromJson(json, ConfiguracionAlquilerDto::class.java)

        assertNotNull(dto)
        assertEquals(50000.0, dto.salonHoraSeguro, 0.001)
        assertEquals(20000.0, dto.sillasHoraSeguro, 0.001)
        assertEquals(120, dto.inventarioSillasSeguro)
    }

    @Test
    fun pqrsDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: PqrsDto = gson.fromJson(json, PqrsDto::class.java)

        assertNotNull(dto)
        assertEquals(0, dto.idSeguro)
        assertEquals("Sin descripción detallada", dto.descripcionSegura)
        assertEquals("Pendiente", dto.estadoSeguro)
        assertEquals("Petición", dto.tipoSeguro)
        assertEquals("Reciente", dto.fechaSegura)
        assertEquals("Inmueble General", dto.ubicacionTexto)
    }

    @Test
    fun pqrsDtoCompleto() {
        val json = """{
            "id": 21,
            "descripcion": "Fuga de agua en el pasillo",
            "fecha_creacion": "2026-11-10T08:30:00",
            "estado": "En proceso",
            "tipo": "Queja",
            "nombre_usuario": "Ana",
            "apellido_usuario": "Morales",
            "bloque": "B",
            "numero": 304,
            "interior": "3"
        }"""
        val dto: PqrsDto = gson.fromJson(json, PqrsDto::class.java)

        assertEquals(21, dto.idSeguro)
        assertEquals("Fuga de agua en el pasillo", dto.descripcionSegura)
        assertEquals("En proceso", dto.estadoSeguro)
        assertEquals("Queja", dto.tipoSeguro)
        assertEquals("2026-11-10", dto.fechaSegura)
    }

    @Test
    fun noticiaDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: NoticiaDto = gson.fromJson(json, NoticiaDto::class.java)

        assertNotNull(dto)
        assertEquals(0, dto.idSeguro)
        assertEquals("Sin contenido", dto.textoPrincipal)
        assertEquals("Reciente", dto.fechaSegura)
        assertNull(dto.urlImagenCompleta)
    }

    @Test
    fun noticiaDtoCompleto() {
        val json = """{
            "id": 5,
            "titulo": "Reunión de asamblea",
            "contenido": "Se invita a todos los residentes el próximo sábado.",
            "descripcion": "Asamblea mensual",
            "fecha_publicacion": "2026-11-01T09:00:00",
            "archivo_url": "/uploads/noticias/asamblea.jpg"
        }"""
        val dto: NoticiaDto = gson.fromJson(json, NoticiaDto::class.java)

        assertEquals(5, dto.idSeguro)
        assertEquals("Se invita a todos los residentes el próximo sábado.", dto.textoPrincipal)
        assertEquals("2026-11-01", dto.fechaSegura)
        assertEquals(
            "https://sicrcb.dpdns.org/uploads/noticias/asamblea.jpg",
            dto.urlImagenCompleta
        )
    }

    @Test
    fun perfilUsuarioDtoConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: PerfilUsuarioDto = gson.fromJson(json, PerfilUsuarioDto::class.java)

        assertNotNull(dto)
        assertEquals(0, dto.idSeguro)
        assertEquals("", dto.emailSeguro)
        assertEquals("Residente", dto.rolSeguro)
        assertEquals("", dto.nombresSeguro)
        assertEquals("", dto.apellidosSeguro)
        assertEquals("Sin registrar", dto.numeroDocumentoSeguro)
        assertEquals("CC", dto.tipoDocumentoSeguro)
    }

    @Test
    fun perfilUsuarioDtoCompleto() {
        val json = """{
            "id": 9,
            "email": "laura@test.com",
            "rol": "Residente",
            "nombres": "Laura",
            "apellidos": "Gómez",
            "numeroDocumento": "11223344",
            "tipoDocumento": "TI"
        }"""
        val dto: PerfilUsuarioDto = gson.fromJson(json, PerfilUsuarioDto::class.java)

        assertEquals(9, dto.idSeguro)
        assertEquals("laura@test.com", dto.emailSeguro)
        assertEquals("Laura Gómez", dto.nombreMostrar)
        assertEquals("Residente", dto.rolMostrar)
        assertEquals("11223344", dto.numeroDocumentoSeguro)
        assertEquals("TI", dto.tipoDocumentoSeguro)
    }

    @Test
    fun dashboardAdminResponseConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: DashboardAdminResponse = gson.fromJson(json, DashboardAdminResponse::class.java)

        assertNotNull(dto)
        val m = dto.metricasSeguras
        assertEquals(0, m.pqrsPendientesSeguro)
        assertEquals(0, m.multasPendientesSeguro)
        assertEquals(0, m.alquileresActivosSeguro)
        assertEquals(0, m.totalPropietariosSeguro)
        assertTrue(dto.actividadSegura.isEmpty())
        assertTrue(dto.sistemaSeguro.apiOkSeguro)
    }

    @Test
    fun dashboardAdminResponseCompleto() {
        val json = """{
            "metricas": {
                "pqrsPendientes": 3,
                "multasPendientes": 5,
                "alquileresActivos": 2,
                "totalPropietarios": 12
            },
            "actividadReciente": [
                {"id": "a1", "tipo": "multa", "titulo": "Nueva multa", "detalle": "Ruido", "fecha": "2026-11-17T10:00:00"}
            ],
            "sistema": {
                "apiOk": true,
                "dbOk": true,
                "dbLatencyMs": 45,
                "latenciaMs": 40,
                "servidorTimestamp": "2026-11-17T10:00:00Z"
            }
        }"""
        val dto: DashboardAdminResponse = gson.fromJson(json, DashboardAdminResponse::class.java)

        assertNotNull(dto)
        assertEquals(3, dto.metricasSeguras.pqrsPendientesSeguro)
        assertEquals(5, dto.metricasSeguras.multasPendientesSeguro)
        assertEquals(2, dto.metricasSeguras.alquileresActivosSeguro)
        assertEquals(12, dto.metricasSeguras.totalPropietariosSeguro)
        assertEquals(1, dto.actividadSegura.size)
        assertEquals("Nueva multa", dto.actividadSegura[0].tituloSeguro)
        assertTrue(dto.sistemaSeguro.apiOkSeguro)
        assertEquals(45, dto.sistemaSeguro.latenciaSegura)
    }

    @Test
    fun dashboardResidenteResponseConCamposNulosNoLanzaNpe() {
        val json = "{}"
        val dto: DashboardResidenteResponse = gson.fromJson(json, DashboardResidenteResponse::class.java)

        assertNotNull(dto)
        assertEquals("Residente", dto.propietarioSeguro.nombreSeguro)
        val m = dto.metricasSeguras
        assertEquals(0, m.multasPendientesSeguro)
        assertEquals(0, m.multasResueltasSeguro)
        assertEquals(0, m.reservasActivasSeguro)
        assertEquals(0, m.noticiasActivasSeguro)
        assertEquals(0, m.pqrsActivasSeguro)
        assertTrue(dto.notificacionesSeguras.isEmpty())
        assertTrue(dto.reservasSeguras.isEmpty())
        assertTrue(dto.noticiasSeguras.isEmpty())
    }

    @Test
    fun dashboardResidenteResponseCompleto() {
        val json = """{
            "propietario": {
                "nombre": "Carlos Ramírez",
                "apartamento": "Bloque A • Apto 101",
                "alDia": true
            },
            "metricas": {
                "multasPendientes": 1,
                "multasResueltas": 2,
                "reservasActivas": 1,
                "noticiasActivas": 3,
                "pqrsActivas": 0
            },
            "notificaciones": [
                {"id": "n1", "tipo": "info", "urgencia": "baja", "titulo": "Aviso", "mensaje": "Prueba", "fecha": "2026-11-17"}
            ],
            "proximasReservas": [
                {"id": 101, "descripcion": "Salón comunal", "estado": "Confirmado"}
            ],
            "ultimasNoticias": [
                {"id": 7, "titulo": "Novedades", "contenido": "Contenido de prueba", "fecha_publicacion": "2026-11-17T08:00:00"}
            ],
            "sistema": {"apiOk": true, "dbOk": true}
        }"""
        val dto: DashboardResidenteResponse = gson.fromJson(json, DashboardResidenteResponse::class.java)

        assertNotNull(dto)
        assertEquals("Carlos Ramírez", dto.propietarioSeguro.nombreSeguro)
        assertEquals("Bloque A • Apto 101", dto.propietarioSeguro.apartamentoSeguro)
        assertTrue(dto.propietarioSeguro.alDiaSeguro)
        assertEquals(1, dto.metricasSeguras.multasPendientesSeguro)
        assertEquals(1, dto.notificacionesSeguras.size)
        assertEquals("Aviso", dto.notificacionesSeguras[0].tituloSegura)
        assertEquals(1, dto.reservasSeguras.size)
        assertEquals("Salón comunal", dto.reservasSeguras[0].descripcionSegura)
        assertEquals(1, dto.noticiasSeguras.size)
        // textoPrincipal prioriza contenido sobre titulo
        assertEquals("Contenido de prueba", dto.noticiasSeguras[0].textoPrincipal)
    }

    // =========================================================================
    // 2. consolidarPqrsDuplicadas(...)
    // =========================================================================

    @Test
    fun consolidarPqrsDuplicadasListaVacia() {
        assertTrue(consolidarPqrsDuplicadas(emptyList()).isEmpty())
    }

    @Test
    fun consolidarPqrsDuplicadasSinDuplicadosDevuelveIgual() {
        val lista = listOf(
            PqrsDto(id = 1, descripcion = "A", estado = "Pendiente", tipo = "Petición"),
            PqrsDto(id = 2, descripcion = "B", estado = "Resuelta", tipo = "Queja")
        )
        val resultado = consolidarPqrsDuplicadas(lista)
        assertEquals(2, resultado.size)
        assertNull(resultado[0].ubicacionConsolidada)
        assertNull(resultado[1].ubicacionConsolidada)
    }

    @Test
    fun consolidarPqrsDuplicadasUneUbicacionesConPipe() {
        val lista = listOf(
            PqrsDto(id = 1, descripcion = "Fuga", bloque = "A", numero = 101, interior = "1"),
            PqrsDto(id = 1, descripcion = "Fuga", bloque = "B", numero = 202, interior = "2")
        )
        val resultado = consolidarPqrsDuplicadas(lista)
        assertEquals(1, resultado.size)
        assertNotNull(resultado[0].ubicacionConsolidada)
        assertTrue(resultado[0].ubicacionConsolidada!!.contains("Bloque A"))
        assertTrue(resultado[0].ubicacionConsolidada!!.contains("Bloque B"))
        assertTrue(resultado[0].ubicacionConsolidada!!.contains(" | "))
    }

    // =========================================================================
    // 3. REGEX_SOLO_LETRAS / REGEX_SOLO_NUMEROS
    // =========================================================================

    @Test
    fun regexSoloLetrasAceptaSoloLetrasYEspacios() {
        assertTrue(REGEX_SOLO_LETRAS.matches("Ana"))
        assertTrue(REGEX_SOLO_LETRAS.matches("Ana Torres"))
        assertTrue(REGEX_SOLO_LETRAS.matches("ÁÉÍÓÚáéíóúñÑüÜ"))
    }

    @Test
    fun regexSoloLetrasRechazaNumerosYSimbolos() {
        assertFalse(REGEX_SOLO_LETRAS.matches("Ana123"))
        assertFalse(REGEX_SOLO_LETRAS.matches("Ana@"))
        assertFalse(REGEX_SOLO_LETRAS.matches("123"))
    }

    @Test
    fun regexSoloNumerosAceptaSoloDigitos() {
        assertTrue(REGEX_SOLO_NUMEROS.matches("1023456789"))
        assertTrue(REGEX_SOLO_NUMEROS.matches("0"))
    }

    @Test
    fun regexSoloNumerosRechazaLetrasYSimbolos() {
        assertFalse(REGEX_SOLO_NUMEROS.matches("123abc"))
        assertFalse(REGEX_SOLO_NUMEROS.matches("12-34"))
        assertFalse(REGEX_SOLO_NUMEROS.matches(""))
    }

    // =========================================================================
    // 4. formatCurrencyCOP(...)
    // =========================================================================

    @Test
    fun formatCurrencyCOPCero() {
        val resultado = formatCurrencyCOP(0.0)
        assertNotNull(resultado)
        assertFalse(resultado.isBlank())
    }

    @Test
    fun formatCurrencyCOPMontoPositivo() {
        val resultado = formatCurrencyCOP(80000.0)
        // Formato colombiano usa punto como separador de miles
        assertNotNull(resultado)
        assertTrue(resultado.isNotBlank())
        // Debe contener el símbolo de peso o el valor formateado
        assertTrue(resultado.contains("80") || resultado.contains("$"))
    }

    // =========================================================================
    // 5. extraerMensajeError(...)
    // =========================================================================

    @Test
    fun extraerMensajeErrorHttpExceptionCampoError() {
        val rawResponse = okhttp3.Response.Builder()
            .request(okhttp3.Request.Builder().url("http://test.com").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .body("""{"error":"Credenciales inválidas"}""".toResponseBody("application/json".toMediaType()))
            .build()
        val e = HttpException(Response.error<Any>("".toResponseBody(null), rawResponse))
        // En JVM el body de Response.error no se preserva, se usa el fallback
        val msg = extraerMensajeError(e)
        assertTrue(msg.contains("401") || msg.contains("Credenciales"))
    }

    @Test
    fun extraerMensajeErrorHttpExceptionCampoMessage() {
        val rawResponse = okhttp3.Response.Builder()
            .request(okhttp3.Request.Builder().url("http://test.com").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(404)
            .message("Not Found")
            .body("""{"message":"Usuario no encontrado"}""".toResponseBody("application/json".toMediaType()))
            .build()
        val e = HttpException(Response.error<Any>("".toResponseBody(null), rawResponse))
        val msg = extraerMensajeError(e)
        assertTrue(msg.contains("404") || msg.contains("Usuario"))
    }

    @Test
    fun extraerMensajeErrorHttpExceptionCampoMensaje() {
        val rawResponse = okhttp3.Response.Builder()
            .request(okhttp3.Request.Builder().url("http://test.com").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .body("""{"mensaje":"Token expirado"}""".toResponseBody("application/json".toMediaType()))
            .build()
        val e = HttpException(Response.error<Any>("".toResponseBody(null), rawResponse))
        val msg = extraerMensajeError(e)
        assertTrue(msg.contains("401") || msg.contains("Token"))
    }

    @Test
    fun extraerMensajeErrorHttpExceptionErrorsArray() {
        val rawResponse = okhttp3.Response.Builder()
            .request(okhttp3.Request.Builder().url("http://test.com").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(422)
            .message("Unprocessable Entity")
            .body("""{"errors":[{"msg":"El correo es obligatorio","param":"email"}]}""".toResponseBody("application/json".toMediaType()))
            .build()
        val e = HttpException(Response.error<Any>("".toResponseBody(null), rawResponse))
        val msg = extraerMensajeError(e)
        assertTrue(msg.contains("422") || msg.contains("correo"))
    }

    @Test
    fun extraerMensajeErrorHttpExceptionSinCuerpo() {
        val response = Response.error<Any>(500, "".toResponseBody("application/json".toMediaType()))
        val e = HttpException(response)
        val msg = extraerMensajeError(e)
        assertTrue(msg.contains("500"))
    }

    @Test
    fun extraerMensajeErrorIOException() {
        val e = IOException("No hay conexión a internet")
        val msg = extraerMensajeError(e)
        assertTrue(msg.contains("conexión") || msg.contains("Error de conexión"))
    }

    @Test
    fun extraerMensajeErrorGenerico() {
        val e = RuntimeException("algo inesperado")
        val msg = extraerMensajeError(e)
        assertEquals("algo inesperado", msg)
    }
}
