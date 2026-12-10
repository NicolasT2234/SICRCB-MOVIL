package com.example.sicrcb.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBackground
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
import com.example.sicrcb.ui.theme.EditorialWarning
import com.example.sicrcb.ui.theme.EditorialWarningBg
import com.example.sicrcb.viewmodel.ResidenteDashboardUiState
import com.example.sicrcb.viewmodel.ResidenteDashboardViewModel

@Composable
fun ResidenteDashboardScreen(
    viewModel: ResidenteDashboardViewModel,
    tokenManager: TokenManager,
    onIrAModulo: (String) -> Unit,
    notificacionesNoLeidas: Int = 0,
    onAbrirNotificaciones: () -> Unit = { onIrAModulo("notificaciones") }
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.cargar()
    }

    ResidenteDashboardContent(
        state = state,
        onRefresh = { viewModel.cargar(forzar = true) },
        onRetry = { viewModel.reintentar() },
        onToggleSoloUrgentes = { viewModel.alternarSoloUrgentes(it) },
        onDescargarPazYSalvo = {
            viewModel.descargarReporte(
                descarga = {
                    descargarYAbrirPdf(
                        context = appContext,
                        tokenManager = tokenManager,
                        endpointRelativo = "reportes/residente/paz-y-salvo-pdf",
                        nombreArchivo = "paz_y_salvo.pdf"
                    )
                },
                nombreArchivo = "paz_y_salvo.pdf"
            )
        },
        onDescargarComprobanteReserva = { reservaId ->
            val nombre = "comprobante_reserva_$reservaId.pdf"
            viewModel.descargarReporte(
                descarga = {
                    descargarYAbrirPdf(
                        context = appContext,
                        tokenManager = tokenManager,
                        endpointRelativo = "reportes/residente/comprobante-reserva-pdf/$reservaId",
                        nombreArchivo = nombre
                    )
                },
                nombreArchivo = nombre
            )
        },
        onIrAModulo = onIrAModulo,
        onDismissFeedback = { viewModel.limpiarFeedback() },
        notificacionesNoLeidas = notificacionesNoLeidas,
        onAbrirNotificaciones = onAbrirNotificaciones
    )
}

