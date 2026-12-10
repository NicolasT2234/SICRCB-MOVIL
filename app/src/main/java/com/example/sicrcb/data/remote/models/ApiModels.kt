package com.example.sicrcb.data.remote.models

import com.example.sicrcb.data.remote.RetrofitClient
import com.google.gson.annotations.SerializedName

// =========================================================================
// RESPUESTAS GENÉRICAS DEL API GATEWAY SICRCB
// =========================================================================

data class OperacionResponse(
    @SerializedName("message") val message: String? = null,
    @SerializedName("mensaje") val mensaje: String? = null,
    @SerializedName("error") val error: String? = null,
    @SerializedName("id") val id: Int? = null,
    @SerializedName("numero") val numero: Int? = null,
    @SerializedName("valorHora") val valorHora: Double? = null,
    @SerializedName("evidencia_url") val evidenciaUrl: String? = null,
    @SerializedName("comprobante_url") val comprobanteUrl: String? = null,
    @SerializedName("noLeidas") val noLeidas: Int? = null
) {
    val textoMensaje: String
        get() = message ?: mensaje ?: "Operación realizada exitosamente"

    val errorSeguro: String?
        get() = error?.trim()?.takeIf { it.isNotEmpty() }
}

// =========================================================================
// 1. MÓDULO USUARIOS Y APARTAMENTOS (/api/usuarios, /api/apartamentos)
// =========================================================================

data class PerfilUsuarioDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("email") val email: String? = "",
    @SerializedName("rol") val rol: String? = "Residente",
    @SerializedName("nombres") val nombres: String? = null,
    @SerializedName("nombre") val nombre: String? = null,
    @SerializedName("apellidos") val apellidos: String? = null,
    @SerializedName("apellido") val apellido: String? = null,
    @SerializedName("numeroDocumento") val numeroDocumento: String? = null,
    @SerializedName("tipoDocumento") val tipoDocumento: String? = null
) {
    val nombreMostrar: String
        get() = "${nombres ?: nombre ?: ""} ${apellidos ?: apellido ?: ""}".trim()
            .ifEmpty { email ?: "Usuario SICRCB" }

    val rolMostrar: String
        get() = rol?.takeIf { it.isNotBlank() } ?: "Residente"

    val idSeguro: Int get() = id ?: 0
    val emailSeguro: String get() = email ?: ""
    val rolSeguro: String get() = rolMostrar
    val nombresSeguro: String get() = (nombres ?: nombre ?: "").trim()
    val apellidosSeguro: String get() = (apellidos ?: apellido ?: "").trim()
    val numeroDocumentoSeguro: String
        get() = numeroDocumento?.takeIf { it.isNotBlank() } ?: "Sin registrar"
    val tipoDocumentoSeguro: String
        get() = tipoDocumento?.takeIf { it.isNotBlank() } ?: "CC"
}

data class ActualizarPerfilRequest(
    @SerializedName("nombres") val nombres: String? = null,
    @SerializedName("apellidos") val apellidos: String? = null,
    @SerializedName("contraseña") val contraseña: String? = null
)

data class CambiarPasswordRequest(
    @SerializedName("passwordActual") val passwordActual: String,
    @SerializedName("nuevaPassword") val nuevaPassword: String
)

data class SolicitarRecuperacionRequest(
    @SerializedName("email") val email: String
)

data class ApartamentoDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("numero") val numero: Int? = 0,
    @SerializedName("estado") val estado: String? = "Activo",
    @SerializedName("bloque_nombre") val bloqueNombre: String? = null,
    @SerializedName("bloque") val bloque: String? = null,
    @SerializedName("interior") val interior: String? = null,
    @SerializedName("nombre_propietario") val nombrePropietario: String? = null,
    @SerializedName("apellido_propietario") val apellidoPropietario: String? = null
) {
    val idSeguro: Int
        get() = id ?: 0

    val numeroSeguro: Int
        get() = numero ?: 0

    val etiquetaCompleta: String
        get() {
            val blq = bloqueNombre ?: bloque ?: ""
            val intStr = if (!interior.isNullOrBlank()) "Int $interior - " else ""
            return "$blq ${intStr}Apto ${numero ?: 0}".trim()
        }
}

data class UsuariosAdminResponse(
    @SerializedName("usuarios") val usuarios: List<UsuarioAdminDto>? = emptyList()
)

data class ApartamentoAsignadoDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("numero") val numero: Int? = null,
    @SerializedName("interior") val interior: String? = null,
    @SerializedName("bloque") val bloque: String? = null
) {
    val idSeguro: Int get() = id ?: 0
    val etiqueta: String
        get() = "Bloque ${bloque ?: "-"} • Apto ${numero ?: "?"}" +
            (if (!interior.isNullOrBlank()) " (Int $interior)" else "")
}

