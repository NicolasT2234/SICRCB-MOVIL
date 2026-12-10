package com.example.sicrcb.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBorder
import com.example.sicrcb.ui.theme.EditorialDanger
import com.example.sicrcb.ui.theme.EditorialDangerBg
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialSuccess
import com.example.sicrcb.ui.theme.EditorialSuccessBg
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.ui.theme.EditorialSurfaceMuted

data class EditorialMetricItem(
    val label: String,
    val value: String,
    val highlight: Boolean = false,
    val onClick: (() -> Unit)? = null
)

@Composable
fun EditorialFeedbackStrip(
    message: String?,
    isError: Boolean,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (message.isNullOrBlank()) return
    val accent = if (isError) EditorialDanger else EditorialSuccess
    val bg = if (isError) EditorialDangerBg else EditorialSuccessBg

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(bg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accent)
        )
        Text(
            text = message,
            color = accent,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )
        if (onDismiss != null) {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Cerrar",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun EditorialLoadingState(
    label: String = "Cargando información...",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(
            color = EditorialAccent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            fontSize = 13.sp,
            color = EditorialInkSecondary
        )
    }
}

@Composable
fun EditorialErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        EditorialFeedbackStrip(
            message = message,
            isError = true
        )
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = EditorialAccent,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(10.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = "Reintentar",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }
    }
}

@Composable
fun EditorialEmptyBlock(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = EditorialSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, EditorialBorder),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorialInk
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = EditorialInkSecondary
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EditorialAccent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = EditorialAccent)
                ) {
                    Text(
                        text = actionLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun EditorialMetricGrid(
    items: List<EditorialMetricItem>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { item ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .let { base ->
                                if (item.onClick != null) {
                                    base.clickable(onClick = item.onClick)
                                } else {
                                    base
                                }
                            },
                        color = EditorialSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, EditorialBorder),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.value,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (item.highlight) EditorialAccent else EditorialInk
                            )
                            Text(
                                text = item.label,
                                fontSize = 12.sp,
                                color = EditorialInkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun EditorialSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = EditorialInk
        )
        trailing?.invoke()
    }
}

@Composable
fun EditorialFilterRow(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val activo = option == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (activo) EditorialAccent else EditorialSurface)
                    .border(
                        width = 1.dp,
                        color = if (activo) EditorialAccent else EditorialBorder,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelect(option) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = option,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (activo) Color.White else EditorialInkLabel,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun EditorialReportRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    emphasized: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        color = if (emphasized) EditorialSurfaceMuted else EditorialSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (emphasized) EditorialAccent.copy(alpha = 0.35f) else EditorialBorder),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialInk
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = EditorialInkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "PDF",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) EditorialAccent else EditorialInkSecondary
            )
        }
    }
}

@Composable
fun EditorialStatusLine(
    apiOk: Boolean,
    dbOk: Boolean,
    latencyMs: Int,
    modifier: Modifier = Modifier
) {
    val todoOk = apiOk && dbOk
    val dotColor = if (todoOk) EditorialSuccess else EditorialDanger
    val statusText = when {
        todoOk -> "API operativa · Base de datos ${latencyMs} ms"
        !apiOk -> "API con intermitencias"
        else -> "Base de datos sin respuesta"
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = statusText,
            fontSize = 12.sp,
            color = if (todoOk) EditorialInkSecondary else EditorialDanger,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun EditorialPorteriaBlock(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = EditorialSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, EditorialBorder),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "PORTERÍA 24/7",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.8.sp,
                color = EditorialAccent
            )
            Text(
                text = "Atención y emergencias del conjunto",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorialInk
            )
            Text(
                text = "Calle 52 Sur #79B-15 · Lun–Sáb 8:00 a.m.–12:00 m. y 2:00–4:00 p.m.",
                fontSize = 12.sp,
                color = EditorialInkSecondary
            )
            HorizontalDivider(
                color = EditorialBorder,
                thickness = 1.dp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:6010000001")))
                        }
                    },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        text = "Fijo (601) 000 0001",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialAccent
                    )
                }
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+573208524187")))
                        }
                    },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        text = "Celular 320 8524187",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialAccent
                    )
                }
                TextButton(
                    onClick = {
                        runCatching {
                            val intentMail = Intent(
                                Intent.ACTION_SENDTO,
                                Uri.parse("mailto:administracion@conjunto.com")
                            )
                            context.startActivity(Intent.createChooser(intentMail, "Enviar correo"))
                        }
                    },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        text = "Correo",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialInkLabel
                    )
                }
            }
        }
    }
}
