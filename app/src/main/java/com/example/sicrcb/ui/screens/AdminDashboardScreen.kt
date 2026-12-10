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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.viewmodel.AdminDashboardUiState
import com.example.sicrcb.viewmodel.AdminDashboardViewModel

private data class AdminReportItem(
    val title: String,
    val subtitle: String,
    val endpoint: String,
    val fileName: String,
    val emphasized: Boolean = false
)

private val ADMIN_REPORT_ITEMS = listOf(
    AdminReportItem(
        title = "Informe Ejecutivo Mensual",
        subtitle = "Resumen consolidado de cartera, reservas y PQRS",
        endpoint = "reportes/admin/resumen-ejecutivo-pdf",
        fileName = "informe_ejecutivo_mensual.pdf",
        emphasized = true
    ),
    AdminReportItem(
        title = "Cartera, Multas y Recaudo",
        subtitle = "Detalle completo de sanciones y estado de pagos",
        endpoint = "reportes/admin/multas-pdf",
        fileName = "reporte_cartera_multas.pdf"
    ),
    AdminReportItem(
        title = "Alquileres y Reservas",
        subtitle = "Uso del salón comunal y mobiliario por fecha",
        endpoint = "reportes/admin/alquileres-pdf",
        fileName = "reporte_alquileres.pdf"
    ),
    AdminReportItem(
        title = "Informe de PQRS",
        subtitle = "Radicados pendientes, en proceso y resueltos",
        endpoint = "reportes/admin/pqrs-pdf",
        fileName = "informe_pqrs.pdf"
    ),
    AdminReportItem(
        title = "Directorio y Censo de Inmuebles",
        subtitle = "Listado de apartamentos, torres y propietarios",
        endpoint = "reportes/admin/censo-apartamentos-pdf",
        fileName = "censo_inmuebles.pdf"
    )
)

@Composable
fun AdminDashboardScreen(
    viewModel: AdminDashboardViewModel,
    tokenManager: TokenManager,
    onIrAModulo: (String) -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.cargar()
    }

    AdminDashboardContent(
        state = state,
        onRefresh = { viewModel.cargar(forzar = true) },
        onRetry = { viewModel.reintentar() },
        onSelectFiltroActividad = { viewModel.seleccionarFiltroActividad(it) },
        onDescargarReporte = { endpoint, fileName ->
            viewModel.descargarReporte(
                descarga = {
                    descargarYAbrirPdf(
                        context = appContext,
                        tokenManager = tokenManager,
                        endpointRelativo = endpoint,
                        nombreArchivo = fileName
                    )
                },
                nombreArchivo = fileName
            )
        },
        onIrAModulo = onIrAModulo,
        onDismissFeedback = { viewModel.limpiarFeedback() }
    )
}