data class UsuarioAdminDto(
    @SerializedName("id_usuario") val idUsuario: Int? = 0,
    @SerializedName("email") val email: String? = "",
    @SerializedName("estado_usuario") val estadoUsuario: String? = "Activo",
    @SerializedName("numero_documento") val numeroDocumento: String? = null,
    @SerializedName("tipo_documento") val tipoDocumento: String? = null,
    @SerializedName("primer_nombre") val primerNombre: String? = "",
    @SerializedName("segundo_nombre") val segundoNombre: String? = null,
    @SerializedName("primer_apellido") val primerApellido: String? = "",
    @SerializedName("segundo_apellido") val segundoApellido: String? = null,
    @SerializedName("rol") val rol: String? = "Propietario",
    @SerializedName("numero_apartamento") val numeroApartamento: Int? = null,
    @SerializedName("nombre_bloque") val nombreBloque: String? = null,
    @SerializedName("apartamentos") val apartamentos: List<ApartamentoAsignadoDto>? = null
) {
    val idSeguro: Int get() = idUsuario ?: 0
    val emailSeguro: String get() = email ?: ""
    val estadoSeguro: String
        get() = estadoUsuario?.takeIf { it.isNotBlank() } ?: "Activo"
    val rolSeguro: String
        get() = rol?.takeIf { it.isNotBlank() } ?: "Propietario"
    val nombreCompletoTexto: String
        get() = listOfNotNull(primerNombre, segundoNombre, primerApellido, segundoApellido)
            .filter { !it.isNullOrBlank() }
            .joinToString(" ")
            .ifBlank { "Sin nombre registrado" }
    val documentoTexto: String
        get() = numeroDocumento?.takeIf { it.isNotBlank() }?.let {
            "${tipoDocumento?.takeIf { t -> !t.isNullOrBlank() } ?: "Doc"} $it"
        } ?: "Sin registrar"
    val apartamentosSeguros: List<ApartamentoAsignadoDto>
        get() = apartamentos ?: emptyList()
    val etiquetaApartamentos: String
        get() = apartamentosSeguros.joinToString(", ") { it.etiqueta }.ifBlank { "Sin apartamento asignado" }
}

// =========================================================================
// 2. MÓDULO MULTAS Y TIPOS DE MULTA (/api/multas, /api/tipos_multa)
// =========================================================================

data class MultaDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("numero") val numero: Int? = 0,
    @SerializedName("nombre") val nombre: String? = "",
    @SerializedName("descripcion") val descripcion: String? = "",
    @SerializedName("estado") val estado: String? = "Pendiente",
    @SerializedName("bloque") val bloque: String? = null,
    @SerializedName("interior") val interior: String? = null,
    @SerializedName("numero_apartamento") val numeroApartamento: Int? = null,
    @SerializedName("monto") val monto: Double? = 0.0,
    @SerializedName("evidencia") val evidencia: String? = null,
    @SerializedName("comprobante_url") val comprobanteUrl: String? = null,
    @SerializedName("id_apartamento") val idApartamento: Int? = null,
    @SerializedName("id_tipo_multa") val idTipoMulta: Int? = null,
    @SerializedName("numero_tipo_multa") val numeroTipoMulta: String? = null,
    @SerializedName("descripcion_tipo_multa") val descripcionTipoMulta: String? = null
) {
    val idSeguro: Int
        get() = id ?: 0

    val numeroSeguro: Int
        get() = numero ?: idSeguro

    val nombreSeguro: String
        get() = nombre?.takeIf { it.isNotBlank() } ?: "Sanción de convivencia"

    val descripcionSegura: String
        get() = descripcion?.takeIf { it.isNotBlank() } ?: "Sin descripción registrada"

    val estadoSeguro: String
        get() = estado?.takeIf { it.isNotBlank() } ?: "Pendiente"

    val montoSeguro: Double
        get() = monto ?: 0.0

    val urlComprobanteCompleto: String?
        get() = comprobanteUrl?.takeIf { it.isNotBlank() }?.let {
            if (it.startsWith("http")) it else "${RetrofitClient.getServerRootUrl()}$it"
        }

    val ubicacionTexto: String
        get() {
            val partes = mutableListOf<String>()
            if (!bloque.isNullOrBlank()) partes.add("Bloque $bloque")
            if (!interior.isNullOrBlank()) partes.add("Int $interior")
            if (numeroApartamento != null) partes.add("Apto $numeroApartamento")
            return if (partes.isEmpty()) "Apartamento #${idApartamento ?: "-"}" else partes.joinToString(" • ")
        }
}

