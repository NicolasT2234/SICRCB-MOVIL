package com.example.sicrcb.data.remote

import com.example.sicrcb.data.remote.models.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.*

/**
 * Interfaz de Retrofit conectada al API Gateway de SICRCB (https://sicrcb.dpdns.org/api/)
 */
interface ApiService {

    // =========================================================================
    // 1. AUTENTICACIÓN (/api/auth)
    // =========================================================================

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @POST("auth/solicitar-recuperacion")
    suspend fun solicitarRecuperacion(@Body request: SolicitarRecuperacionRequest): OperacionResponse

    @POST("auth/logout")
    suspend fun logout(): OperacionResponse

    // =========================================================================
    // 2. USUARIOS Y APARTAMENTOS (/api/usuarios, /api/admin/usuarios, /api/apartamentos)
    // =========================================================================

    @GET("usuarios/me")
    suspend fun obtenerMiPerfil(): PerfilUsuarioDto

    @PUT("usuarios/me")
    suspend fun actualizarMiPerfil(@Body request: ActualizarPerfilRequest): PerfilUsuarioDto

    @PUT("usuarios/me/password")
    suspend fun cambiarMiPassword(@Body request: CambiarPasswordRequest): OperacionResponse

    @GET("admin/usuarios")
    suspend fun listarUsuariosAdmin(@Query("search") search: String? = null): UsuariosAdminResponse

    @GET("apartamentos")
    suspend fun listarApartamentos(): List<ApartamentoDto>

    // =========================================================================
    // 3. MULTAS Y TIPOS DE MULTA (/api/multas, /api/tipos_multa)
    // =========================================================================

    @GET("multas")
    suspend fun listarTodasMultas(): List<MultaDto>

    @GET("multas/mis-multas")
    suspend fun listarMisMultas(): List<MultaDto>

    @POST("multas")
    suspend fun crearMulta(@Body request: CrearMultaRequest): OperacionResponse

    @PUT("multas/{id}")
    suspend fun actualizarMulta(
        @Path("id") id: Int,
        @Body request: ActualizarMultaRequest
    ): OperacionResponse

    @DELETE("multas/{id}")
    suspend fun eliminarMulta(@Path("id") id: Int): OperacionResponse

    @Multipart
    @POST("multas/{id}/comprobante")
    suspend fun subirComprobanteMulta(
        @Path("id") id: Int,
        @Part comprobante: MultipartBody.Part
    ): OperacionResponse

    @GET("tipos_multa")
    suspend fun listarTiposMulta(): List<TipoMultaDto>

    // =========================================================================
    // 4. ALQUILERES / RESERVAS (/api/alquileres)
    // =========================================================================

    @GET("alquileres/configuracion")
    suspend fun obtenerConfiguracionAlquiler(): ConfiguracionAlquilerDto

    @GET("alquileres/ocupacion")
    suspend fun consultarOcupacionAlquiler(
        @Query("fecha") fecha: String,
        @Query("excludeId") excludeId: Int? = null
    ): OcupacionAlquilerDto

    @GET("alquileres")
    suspend fun listarTodosAlquileres(): List<AlquilerDto>

    @GET("alquileres/mis-alquileres")
    suspend fun listarMisAlquileres(): List<AlquilerDto>

    @POST("alquileres")
    suspend fun crearAlquiler(@Body request: CrearAlquilerRequest): OperacionResponse

    @PUT("alquileres/{id}")
    suspend fun actualizarAlquiler(
        @Path("id") id: Int,
        @Body request: ActualizarAlquilerRequest
    ): OperacionResponse

    @PUT("alquileres/{id}")
    suspend fun actualizarEstadoAlquiler(
        @Path("id") id: Int,
        @Body request: ActualizarEstadoAlquilerRequest
    ): OperacionResponse

    @DELETE("alquileres/{id}")
    suspend fun cancelarAlquiler(@Path("id") id: Int): OperacionResponse

    @Multipart
    @POST("alquileres/{id}/comprobante")
    suspend fun subirComprobanteAlquiler(
        @Path("id") id: Int,
        @Part comprobante: MultipartBody.Part
    ): OperacionResponse

    // =========================================================================
    // 5. PQRS (/api/pqrs)
    // =========================================================================

    @GET("pqrs")
    suspend fun listarTodasPqrs(): List<PqrsDto>

    @GET("pqrs/mis-pqrs")
    suspend fun listarMisPqrs(): List<PqrsDto>

    @GET("pqrs/mi-apartamento")
    suspend fun obtenerMiApartamentoPqrs(): MiApartamentoResponse

    @POST("pqrs")
    suspend fun crearPqrs(@Body request: CrearPqrsRequest): OperacionResponse

    @Multipart
    @POST("pqrs")
    suspend fun crearPqrsMultipart(
        @Part("descripcion") descripcion: RequestBody,
        @Part("tipo") tipo: RequestBody,
        @Part("idApartamento") idApartamento: RequestBody? = null,
        @Part evidencia: MultipartBody.Part? = null
    ): OperacionResponse

