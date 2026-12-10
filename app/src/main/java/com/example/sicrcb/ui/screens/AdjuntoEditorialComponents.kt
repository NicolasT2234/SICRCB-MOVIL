package com.example.sicrcb.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.sicrcb.data.repository.ArchivoAdjunto
import com.example.sicrcb.data.repository.esUrlPdf
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBackground
import com.example.sicrcb.ui.theme.EditorialBorder
import com.example.sicrcb.ui.theme.EditorialDanger
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.ui.theme.EditorialSurfaceMuted
import java.util.Locale

@Composable
fun EditorialAdjuntoPickerRow(
    adjunto: ArchivoAdjunto?,
    cargando: Boolean,
    error: String?,
    enabled: Boolean = true,
    titulo: String = "Evidencia adjunta (opcional)",
    subtitulo: String = "JPG, PNG, WEBP o PDF (máx. 5 MB)",
    onElegirImagen: () -> Unit,
    onElegirPdf: () -> Unit,
    onQuitar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(EditorialBackground, RoundedCornerShape(10.dp))
            .border(1.dp, EditorialBorder, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = titulo,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = EditorialInk
            )
            Text(
                text = subtitulo,
                fontSize = 12.sp,
                color = EditorialInkSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onElegirImagen,
                enabled = enabled && !cargando,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EditorialBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = EditorialSurface,
                    contentColor = EditorialAccent
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Elegir imagen",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onElegirPdf,
                enabled = enabled && !cargando,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EditorialBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = EditorialSurface,
                    contentColor = EditorialAccent
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Elegir PDF",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (cargando) {
            Text(
                text = "Procesando archivo...",
                fontSize = 12.sp,
                color = EditorialInkSecondary
            )
        }

        if (adjunto != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = EditorialSurfaceMuted,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EditorialBorder),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = adjunto.nombre,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val tipoEtiqueta = if (adjunto.esPdf) "PDF" else "Imagen"
                        Text(
                            text = "$tipoEtiqueta · ${formatearTamanoAdjunto(adjunto.bytes.size)}",
                            fontSize = 12.sp,
                            color = EditorialInkSecondary
                        )
                    }

                    TextButton(
                        onClick = onQuitar,
                        enabled = enabled && !cargando,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Quitar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialDanger
                        )
                    }
                }
            }
        }

        if (!error.isNullOrBlank()) {
            EditorialFeedbackStrip(
                message = error,
                isError = true
            )
        }
    }
}

@Composable
fun EditorialAdjuntoVisualizador(
    urlCompleta: String,
    etiqueta: String,
    onAbrirZoom: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (urlCompleta.isBlank()) return
    val context = LocalContext.current

    if (esUrlPdf(urlCompleta)) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = EditorialSurfaceMuted,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, EditorialBorder),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = etiqueta,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialInkLabel
                    )
                    Text(
                        text = "Documento PDF adjunto",
                        fontSize = 12.sp,
                        color = EditorialInkSecondary
                    )
                }

                TextButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(urlCompleta))
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, etiqueta))
                            }
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Abrir PDF",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialAccent
                    )
                }
            }
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = etiqueta,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = EditorialInkLabel
            )
            AsyncImage(
                model = urlCompleta,
                contentDescription = etiqueta,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, EditorialBorder, RoundedCornerShape(10.dp))
                    .clickable { onAbrirZoom(urlCompleta) }
            )
            Text(
                text = "Tocar para ampliar",
                fontSize = 11.sp,
                color = EditorialInkSecondary
            )
        }
    }
}

@Composable
fun EditorialZoomImagenDialog(
    url: String?,
    onDismiss: () -> Unit
) {
    if (url.isNullOrBlank()) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EditorialSurface,
        shape = RoundedCornerShape(12.dp),
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cerrar",
                    color = EditorialAccent,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        text = {
            AsyncImage(
                model = url,
                contentDescription = "Imagen ampliada",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
            )
        }
    )
}

private fun formatearTamanoAdjunto(bytes: Int): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