data class TipoMultaDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("numero") val numero: String? = "",
    @SerializedName("descripcion") val descripcion: String? = "",
    @SerializedName("valor") val valor: Double? = 0.0,
    @SerializedName("estado") val estado: String? = "Activa"
) {
    val idSeguro: Int
        get() = id ?: 0

    val numeroSeguro: String
        get() = numero ?: ""

    val descripcionSegura: String
        get() = descripcion ?: "Tipo de sanción"

    val valorSeguro: Double
        get() = valor ?: 0.0
}

data class CrearMultaRequest(
    @SerializedName("nombre") val nombre: String,
    @SerializedName("descripcion") val descripcion: String,
    @SerializedName("id_tipo_multa") val idTipoMulta: Int,
    @SerializedName("idApartamento") val idApartamento: Int,
    @SerializedName("evidencia") val evidencia: String = "Sin evidencia adjunta",
    @SerializedName("estado") val estado: String = "Pendiente"
)

data class ActualizarMultaRequest(
    @SerializedName("nombre") val nombre: String? = null,
    @SerializedName("descripcion") val descripcion: String? = null,
    @SerializedName("id_tipo_multa") val idTipoMulta: Int? = null,
    @SerializedName("idApartamento") val idApartamento: Int? = null,
    @SerializedName("evidencia") val evidencia: String? = null,
    @SerializedName("estado") val estado: String? = null
)

// =========================================================================
// 3. MÓDULO ALQUILERES / RESERVAS (/api/alquileres)
// =========================================================================

data class AlquilerDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("descripcion") val descripcion: String? = "",
    @SerializedName("hora_inicio") val horaInicio: String? = "",
    @SerializedName("hora_fin") val horaFin: String? = "",
    @SerializedName("valor_hora") val valorHora: Double? = 0.0,
    @SerializedName("estado") val estado: String? = "Reservado",
    @SerializedName("id_propietario") val idPropietario: Int? = null,
    @SerializedName("nombre_propietario") val nombrePropietario: String? = null,
    @SerializedName("apellido_propietario") val apellidoPropietario: String? = null,
    @SerializedName("id_salon_comunal") val idSalonComunal: Int? = null,
    @SerializedName("cantidad_sillas_alquiladas") val cantidadSillasAlquiladas: Int? = 0,
    @SerializedName("tipo_alquiler") val tipoAlquiler: String? = "salon",
    @SerializedName("comprobante_url") val comprobanteUrl: String? = null
) {
    val idSeguro: Int
        get() = id ?: 0

    val descripcionSegura: String
        get() = descripcion?.takeIf { it.isNotBlank() } ?: "Reserva de zona común"

    val horaInicioSegura: String
        get() = horaInicio ?: ""

    val horaFinSegura: String
        get() = horaFin ?: ""

    val valorHoraSeguro: Double
        get() = valorHora ?: 0.0

    val estadoSeguro: String
        get() = estado?.takeIf { it.isNotBlank() } ?: "Reservado"

    val tipoAlquilerSeguro: String
        get() = tipoAlquiler?.takeIf { it.isNotBlank() } ?: "salon"

    val sillasSeguras: Int
        get() = cantidadSillasAlquiladas ?: 0

    val residenteTexto: String
        get() = "${nombrePropietario ?: ""} ${apellidoPropietario ?: ""}".trim()
            .ifEmpty { "Residente titular" }

    val urlComprobanteCompleto: String?
        get() = comprobanteUrl?.takeIf { it.isNotBlank() }?.let {
            if (it.startsWith("http")) it else "${RetrofitClient.getServerRootUrl()}$it"
        }
}

data class ConfiguracionAlquilerDto(
    @SerializedName("valorHoraSalon") val valorHoraSalon: Double? = 50000.0,
    @SerializedName("valorHoraSillas") val valorHoraSillas: Double? = 20000.0,
    @SerializedName("totalSillas") val totalSillas: Int? = 120
) {
    val salonHoraSeguro: Double get() = valorHoraSalon ?: 50000.0
    val sillasHoraSeguro: Double get() = valorHoraSillas ?: 20000.0
    val inventarioSillasSeguro: Int get() = totalSillas ?: 120
}

data class CrearAlquilerRequest(
    @SerializedName("descripcion") val descripcion: String,
    @SerializedName("horaInicio") val horaInicio: String,
    @SerializedName("horaFin") val horaFin: String,
    @SerializedName("tipoAlquiler") val tipoAlquiler: String,
    @SerializedName("cantidadSillas") val cantidadSillas: Int = 0
)

data class ActualizarAlquilerRequest(
    @SerializedName("descripcion") val descripcion: String? = null,
    @SerializedName("horaInicio") val horaInicio: String? = null,
    @SerializedName("horaFin") val horaFin: String? = null,
    @SerializedName("tipoAlquiler") val tipoAlquiler: String? = null,
    @SerializedName("cantidadSillas") val cantidadSillas: Int? = null,
    @SerializedName("estado") val estado: String? = null
)

