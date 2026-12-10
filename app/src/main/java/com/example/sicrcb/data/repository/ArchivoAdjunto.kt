package com.example.sicrcb.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.Locale

const val MAX_BYTES_ADJUNTO = 5 * 1024 * 1024

private val MIMES_PERMITIDOS_ADJUNTO = setOf(
    "image/jpeg",
    "image/jpg",
    "image/png",
    "image/webp",
    "application/pdf"
)

private val EXTENSIONES_PERMITIDAS_ADJUNTO = listOf(
    ".jpg",
    ".jpeg",
    ".png",
    ".webp",
    ".pdf"
)

data class ArchivoAdjunto(
    val bytes: ByteArray,
    val nombre: String,
    val mimeType: String,
    val uriString: String? = null
) {
    val esPdf: Boolean
        get() = mimeType.contains("pdf", ignoreCase = true) || nombre.endsWith(".pdf", ignoreCase = true)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ArchivoAdjunto) return false
        return bytes.contentEquals(other.bytes) &&
            nombre == other.nombre &&
            mimeType == other.mimeType &&
            uriString == other.uriString
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + nombre.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + (uriString?.hashCode() ?: 0)
        return result
    }
}

fun validarArchivoAdjunto(
    nombre: String,
    mimeType: String,
    tamanioBytes: Int
): String? {
    if (tamanioBytes <= 0) {
        return "El archivo seleccionado está vacío."
    }
    if (tamanioBytes > MAX_BYTES_ADJUNTO) {
        return "El archivo supera el tamaño máximo permitido de 5 MB."
    }
    val mimeNorm = mimeType.trim().lowercase(Locale.US).substringBefore(";").trim()
    val nombreNorm = nombre.trim().lowercase(Locale.US)
    val mimeValido = mimeNorm in MIMES_PERMITIDOS_ADJUNTO
    val extensionValida = EXTENSIONES_PERMITIDAS_ADJUNTO.any { nombreNorm.endsWith(it) }
    if (!mimeValido && !extensionValida) {
        return "Formato no permitido. Solo se aceptan imágenes JPG, PNG, WEBP o archivos PDF."
    }
    return null
}

suspend fun leerArchivoAdjuntoDesdeUri(
    appContext: Context,
    uri: Uri
): Result<ArchivoAdjunto> = withContext(Dispatchers.IO) {
    try {
        val resolver = appContext.contentResolver
        val mimeCrudo = resolver.getType(uri)?.trim().orEmpty()
        var nombreDetectado: String? = null
        var tamanoReportado: Long? = null

        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idxNombre = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idxNombre >= 0 && !cursor.isNull(idxNombre)) {
                    nombreDetectado = cursor.getString(idxNombre)
                }
                val idxSize = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idxSize >= 0 && !cursor.isNull(idxSize)) {
                    tamanoReportado = cursor.getLong(idxSize)
                }
            }
        }

        if (tamanoReportado != null && tamanoReportado!! > MAX_BYTES_ADJUNTO) {
            return@withContext Result.failure(
                IllegalArgumentException("El archivo supera el tamaño máximo permitido de 5 MB.")
            )
        }

        val mimeNormalizado = inferirMimeAdjunto(mimeCrudo, nombreDetectado.orEmpty())
        val nombreFinal = nombreDetectado?.takeIf { it.isNotBlank() }
            ?: generarNombreRespaldo(mimeNormalizado)

        val stream = resolver.openInputStream(uri)
            ?: return@withContext Result.failure(
                IllegalStateException("No se pudo abrir el archivo seleccionado.")
            )

        val bytes = stream.use { input ->
            val buffer = ByteArray(8 * 1024)
            val salida = ByteArrayOutputStream()
            var totalLeido = 0
            while (true) {
                val leidos = input.read(buffer)
                if (leidos == -1) break
                totalLeido += leidos
                if (totalLeido > MAX_BYTES_ADJUNTO) {
                    return@withContext Result.failure(
                        IllegalArgumentException("El archivo supera el tamaño máximo permitido de 5 MB.")
                    )
                }
                salida.write(buffer, 0, leidos)
            }
            salida.toByteArray()
        }

        val errorValidacion = validarArchivoAdjunto(
            nombre = nombreFinal,
            mimeType = mimeNormalizado,
            tamanioBytes = bytes.size
        )
        if (errorValidacion != null) {
            return@withContext Result.failure(IllegalArgumentException(errorValidacion))
        }

        Result.success(
            ArchivoAdjunto(
                bytes = bytes,
                nombre = nombreFinal,
                mimeType = mimeNormalizado,
                uriString = uri.toString()
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun construirMultipartAdjunto(
    fieldName: String,
    adjunto: ArchivoAdjunto
): MultipartBody.Part {
    val mimeSeguro = adjunto.mimeType.trim().ifBlank {
        if (adjunto.esPdf) "application/pdf" else "image/jpeg"
    }
    val mediaType = mimeSeguro.toMediaTypeOrNull()
    val body = adjunto.bytes.toRequestBody(mediaType)
    val nombreSeguro = adjunto.nombre.trim().ifBlank {
        if (adjunto.esPdf) "documento.pdf" else "imagen.jpg"
    }
    return MultipartBody.Part.createFormData(fieldName, nombreSeguro, body)
}

fun esUrlPdf(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val limpio = url.trim().substringBefore("?").substringBefore("#").lowercase(Locale.US)
    return limpio.endsWith(".pdf")
}

private fun inferirMimeAdjunto(mimeRaw: String, nombre: String): String {
    val mimeNorm = mimeRaw.trim().lowercase(Locale.US).substringBefore(";").trim()
    if (mimeNorm.isNotBlank() && mimeNorm != "application/octet-stream") {
        return if (mimeNorm == "image/jpg") "image/jpeg" else mimeNorm
    }
    val nombreNorm = nombre.trim().lowercase(Locale.US)
    return when {
        nombreNorm.endsWith(".pdf") -> "application/pdf"
        nombreNorm.endsWith(".png") -> "image/png"
        nombreNorm.endsWith(".webp") -> "image/webp"
        nombreNorm.endsWith(".jpg") || nombreNorm.endsWith(".jpeg") -> "image/jpeg"
        else -> mimeNorm
    }
}

private fun generarNombreRespaldo(mimeType: String): String {
    val marca = System.currentTimeMillis()
    return when (mimeType.lowercase(Locale.US)) {
        "application/pdf" -> "documento_$marca.pdf"
        "image/png" -> "imagen_$marca.png"
        "image/webp" -> "imagen_$marca.webp"
        else -> "imagen_$marca.jpg"
    }
}
