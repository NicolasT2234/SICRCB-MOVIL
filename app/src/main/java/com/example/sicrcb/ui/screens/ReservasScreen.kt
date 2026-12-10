package com.example.sicrcb.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.AlquilerDto
import com.example.sicrcb.data.remote.models.ConfiguracionAlquilerDto
import com.example.sicrcb.data.repository.RemoteReservasRepository
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBackground
import com.example.sicrcb.ui.theme.EditorialBorder
import com.example.sicrcb.ui.theme.EditorialDanger
import com.example.sicrcb.ui.theme.EditorialDangerBg
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialPlaceholder
import com.example.sicrcb.ui.theme.EditorialSuccess
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.ui.theme.EditorialSurfaceMuted
import com.example.sicrcb.ui.theme.EditorialWarning
import com.example.sicrcb.viewmodel.FranjaDisponibilidad
import com.example.sicrcb.viewmodel.ReservasFormState
import com.example.sicrcb.viewmodel.ReservasUiState
import com.example.sicrcb.viewmodel.ReservasViewModel
import com.example.sicrcb.viewmodel.ReservasViewModelFactory
import com.example.sicrcb.viewmodel.TarifasFormState
import com.example.sicrcb.viewmodel.calcularCostoEstimadoReserva
import com.example.sicrcb.viewmodel.esEstadoReservaActiva
import com.example.sicrcb.viewmodel.puedeCancelarReserva
import com.example.sicrcb.viewmodel.puedeReprogramarReserva
import java.util.Calendar