data class ActualizarEstadoAlquilerRequest(
    @SerializedName("estado") val estado: String
)

data class ReservaOcupacionDiaDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("id_salon_comunal") val idSalonComunal: Int? = null,
    @SerializedName("hora_inicio") val horaInicio: String? = "",
    @SerializedName("hora_fin") val horaFin: String? = "",
    @SerializedName("fecha_hora_inicio") val fechaHoraInicio: String? = null,
    @SerializedName("fecha_hora_fin") val fechaHoraFin: String? = null,
    @SerializedName("descripcion") val descripcion: String? = "",
    @SerializedName("estado") val estado: String? = "Reservado",
    @SerializedName("cantidad_sillas") val cantidadSillas: Int? = 0,
    @SerializedName("tipo_alquiler") val tipoAlquiler: String? = null
) {
    val idSeguro: Int get() = id ?: 0
    val horaInicioSegura: String get() = (horaInicio ?: "").trim().take(5)
    val horaFinSegura: String get() = (horaFin ?: "").trim().take(5)
    val descripcionSegura: String get() = descripcion?.takeIf { it.isNotBlank() } ?: "Reserva"
    val estadoSeguro: String get() = estado?.takeIf { it.isNotBlank() } ?: "Reservado"
    val sillasSeguras: Int get() = (cantidadSillas ?: 0).coerceAtLeast(0)
    val tipoAlquilerSeguro: String
        get() = tipoAlquiler?.trim()?.takeIf { it.isNotBlank() }?.lowercase()
            ?: when {
                idSalonComunal != null -> if (sillasSeguras > 0) "ambos" else "salon"
                sillasSeguras > 0 -> "sillas"
                else -> "salon"
            }
}

data class FranjaOcupacionDto(
    @SerializedName("hora") val hora: Int? = 0,
    @SerializedName("inicio") val inicio: String? = "",
    @SerializedName("fin") val fin: String? = "",
    @SerializedName("etiqueta") val etiqueta: String? = "",
    @SerializedName("ocupado") val ocupado: Boolean? = false,
    @SerializedName("salonOcupado") val salonOcupado: Boolean? = false,
    @SerializedName("sillasOcupadas") val sillasOcupadas: Int? = 0,
    @SerializedName("sillasDisponibles") val sillasDisponibles: Int? = 120
) {
    val horaSegura: Int
        get() = hora?.takeIf { it > 0 }
            ?: inicio?.trim()?.substringBefore(":")?.toIntOrNull()
            ?: 0

    val inicioSeguro: String
        get() = inicio?.takeIf { it.isNotBlank() } ?: "%02d:00".format(horaSegura)

    val finSeguro: String
        get() = fin?.takeIf { it.isNotBlank() } ?: "%02d:00".format(horaSegura + 1)

    val salonOcupadoSeguro: Boolean
        get() = (salonOcupado ?: ocupado) == true

    val estaOcupado: Boolean
        get() = (ocupado == true) || (salonOcupado == true)

    val sillasOcupadasSeguras: Int
        get() = (sillasOcupadas ?: 0).coerceAtLeast(0)

    val sillasDisponiblesSeguras: Int
        get() = (sillasDisponibles ?: 120).coerceAtLeast(0)
}

data class OcupacionAlquilerDto(
    @SerializedName("fecha") val fecha: String? = "",
    @SerializedName("reservasDelDia") val reservasDelDia: List<ReservaOcupacionDiaDto>? = emptyList(),
    @SerializedName("franjas") val franjas: List<FranjaOcupacionDto>? = emptyList(),
    @SerializedName("totalSillas") val totalSillas: Int? = 120
) {
    val reservasSeguras: List<ReservaOcupacionDiaDto> get() = reservasDelDia ?: emptyList()
    val franjasSeguras: List<FranjaOcupacionDto> get() = franjas ?: emptyList()
    val totalSillasSeguro: Int get() = totalSillas ?: 120
}

// =========================================================================
// 4. MÓDULO PQRS (/api/pqrs)
// =========================================================================

/**
 * Modelo blindado contra valores NULL en MySQL y filas duplicadas por JOIN con pqr_especifica.
 */