@Composable
fun AdminDashboardContent(
    state: AdminDashboardUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onSelectFiltroActividad: (String) -> Unit,
    onDescargarReporte: (endpoint: String, fileName: String) -> Unit,
    onIrAModulo: (String) -> Unit,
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
            AdminDashboardHeader(
                state = state,
                onRefresh = onRefresh
            )
        }

        val feedbackMessage = when (state) {
            is AdminDashboardUiState.Success -> state.feedbackMessage
            is AdminDashboardUiState.Empty -> state.feedbackMessage
            else -> null
        }
        val feedbackIsError = when (state) {
            is AdminDashboardUiState.Success -> state.feedbackIsError
            is AdminDashboardUiState.Empty -> state.feedbackIsError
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
            is AdminDashboardUiState.Loading -> {
                item {
                    EditorialLoadingState(label = "Cargando panel operativo...")
                }
            }

            is AdminDashboardUiState.Error -> {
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

            is AdminDashboardUiState.Empty -> {
                item {
                    EditorialEmptyBlock(
                        title = "Sin indicadores operativos todavía",
                        subtitle = "Aún no hay multas, PQRS, reservas ni actividad registrada.",
                        actionLabel = "Registrar residentes o apartamentos",
                        onAction = { onIrAModulo("usuarios") }
                    )
                }
                item {
                    AdminGestionRapida(onIrAModulo = onIrAModulo)
                }
                item {
                    EditorialSectionHeader(title = "Reportes oficiales (PDF)")
                }
                item {
                    AdminReportesLista(
                        descargandoPdf = state.descargandoPdf,
                        onDescargarReporte = onDescargarReporte
                    )
                }
            }

            is AdminDashboardUiState.Success -> {
                val model = state.model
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
                                label = "PQRS pendientes",
                                value = model.pqrsPendientes.toString(),
                                highlight = model.pqrsPendientes > 0,
                                onClick = { onIrAModulo("pqrs") }
                            ),
                            EditorialMetricItem(
                                label = "Alquileres activos",
                                value = model.alquileresActivos.toString(),
                                onClick = { onIrAModulo("reservas") }
                            ),
                            EditorialMetricItem(
                                label = "Propietarios",
                                value = model.totalPropietarios.toString(),
                                onClick = { onIrAModulo("usuarios") }
                            )
                        )
                    )
                }

                item {
                    AdminGestionRapida(onIrAModulo = onIrAModulo)
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialSectionHeader(title = "Actividad reciente")
                        if (model.actividadReciente.isNotEmpty()) {
                            EditorialFilterRow(
                                options = listOf("Todos", "Multas", "PQRS", "Alquileres", "Usuarios"),
                                selected = state.filtroActividad,
                                onSelect = onSelectFiltroActividad
                            )
                        }
                    }
                }

                val actividadVisible = state.actividadFiltrada
                if (actividadVisible.isEmpty()) {
                    item {
                        val hayFiltroActivo = state.filtroActividad != "Todos"
                        EditorialEmptyBlock(
                            title = if (hayFiltroActivo) {
                                "Sin movimientos en ${state.filtroActividad}"
                            } else {
                                "Sin actividad reciente"
                            },
                            subtitle = "Los cambios en sanciones, solicitudes y reservas aparecerán aquí.",
                            actionLabel = if (hayFiltroActivo) "Ver toda la actividad" else null,
                            onAction = if (hayFiltroActivo) {
                                { onSelectFiltroActividad("Todos") }
                            } else {
                                null
                            }
                        )
                    }
                } else {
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
                                actividadVisible.forEachIndexed { index, act ->
                                    val rutaModulo = rutaParaTipoActividad(act.tipoSeguro)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .let { base ->
                                                if (rutaModulo != null) {
                                                    base.clickable { onIrAModulo(rutaModulo) }
                                                } else {
                                                    base
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = act.tituloSeguro,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = EditorialInk,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = act.fechaSegura,
                                                fontSize = 11.sp,
                                                color = EditorialInkSecondary
                                            )
                                        }
                                        if (act.detalleSeguro.isNotBlank()) {
                                            Text(
                                                text = act.detalleSeguro,
                                                fontSize = 12.sp,
                                                color = EditorialInkSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (index < actividadVisible.lastIndex) {
                                        HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    EditorialSectionHeader(title = "Reportes oficiales (PDF)")
                }

                item {
                    AdminReportesLista(
                        descargandoPdf = state.descargandoPdf,
                        onDescargarReporte = onDescargarReporte
                    )
                }
            }
        }

        item {
            EditorialPorteriaBlock()
        }

        val descargando = (state as? AdminDashboardUiState.Success)?.descargandoPdf
            ?: (state as? AdminDashboardUiState.Empty)?.descargandoPdf
            ?: false
        if (descargando) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                        text = "Generando reporte PDF...",
                        fontSize = 12.sp,
                        color = EditorialInkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminDashboardHeader(
    state: AdminDashboardUiState,
    onRefresh: () -> Unit
) {
    val refreshing = when (state) {
        is AdminDashboardUiState.Success -> state.isRefreshing
        is AdminDashboardUiState.Empty -> state.isRefreshing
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
                text = "ADMINISTRACIÓN",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = EditorialAccent
            )
            if (state !is AdminDashboardUiState.Loading &&
                !(state is AdminDashboardUiState.Error && state.isUnauthorized)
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
            text = "Panel operativo",
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = EditorialInk
        )
        when (state) {
            is AdminDashboardUiState.Success -> {
                EditorialStatusLine(
                    apiOk = state.model.apiOk,
                    dbOk = state.model.dbOk,
                    latencyMs = state.model.latenciaMs
                )
            }
            is AdminDashboardUiState.Empty -> {
                EditorialStatusLine(
                    apiOk = state.apiOk,
                    dbOk = state.dbOk,
                    latencyMs = state.latenciaMs
                )
            }
            else -> {
                Text(
                    text = "Indicadores del conjunto, actividad y reportes PDF",
                    fontSize = 13.sp,
                    color = EditorialInkSecondary
                )
            }
        }
    }
}

@Composable
private fun AdminGestionRapida(
    onIrAModulo: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = { onIrAModulo("usuarios") },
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
                text = "Gestionar residentes y apartamentos",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Multas" to "multas",
                "Reservas" to "reservas",
                "PQRS" to "pqrs",
                "Noticias" to "noticias"
            ).forEach { (titulo, ruta) ->
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .defaultMinSize(minHeight = 44.dp)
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
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = titulo,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialInkLabel,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun rutaParaTipoActividad(tipo: String): String? {
    val clave = tipo.trim().lowercase()
    return when {
        clave.contains("multa") -> "multas"
        clave.contains("pqr") -> "pqrs"
        clave.contains("alquiler") || clave.contains("reserva") -> "reservas"
        clave.contains("usuario") || clave.contains("residente") || clave.contains("propietario") -> "usuarios"
        else -> null
    }
}

@Composable
private fun AdminReportesLista(
    descargandoPdf: Boolean,
    onDescargarReporte: (endpoint: String, fileName: String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ADMIN_REPORT_ITEMS.forEach { item ->
            EditorialReportRow(
                title = item.title,
                subtitle = item.subtitle,
                enabled = !descargandoPdf,
                emphasized = item.emphasized,
                onClick = { onDescargarReporte(item.endpoint, item.fileName) }
            )
        }
    }
}