@Composable
fun ReservasScreen(
    apiService: ApiService,
    esAdmin: Boolean,
    viewModel: ReservasViewModel = viewModel(
        key = "reservas_${esAdmin}",
        factory = remember(apiService, esAdmin) {
            ReservasViewModelFactory(
                repository = RemoteReservasRepository(apiService),
                esAdmin = esAdmin
            )
        }
    )
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val tokenManager = remember(appContext) { TokenManager.getInstance(appContext) }
    val state by viewModel.uiState.collectAsState()
    var reservaIdPendienteAdjunto by remember { mutableStateOf<Int?>(null) }

    val selectorImagen = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val reservaId = reservaIdPendienteAdjunto
        reservaIdPendienteAdjunto = null
        if (uri != null && reservaId != null) {
            viewModel.subirComprobanteDesdeUri(appContext, reservaId, uri)
        }
    }
    val selectorDocumento = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val reservaId = reservaIdPendienteAdjunto
        reservaIdPendienteAdjunto = null
        if (uri != null && reservaId != null) {
            viewModel.subirComprobanteDesdeUri(appContext, reservaId, uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.cargar()
    }

    ReservasContent(
        state = state,
        esAdmin = esAdmin,
        onRefresh = { viewModel.cargar(forzar = true) },
        onRetry = { viewModel.reintentar() },
        onAbrirCrear = { viewModel.abrirFormularioCrear() },
        onAbrirReprogramar = { viewModel.abrirFormularioReprogramar(it) },
        onCerrarFormulario = { viewModel.cerrarFormulario() },
        onCambiarFecha = { viewModel.cambiarFecha(it) },
        onCambiarDescripcion = { viewModel.cambiarDescripcion(it) },
        onCambiarTipo = { viewModel.cambiarTipoAlquiler(it) },
        onCambiarSillas = { viewModel.cambiarCantidadSillas(it) },
        onAlternarBloque = { viewModel.alternarBloqueHora(it) },
        onReiniciarHorario = { viewModel.reiniciarSeleccionHoraria() },
        onGuardarReserva = { viewModel.guardarReserva() },
        onSolicitarCancelar = { viewModel.solicitarCancelarReserva(it) },
        onDescartarCancelar = { viewModel.descartarCancelarReserva() },
        onConfirmarCancelar = { viewModel.cancelarReserva(it) },
        onCambiarEstado = { id, nuevoEstado -> viewModel.cambiarEstadoReserva(id, nuevoEstado) },
        onSeleccionarFiltro = { viewModel.seleccionarFiltro(it) },
        onCambiarBusqueda = { viewModel.cambiarBusqueda(it) },
        onAbrirTarifas = { viewModel.abrirEditorTarifas() },
        onCerrarTarifas = { viewModel.cerrarEditorTarifas() },
        onCambiarTarifaSalon = { viewModel.cambiarTarifaSalon(it) },
        onCambiarTarifaSillas = { viewModel.cambiarTarifaSillas(it) },
        onCambiarTotalSillas = { viewModel.cambiarTotalSillas(it) },
        onGuardarTarifas = { viewModel.guardarTarifas() },
        onDescargarComprobante = { reservaId ->
            viewModel.descargarComprobantePdf(
                appContext = appContext,
                tokenManager = tokenManager,
                reservaId = reservaId
            )
        },
        onDescargarReporteAdmin = {
            viewModel.descargarReporteAdminPdf(
                appContext = appContext,
                tokenManager = tokenManager
            )
        },
        onSubirComprobanteImagen = { reservaId ->
            reservaIdPendienteAdjunto = reservaId
            selectorImagen.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onSubirComprobantePdf = { reservaId ->
            reservaIdPendienteAdjunto = reservaId
            selectorDocumento.launch(
                arrayOf("application/pdf", "image/jpeg", "image/png", "image/webp")
            )
        },
        onAbrirZoomComprobante = { viewModel.abrirZoomComprobante(it) },
        onCerrarZoomComprobante = { viewModel.cerrarZoomComprobante() },
        onDismissFeedback = { viewModel.limpiarMensaje() }
    )
}

@Composable
fun ReservasContent(
    state: ReservasUiState,
    esAdmin: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onAbrirCrear: () -> Unit,
    onAbrirReprogramar: (AlquilerDto) -> Unit,
    onCerrarFormulario: () -> Unit,
    onCambiarFecha: (String) -> Unit,
    onCambiarDescripcion: (String) -> Unit,
    onCambiarTipo: (String) -> Unit,
    onCambiarSillas: (String) -> Unit,
    onAlternarBloque: (Int) -> Unit,
    onReiniciarHorario: () -> Unit,
    onGuardarReserva: () -> Unit,
    onSolicitarCancelar: (AlquilerDto) -> Unit,
    onDescartarCancelar: () -> Unit,
    onConfirmarCancelar: (Int) -> Unit,
    onCambiarEstado: (Int, String) -> Unit,
    onSeleccionarFiltro: (String) -> Unit,
    onCambiarBusqueda: (String) -> Unit,
    onAbrirTarifas: () -> Unit,
    onCerrarTarifas: () -> Unit,
    onCambiarTarifaSalon: (String) -> Unit,
    onCambiarTarifaSillas: (String) -> Unit,
    onCambiarTotalSillas: (String) -> Unit,
    onGuardarTarifas: () -> Unit,
    onDescargarComprobante: (Int) -> Unit,
    onDescargarReporteAdmin: () -> Unit,
    onSubirComprobanteImagen: (Int) -> Unit,
    onSubirComprobantePdf: (Int) -> Unit,
    onAbrirZoomComprobante: (String) -> Unit,
    onCerrarZoomComprobante: () -> Unit,
    onDismissFeedback: () -> Unit
) {
    val formActual = when (state) {
        is ReservasUiState.Success -> state.form
        is ReservasUiState.Empty -> state.form
        else -> null
    }
    val tarifasActual = when (state) {
        is ReservasUiState.Success -> state.tarifas
        is ReservasUiState.Empty -> state.tarifas
        else -> null
    }
    val configActual = when (state) {
        is ReservasUiState.Success -> state.config
        is ReservasUiState.Empty -> state.config
        else -> null
    }
    val guardando = when (state) {
        is ReservasUiState.Success -> state.guardando
        is ReservasUiState.Empty -> state.guardando
        else -> false
    }
    val descargandoPdf = when (state) {
        is ReservasUiState.Success -> state.descargandoPdf
        is ReservasUiState.Empty -> state.descargandoPdf
        else -> false
    }
    val feedbackMessage = when (state) {
        is ReservasUiState.Success -> state.feedbackMessage
        is ReservasUiState.Empty -> state.feedbackMessage
        else -> null
    }
    val feedbackIsError = when (state) {
        is ReservasUiState.Success -> state.feedbackIsError
        is ReservasUiState.Empty -> state.feedbackIsError
        else -> false
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorialBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ReservasHeader(
                esAdmin = esAdmin,
                state = state,
                onRefresh = onRefresh
            )
        }

        if (state is ReservasUiState.Success || state is ReservasUiState.Empty) {
            item {
                ReservasAccionesCabecera(
                    esAdmin = esAdmin,
                    formularioVisible = formActual?.visible == true,
                    tarifasVisibles = tarifasActual?.visible == true,
                    descargandoPdf = descargandoPdf,
                    onToggleFormulario = {
                        if (formActual?.visible == true) onCerrarFormulario() else onAbrirCrear()
                    },
                    onToggleTarifas = {
                        if (tarifasActual?.visible == true) onCerrarTarifas() else onAbrirTarifas()
                    },
                    onDescargarReporteAdmin = onDescargarReporteAdmin
                )
            }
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

        if (descargandoPdf) {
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
                        text = "Descargando documento PDF...",
                        fontSize = 12.sp,
                        color = EditorialInkSecondary
                    )
                }
            }
        }

        if (configActual != null) {
            item {
                TarifasResumenStrip(config = configActual)
            }
        }

        if (esAdmin && tarifasActual != null) {
            item {
                AnimatedVisibility(
                    visible = tarifasActual.visible,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    EditorTarifasCard(
                        tarifas = tarifasActual,
                        guardando = guardando,
                        onCambiarTarifaSalon = onCambiarTarifaSalon,
                        onCambiarTarifaSillas = onCambiarTarifaSillas,
                        onCambiarTotalSillas = onCambiarTotalSillas,
                        onGuardar = onGuardarTarifas,
                        onCerrar = onCerrarTarifas
                    )
                }
            }
        }

        if (formActual != null && configActual != null) {
            item {
                AnimatedVisibility(
                    visible = formActual.visible,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    FormularioReservaCard(
                        form = formActual,
                        config = configActual,
                        guardando = guardando,
                        onCambiarFecha = onCambiarFecha,
                        onCambiarDescripcion = onCambiarDescripcion,
                        onCambiarTipo = onCambiarTipo,
                        onCambiarSillas = onCambiarSillas,
                        onAlternarBloque = onAlternarBloque,
                        onReiniciarHorario = onReiniciarHorario,
                        onGuardar = onGuardarReserva,
                        onCerrar = onCerrarFormulario
                    )
                }
            }
        }

        when (state) {
            is ReservasUiState.Loading -> {
                item {
                    EditorialLoadingState(label = "Cargando reservas y disponibilidad...")
                }
            }

            is ReservasUiState.Error -> {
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

            is ReservasUiState.Empty -> {
                item {
                    EditorialEmptyBlock(
                        title = "No hay reservas registradas",
                        subtitle = "Agenda el salón comunal o mobiliario en bloques de 10:00 a 19:00.",
                        actionLabel = if (!state.form.visible) "Solicitar reserva" else null,
                        onAction = if (!state.form.visible) onAbrirCrear else null
                    )
                }
            }

            is ReservasUiState.Success -> {
                item {
                    EditorialMetricGrid(
                        items = listOf(
                            EditorialMetricItem(
                                label = "Total reservas",
                                value = state.totalReservas.toString()
                            ),
                            EditorialMetricItem(
                                label = "Confirmadas",
                                value = state.reservasConfirmadas.toString()
                            ),
                            EditorialMetricItem(
                                label = "Pendientes",
                                value = state.reservasPendientes.toString(),
                                highlight = state.reservasPendientes > 0
                            )
                        )
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialSectionHeader(title = if (esAdmin) "Solicitudes y agenda" else "Tus reservas")
                        CampoBusquedaEditorial(
                            valor = state.busqueda,
                            onValorChange = onCambiarBusqueda
                        )
                        val opcionesFiltro = if (esAdmin) {
                            listOf("Todas", "Pendientes", "Aprobadas", "Rechazadas", "Canceladas")
                        } else {
                            listOf("Todas", "Reservado", "Confirmado", "Rechazado", "Cancelado")
                        }
                        EditorialFilterRow(
                            options = opcionesFiltro,
                            selected = state.filtroEstado,
                            onSelect = onSeleccionarFiltro
                        )
                    }
                }

                val visibles = state.reservasFiltradas
                if (visibles.isEmpty()) {
                    item {
                        EditorialEmptyBlock(
                            title = "Sin coincidencias",
                            subtitle = "No hay reservas que coincidan con el filtro o búsqueda actual.",
                            actionLabel = "Restablecer filtros",
                            onAction = {
                                onSeleccionarFiltro("Todas")
                                onCambiarBusqueda("")
                            }
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibles,
                        key = { index, item -> "alquiler_${item.idSeguro}_$index" }
                    ) { _, item ->
                        ReservaCardEditorial(
                            item = item,
                            esAdmin = esAdmin,
                            guardando = state.guardando,
                            descargandoPdf = state.descargandoPdf,
                            subiendoComprobante = state.subiendoComprobanteReservaId == item.idSeguro,
                            haySubidaEnCurso = state.subiendoComprobanteReservaId != null,
                            onConfirmar = { onCambiarEstado(item.idSeguro, "Confirmado") },
                            onRechazar = { onCambiarEstado(item.idSeguro, "Rechazado") },
                            onReprogramar = { onAbrirReprogramar(item) },
                            onCancelar = { onSolicitarCancelar(item) },
                            onDescargarComprobante = { onDescargarComprobante(item.idSeguro) },
                            onSubirComprobanteImagen = { onSubirComprobanteImagen(item.idSeguro) },
                            onSubirComprobantePdf = { onSubirComprobantePdf(item.idSeguro) },
                            onAbrirZoomComprobante = onAbrirZoomComprobante
                        )
                    }
                }
            }
        }
    }

    val pendiente = (state as? ReservasUiState.Success)?.pendienteCancelar
    if (pendiente != null) {
        DialogoConfirmacion(
            titulo = "Cancelar reserva",
            mensaje = "¿Confirmas cancelar la reserva #${pendiente.idSeguro} (${pendiente.descripcionSegura})?",
            textoConfirmar = "Sí, cancelar",
            onConfirmar = { onConfirmarCancelar(pendiente.idSeguro) },
            onDescartar = onDescartarCancelar
        )
    }

    EditorialZoomImagenDialog(
        url = (state as? ReservasUiState.Success)?.imagenZoomUrl,
        onDismiss = onCerrarZoomComprobante
    )
}