data class PqrsDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("descripcion") val descripcion: String? = "",
    @SerializedName("fecha_creacion") val fechaCreacion: String? = null,
    @SerializedName("estado") val estado: String? = "Pendiente",
    @SerializedName("tipo") val tipo: String? = "Petición",
    @SerializedName("nombre_usuario") val nombreUsuario: String? = null,
    @SerializedName("apellido_usuario") val apellidoUsuario: String? = null,
    @SerializedName("bloque") val bloque: String? = null,
    @SerializedName("numero") val numero: Int? = null,
    @SerializedName("interior") val interior: String? = null,
    @SerializedName("evidencia_url") val evidenciaUrl: String? = null,
    val ubicacionConsolidada: String? = null
) {
    val idSeguro: Int
        get() = id ?: 0

    val descripcionSegura: String
        get() = descripcion?.takeIf { it.isNotBlank() } ?: "Sin descripción detallada"

    val estadoSeguro: String
        get() = estado?.takeIf { it.isNotBlank() } ?: "Pendiente"

    val tipoSeguro: String
        get() = tipo?.takeIf { it.isNotBlank() } ?: "Petición"

    val fechaSegura: String
        get() = fechaCreacion?.take(10) ?: "Reciente"

    val ubicacionTexto: String
        get() {
            if (!ubicacionConsolidada.isNullOrBlank()) return ubicacionConsolidada
            val partes = mutableListOf<String>()
            if (!bloque.isNullOrBlank()) partes.add("Bloque $bloque")
            if (!interior.isNullOrBlank()) partes.add("Int $interior")
            if (numero != null) partes.add("Apto $numero")
            return partes.joinToString(" • ").ifEmpty { "Inmueble General" }
        }

    val autorTexto: String
        get() = "${nombreUsuario ?: ""} ${apellidoUsuario ?: ""}".trim()

    val urlEvidenciaCompleta: String?
        get() = evidenciaUrl?.takeIf { it.isNotBlank() }?.let {
            if (it.startsWith("http")) it else "${RetrofitClient.getServerRootUrl()}$it"
        }
}

/**
 * Consolida filas duplicadas cuando una misma queja_sugerencia tiene varios apartamentos
 * asociados en la tabla `pqr_especifica` (evita crash en LazyColumn en rol Administrador).
 */
fun consolidarPqrsDuplicadas(lista: List<PqrsDto>): List<PqrsDto> {
    if (lista.isEmpty()) return emptyList()
    return lista
        .groupBy { it.idSeguro }
        .map { (_, filas) ->
            val base = filas.first()
            val ubicaciones = filas.map { item ->
                val partes = mutableListOf<String>()
                if (!item.bloque.isNullOrBlank()) partes.add("Bloque ${item.bloque}")
                if (!item.interior.isNullOrBlank()) partes.add("Int ${item.interior}")
                if (item.numero != null) partes.add("Apto ${item.numero}")
                partes.joinToString(" • ")
            }.filter { it.isNotBlank() }.distinct()

            if (ubicaciones.size > 1) {
                base.copy(ubicacionConsolidada = ubicaciones.joinToString(" | "))
            } else {
                base
            }
        }
}

data class MiApartamentoResponse(
    @SerializedName("apartamento") val apartamento: MiApartamentoDto? = null
)

data class MiApartamentoDto(
    @SerializedName("idApartamento") val idApartamento: Int? = 0,
    @SerializedName("numeroApartamento") val numeroApartamento: Int? = 0,
    @SerializedName("interior") val interior: String? = "",
    @SerializedName("bloque") val bloque: String? = ""
)

data class CrearPqrsRequest(
    @SerializedName("descripcion") val descripcion: String,
    @SerializedName("tipo") val tipo: String,
    @SerializedName("idApartamento") val idApartamento: Int? = null
)

data class ActualizarPqrsRequest(
    @SerializedName("descripcion") val descripcion: String? = null,
    @SerializedName("estado") val estado: String? = null,
    @SerializedName("tipo") val tipo: String? = null
)

// =========================================================================
// 5. MÓDULO NOTICIAS (/api/noticias)
// =========================================================================

data class NoticiaDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("titulo") val titulo: String? = null,
    @SerializedName("contenido") val contenido: String? = null,
    @SerializedName("descripcion") val descripcion: String? = null,
    @SerializedName("fecha_publicacion") val fechaPublicacion: String? = null,
    @SerializedName("archivo_url") val archivoUrl: String? = null
) {
    val idSeguro: Int
        get() = id ?: 0

    val textoPrincipal: String
        get() = contenido?.takeIf { it.isNotBlank() }
            ?: descripcion?.takeIf { it.isNotBlank() }
            ?: titulo?.takeIf { it.isNotBlank() }
            ?: "Sin contenido"

    val fechaSegura: String
        get() = fechaPublicacion?.take(10) ?: "Reciente"

    /** URL absoluta de una imagen almacenada por el backend. */
    val urlImagenCompleta: String?
        get() = archivoUrl?.takeIf { it.isNotBlank() }?.let {
            if (it.startsWith("http")) it else "${RetrofitClient.getServerRootUrl()}$it"
        }
}

