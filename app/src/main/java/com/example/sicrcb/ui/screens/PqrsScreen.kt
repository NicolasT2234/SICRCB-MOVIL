package com.example.sicrcb.ui.screens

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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.ApartamentoDto
import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.PqrsDto
import com.example.sicrcb.data.repository.RemotePqrsRepository
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBackground
import com.example.sicrcb.ui.theme.EditorialBorder
import com.example.sicrcb.ui.theme.EditorialDanger
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialPlaceholder
import com.example.sicrcb.ui.theme.EditorialSuccess
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.ui.theme.EditorialWarning
import com.example.sicrcb.viewmodel.PqrsCrearFormState
import com.example.sicrcb.viewmodel.PqrsEditarFormState
import com.example.sicrcb.viewmodel.PqrsUiState
import com.example.sicrcb.viewmodel.PqrsViewModel
import com.example.sicrcb.viewmodel.PqrsViewModelFactory
import com.example.sicrcb.viewmodel.TIPOS_PQRS_OPCIONES
import com.example.sicrcb.viewmodel.puedeEditarPqrs

@Composable
fun PqrsScreen(
    apiService: ApiService,
    esAdmin: Boolean,
    viewModel: PqrsViewModel = viewModel(
        key = "pqrs_$esAdmin",
        factory = remember(apiService, esAdmin) {
            PqrsViewModelFactory(
                repository = RemotePqrsRepository(apiService),
                esAdmin = esAdmin
            )
        }
    )
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val tokenManager = remember(appContext) { TokenManager.getInstance(appContext) }
    val state by viewModel.uiState.collectAsState()

    val selectorImagen = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.seleccionarEvidenciaDesdeUri(appContext, uri)
        }
    }
    val selectorDocumento = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.seleccionarEvidenciaDesdeUri(appContext, uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.cargar()
    }

    PqrsContent(
        state = state,
        esAdmin = esAdmin,
        onRefresh = { viewModel.cargar(forzar = true) },
        onRetry = { viewModel.reintentar() },
        onToggleCrear = { viewModel.alternarFormularioCrear() },
        onCerrarCrear = { viewModel.cerrarFormularioCrear() },
        onCambiarTipoCrear = { viewModel.cambiarTipoCrear(it) },
        onCambiarDescripcionCrear = { viewModel.cambiarDescripcionCrear(it) },
        onSeleccionarAptoAdminCrear = { viewModel.seleccionarApartamentoAdminCrear(it) },
        onElegirImagenEvidencia = {
            selectorImagen.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onElegirPdfEvidencia = {
            selectorDocumento.launch(
                arrayOf("application/pdf", "image/jpeg", "image/png", "image/webp")
            )
        },
        onQuitarEvidencia = { viewModel.quitarEvidenciaAdjunta() },
        onEnviarNuevaPqr = { viewModel.guardarNuevaPqrs() },
        onCambiarEstado = { pqr, estado -> viewModel.cambiarEstadoPqr(pqr, estado) },
        onAbrirEdicion = { viewModel.abrirEdicionPqr(it) },
        onCerrarEdicion = { viewModel.cerrarEdicionPqr() },
        onCambiarTipoEdicion = { viewModel.cambiarTipoEdicion(it) },
        onCambiarDescripcionEdicion = { viewModel.cambiarDescripcionEdicion(it) },
        onGuardarEdicion = { viewModel.guardarEdicionPqr() },
        onSolicitarEliminar = { viewModel.solicitarEliminarPqr(it) },
        onDescartarEliminar = { viewModel.descartarEliminarPqr() },
        onConfirmarEliminar = { viewModel.confirmarEliminarPqr(it) },
        onSeleccionarFiltroEstado = { viewModel.seleccionarFiltroEstado(it) },
        onSeleccionarFiltroTipo = { viewModel.seleccionarFiltroTipo(it) },
        onCambiarBusqueda = { viewModel.cambiarBusqueda(it) },
        onDescargarInformeAdminPdf = { viewModel.descargarInformeAdminPdf(appContext, tokenManager) },
        onDescargarRadicadoPdf = { pqrId ->
            viewModel.descargarRadicadoPdf(appContext, tokenManager, pqrId)
        },
        onAbrirZoomEvidencia = { viewModel.abrirZoomEvidencia(it) },
        onCerrarZoomEvidencia = { viewModel.cerrarZoomEvidencia() },
        onDismissFeedback = { viewModel.limpiarMensaje() }
    )
}