    @PUT("pqrs/{id}")
    suspend fun actualizarPqrs(
        @Path("id") id: Int,
        @Body request: ActualizarPqrsRequest
    ): OperacionResponse

    @DELETE("pqrs/{id}")
    suspend fun eliminarPqrs(@Path("id") id: Int): OperacionResponse

    // =========================================================================
    // 6. NOTICIAS (/api/noticias)
    // =========================================================================

    @GET("noticias/destacadas")
    suspend fun listarNoticiasDestacadas(): List<NoticiaDto>

    @GET("noticias")
    suspend fun listarTodasNoticias(): List<NoticiaDto>

    @Multipart
    @POST("noticias")
    suspend fun crearNoticia(
        @Part("descripcion") descripcion: RequestBody,
        @Part("fechaPublicacion") fechaPublicacion: RequestBody,
        @Part archivo: MultipartBody.Part? = null
    ): OperacionResponse

    @DELETE("noticias/{id}")
    suspend fun eliminarNoticia(@Path("id") id: Int): OperacionResponse

    // =========================================================================
    // =========================================================================

    // Restablecer contraseña (paso 2): POST /api/auth/restablecer-password
    @POST("auth/restablecer-password")
    suspend fun restablecerPassword(@Body request: RestablecerPasswordRequest): OperacionResponse

    // Editar noticia con o sin nueva imagen: PUT /api/noticias/{id} (@Multipart, campo "archivo")
    @Multipart
    @PUT("noticias/{id}")
    suspend fun actualizarNoticia(
        @Path("id") id: Int,
        @Part("descripcion") descripcion: RequestBody,
        @Part("fechaPublicacion") fechaPublicacion: RequestBody,
        @Part archivo: MultipartBody.Part? = null
    ): OperacionResponse

    // Admin: catálogos (tipos de documento + apartamentos libres) para registrar/editar residente
    @GET("admin/usuarios/catalogos")
    suspend fun obtenerCatalogosAdmin(@Query("idUsuario") idUsuario: Int? = null): CatalogosAdminResponse

    // Admin: registrar residente (devuelve credenciales provisionales)
    @POST("admin/usuarios")
    suspend fun crearUsuarioAdmin(@Body request: CrearUsuarioAdminRequest): CrearUsuarioAdminResponse

    // Admin: editar residente y sus apartamentos
    @PUT("admin/usuarios/{id}")
    suspend fun actualizarUsuarioAdmin(
        @Path("id") id: Int,
        @Body request: ActualizarUsuarioAdminRequest
    ): OperacionResponse

    // Admin: activar / inactivar residente
    @PATCH("admin/usuarios/{id}/estado")
    suspend fun cambiarEstadoUsuario(
        @Path("id") id: Int,
        @Body request: CambiarEstadoUsuarioRequest
    ): CambiarEstadoUsuarioResponse

    // Admin: crear / editar tipo de multa
    @POST("tipos_multa")
    suspend fun crearTipoMulta(@Body request: CrearTipoMultaRequest): OperacionResponse

    @PUT("tipos_multa/{id}")
    suspend fun actualizarTipoMulta(
        @Path("id") id: Int,
        @Body request: ActualizarTipoMultaRequest
    ): OperacionResponse

    // Admin: registrar / editar apartamento
    @POST("apartamentos")
    suspend fun crearApartamento(@Body request: CrearApartamentoRequest): OperacionResponse

    @PUT("apartamentos/{id}")
    suspend fun actualizarApartamento(
        @Path("id") id: Int,
        @Body request: ActualizarApartamentoRequest
    ): OperacionResponse

    // =========================================================================
    // 8. DASHBOARD EN TIEMPO REAL Y CONFIGURACIÓN DE ALQUILERES (/api/dashboard, /api/alquileres/configuracion)
    // =========================================================================

    // GET /api/dashboard/estadisticas (Solo Administrador)
    @GET("dashboard/estadisticas")
    suspend fun obtenerEstadisticasAdmin(): DashboardAdminResponse

    // GET /api/dashboard/residente (Residente autenticado)
    @GET("dashboard/residente")
    suspend fun obtenerDashboardResidente(): DashboardResidenteResponse

    // PUT /api/alquileres/configuracion (Admin): tarifas e inventario de sillas
    @PUT("alquileres/configuracion")
    suspend fun actualizarConfiguracionAlquiler(
        @Body request: ActualizarConfiguracionAlquilerRequest
    ): OperacionResponse

    // =========================================================================
    // 9. CENTRO DE NOTIFICACIONES (/api/notificaciones)
    // =========================================================================

    @GET("notificaciones")
    suspend fun listarNotificaciones(): NotificacionesCentroResponse

    @PUT("notificaciones/{id}/leer")
    suspend fun marcarNotificacionLeida(@Path("id") id: Int): OperacionResponse

    @PUT("notificaciones/leer-todas")
    suspend fun marcarTodasNotificacionesLeidas(): OperacionResponse
}