data class RestablecerPasswordRequest(
    @SerializedName("token") val token: String,
    @SerializedName("nuevaPassword") val nuevaPassword: String
)

data class TipoDocumentoDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("sigla") val sigla: String? = null,
    @SerializedName("nombre_documento") val nombreDocumento: String? = null
) {
    val idSeguro: Int get() = id ?: 0
    val etiqueta: String
        get() = "${sigla?.takeIf { it.isNotBlank() } ?: "Doc"} - ${nombreDocumento?.takeIf { it.isNotBlank() } ?: "Documento"}"
}

data class ApartamentoCatalogoDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("numero_apto") val numeroApto: Int? = null,
    @SerializedName("interior") val interior: String? = null,
    @SerializedName("bloque") val bloque: String? = null
) {
    val idSeguro: Int get() = id ?: 0
    val etiqueta: String
        get() = "Bloque ${bloque ?: "-"} • Apto ${numeroApto ?: "?"}" +
            (if (!interior.isNullOrBlank()) " (Int $interior)" else "")
}

data class CatalogosAdminResponse(
    @SerializedName("tiposDocumento") val tiposDocumento: List<TipoDocumentoDto>? = null,
    @SerializedName("apartamentos") val apartamentos: List<ApartamentoCatalogoDto>? = null
) {
    val tiposDocumentoSeguros: List<TipoDocumentoDto> get() = tiposDocumento ?: emptyList()
    val apartamentosSeguros: List<ApartamentoCatalogoDto> get() = apartamentos ?: emptyList()
}

data class CrearUsuarioAdminRequest(
    @SerializedName("primerNombre") val primerNombre: String,
    @SerializedName("segundoNombre") val segundoNombre: String? = null,
    @SerializedName("primerApellido") val primerApellido: String,
    @SerializedName("segundoApellido") val segundoApellido: String? = null,
    @SerializedName("idTipoDocumento") val idTipoDocumento: Int,
    @SerializedName("numeroDocumento") val numeroDocumento: String,
    @SerializedName("email") val email: String,
    @SerializedName("idApartamentos") val idApartamentos: List<Int>,
    @SerializedName("rol") val rol: String = "Propietario"
)

data class CredencialesProvisionalesDto(
    @SerializedName("email") val email: String? = null,
    @SerializedName("contrasenaProvisional") val contrasenaProvisional: String? = null
) {
    val emailSeguro: String get() = email ?: ""
    val claveSegura: String get() = contrasenaProvisional ?: ""
}

data class CrearUsuarioAdminResponse(
    @SerializedName("message") val message: String? = null,
    @SerializedName("mensaje") val mensaje: String? = null,
    @SerializedName("error") val error: String? = null,
    @SerializedName("credenciales") val credenciales: CredencialesProvisionalesDto? = null
) {
    val textoMensaje: String
        get() = message ?: mensaje ?: error ?: "Usuario registrado"
}

data class ActualizarUsuarioAdminRequest(
    @SerializedName("primerNombre") val primerNombre: String? = null,
    @SerializedName("segundoNombre") val segundoNombre: String? = null,
    @SerializedName("primerApellido") val primerApellido: String? = null,
    @SerializedName("segundoApellido") val segundoApellido: String? = null,
    @SerializedName("idTipoDocumento") val idTipoDocumento: Int? = null,
    @SerializedName("numeroDocumento") val numeroDocumento: String? = null,
    @SerializedName("email") val email: String? = null,
    @SerializedName("idApartamentos") val idApartamentos: List<Int>? = null,
    @SerializedName("rol") val rol: String? = null
)

data class CambiarEstadoUsuarioRequest(
    @SerializedName("nuevoEstado") val nuevoEstado: String
)

data class CambiarEstadoUsuarioResponse(
    @SerializedName("message") val message: String? = null,
    @SerializedName("mensaje") val mensaje: String? = null,
    @SerializedName("error") val error: String? = null,
    @SerializedName("advertencia") val advertencia: String? = null,
    @SerializedName("apartamentosOcupados") val apartamentosOcupados: List<Any>? = null
) {
    val textoMensaje: String
        get() = message ?: mensaje ?: "Estado actualizado"
    val advertenciaSegura: String?
        get() = advertencia?.takeIf { it.isNotBlank() }
    val ocupadosTexto: List<String>
        get() = apartamentosOcupados?.map { it.toString() } ?: emptyList()
}

data class CrearTipoMultaRequest(
    @SerializedName("numero") val numero: String,
    @SerializedName("descripcion") val descripcion: String,
    @SerializedName("valor") val valor: Double,
    @SerializedName("estado") val estado: String = "Activa"
)