@Composable
fun PqrsContent(
    state: PqrsUiState,
    esAdmin: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onToggleCrear: () -> Unit,
    onCerrarCrear: () -> Unit,
    onCambiarTipoCrear: (String) -> Unit,
    onCambiarDescripcionCrear: (String) -> Unit,
    onSeleccionarAptoAdminCrear: (ApartamentoDto) -> Unit,
    onElegirImagenEvidencia: () -> Unit,
    onElegirPdfEvidencia: () -> Unit,
    onQuitarEvidencia: () -> Unit,
    onEnviarNuevaPqr: () -> Unit,
    onCambiarEstado: (PqrsDto, String) -> Unit,
    onAbrirEdicion: (PqrsDto) -> Unit,
    onCerrarEdicion: () -> Unit,
    onCambiarTipoEdicion: (String) -> Unit,
    onCambiarDescripcionEdicion: (String) -> Unit,
    onGuardarEdicion: () -> Unit,
    onSolicitarEliminar: (PqrsDto) -> Unit,
    onDescartarEliminar: () -> Unit,
    onConfirmarEliminar: (Int) -> Unit,
    onSeleccionarFiltroEstado: (String) -> Unit,
    onSeleccionarFiltroTipo: (String) -> Unit,
    onCambiarBusqueda: (String) -> Unit,
    onDescargarInformeAdminPdf: () -> Unit,
    onDescargarRadicadoPdf: (Int) -> Unit,
    onAbrirZoomEvidencia: (String) -> Unit,
    onCerrarZoomEvidencia: () -> Unit,
    onDismissFeedback: () -> Unit
) {
    val crearForm = when (state) {
        is PqrsUiState.Success -> state.crearForm
        is PqrsUiState.Empty -> state.crearForm
        else -> null
    }
    val miApartamento = when (state) {
        is PqrsUiState.Success -> state.miApartamento
        is PqrsUiState.Empty -> state.miApartamento
        else -> null
    }
    val apartamentosAdmin = when (state) {
        is PqrsUiState.Success -> state.apartamentosAdmin
        is PqrsUiState.Empty -> state.apartamentosAdmin
        else -> emptyList()
    }
    val guardando = when (state) {
        is PqrsUiState.Success -> state.guardando
        is PqrsUiState.Empty -> state.guardando
        else -> false
    }
    val descargandoPdf = when (state) {
        is PqrsUiState.Success -> state.descargandoPdf
        is PqrsUiState.Empty -> state.descargandoPdf
        else -> false
    }
    val feedbackMessage = when (state) {
        is PqrsUiState.Success -> state.feedbackMessage
        is PqrsUiState.Empty -> state.feedbackMessage
        else -> null
    }
    val feedbackIsError = when (state) {
        is PqrsUiState.Success -> state.feedbackIsError
        is PqrsUiState.Empty -> state.feedbackIsError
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
            PqrsHeader(
                esAdmin = esAdmin,
                state = state,
                onRefresh = onRefresh
            )
        }

        if (state is PqrsUiState.Success || state is PqrsUiState.Empty) {
            item {
                PqrsAccionesCabecera(
                    esAdmin = esAdmin,
                    formularioVisible = crearForm?.visible == true,
                    descargandoPdf = descargandoPdf,
                    onToggleCrear = onToggleCrear,
                    onDescargarInformeAdmin = onDescargarInformeAdminPdf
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

        if (crearForm != null) {
            item {
                AnimatedVisibility(
                    visible = crearForm.visible,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    FormularioRadicarPqrsCard(
                        form = crearForm,
                        esAdmin = esAdmin,
                        miApartamento = miApartamento,
                        apartamentosAdmin = apartamentosAdmin,
                        guardando = guardando,
                        onCambiarTipo = onCambiarTipoCrear,
                        onCambiarDescripcion = onCambiarDescripcionCrear,
                        onSeleccionarAptoAdmin = onSeleccionarAptoAdminCrear,
                        onElegirImagenEvidencia = onElegirImagenEvidencia,
                        onElegirPdfEvidencia = onElegirPdfEvidencia,
                        onQuitarEvidencia = onQuitarEvidencia,
                        onEnviar = onEnviarNuevaPqr,
                        onCerrar = onCerrarCrear
                    )
                }
            }
        }

        when (state) {
            is PqrsUiState.Loading -> {
                item {
                    EditorialLoadingState(label = "Cargando solicitudes PQRS...")
                }
            }

            is PqrsUiState.Error -> {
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

            is PqrsUiState.Empty -> {
                item {
                    EditorialEmptyBlock(
                        title = "Sin solicitudes PQRS registradas",
                        subtitle = if (esAdmin) {
                            "Aún no hay peticiones, quejas, reclamos o sugerencias radicadas."
                        } else {
                            "No has radicado solicitudes ante la administración todavía."
                        },
                        actionLabel = if (!state.crearForm.visible) "Radicar solicitud" else null,
                        onAction = if (!state.crearForm.visible) onToggleCrear else null
                    )
                }
            }

            is PqrsUiState.Success -> {
                item {
                    EditorialMetricGrid(
                        items = listOf(
                            EditorialMetricItem(
                                label = "Total radicados",
                                value = state.totalPqrs.toString()
                            ),
                            EditorialMetricItem(
                                label = "Pendientes",
                                value = state.pendientesCount.toString(),
                                highlight = state.pendientesCount > 0
                            ),
                            EditorialMetricItem(
                                label = "En proceso",
                                value = state.enProcesoCount.toString()
                            ),
                            EditorialMetricItem(
                                label = "Resueltas",
                                value = state.resueltasCount.toString()
                            )
                        )
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialSectionHeader(
                            title = if (esAdmin) {
                                "Solicitudes (${state.pqrsFiltradas.size})"
                            } else {
                                "Mis radicados (${state.pqrsFiltradas.size})"
                            }
                        )
                        CampoBusquedaPqrsEditorial(
                            valor = state.busqueda,
                            onValorChange = onCambiarBusqueda
                        )
                        EditorialFilterRow(
                            options = listOf("Todos") + TIPOS_PQRS_OPCIONES,
                            selected = state.filtroTipo,
                            onSelect = onSeleccionarFiltroTipo
                        )
                        val estadosFiltro = if (esAdmin) {
                            listOf("Todas", "Pendiente", "En proceso", "Resuelta", "Rechazada")
                        } else {
                            listOf("Todas", "Pendiente", "En proceso", "Resuelta")
                        }
                        EditorialFilterRow(
                            options = estadosFiltro,
                            selected = state.filtroEstado,
                            onSelect = onSeleccionarFiltroEstado
                        )
                    }
                }

                val visibles = state.pqrsFiltradas
                if (visibles.isEmpty()) {
                    item {
                        EditorialEmptyBlock(
                            title = "Sin coincidencias",
                            subtitle = "No existen peticiones, quejas o reclamos con los filtros actuales.",
                            actionLabel = "Restablecer filtros",
                            onAction = {
                                onSeleccionarFiltroEstado("Todas")
                                onSeleccionarFiltroTipo("Todos")
                                onCambiarBusqueda("")
                            }
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibles,
                        key = { index, pqr -> "pqr_${pqr.idSeguro}_$index" }
                    ) { _, pqr ->
                        PqrsCardEditorial(
                            pqr = pqr,
                            esAdmin = esAdmin,
                            guardando = state.guardando,
                            descargandoPdf = state.descargandoPdf,
                            onCambiarEstado = { nuevoEstado -> onCambiarEstado(pqr, nuevoEstado) },
                            onEditar = { onAbrirEdicion(pqr) },
                            onEliminar = { onSolicitarEliminar(pqr) },
                            onDescargarRadicado = { onDescargarRadicadoPdf(pqr.idSeguro) },
                            onAbrirZoomEvidencia = onAbrirZoomEvidencia
                        )
                    }
                }
            }
        }
    }

    val pendiente = (state as? PqrsUiState.Success)?.pendienteEliminar
    if (pendiente != null) {
        DialogoConfirmacion(
            titulo = "Eliminar PQRS",
            mensaje = "¿Seguro que deseas eliminar el radicado #${pendiente.idSeguro} (${pendiente.tipoSeguro})? Esta acción no se puede deshacer.",
            onConfirmar = { onConfirmarEliminar(pendiente.idSeguro) },
            onDescartar = onDescartarEliminar
        )
    }

    val editarForm = (state as? PqrsUiState.Success)?.editarForm
    if (!esAdmin && editarForm != null && editarForm.visible) {
        DialogoEditarPqr(
            form = editarForm,
            guardando = guardando,
            onDismiss = onCerrarEdicion,
            onCambiarTipo = onCambiarTipoEdicion,
            onCambiarDescripcion = onCambiarDescripcionEdicion,
            onGuardar = onGuardarEdicion
        )
    }

    EditorialZoomImagenDialog(
        url = (state as? PqrsUiState.Success)?.imagenZoomUrl,
        onDismiss = onCerrarZoomEvidencia
    )
}

@Composable
private fun PqrsHeader(
    esAdmin: Boolean,
    state: PqrsUiState,
    onRefresh: () -> Unit
) {
    val refreshing = when (state) {
        is PqrsUiState.Success -> state.isRefreshing
        is PqrsUiState.Empty -> state.isRefreshing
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
                text = "ATENCIÓN AL RESIDENTE",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = EditorialAccent
            )
            if (state !is PqrsUiState.Loading &&
                !(state is PqrsUiState.Error && state.isUnauthorized)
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
            text = if (esAdmin) "Gestión de PQRS" else "Mis PQRS",
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = EditorialInk
        )
        Text(
            text = if (esAdmin) {
                "Control de peticiones, quejas, reclamos y sugerencias"
            } else {
                "Solicitudes radicadas ante la administración"
            },
            fontSize = 13.sp,
            color = EditorialInkSecondary
        )
    }
}

@Composable
private fun PqrsAccionesCabecera(
    esAdmin: Boolean,
    formularioVisible: Boolean,
    descargandoPdf: Boolean,
    onToggleCrear: () -> Unit,
    onDescargarInformeAdmin: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onToggleCrear,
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
                text = if (formularioVisible) "Cerrar formulario" else "Radicar PQR",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }

        if (esAdmin) {
            OutlinedButton(
                onClick = onDescargarInformeAdmin,
                enabled = !descargandoPdf,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EditorialBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = EditorialSurface,
                    contentColor = EditorialAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                Text(
                    text = "Informe PQRS (PDF)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormularioRadicarPqrsCard(
    form: PqrsCrearFormState,
    esAdmin: Boolean,
    miApartamento: MiApartamentoDto?,
    apartamentosAdmin: List<ApartamentoDto>,
    guardando: Boolean,
    onCambiarTipo: (String) -> Unit,
    onCambiarDescripcion: (String) -> Unit,
    onSeleccionarAptoAdmin: (ApartamentoDto) -> Unit,
    onElegirImagenEvidencia: () -> Unit,
    onElegirPdfEvidencia: () -> Unit,
    onQuitarEvidencia: () -> Unit,
    onEnviar: () -> Unit,
    onCerrar: () -> Unit
) {
    var menuAptoExpandido by remember { mutableStateOf(false) }
    var menuTipoExpandido by remember { mutableStateOf(false) }
    val coloresCampo = pqrsTextFieldColors()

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
                        text = "NUEVO RADICADO",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.8.sp,
                        color = EditorialAccent
                    )
                    Text(
                        text = "Radicar nueva solicitud PQR",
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

            if (!esAdmin) {
                miApartamento?.let { apto ->
                    Text(
                        text = "Inmueble asociado: Bloque ${apto.bloque ?: "-"} · Int ${apto.interior ?: "-"} · Apto ${apto.numeroApartamento ?: "-"}",
                        fontSize = 13.sp,
                        color = EditorialInkLabel
                    )
                }
            } else if (apartamentosAdmin.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = menuAptoExpandido,
                    onExpandedChange = { menuAptoExpandido = !menuAptoExpandido }
                ) {
                    OutlinedTextField(
                        value = form.aptoSeleccionadoAdmin?.etiquetaCompleta ?: "Selecciona apartamento",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Apartamento asociado") },
                        trailingIcon = {
                            Text(
                                text = if (menuAptoExpandido) "Ocultar" else "Elegir",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = EditorialAccent,
                                modifier = Modifier.padding(end = 12.dp)
                            )
                        },
                        textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                        colors = coloresCampo,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = menuAptoExpandido,
                        onDismissRequest = { menuAptoExpandido = false }
                    ) {
                        apartamentosAdmin.forEach { apto ->
                            DropdownMenuItem(
                                text = { Text(apto.etiquetaCompleta) },
                                onClick = {
                                    onSeleccionarAptoAdmin(apto)
                                    menuAptoExpandido = false
                                }
                            )
                        }
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = menuTipoExpandido,
                onExpandedChange = { menuTipoExpandido = !menuTipoExpandido }
            ) {
                OutlinedTextField(
                    value = form.tipo,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Tipo de solicitud") },
                    trailingIcon = {
                        Text(
                            text = if (menuTipoExpandido) "Ocultar" else "Elegir",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialAccent,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    },
                    textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                    colors = coloresCampo,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = menuTipoExpandido,
                    onDismissRequest = { menuTipoExpandido = false }
                ) {
                    TIPOS_PQRS_OPCIONES.forEach { opcion ->
                        DropdownMenuItem(
                            text = { Text(opcion) },
                            onClick = {
                                onCambiarTipo(opcion)
                                menuTipoExpandido = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = form.descripcion,
                onValueChange = onCambiarDescripcion,
                label = { Text("Describe la solicitud detalladamente") },
                textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            EditorialAdjuntoPickerRow(
                adjunto = form.evidenciaAdjunta,
                cargando = form.cargandoAdjunto,
                error = form.adjuntoError,
                enabled = !guardando,
                titulo = "Evidencia adjunta (opcional)",
                onElegirImagen = onElegirImagenEvidencia,
                onElegirPdf = onElegirPdfEvidencia,
                onQuitar = onQuitarEvidencia
            )

            if (!form.formError.isNullOrBlank()) {
                EditorialFeedbackStrip(
                    message = form.formError,
                    isError = true
                )
            }

            Button(
                onClick = onEnviar,
                enabled = !guardando && !form.cargandoAdjunto,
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
                    text = if (guardando) "Enviando..." else "Enviar PQR",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun CampoBusquedaPqrsEditorial(
    valor: String,
    onValorChange: (String) -> Unit
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onValorChange,
        placeholder = {
            Text(
                text = "Buscar por texto, tipo, autor o apartamento",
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
        colors = pqrsTextFieldColors(),
        shape = RoundedCornerShape(10.dp),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PqrsCardEditorial(
    pqr: PqrsDto,
    esAdmin: Boolean,
    guardando: Boolean,
    descargandoPdf: Boolean,
    onCambiarEstado: (String) -> Unit,
    onEditar: () -> Unit,
    onEliminar: () -> Unit,
    onDescargarRadicado: () -> Unit,
    onAbrirZoomEvidencia: (String) -> Unit
) {
    val estadoActual = pqr.estadoSeguro
    val puedeEditar = puedeEditarPqrs(estadoActual, esAdmin)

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
                    text = "Radicado #${pqr.idSeguro} · ${pqr.tipoSeguro}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                EstadoChip(estado = estadoActual)
            }

            Text(
                text = pqr.descripcionSegura,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = EditorialInk
            )

            pqr.urlEvidenciaCompleta?.let { urlEvidencia ->
                EditorialAdjuntoVisualizador(
                    urlCompleta = urlEvidencia,
                    etiqueta = "Evidencia adjunta",
                    onAbrirZoom = onAbrirZoomEvidencia
                )
            }

            HorizontalDivider(
                color = EditorialBorder,
                thickness = 1.dp,
                modifier = Modifier.padding(top = 2.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pqr.ubicacionTexto,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialInkLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = pqr.fechaSegura,
                    fontSize = 12.sp,
                    color = EditorialInkSecondary
                )
            }

            if (esAdmin && pqr.autorTexto.isNotBlank()) {
                Text(
                    text = "Remitente: ${pqr.autorTexto}",
                    fontSize = 12.sp,
                    color = EditorialInkSecondary
                )
            }

            HorizontalDivider(
                color = EditorialBorder,
                thickness = 1.dp,
                modifier = Modifier.padding(top = 2.dp)
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (esAdmin) {
                    if (!estadoActual.equals("Pendiente", ignoreCase = true)) {
                        TextButton(
                            onClick = { onCambiarEstado("Pendiente") },
                            enabled = !guardando,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Pendiente",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = EditorialInkLabel
                            )
                        }
                    }
                    if (!estadoActual.equals("En proceso", ignoreCase = true)) {
                        TextButton(
                            onClick = { onCambiarEstado("En proceso") },
                            enabled = !guardando,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "En proceso",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = EditorialWarning
                            )
                        }
                    }
                    if (!estadoActual.equals("Resuelta", ignoreCase = true)) {
                        TextButton(
                            onClick = { onCambiarEstado("Resuelta") },
                            enabled = !guardando,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Resolver",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = EditorialSuccess
                            )
                        }
                    }
                    if (!estadoActual.equals("Rechazada", ignoreCase = true)) {
                        TextButton(
                            onClick = { onCambiarEstado("Rechazada") },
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
                    TextButton(
                        onClick = onEliminar,
                        enabled = !guardando,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Eliminar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialDanger
                        )
                    }
                } else if (puedeEditar) {
                    TextButton(
                        onClick = onEditar,
                        enabled = !guardando,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Editar",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialAccent
                        )
                    }
                }

                if (pqr.idSeguro > 0) {
                    TextButton(
                        onClick = onDescargarRadicado,
                        enabled = !descargandoPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Radicado PDF",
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

@Composable
private fun DialogoEditarPqr(
    form: PqrsEditarFormState,
    guardando: Boolean,
    onDismiss: () -> Unit,
    onCambiarTipo: (String) -> Unit,
    onCambiarDescripcion: (String) -> Unit,
    onGuardar: () -> Unit
) {
    val pqr = form.pqr ?: return
    val coloresCampo = pqrsTextFieldColors()

    AlertDialog(
        onDismissRequest = { if (!guardando) onDismiss() },
        containerColor = EditorialSurface,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(
                text = "Editar PQR #${pqr.idSeguro}",
                fontWeight = FontWeight.SemiBold,
                color = EditorialInk
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tipo de solicitud",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialInkSecondary
                )
                EditorialFilterRow(
                    options = TIPOS_PQRS_OPCIONES,
                    selected = form.tipo,
                    onSelect = onCambiarTipo
                )
                OutlinedTextField(
                    value = form.descripcion,
                    onValueChange = onCambiarDescripcion,
                    label = { Text("Descripción de la solicitud") },
                    textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                    colors = coloresCampo,
                    shape = RoundedCornerShape(10.dp),
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!form.error.isNullOrBlank()) {
                    EditorialFeedbackStrip(message = form.error, isError = true)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onGuardar,
                enabled = !guardando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorialAccent,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
            ) {
                Text(
                    text = if (guardando) "Guardando..." else "Guardar cambios",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !guardando) {
                Text("Cancelar", color = EditorialInkSecondary)
            }
        }
    )
}

@Composable
private fun pqrsTextFieldColors() = OutlinedTextFieldDefaults.colors(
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
