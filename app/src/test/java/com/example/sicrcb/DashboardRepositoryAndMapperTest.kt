package com.example.sicrcb

import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.*
import com.example.sicrcb.data.repository.RemoteDashboardRepository
import com.example.sicrcb.data.repository.filtrarActividadAdmin
import com.example.sicrcb.data.repository.filtrarNotificacionesResidente
import com.example.sicrcb.data.repository.mapAdminDashboardUiModel
import com.example.sicrcb.data.repository.mapResidenteDashboardUiModel
import com.example.sicrcb.ui.screens.esErrorNoAutorizado
import com.example.sicrcb.ui.screens.extraerMensajeError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardRepositoryAndMapperTest {

    private class FakeApiService : ApiService {
        var adminResponse = DashboardAdminResponse(
            metricas = DashboardMetricasAdminDto(pqrsPendientes = 3, multasPendientes = 5, alquileresActivos = 2, totalPropietarios = 30),
            sistema = SistemaEstadoDto(apiOk = true, dbOk = true, dbLatencyMs = 15)
        )
        var residenteResponse = DashboardResidenteResponse(
            propietario = DashboardPropietarioDto(nombre = "Lucía Pérez", apartamento = "Apto 202", alDia = true),
            metricas = DashboardMetricasResidenteDto(multasPendientes = 0, reservasActivas = 1)
        )
        var logoutCalled = false

        override suspend fun obtenerEstadisticasAdmin(): DashboardAdminResponse = adminResponse
        override suspend fun obtenerDashboardResidente(): DashboardResidenteResponse = residenteResponse
        override suspend fun logout(): OperacionResponse {
            logoutCalled = true
            return OperacionResponse(message = "Sesión cerrada")
        }

        override suspend fun login(request: LoginRequest): LoginResponse = error("no usado")
        override suspend fun solicitarRecuperacion(request: SolicitarRecuperacionRequest): OperacionResponse = error("no usado")
        override suspend fun restablecerPassword(request: RestablecerPasswordRequest): OperacionResponse = error("no usado")
        override suspend fun obtenerMiPerfil(): PerfilUsuarioDto = error("no usado")
        override suspend fun actualizarMiPerfil(request: ActualizarPerfilRequest): PerfilUsuarioDto = error("no usado")
        override suspend fun cambiarMiPassword(request: CambiarPasswordRequest): OperacionResponse = error("no usado")
        override suspend fun listarUsuariosAdmin(search: String?): UsuariosAdminResponse = error("no usado")
        override suspend fun listarApartamentos(): List<ApartamentoDto> = error("no usado")
        override suspend fun listarTodasMultas(): List<MultaDto> = error("no usado")
        override suspend fun listarMisMultas(): List<MultaDto> = error("no usado")
        override suspend fun crearMulta(request: CrearMultaRequest): OperacionResponse = error("no usado")
        override suspend fun actualizarMulta(id: Int, request: ActualizarMultaRequest): OperacionResponse = error("no usado")
        override suspend fun eliminarMulta(id: Int): OperacionResponse = error("no usado")
        override suspend fun subirComprobanteMulta(id: Int, comprobante: MultipartBody.Part): OperacionResponse = error("no usado")
        override suspend fun listarTiposMulta(): List<TipoMultaDto> = error("no usado")
        override suspend fun obtenerConfiguracionAlquiler(): ConfiguracionAlquilerDto = error("no usado")
        override suspend fun consultarOcupacionAlquiler(fecha: String, excludeId: Int?): OcupacionAlquilerDto = error("no usado")
        override suspend fun listarTodosAlquileres(): List<AlquilerDto> = error("no usado")
        override suspend fun listarMisAlquileres(): List<AlquilerDto> = error("no usado")
        override suspend fun crearAlquiler(request: CrearAlquilerRequest): OperacionResponse = error("no usado")
        override suspend fun actualizarAlquiler(id: Int, request: ActualizarAlquilerRequest): OperacionResponse = error("no usado")
        override suspend fun actualizarEstadoAlquiler(id: Int, request: ActualizarEstadoAlquilerRequest): OperacionResponse = error("no usado")
        override suspend fun cancelarAlquiler(id: Int): OperacionResponse = error("no usado")
        override suspend fun subirComprobanteAlquiler(id: Int, comprobante: MultipartBody.Part): OperacionResponse = error("no usado")
        override suspend fun listarTodasPqrs(): List<PqrsDto> = error("no usado")
        override suspend fun listarMisPqrs(): List<PqrsDto> = error("no usado")
        override suspend fun obtenerMiApartamentoPqrs(): MiApartamentoResponse = error("no usado")
        override suspend fun crearPqrs(request: CrearPqrsRequest): OperacionResponse = error("no usado")
        override suspend fun crearPqrsMultipart(descripcion: RequestBody, tipo: RequestBody, idApartamento: RequestBody?, evidencia: MultipartBody.Part?): OperacionResponse = error("no usado")
        override suspend fun actualizarPqrs(id: Int, request: ActualizarPqrsRequest): OperacionResponse = error("no usado")
        override suspend fun eliminarPqrs(id: Int): OperacionResponse = error("no usado")
        override suspend fun listarNoticiasDestacadas(): List<NoticiaDto> = error("no usado")
        override suspend fun listarTodasNoticias(): List<NoticiaDto> = error("no usado")
        override suspend fun crearNoticia(descripcion: RequestBody, fechaPublicacion: RequestBody, archivo: MultipartBody.Part?): OperacionResponse = error("no usado")
        override suspend fun eliminarNoticia(id: Int): OperacionResponse = error("no usado")
        override suspend fun actualizarNoticia(id: Int, descripcion: RequestBody, fechaPublicacion: RequestBody, archivo: MultipartBody.Part?): OperacionResponse = error("no usado")
        override suspend fun obtenerCatalogosAdmin(idUsuario: Int?): CatalogosAdminResponse = error("no usado")
        override suspend fun crearUsuarioAdmin(request: CrearUsuarioAdminRequest): CrearUsuarioAdminResponse = error("no usado")
        override suspend fun actualizarUsuarioAdmin(id: Int, request: ActualizarUsuarioAdminRequest): OperacionResponse = error("no usado")
        override suspend fun cambiarEstadoUsuario(id: Int, request: CambiarEstadoUsuarioRequest): CambiarEstadoUsuarioResponse = error("no usado")
        override suspend fun crearTipoMulta(request: CrearTipoMultaRequest): OperacionResponse = error("no usado")
        override suspend fun actualizarTipoMulta(id: Int, request: ActualizarTipoMultaRequest): OperacionResponse = error("no usado")
        override suspend fun crearApartamento(request: CrearApartamentoRequest): OperacionResponse = error("no usado")
        override suspend fun actualizarApartamento(id: Int, request: ActualizarApartamentoRequest): OperacionResponse = error("no usado")
        override suspend fun actualizarConfiguracionAlquiler(request: ActualizarConfiguracionAlquilerRequest): OperacionResponse = error("no usado")
        override suspend fun listarNotificaciones(): NotificacionesCentroResponse = error("no usado")
        override suspend fun marcarNotificacionLeida(id: Int): OperacionResponse = error("no usado")
        override suspend fun marcarTodasNotificacionesLeidas(): OperacionResponse = error("no usado")
    }

    @Test
    fun remoteDashboardRepositoryDelegaAApiService() = runTest {
        val api = FakeApiService()
        val repo = RemoteDashboardRepository(api)

        val admin = repo.obtenerDashboardAdmin()
        assertEquals(3, admin.metricasSeguras.pqrsPendientesSeguro)
        assertEquals(15, admin.sistemaSeguro.latenciaSegura)

        val residente = repo.obtenerDashboardResidente()
        assertEquals("Lucía Pérez", residente.propietarioSeguro.nombreSeguro)

        repo.cerrarSesionRemota()
        assertTrue(api.logoutCalled)
    }

    @Test
    fun mappersDeAdminYResidenteManejanNulosYLimitanNoticias() {
        val emptyAdmin = mapAdminDashboardUiModel(DashboardAdminResponse())
        assertTrue(emptyAdmin.estaVacio)
        assertEquals(0, emptyAdmin.multasPendientes)

        val residenteCon4Noticias = mapResidenteDashboardUiModel(
            DashboardResidenteResponse(
                ultimasNoticias = (1..4).map { NoticiaDto(id = it, titulo = "Noticia $it") }
            )
        )
        assertFalse(residenteCon4Noticias.estaVacio)
        assertEquals(3, residenteCon4Noticias.ultimasNoticias.size)
        assertEquals("Residente", residenteCon4Noticias.nombrePropietario)
    }

    @Test
    fun idsDeterministasDeActividadYNotificacionYFiltros() {
        val a1 = ActividadRecienteDto(tipo = "multa", titulo = "Sanción", fecha = "2026-12-08T10:00:00")
        val a2 = ActividadRecienteDto(tipo = "multa", titulo = "Sanción", fecha = "2026-12-08T10:00:00")
        assertEquals(a1.idSeguro, a2.idSeguro)

        val n1 = NotificacionResidenteDto(urgencia = "urgente", titulo = "Corte", fecha = "2026-12-08")
        val n2 = NotificacionResidenteDto(urgencia = "info", titulo = "Aviso", fecha = "2026-12-08")
        assertEquals(1, filtrarNotificacionesResidente(listOf(n1, n2), soloUrgentes = true).size)
        assertEquals(1, filtrarActividadAdmin(listOf(a1), "Multas").size)
    }

    @Test
    fun extraerMensajeErrorCubre401_403_5xxYRed() {
        val exc401SinBody = HttpException(Response.error<Any>(401, "".toResponseBody("application/json".toMediaType())))
        assertTrue(esErrorNoAutorizado(exc401SinBody))
        assertTrue(extraerMensajeError(exc401SinBody).contains("401"))

        val exc403SinBody = HttpException(Response.error<Any>(403, "".toResponseBody("application/json".toMediaType())))
        assertFalse(esErrorNoAutorizado(exc403SinBody))
        assertTrue(extraerMensajeError(exc403SinBody).contains("permisos", ignoreCase = true))

        val exc502SinBody = HttpException(Response.error<Any>(502, "".toResponseBody("application/json".toMediaType())))
        assertTrue(extraerMensajeError(exc502SinBody).contains("502"))

        val excIo = IOException("Connection timed out")
        assertTrue(extraerMensajeError(excIo).contains("conexión", ignoreCase = true))
    }
}