@Composable
fun ResidenteDashboardContent(
    state: ResidenteDashboardUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onToggleSoloUrgentes: (Boolean) -> Unit,
    onDescargarPazYSalvo: () -> Unit,
    onDescargarComprobanteReserva: (Int) -> Unit,
    onIrAModulo: (String) -> Unit,
    onDismissFeedback: () -> Unit,
    notificacionesNoLeidas: Int = 0,
    onAbrirNotificaciones: () -> Unit = { onIrAModulo("notificaciones") }
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorialBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ResidenteDashboardHeader(
                state = state,
                onRefresh = onRefresh
            )
        }

        val feedbackMessage = when (state) {
            is ResidenteDashboardUiState.Success -> state.feedbackMessage
            is ResidenteDashboardUiState.Empty -> state.feedbackMessage
            else -> null
        }
        val feedbackIsError = when (state) {
            is ResidenteDashboardUiState.Success -> state.feedbackIsError
            is ResidenteDashboardUiState.Empty -> state.feedbackIsError
            else -> false
        }
        if (!feedbackMessage.isNullOrBlank()) {
            item {
                EditorialFeedbackStrip(
                    message = feedbackMessage,
                    isError = feedbackIsError,
                    onDismiss = onDismissFeedback
                )
            }
        }

        val descargando = (state as? ResidenteDashboardUiState.Success)?.descargandoPdf
            ?: (state as? ResidenteDashboardUiState.Empty)?.descargandoPdf
            ?: false
        if (descargando) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = EditorialAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Descargando PDF...",
                        fontSize = 12.sp,
                        color = EditorialInkSecondary
                    )
                }
            }
        }

        when (state) {
            is ResidenteDashboardUiState.Loading -> {
                item {
                    EditorialLoadingState(label = "Cargando tu resumen residencial...")
                }
            }

            is ResidenteDashboardUiState.Error -> {
                item {
                    if (state.isUnauthorized) {
                        EditorialFeedbackStrip(
                            message = state.message,
                            isError = true
                        )
                    } else {
                        EditorialErrorState(
                            message = state.message,
                            onRetry = onRetry
                        )
                    }
                }
            }

            is ResidenteDashboardUiState.Empty -> {
                item {
                    ResidenteCentroNotificacionesBlock(
                        noLeidas = notificacionesNoLeidas,
                        onClick = onAbrirNotificaciones
                    )
                }
                item {
                    EditorialEmptyBlock(
                        title = "Sin novedades activas",
                        subtitle = "No tienes multas pendientes, reservas próximas ni avisos recientes.",
                        actionLabel = "Explorar reservas",
                        onAction = { onIrAModulo("reservas") }
                    )
                }
                item {
                    ResidenteAccionesRapidas(
                        descargandoPdf = state.descargandoPdf,
                        onDescargarPazYSalvo = onDescargarPazYSalvo,
                        onIrAModulo = onIrAModulo
                    )
                }
            }

            is ResidenteDashboardUiState.Success -> {
                val model = state.model
                item {
                    ResidenteCentroNotificacionesBlock(
                        noLeidas = notificacionesNoLeidas,
                        onClick = onAbrirNotificaciones
                    )
                }
                item {
                    EditorialMetricGrid(
                        items = listOf(
                            EditorialMetricItem(
                                label = "Multas pendientes",
                                value = model.multasPendientes.toString(),
                                highlight = model.multasPendientes > 0,
                                onClick = { onIrAModulo("multas") }
                            ),
                            EditorialMetricItem(
                                label = "Reservas activas",
                                value = model.reservasActivas.toString(),
                                onClick = { onIrAModulo("reservas") }
                            ),
                            EditorialMetricItem(
                                label = "PQRS activas",
                                value = model.pqrsActivas.toString(),
                                onClick = { onIrAModulo("pqrs") }
                            ),
                            EditorialMetricItem(
                                label = "Comunicados",
                                value = model.noticiasActivas.toString(),
                                onClick = { onIrAModulo("noticias") }
                            )
                        )
                    )
                }

                item {
                    ResidenteAccionesRapidas(
                        descargandoPdf = state.descargandoPdf,
                        onDescargarPazYSalvo = onDescargarPazYSalvo,
                        onIrAModulo = onIrAModulo
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialSectionHeader(title = "Avisos")
                        if (model.notificaciones.isNotEmpty()) {
                            EditorialFilterRow(
                                options = listOf("Todas", "Urgentes"),
                                selected = if (state.soloUrgentes) "Urgentes" else "Todas",
                                onSelect = { seleccion ->
                                    onToggleSoloUrgentes(seleccion == "Urgentes")
                                }
                            )
                        }
                    }
                }

                val notificacionesVisibles = state.notificacionesFiltradas
                if (notificacionesVisibles.isEmpty()) {
                    item {
                        EditorialEmptyBlock(
                            title = if (state.soloUrgentes) "Sin avisos urgentes" else "Sin avisos recientes",
                            subtitle = if (state.soloUrgentes) {
                                "No hay notificaciones marcadas como urgentes en este momento."
                            } else {
                                "Cuando la administración registre avisos aparecerán aquí."
                            }
                        )
                    }
                } else {
                    itemsIndexed(
                        items = notificacionesVisibles,
                        key = { index, item -> "${item.idSeguro}_$index" }
                    ) { _, notif ->
                        val urgente = notif.urgenciaSegura.trim().equals("urgente", ignoreCase = true)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = if (urgente) EditorialDangerBg else EditorialSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (urgente) EditorialDanger.copy(alpha = 0.25f) else EditorialBorder
                            ),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                if (urgente) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(EditorialDanger)
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = notif.tituloSegura,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (urgente) EditorialDanger else EditorialInk,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = notif.fechaSegura,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            color = EditorialInkSecondary
                                        )
                                    }
                                    if (notif.mensajeSeguro.isNotBlank()) {
                                        Text(
                                            text = notif.mensajeSeguro,
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            color = EditorialInkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (model.proximasReservas.isNotEmpty()) {
                    item {
                        EditorialSectionHeader(
                            title = "Próximas reservas",
                            trailing = {
                                TextButton(
                                    onClick = { onIrAModulo("reservas") },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(
                                        text = "Ver todas",
                                        fontSize = 12.sp,
                                        color = EditorialAccent,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        )
                    }

                    itemsIndexed(
                        items = model.proximasReservas,
                        key = { index, reserva -> "res_dash_${reserva.idSeguro}_$index" }
                    ) { _, reserva ->
                        val etiquetaTipo = reserva.tipoAlquilerSeguro.uppercase()
                        val encabezadoReserva = if (reserva.idSeguro > 0) {
                            "Reserva #${reserva.idSeguro} · $etiquetaTipo"
                        } else {
                            etiquetaTipo
                        }
                        val horarioTexto = formatearHorarioReserva(
                            inicioRaw = reserva.horaInicioSegura,
                            finRaw = reserva.horaFinSegura
                        )
                        val detalleSillas = if (
                            reserva.tipoAlquilerSeguro.equals("sillas", ignoreCase = true) &&
                            reserva.sillasSeguras > 0
                        ) {
                            " · ${reserva.sillasSeguras} sillas"
                        } else {
                            ""
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = EditorialSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EditorialBorder),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = encabezadoReserva,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EditorialAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    EstadoChip(estado = reserva.estadoSeguro)
                                }
                                Text(
                                    text = reserva.descripcionSegura,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = EditorialInk,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$horarioTexto$detalleSillas",
                                    fontSize = 12.sp,
                                    color = EditorialInkSecondary
                                )
                                if (reserva.idSeguro > 0) {
                                    TextButton(
                                        onClick = { onDescargarComprobanteReserva(reserva.idSeguro) },
                                        enabled = !state.descargandoPdf,
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(
                                            text = "Descargar comprobante PDF",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = EditorialAccent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (model.ultimasNoticias.isNotEmpty()) {
                    item {
                        EditorialSectionHeader(
                            title = "Comunicados recientes",
                            trailing = {
                                TextButton(
                                    onClick = { onIrAModulo("noticias") },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(
                                        text = "Cartelera",
                                        fontSize = 12.sp,
                                        color = EditorialAccent,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        )
                    }

                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = EditorialSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EditorialBorder),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                model.ultimasNoticias.forEachIndexed { index, noticia ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onIrAModulo("noticias") }
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = noticia.textoPrincipal,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = EditorialInk,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = noticia.fechaSegura,
                                            fontSize = 11.sp,
                                            color = EditorialInkSecondary
                                        )
                                    }
                                    if (index < model.ultimasNoticias.lastIndex) {
                                        HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            EditorialPorteriaBlock()
        }
    }
}

@Composable
private fun ResidenteCentroNotificacionesBlock(
    noLeidas: Int,
    onClick: () -> Unit
) {
    val tieneNoLeidas = noLeidas > 0
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (tieneNoLeidas) EditorialSurfaceMuted else EditorialSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (tieneNoLeidas) EditorialAccent.copy(alpha = 0.35f) else EditorialBorder
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            if (tieneNoLeidas) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(EditorialAccent)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Centro de notificaciones",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EditorialInk
                    )
                    Text(
                        text = if (tieneNoLeidas) "$noLeidas sin leer" else "Sin avisos nuevos",
                        fontSize = 12.sp,
                        fontWeight = if (tieneNoLeidas) FontWeight.Medium else FontWeight.Normal,
                        color = if (tieneNoLeidas) EditorialAccent else EditorialInkSecondary
                    )
                }
                Text(
                    text = "Ver todos",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialAccent
                )
            }
        }
    }
}

private fun formatearHorarioReserva(inicioRaw: String, finRaw: String): String {
    val inicio = inicioRaw.trim().replace("T", " ").take(16)
    val fin = finRaw.trim().replace("T", " ").take(16)
    return when {
        inicio.isNotBlank() && fin.isNotBlank() -> "$inicio — $fin"
        inicio.isNotBlank() -> inicio
        fin.isNotBlank() -> "Hasta $fin"
        else -> "Horario por confirmar"
    }
}

@Composable
private fun ResidenteDashboardHeader(
    state: ResidenteDashboardUiState,
    onRefresh: () -> Unit
) {
    val nombre = when (state) {
        is ResidenteDashboardUiState.Success -> state.model.nombrePropietario
        is ResidenteDashboardUiState.Empty -> state.nombrePropietario
        else -> "Residente"
    }
    val apartamento = when (state) {
        is ResidenteDashboardUiState.Success -> state.model.apartamento
        is ResidenteDashboardUiState.Empty -> state.apartamento
        else -> "Tu vivienda"
    }
    val alDia = when (state) {
        is ResidenteDashboardUiState.Success -> state.model.alDia && state.model.multasPendientes == 0
        is ResidenteDashboardUiState.Empty -> state.alDia
        else -> null
    }
    val refreshing = when (state) {
        is ResidenteDashboardUiState.Success -> state.isRefreshing
        is ResidenteDashboardUiState.Empty -> state.isRefreshing
        else -> false
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TU HOGAR",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = EditorialAccent
            )
            if (state !is ResidenteDashboardUiState.Loading &&
                !(state is ResidenteDashboardUiState.Error && state.isUnauthorized)
            ) {
                TextButton(
                    onClick = onRefresh,
                    enabled = !refreshing,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (refreshing) "Actualizando..." else "Actualizar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialAccent
                    )
                }
            }
        }
        Text(
            text = nombre,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = EditorialInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = apartamento,
            fontSize = 13.sp,
            color = EditorialInkSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (alDia != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (alDia) EditorialSuccessBg else EditorialWarningBg)
                    .border(
                        width = 1.dp,
                        color = if (alDia) EditorialSuccess.copy(alpha = 0.25f) else EditorialWarning.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (alDia) "Al día en convivencia" else "Multas pendientes por revisar",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (alDia) EditorialSuccess else EditorialWarning
                )
            }
        }
    }
}

@Composable
private fun ResidenteAccionesRapidas(
    descargandoPdf: Boolean,
    onDescargarPazYSalvo: () -> Unit,
    onIrAModulo: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onDescargarPazYSalvo,
            enabled = !descargandoPdf,
            colors = ButtonDefaults.buttonColors(
                containerColor = EditorialAccent,
                contentColor = Color.White,
                disabledContainerColor = EditorialAccent.copy(alpha = 0.6f),
                disabledContentColor = Color.White
            ),
            shape = RoundedCornerShape(10.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = "Certificado de Paz y Salvo (PDF)",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Reservas" to "reservas",
                "PQRS" to "pqrs",
                "Multas" to "multas"
            ).forEach { (titulo, ruta) ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onIrAModulo(ruta) },
                    color = EditorialSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EditorialBorder),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .padding(horizontal = 6.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = titulo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialInkLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
