package com.example.sicrcb.data.repository

import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.NoticiaDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

data class ImagenNoticiaAdjunta(
    val bytes: ByteArray,
    val nombre: String,
    val mimeType: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ImagenNoticiaAdjunta) return false
        return bytes.contentEquals(other.bytes) &&
            nombre == other.nombre &&
            mimeType == other.mimeType
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + nombre.hashCode()
        result = 31 * result + mimeType.hashCode()
        return result
    }
}

interface NoticiasRepository {
    suspend fun listarTodasNoticias(): List<NoticiaDto>
    suspend fun listarNoticiasDestacadas(): List<NoticiaDto>
    suspend fun crearNoticia(
        descripcion: String,
        fechaPublicacion: String,
        imagen: ImagenNoticiaAdjunta? = null
    ): OperacionResponse
    suspend fun actualizarNoticia(
        id: Int,
        descripcion: String,
        fechaPublicacion: String,
        imagen: ImagenNoticiaAdjunta? = null
    ): OperacionResponse
    suspend fun eliminarNoticia(id: Int): OperacionResponse
}

class RemoteNoticiasRepository(
    private val apiService: ApiService
) : NoticiasRepository {

    override suspend fun listarTodasNoticias(): List<NoticiaDto> {
        return apiService.listarTodasNoticias()
    }

    override suspend fun listarNoticiasDestacadas(): List<NoticiaDto> {
        return apiService.listarNoticiasDestacadas()
    }

    override suspend fun crearNoticia(
        descripcion: String,
        fechaPublicacion: String,
        imagen: ImagenNoticiaAdjunta?
    ): OperacionResponse {
        val textMediaType = "text/plain".toMediaTypeOrNull()
        val descBody = descripcion.toRequestBody(textMediaType)
        val fechaBody = fechaPublicacion.toRequestBody(textMediaType)
        val archivoPart = construirParteArchivo(imagen)
        return apiService.crearNoticia(
            descripcion = descBody,
            fechaPublicacion = fechaBody,
            archivo = archivoPart
        )
    }

    override suspend fun actualizarNoticia(
        id: Int,
        descripcion: String,
        fechaPublicacion: String,
        imagen: ImagenNoticiaAdjunta?
    ): OperacionResponse {
        val textMediaType = "text/plain".toMediaTypeOrNull()
        val descBody = descripcion.toRequestBody(textMediaType)
        val fechaBody = fechaPublicacion.toRequestBody(textMediaType)
        val archivoPart = construirParteArchivo(imagen)
        return apiService.actualizarNoticia(
            id = id,
            descripcion = descBody,
            fechaPublicacion = fechaBody,
            archivo = archivoPart
        )
    }

    override suspend fun eliminarNoticia(id: Int): OperacionResponse {
        return apiService.eliminarNoticia(id = id)
    }

    private fun construirParteArchivo(imagen: ImagenNoticiaAdjunta?): MultipartBody.Part? {
        if (imagen == null) return null
        val mediaType = imagen.mimeType.ifBlank { "image/jpeg" }.toMediaTypeOrNull()
        val body = imagen.bytes.toRequestBody(mediaType)
        return MultipartBody.Part.createFormData(
            "archivo",
            imagen.nombre.ifBlank { "imagen.jpg" },
            body
        )
    }
}