data class ActualizarTipoMultaRequest(
    @SerializedName("numero") val numero: String? = null,
    @SerializedName("descripcion") val descripcion: String? = null,
    @SerializedName("valor") val valor: Double? = null,
    @SerializedName("estado") val estado: String? = null
)

data class CrearApartamentoRequest(
    @SerializedName("numero") val numero: String,
    @SerializedName("estado") val estado: String = "Activo",
    @SerializedName("idInterior") val idInterior: Int
)

data class ActualizarApartamentoRequest(
    @SerializedName("numero") val numero: String? = null,
    @SerializedName("estado") val estado: String? = null,
    @SerializedName("idInterior") val idInterior: Int? = null
)

// =========================================================================
// 6. DASHBOARD EN TIEMPO REAL Y REPORTES PDF (/api/dashboard, /api/reportes)
// =========================================================================

data class DashboardMetricasAdminDto(
    @SerializedName("pqrsPendientes") val pqrsPendientes: Int? = 0,
    @SerializedName("multasPendientes") val multasPendientes: Int? = 0,
    @SerializedName("alquileresActivos") val alquileresActivos: Int? = 0,
    @SerializedName("totalPropietarios") val totalPropietarios: Int? = 0
) {
    val pqrsPendientesSeguro: Int get() = pqrsPendientes ?: 0
    val multasPendientesSeguro: Int get() = multasPendientes ?: 0
    val alquileresActivosSeguro: Int get() = alquileresActivos ?: 0
    val totalPropietariosSeguro: Int get() = totalPropietarios ?: 0
}

data class ActividadRecienteDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("tipo") val tipo: String? = null,
    @SerializedName("titulo") val titulo: String? = null,
    @SerializedName("detalle") val detalle: String? = null,
    @SerializedName("fecha") val fecha: String? = null
) {
    val tipoSeguro: String get() = tipo?.takeIf { it.isNotBlank() } ?: "evento"
    val tituloSeguro: String get() = titulo?.takeIf { it.isNotBlank() } ?: "Actividad reciente"
    val detalleSeguro: String get() = detalle?.takeIf { it.isNotBlank() } ?: ""
    val fechaSegura: String get() = fecha?.take(10)?.takeIf { it.isNotBlank() } ?: "Reciente"
    val idSeguro: String get() = id?.takeIf { it.isNotBlank() } ?: "${tipoSeguro}_${tituloSeguro}_${fechaSegura}"
}

data class SistemaEstadoDto(
    @SerializedName("apiOk") val apiOk: Boolean? = true,
    @SerializedName("dbOk") val dbOk: Boolean? = true,
    @SerializedName("dbLatencyMs") val dbLatencyMs: Int? = 0,
    @SerializedName("latenciaMs") val latenciaMs: Int? = 0,
    @SerializedName("servidorTimestamp") val servidorTimestamp: String? = null
) {
    val apiOkSeguro: Boolean get() = apiOk ?: true
    val dbOkSeguro: Boolean get() = dbOk ?: true
    val latenciaSegura: Int get() = dbLatencyMs ?: latenciaMs ?: 0
}

data class DashboardAdminResponse(
    @SerializedName("metricas") val metricas: DashboardMetricasAdminDto? = null,
    @SerializedName("actividadReciente") val actividadReciente: List<ActividadRecienteDto>? = null,
    @SerializedName("sistema") val sistema: SistemaEstadoDto? = null
) {
    val metricasSeguras: DashboardMetricasAdminDto get() = metricas ?: DashboardMetricasAdminDto()
    val actividadSegura: List<ActividadRecienteDto> get() = actividadReciente ?: emptyList()
    val sistemaSeguro: SistemaEstadoDto get() = sistema ?: SistemaEstadoDto()
}

data class DashboardPropietarioDto(
    @SerializedName("nombre") val nombre: String? = null,
    @SerializedName("apartamento") val apartamento: String? = null,
    @SerializedName("alDia") val alDia: Boolean? = true
) {
    val nombreSeguro: String get() = nombre?.takeIf { it.isNotBlank() } ?: "Residente"
    val apartamentoSeguro: String get() = apartamento?.takeIf { it.isNotBlank() } ?: "Apartamento asignado"
    val alDiaSeguro: Boolean get() = alDia ?: true
}

data class DashboardMetricasResidenteDto(
    @SerializedName("multasPendientes") val multasPendientes: Int? = 0,
    @SerializedName("multasResueltas") val multasResueltas: Int? = 0,
    @SerializedName("reservasActivas") val reservasActivas: Int? = 0,
    @SerializedName("noticiasActivas") val noticiasActivas: Int? = 0,
    @SerializedName("pqrsActivas") val pqrsActivas: Int? = 0
) {
    val multasPendientesSeguro: Int get() = multasPendientes ?: 0
    val multasResueltasSeguro: Int get() = multasResueltas ?: 0
    val reservasActivasSeguro: Int get() = reservasActivas ?: 0
    val noticiasActivasSeguro: Int get() = noticiasActivas ?: 0
    val pqrsActivasSeguro: Int get() = pqrsActivas ?: 0
}