@Composable
private fun ReservasHeader(
    esAdmin: Boolean,
    state: ReservasUiState,
    onRefresh: () -> Unit
) {
    val refreshing = when (state) {
        is ReservasUiState.Success -> state.isRefreshing
        is ReservasUiState.Empty -> state.isRefreshing
        else -> false
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "RESERVAS Y ALQUILERES",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = EditorialAccent
            )
            if (state !is ReservasUiState.Loading &&
                !(state is ReservasUiState.Error && state.isUnauthorized)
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
            text = if (esAdmin) "Gestión de Reservas" else "Mis Reservas",
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = EditorialInk
        )
        Text(
            text = "Salón comunal y mobiliario · 10:00 a.m. – 7:00 p.m.",
            fontSize = 13.sp,
            color = EditorialInkSecondary
        )
    }
}

@Composable
private fun ReservasAccionesCabecera(
    esAdmin: Boolean,
    formularioVisible: Boolean,
    tarifasVisibles: Boolean,
    descargandoPdf: Boolean,
    onToggleFormulario: () -> Unit,
    onToggleTarifas: () -> Unit,
    onDescargarReporteAdmin: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onToggleFormulario,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (formularioVisible) EditorialInkLabel else EditorialAccent,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(10.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = if (formularioVisible) "Cerrar formulario" else "Nueva reserva",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }

        if (esAdmin) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleTarifas,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (tarifasVisibles) EditorialAccent else EditorialBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = EditorialSurface,
                        contentColor = if (tarifasVisibles) EditorialAccent else EditorialInkLabel
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Text(
                        text = if (tarifasVisibles) "Cerrar tarifas" else "Tarifas e inventario",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onDescargarReporteAdmin,
                    enabled = !descargandoPdf,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EditorialBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = EditorialSurface,
                        contentColor = EditorialAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Text(
                        text = "Reporte PDF",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TarifasResumenStrip(config: ConfiguracionAlquilerDto) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = EditorialSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, EditorialBorder),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TarifaResumenColumna(
                etiqueta = "Salón / hora",
                valor = formatCurrencyCOP(config.salonHoraSeguro),
                modifier = Modifier.weight(1f)
            )
            TarifaResumenColumna(
                etiqueta = "Silla / hora",
                valor = formatCurrencyCOP(config.sillasHoraSeguro),
                modifier = Modifier.weight(1f)
            )
            TarifaResumenColumna(
                etiqueta = "Inventario",
                valor = "${config.inventarioSillasSeguro} sillas",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TarifaResumenColumna(
    etiqueta: String,
    valor: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = etiqueta,
            fontSize = 11.sp,
            color = EditorialInkSecondary
        )
        Text(
            text = valor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = EditorialAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EditorTarifasCard(
    tarifas: TarifasFormState,
    guardando: Boolean,
    onCambiarTarifaSalon: (String) -> Unit,
    onCambiarTarifaSillas: (String) -> Unit,
    onCambiarTotalSillas: (String) -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit
) {
    val coloresCampo = editorialTextFieldColors()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = EditorialSurfaceMuted,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, EditorialBorder),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "CONFIGURACIÓN DE TARIFAS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.8.sp,
                color = EditorialAccent
            )
            Text(
                text = "Valores oficiales e inventario de mobiliario",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorialInk
            )

            OutlinedTextField(
                value = tarifas.valorHoraSalon,
                onValueChange = onCambiarTarifaSalon,
                label = { Text("Valor hora Salón Comunal (COP)") },
                textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = tarifas.valorHoraSillas,
                onValueChange = onCambiarTarifaSillas,
                label = { Text("Valor hora por silla (COP)") },
                textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = tarifas.totalSillas,
                onValueChange = onCambiarTotalSillas,
                label = { Text("Inventario total de sillas") },
                textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (!tarifas.error.isNullOrBlank()) {
                EditorialFeedbackStrip(
                    message = tarifas.error,
                    isError = true
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onGuardar,
                    enabled = !guardando,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EditorialAccent,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text(
                        text = if (guardando) "Guardando..." else "Guardar tarifas",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                OutlinedButton(
                    onClick = onCerrar,
                    enabled = !guardando,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EditorialBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = EditorialSurface,
                        contentColor = EditorialInkLabel
                    ),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Cancelar", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun FormularioReservaCard(
    form: ReservasFormState,
    config: ConfiguracionAlquilerDto,
    guardando: Boolean,
    onCambiarFecha: (String) -> Unit,
    onCambiarDescripcion: (String) -> Unit,
    onCambiarTipo: (String) -> Unit,
    onCambiarSillas: (String) -> Unit,
    onAlternarBloque: (Int) -> Unit,
    onReiniciarHorario: () -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit
) {
    val context = LocalContext.current
    val coloresCampo = editorialTextFieldColors()
    var mostrarDatePicker by remember { mutableStateOf(false) }

    val totalSillas = (form.ocupacionDia?.totalSillasSeguro ?: config.inventarioSillasSeguro).coerceAtLeast(0)
    val costoEstimado = remember(
        form.horaInicio,
        form.horaFin,
        form.tipoAlquiler,
        form.cantidadSillas,
        config
    ) {
        calcularCostoEstimadoReserva(
            horaInicio = form.horaInicio,
            horaFin = form.horaFin,
            tipoAlquiler = form.tipoAlquiler,
            cantidadSillas = form.cantidadSillasInt,
            config = config
        )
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (form.esEdicion) {
                            "REPROGRAMAR RESERVA #${form.editingReservaId}"
                        } else {
                            "NUEVA SOLICITUD"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.8.sp,
                        color = EditorialAccent
                    )
                    Text(
                        text = if (form.esEdicion) {
                            "Actualizar fecha, horario o detalles"
                        } else {
                            "Solicitar espacio o mobiliario"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EditorialInk
                    )
                }
                TextButton(
                    onClick = onCerrar,
                    enabled = !guardando,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Cerrar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialInkSecondary
                    )
                }
            }

            HorizontalDivider(color = EditorialBorder, thickness = 1.dp)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Motivo o descripción",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialInkLabel
                )
                OutlinedTextField(
                    value = form.descripcion,
                    onValueChange = onCambiarDescripcion,
                    placeholder = {
                        Text(
                            text = "Ej. Reunión familiar o evento",
                            color = EditorialPlaceholder,
                            fontSize = 14.sp
                        )
                    },
                    textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                    colors = coloresCampo,
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Fecha del evento",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialInkLabel
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { mostrarDatePicker = true },
                    color = EditorialSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EditorialBorder),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = form.fecha.ifBlank { "Seleccionar fecha" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialInk
                        )
                        Text(
                            text = "Cambiar fecha",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialAccent
                        )
                    }
                }
            }

            if (mostrarDatePicker) {
                val calInicial = remember(form.fecha) { parseCalendarDesdeIso(form.fecha) }
                val calHoy = remember {
                    Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                }
                val datePicker = remember(form.fecha) {
                    DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            onCambiarFecha("%04d-%02d-%02d".format(year, month + 1, day))
                            mostrarDatePicker = false
                        },
                        calInicial.get(Calendar.YEAR),
                        calInicial.get(Calendar.MONTH),
                        calInicial.get(Calendar.DAY_OF_MONTH)
                    ).apply {
                        datePicker.minDate = calHoy.timeInMillis
                        setOnCancelListener { mostrarDatePicker = false }
                    }
                }
                DisposableEffect(datePicker) {
                    datePicker.show()
                    onDispose {
                        if (datePicker.isShowing) datePicker.dismiss()
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tipo de alquiler",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialInkLabel
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "salon" to "Salón",
                        "sillas" to "Solo sillas",
                        "ambos" to "Salón + sillas"
                    ).forEach { (codigo, etiqueta) ->
                        val activo = form.tipoAlquiler == codigo
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (activo) EditorialAccent else EditorialSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (activo) EditorialAccent else EditorialBorder,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onCambiarTipo(codigo) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = etiqueta,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (activo) Color.White else EditorialInkLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (form.tipoAlquiler == "sillas" || form.tipoAlquiler == "ambos") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Cantidad de sillas (máx. $totalSillas)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialInkLabel
                    )
                    OutlinedTextField(
                        value = form.cantidadSillas,
                        onValueChange = onCambiarSillas,
                        placeholder = {
                            Text("Ej. 40", color = EditorialPlaceholder, fontSize = 14.sp)
                        },
                        textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                        colors = coloresCampo,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            HorizontalDivider(color = EditorialBorder, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Disponibilidad del día (${form.fecha})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialInk
                )
                if (form.slotsSeleccionados.isNotEmpty()) {
                    TextButton(
                        onClick = onReiniciarHorario,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Reiniciar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialAccent
                        )
                    }
                }
            }

            if (form.cargandoOcupacion) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = EditorialAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Consultando ocupación por franja...",
                        fontSize = 12.sp,
                        color = EditorialInkSecondary
                    )
                }
            } else {
                val disponiblesCount = form.franjas.count { !it.bloqueadaParaTipo }
                Text(
                    text = if (disponiblesCount > 0) {
                        "$disponiblesCount de ${form.franjas.size} franjas disponibles · Toca hora inicio y fin"
                    } else {
                        "No hay franjas disponibles para la combinación seleccionada en ${form.fecha}."
                    },
                    fontSize = 12.sp,
                    color = if (disponiblesCount > 0) EditorialInkSecondary else EditorialDanger,
                    fontWeight = FontWeight.Medium
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                form.franjas.chunked(2).forEach { fila ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        fila.forEach { franja ->
                            FranjaDisponibilidadCelda(
                                franja = franja,
                                seleccionada = !franja.bloqueadaParaTipo && form.slotsSeleccionados.contains(franja.hora),
                                onClick = { onAlternarBloque(franja.hora) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (fila.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = EditorialSurfaceMuted,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, EditorialBorder),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (form.horaInicio.isNotBlank() && form.horaFin.isNotBlank()) {
                            "Horario seleccionado: ${form.horaInicio} – ${form.horaFin}"
                        } else {
                            "Selecciona una franja disponible (10:00 – 19:00)"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialInk
                    )
                    costoEstimado?.let { costo ->
                        Text(
                            text = "Costo estimado: ${formatCurrencyCOP(costo)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EditorialAccent
                        )
                    }
                }
            }

            if (!form.formError.isNullOrBlank()) {
                EditorialFeedbackStrip(
                    message = form.formError,
                    isError = true
                )
            }

            Button(
                onClick = onGuardar,
                enabled = !guardando,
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
                    text = when {
                        guardando -> "Guardando..."
                        form.esEdicion -> "Guardar reprogramación"
                        else -> "Confirmar reserva"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun FranjaDisponibilidadCelda(
    franja: FranjaDisponibilidad,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bloqueada = franja.bloqueadaParaTipo
    val bgColor = when {
        seleccionada -> EditorialAccent
        bloqueada -> EditorialDangerBg
        franja.salonOcupado || franja.sillasOcupadas > 0 -> EditorialSurfaceMuted
        else -> EditorialSurface
    }
    val borderColor = when {
        seleccionada -> EditorialAccent
        bloqueada -> EditorialDanger.copy(alpha = 0.35f)
        else -> EditorialBorder
    }
    val titleColor = when {
        seleccionada -> Color.White
        bloqueada -> EditorialDanger
        else -> EditorialInk
    }
    val detailColor = when {
        seleccionada -> Color.White.copy(alpha = 0.9f)
        bloqueada -> EditorialDanger
        franja.salonOcupado || franja.sillasOcupadas > 0 -> EditorialWarning
        else -> EditorialSuccess
    }
    val detailText = when {
        bloqueada -> franja.motivoBloqueo ?: "Ocupado"
        franja.salonOcupado -> "Salón ocup. · ${franja.sillasDisponibles} sil."
        else -> "Salón libre · ${franja.sillasDisponibles} sil."
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "${franja.inicio} – ${franja.fin}",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = titleColor,
            maxLines = 1
        )
        Text(
            text = detailText,
            fontSize = 11.sp,
            color = detailColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CampoBusquedaEditorial(
    valor: String,
    onValorChange: (String) -> Unit
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onValorChange,
        placeholder = {
            Text(
                text = "Buscar por motivo, tipo, titular o #ID",
                color = EditorialPlaceholder,
                fontSize = 14.sp
            )
        },
        trailingIcon = if (valor.isNotEmpty()) {
            {
                TextButton(
                    onClick = { onValorChange("") },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Limpiar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialAccent
                    )
                }
            }
        } else {
            null
        },
        textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
        colors = editorialTextFieldColors(),
        shape = RoundedCornerShape(10.dp),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReservaCardEditorial(
    item: AlquilerDto,
    esAdmin: Boolean,
    guardando: Boolean,
    descargandoPdf: Boolean,
    subiendoComprobante: Boolean,
    haySubidaEnCurso: Boolean,
    onConfirmar: () -> Unit,
    onRechazar: () -> Unit,
    onReprogramar: () -> Unit,
    onCancelar: () -> Unit,
    onDescargarComprobante: () -> Unit,
    onSubirComprobanteImagen: () -> Unit,
    onSubirComprobantePdf: () -> Unit,
    onAbrirZoomComprobante: (String) -> Unit
) {
    val estadoNorm = item.estadoSeguro.trim().lowercase()
    val mostrarConfirmar = esAdmin && estadoNorm != "confirmado" && estadoNorm != "cancelado" && estadoNorm != "cancelada"
    val mostrarRechazar = esAdmin && estadoNorm == "reservado"
    val mostrarReprogramar = puedeReprogramarReserva(item.estadoSeguro, esAdmin)
    val mostrarCancelar = puedeCancelarReserva(item.estadoSeguro, esAdmin)
    val puedeAdjuntarComprobante = !esAdmin && item.idSeguro > 0 && esEstadoReservaActiva(item.estadoSeguro)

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
                    text = "Reserva #${item.idSeguro} · ${item.tipoAlquilerSeguro.uppercase()}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                EstadoChip(estado = item.estadoSeguro)
            }

            Text(
                text = item.descripcionSegura,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorialInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = formatearRangoReserva(item.horaInicioSegura, item.horaFinSegura),
                fontSize = 13.sp,
                color = EditorialInkSecondary
            )

            if (item.sillasSeguras > 0) {
                Text(
                    text = "Sillas solicitadas: ${item.sillasSeguras}",
                    fontSize = 12.sp,
                    color = EditorialInkSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (esAdmin) "Titular: ${item.residenteTexto}" else "Tarifa por hora",
                    fontSize = 12.sp,
                    color = EditorialInkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatCurrencyCOP(item.valorHoraSeguro),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialInk
                )
            }

            item.urlComprobanteCompleto?.let { urlComprobante ->
                EditorialAdjuntoVisualizador(
                    urlCompleta = urlComprobante,
                    etiqueta = "Comprobante de pago",
                    onAbrirZoom = onAbrirZoomComprobante,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            HorizontalDivider(
                color = EditorialBorder,
                thickness = 1.dp,
                modifier = Modifier.padding(top = 4.dp)
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (mostrarConfirmar) {
                    TextButton(
                        onClick = onConfirmar,
                        enabled = !guardando,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Confirmar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialSuccess
                        )
                    }
                }
                if (mostrarRechazar) {
                    TextButton(
                        onClick = onRechazar,
                        enabled = !guardando,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Rechazar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialDanger
                        )
                    }
                }
                if (mostrarReprogramar) {
                    TextButton(
                        onClick = onReprogramar,
                        enabled = !guardando,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Reprogramar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialAccent
                        )
                    }
                }
                if (item.idSeguro > 0) {
                    TextButton(
                        onClick = onDescargarComprobante,
                        enabled = !descargandoPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Comprobante PDF",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialInkLabel
                        )
                    }
                }
                if (puedeAdjuntarComprobante) {
                    if (subiendoComprobante) {
                        Text(
                            text = "Subiendo comprobante...",
                            fontSize = 12.sp,
                            color = EditorialInkSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    } else {
                        val yaTieneComprobante = !item.urlComprobanteCompleto.isNullOrBlank()
                        TextButton(
                            onClick = onSubirComprobanteImagen,
                            enabled = !guardando && !haySubidaEnCurso,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (yaTieneComprobante) {
                                    "Reemplazar comprobante (imagen)"
                                } else {
                                    "Subir comprobante (imagen)"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = EditorialAccent
                            )
                        }
                        TextButton(
                            onClick = onSubirComprobantePdf,
                            enabled = !guardando && !haySubidaEnCurso,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (yaTieneComprobante) {
                                    "Reemplazar comprobante (PDF)"
                                } else {
                                    "Subir comprobante (PDF)"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = EditorialInkLabel
                            )
                        }
                    }
                }
                if (mostrarCancelar) {
                    TextButton(
                        onClick = onCancelar,
                        enabled = !guardando,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Cancelar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialDanger
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun editorialTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = EditorialInk,
    unfocusedTextColor = EditorialInk,
    cursorColor = EditorialAccent,
    focusedContainerColor = EditorialSurface,
    unfocusedContainerColor = EditorialSurface,
    focusedBorderColor = EditorialAccent,
    unfocusedBorderColor = EditorialBorder,
    focusedLabelColor = EditorialAccent,
    unfocusedLabelColor = EditorialInkSecondary
)

private fun formatearRangoReserva(inicioRaw: String, finRaw: String): String {
    val inicio = inicioRaw.trim().replace("T", " ").take(16)
    val fin = finRaw.trim().replace("T", " ").take(16)
    return when {
        inicio.isNotBlank() && fin.isNotBlank() -> "$inicio — $fin"
        inicio.isNotBlank() -> inicio
        fin.isNotBlank() -> "Hasta $fin"
        else -> "Horario por confirmar"
    }
}

private fun parseCalendarDesdeIso(fechaIso: String): Calendar {
    val cal = Calendar.getInstance()
    val partes = fechaIso.trim().take(10).split("-")
    val year = partes.getOrNull(0)?.toIntOrNull()
    val month = partes.getOrNull(1)?.toIntOrNull()
    val day = partes.getOrNull(2)?.toIntOrNull()
    if (year != null && month != null && day != null && month in 1..12 && day in 1..31) {
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month - 1)
        cal.set(Calendar.DAY_OF_MONTH, day)
    }
    return cal
}
