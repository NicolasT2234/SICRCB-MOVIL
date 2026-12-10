package com.example.sicrcb.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sicrcb.data.remote.models.NotificacionItemDto
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBackground
import com.example.sicrcb.ui.theme.EditorialBorder
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.ui.theme.EditorialSurfaceMuted
import com.example.sicrcb.viewmodel.NotificacionesUiState
import com.example.sicrcb.viewmodel.NotificacionesViewModel
import com.example.sicrcb.viewmodel.resolverRutaModuloNotificacion

@Composable
fun NotificacionesScreen(
    viewModel: NotificacionesViewModel,
    onNavegarAModulo: (String) -> Unit,
    onVolver: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.cargar()
    }

    NotificacionesContent(
        state = state,
        onRefresh = { viewModel.cargar(forzar = true) },
        onRetry = { viewModel.reintentar() },
        onVolver = onVolver,
        onToggleSoloNoLeidas = { viewModel.alternarSoloNoLeidas(it) },
        onMarcarLeida = { id -> viewModel.marcarLeida(id) },
        onMarcarTodasLeidas = { viewModel.marcarTodasLeidas() },
        onNavegarAModulo = onNavegarAModulo,
        onDismissFeedback = { viewModel.limpiarFeedback() }
    )
}

@Composable
fun NotificacionesContent(
    state: NotificacionesUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onVolver: () -> Unit,
    onToggleSoloNoLeidas: (Boolean) -> Unit,
    onMarcarLeida: (Int) -> Unit,
    onMarcarTodasLeidas: () -> Unit,
    onNavegarAModulo: (String) -> Unit,
    onDismissFeedback: () -> Unit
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
            NotificacionesHeader(
                state = state,
                onRefresh = onRefresh,
                onVolver = onVolver
            )
        }

        val feedbackMessage = when (state) {
            is NotificacionesUiState.Success -> state.feedbackMessage
            is NotificacionesUiState.Empty -> state.feedbackMessage
            else -> null
        }
        val feedbackIsError = when (state) {
            is NotificacionesUiState.Success -> state.feedbackIsError
            is NotificacionesUiState.Empty -> state.feedbackIsError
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

        when (state) {
            is NotificacionesUiState.Loading -> {
                item {
                    EditorialLoadingState(label = "Cargando notificaciones...")
                }
            }

            is NotificacionesUiState.Error -> {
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

            is NotificacionesUiState.Empty -> {
                item {
                    EditorialEmptyBlock(
                        title = "Sin notificaciones",
                        subtitle = "No tienes avisos registrados en este momento. Cuando haya novedades aparecerán aquí.",
                        actionLabel = "Actualizar",
                        onAction = onRefresh
                    )
                }
            }

            is NotificacionesUiState.Success -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialFilterRow(
                            options = listOf("Todas", "No leídas"),
                            selected = if (state.filtroSoloNoLeidas) "No leídas" else "Todas",
                            onSelect = { seleccion ->
                                onToggleSoloNoLeidas(seleccion == "No leídas")
                            }
                        )
                        if (state.noLeidas > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = onMarcarTodasLeidas,
                                    enabled = !state.procesandoTodas && state.procesandoId == null,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (state.procesandoTodas) {
                                            "Marcando todas..."
                                        } else {
                                            "Marcar todas como leídas"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = EditorialAccent
                                    )
                                }
                            }
                        }
                    }
                }

                val visibles = state.notificacionesFiltradas
                if (visibles.isEmpty()) {
                    item {
                        EditorialEmptyBlock(
                            title = if (state.filtroSoloNoLeidas) {
                                "Sin notificaciones sin leer"
                            } else {
                                "Sin notificaciones"
                            },
                            subtitle = if (state.filtroSoloNoLeidas) {
                                "Ya revisaste todos los avisos pendientes."
                            } else {
                                "No hay avisos para mostrar."
                            },
                            actionLabel = if (state.filtroSoloNoLeidas) "Ver todas" else null,
                            onAction = if (state.filtroSoloNoLeidas) {
                                { onToggleSoloNoLeidas(false) }
                            } else {
                                null
                            }
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibles,
                        key = { index, item -> "notif_${item.idSeguro}_$index" }
                    ) { _, item ->
                        NotificacionEditorialCard(
                            item = item,
                            procesandoEste = state.procesandoId == item.idSeguro,
                            ocupadoGlobal = state.procesandoTodas || state.procesandoId != null,
                            onAbrir = {
                                if (!item.leidaSegura) {
                                    onMarcarLeida(item.idSeguro)
                                }
                                resolverRutaModuloNotificacion(item.moduloSeguro)?.let { ruta ->
                                    onNavegarAModulo(ruta)
                                }
                            },
                            onMarcarLeida = { onMarcarLeida(item.idSeguro) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificacionesHeader(
    state: NotificacionesUiState,
    onRefresh: () -> Unit,
    onVolver: () -> Unit
) {
    val refreshing = when (state) {
        is NotificacionesUiState.Success -> state.isRefreshing
        is NotificacionesUiState.Empty -> state.isRefreshing
        else -> false
    }
    val resumen = when (state) {
        is NotificacionesUiState.Success -> if (state.noLeidas > 0) {
            "${state.noLeidas} sin leer"
        } else {
            "Todo leído"
        }
        is NotificacionesUiState.Empty -> "Todo leído"
        else -> "Avisos y novedades del conjunto"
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
                text = "AVISOS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = EditorialAccent
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state !is NotificacionesUiState.Loading &&
                    !(state is NotificacionesUiState.Error && state.isUnauthorized)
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
                TextButton(
                    onClick = onVolver,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Volver",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialInkLabel
                    )
                }
            }
        }
        Text(
            text = "Centro de notificaciones",
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = EditorialInk
        )
        Text(
            text = resumen,
            fontSize = 13.sp,
            color = EditorialInkSecondary
        )
    }
}

@Composable
private fun NotificacionEditorialCard(
    item: NotificacionItemDto,
    procesandoEste: Boolean,
    ocupadoGlobal: Boolean,
    onAbrir: () -> Unit,
    onMarcarLeida: () -> Unit
) {
    val noLeida = !item.leidaSegura
    val rutaModulo = resolverRutaModuloNotificacion(item.moduloSeguro)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !ocupadoGlobal || rutaModulo != null, onClick = onAbrir),
        color = if (noLeida) EditorialSurfaceMuted else EditorialSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (noLeida) EditorialAccent.copy(alpha = 0.35f) else EditorialBorder
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            if (noLeida) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(EditorialAccent)
                )
            }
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (noLeida) {
                            Text(
                                text = "Nueva",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EditorialAccent
                            )
                        }
                        if (item.moduloSeguro.isNotBlank() && item.moduloSeguro != "dashboard") {
                            Text(
                                text = item.moduloSeguro.uppercase(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 1.2.sp,
                                color = EditorialInkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = item.fechaSegura,
                        fontSize = 11.sp,
                        color = EditorialInkSecondary,
                        maxLines = 1
                    )
                }

                Text(
                    text = item.tituloSeguro,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (item.mensajeSeguro.isNotBlank()) {
                    Text(
                        text = item.mensajeSeguro,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = EditorialInkSecondary
                    )
                }

                if (rutaModulo != null || noLeida) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (rutaModulo != null) {
                            TextButton(
                                onClick = onAbrir,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Abrir módulo",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = EditorialAccent
                                )
                            }
                        }
                        if (noLeida) {
                            TextButton(
                                onClick = onMarcarLeida,
                                enabled = !ocupadoGlobal,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (procesandoEste) "Marcando..." else "Marcar leída",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = EditorialInkLabel
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