data class NotificacionResidenteDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("tipo") val tipo: String? = null,
    @SerializedName("urgencia") val urgencia: String? = null,
    @SerializedName("titulo") val titulo: String? = null,
    @SerializedName("mensaje") val mensaje: String? = null,
    @SerializedName("fecha") val fecha: String? = null
) {
    val tituloSegura: String get() = titulo?.takeIf { it.isNotBlank() } ?: "Notificación"
    val mensajeSeguro: String get() = mensaje?.takeIf { it.isNotBlank() } ?: ""
    val urgenciaSegura: String get() = urgencia?.takeIf { it.isNotBlank() } ?: "info"
    val fechaSegura: String get() = fecha?.take(10)?.takeIf { it.isNotBlank() } ?: "Reciente"
    val idSeguro: String get() = id?.takeIf { it.isNotBlank() } ?: "${urgenciaSegura}_${tituloSegura}_${fechaSegura}"
}

data class DashboardResidenteResponse(
    @SerializedName("propietario") val propietario: DashboardPropietarioDto? = null,
    @SerializedName("metricas") val metricas: DashboardMetricasResidenteDto? = null,
    @SerializedName("notificaciones") val notificaciones: List<NotificacionResidenteDto>? = null,
    @SerializedName("proximasReservas") val proximasReservas: List<AlquilerDto>? = null,
    @SerializedName("ultimasNoticias") val ultimasNoticias: List<NoticiaDto>? = null,
    @SerializedName("sistema") val sistema: SistemaEstadoDto? = null
) {
    val propietarioSeguro: DashboardPropietarioDto get() = propietario ?: DashboardPropietarioDto()
    val metricasSeguras: DashboardMetricasResidenteDto get() = metricas ?: DashboardMetricasResidenteDto()
    val notificacionesSeguras: List<NotificacionResidenteDto> get() = notificaciones ?: emptyList()
    val reservasSeguras: List<AlquilerDto> get() = proximasReservas ?: emptyList()
    val noticiasSeguras: List<NoticiaDto> get() = (ultimasNoticias ?: emptyList()).take(3)
    val sistemaSeguro: SistemaEstadoDto get() = sistema ?: SistemaEstadoDto()
}

/** PUT /api/alquileres/configuracion (Admin): tarifas oficiales e inventario de sillas */
data class ActualizarConfiguracionAlquilerRequest(
    @SerializedName("valorHoraSalon") val valorHoraSalon: Int? = null,
    @SerializedName("valorHoraSillas") val valorHoraSillas: Int? = null,
    @SerializedName("totalSillas") val totalSillas: Int? = null
)

// =========================================================================
// 7. CENTRO DE NOTIFICACIONES (/api/notificaciones)
// =========================================================================

data class NotificacionItemDto(
    @SerializedName("id") val id: Int? = 0,
    @SerializedName("tipo") val tipo: String? = null,
    @SerializedName("modulo") val modulo: String? = null,
    @SerializedName("referencia_id") val referenciaId: Int? = null,
    @SerializedName("titulo") val titulo: String? = null,
    @SerializedName("mensaje") val mensaje: String? = null,
    @SerializedName("leida") val leida: Boolean? = false,
    @SerializedName("fecha_creacion") val fechaCreacion: String? = null
) {
    val idSeguro: Int get() = id ?: 0
    val tipoSeguro: String get() = tipo?.takeIf { it.isNotBlank() } ?: "general"
    val moduloSeguro: String get() = modulo?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "dashboard"
    val tituloSeguro: String get() = titulo?.takeIf { it.isNotBlank() } ?: "Notificación"
    val mensajeSeguro: String get() = mensaje?.takeIf { it.isNotBlank() } ?: ""
    val leidaSegura: Boolean get() = leida == true
    val fechaSegura: String get() = fechaCreacion?.take(16)?.replace("T", " ")?.takeIf { it.isNotBlank() } ?: "Reciente"
}

data class NotificacionesCentroResponse(
    @SerializedName("notificaciones") val notificaciones: List<NotificacionItemDto>? = emptyList(),
    @SerializedName("noLeidas") val noLeidas: Int? = null
) {
    val notificacionesSeguras: List<NotificacionItemDto> get() = notificaciones ?: emptyList()
    val noLeidasSeguras: Int get() = noLeidas ?: notificacionesSeguras.count { !it.leidaSegura }
}
