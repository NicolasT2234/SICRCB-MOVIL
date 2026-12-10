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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import com.example.sicrcb.data.remote.models.ApartamentoDto
import com.example.sicrcb.data.remote.models.MultaDto
import com.example.sicrcb.data.remote.models.TipoMultaDto
import com.example.sicrcb.data.repository.RemoteMultasRepository
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBackground
import com.example.sicrcb.ui.theme.EditorialBorder
import com.example.sicrcb.ui.theme.EditorialDanger
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialPlaceholder
import com.example.sicrcb.ui.theme.EditorialSuccess
import com.example.sicrcb.ui.theme.EditorialSuccessBg
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.ui.theme.EditorialSurfaceMuted
import com.example.sicrcb.viewmodel.MultasCrearFormState
import com.example.sicrcb.viewmodel.MultasEditarFormState
import com.example.sicrcb.viewmodel.MultasUiState
import com.example.sicrcb.viewmodel.MultasViewModel
import com.example.sicrcb.viewmodel.MultasViewModelFactory
import com.example.sicrcb.viewmodel.TiposMultaCatalogoState

@Composable
fun MultasScreen(
    apiService: ApiService,
    esAdmin: Boolean,
    viewModel: MultasViewModel = viewModel(
        key = "multas_$esAdmin",
        factory = remember(apiService, esAdmin) {
            MultasViewModelFactory(
                repository = RemoteMultasRepository(apiService),
                esAdmin = esAdmin
            )
        }
    )
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val tokenManager = remember(appContext) { TokenManager.getInstance(appContext) }
    val state by viewModel.uiState.collectAsState()
    var multaIdPendienteAdjunto by remember { mutableStateOf<Int?>(null) }

    val selectorImagen = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val multaId = multaIdPendienteAdjunto
        multaIdPendienteAdjunto = null
        if (uri != null && multaId != null) {
            viewModel.subirComprobanteDesdeUri(appContext, multaId, uri)
        }
    }
    val selectorDocumento = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val multaId = multaIdPendienteAdjunto
        multaIdPendienteAdjunto = null
        if (uri != null && multaId != null) {
            viewModel.subirComprobanteDesdeUri(appContext, multaId, uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.cargar()
    }

    MultasContent(
        state = state,
        esAdmin = esAdmin,
        onRefresh = { viewModel.cargar(forzar = true) },
        onRetry = { viewModel.reintentar() },
        onToggleCrear = { viewModel.alternarFormularioCrear() },
        onCerrarCrear = { viewModel.cerrarFormularioCrear() },
        onCambiarNombreCrear = { viewModel.cambiarNombreCrear(it) },
        onCambiarDescripcionCrear = { viewModel.cambiarDescripcionCrear(it) },
        onCambiarEvidenciaCrear = { viewModel.cambiarEvidenciaCrear(it) },
        onSeleccionarTipoCrear = { viewModel.seleccionarTipoCrear(it) },
        onSeleccionarAptoCrear = { viewModel.seleccionarApartamentoCrear(it) },
        onGuardarNuevaMulta = { viewModel.guardarNuevaMulta() },
        onAbrirEdicion = { viewModel.abrirEdicionMulta(it) },
        onCerrarEdicion = { viewModel.cerrarEdicionMulta() },
        onCambiarNombreEdicion = { viewModel.cambiarNombreEdicion(it) },
        onCambiarDescripcionEdicion = { viewModel.cambiarDescripcionEdicion(it) },
        onCambiarEvidenciaEdicion = { viewModel.cambiarEvidenciaEdicion(it) },
        onSeleccionarTipoEdicion = { viewModel.seleccionarTipoEdicion(it) },
        onSeleccionarAptoEdicion = { viewModel.seleccionarApartamentoEdicion(it) },
        onGuardarEdicion = { viewModel.guardarEdicionMulta() },
        onMarcarResuelta = { viewModel.marcarMultaResuelta(it) },
        onSolicitarEliminar = { viewModel.solicitarEliminarMulta(it) },
        onDescartarEliminar = { viewModel.descartarEliminarMulta() },
        onConfirmarEliminar = { viewModel.confirmarEliminarMulta(it) },
        onSeleccionarFiltro = { viewModel.seleccionarFiltro(it) },
        onCambiarBusqueda = { viewModel.cambiarBusqueda(it) },
        onSeleccionarPestanaResidente = { viewModel.seleccionarPestanaResidente(it) },
        onAbrirDialogoTipos = { viewModel.abrirDialogoTipos() },
        onCerrarDialogoTipos = { viewModel.cerrarDialogoTipos() },
        onAbrirFormTipo = { viewModel.abrirFormularioTipo(it) },
        onCerrarFormTipo = { viewModel.cerrarFormularioTipo() },
        onCambiarTipoNumero = { viewModel.cambiarTipoNumero(it) },
        onCambiarTipoDescripcion = { viewModel.cambiarTipoDescripcion(it) },
        onCambiarTipoValor = { viewModel.cambiarTipoValor(it) },
        onCambiarTipoEstado = { viewModel.cambiarTipoEstado(it) },
        onGuardarTipoMulta = { viewModel.guardarTipoMulta() },
        onAlternarEstadoTipo = { viewModel.alternarEstadoTipo(it) },
        onDescargarCarteraPdf = { viewModel.descargarCarteraPdf(appContext, tokenManager) },
        onDescargarPazYSalvoPdf = { viewModel.descargarPazYSalvoPdf(appContext, tokenManager) },
        onSubirComprobanteImagen = { multaId ->
            multaIdPendienteAdjunto = multaId
            selectorImagen.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onSubirComprobantePdf = { multaId ->
            multaIdPendienteAdjunto = multaId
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
fun MultasContent(
    state: MultasUiState,
    esAdmin: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onToggleCrear: () -> Unit,
    onCerrarCrear: () -> Unit,
    onCambiarNombreCrear: (String) -> Unit,
    onCambiarDescripcionCrear: (String) -> Unit,
    onCambiarEvidenciaCrear: (String) -> Unit,
    onSeleccionarTipoCrear: (TipoMultaDto) -> Unit,
    onSeleccionarAptoCrear: (ApartamentoDto) -> Unit,
    onGuardarNuevaMulta: () -> Unit,
    onAbrirEdicion: (MultaDto) -> Unit,
    onCerrarEdicion: () -> Unit,
    onCambiarNombreEdicion: (String) -> Unit,
    onCambiarDescripcionEdicion: (String) -> Unit,
    onCambiarEvidenciaEdicion: (String) -> Unit,
    onSeleccionarTipoEdicion: (TipoMultaDto) -> Unit,
    onSeleccionarAptoEdicion: (ApartamentoDto) -> Unit,
    onGuardarEdicion: () -> Unit,
    onMarcarResuelta: (MultaDto) -> Unit,
    onSolicitarEliminar: (MultaDto) -> Unit,
    onDescartarEliminar: () -> Unit,
    onConfirmarEliminar: (Int) -> Unit,
    onSeleccionarFiltro: (String) -> Unit,
    onCambiarBusqueda: (String) -> Unit,
    onSeleccionarPestanaResidente: (String) -> Unit,
    onAbrirDialogoTipos: () -> Unit,
    onCerrarDialogoTipos: () -> Unit,
    onAbrirFormTipo: (TipoMultaDto?) -> Unit,
    onCerrarFormTipo: () -> Unit,
    onCambiarTipoNumero: (String) -> Unit,
    onCambiarTipoDescripcion: (String) -> Unit,
    onCambiarTipoValor: (String) -> Unit,
    onCambiarTipoEstado: (String) -> Unit,
    onGuardarTipoMulta: () -> Unit,
    onAlternarEstadoTipo: (TipoMultaDto) -> Unit,
    onDescargarCarteraPdf: () -> Unit,
    onDescargarPazYSalvoPdf: () -> Unit,
    onSubirComprobanteImagen: (Int) -> Unit,
    onSubirComprobantePdf: (Int) -> Unit,
    onAbrirZoomComprobante: (String) -> Unit,
    onCerrarZoomComprobante: () -> Unit,
    onDismissFeedback: () -> Unit
) {
    val crearForm = when (state) {
        is MultasUiState.Success -> state.crearForm
        is MultasUiState.Empty -> state.crearForm
        else -> null
    }
    val tiposMulta = when (state) {
        is MultasUiState.Success -> state.tiposMulta
        is MultasUiState.Empty -> state.tiposMulta
        else -> emptyList()
    }
    val apartamentos = when (state) {
        is MultasUiState.Success -> state.apartamentos
        is MultasUiState.Empty -> state.apartamentos
        else -> emptyList()
    }
    val catalogoTipos = when (state) {
        is MultasUiState.Success -> state.catalogoTipos
        is MultasUiState.Empty -> state.catalogoTipos
        else -> null
    }
    val pestanaResidente = when (state) {
        is MultasUiState.Success -> state.pestanaResidente
        is MultasUiState.Empty -> state.pestanaResidente
        else -> "sanciones"
    }
    val guardando = when (state) {
        is MultasUiState.Success -> state.guardando
        is MultasUiState.Empty -> state.guardando
        else -> false
    }
    val descargandoPdf = when (state) {
        is MultasUiState.Success -> state.descargandoPdf
        is MultasUiState.Empty -> state.descargandoPdf
        else -> false
    }
    val feedbackMessage = when (state) {
        is MultasUiState.Success -> state.feedbackMessage
        is MultasUiState.Empty -> state.feedbackMessage
        else -> null
    }
    val feedbackIsError = when (state) {
        is MultasUiState.Success -> state.feedbackIsError
        is MultasUiState.Empty -> state.feedbackIsError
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
            MultasHeader(
                esAdmin = esAdmin,
                state = state,
                onRefresh = onRefresh
            )
        }

        if (esAdmin && (state is MultasUiState.Success || state is MultasUiState.Empty)) {
            item {
                MultasAccionesAdmin(
                    formularioVisible = crearForm?.visible == true,
                    descargandoPdf = descargandoPdf,
                    onToggleCrear = onToggleCrear,
                    onAbrirTipos = onAbrirDialogoTipos,
                    onDescargarCartera = onDescargarCarteraPdf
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

        if (esAdmin && crearForm != null) {
            item {
                AnimatedVisibility(
                    visible = crearForm.visible,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    FormularioCrearMultaCard(
                        form = crearForm,
                        tiposMulta = tiposMulta,
                        apartamentos = apartamentos,
                        guardando = guardando,
                        onCambiarNombre = onCambiarNombreCrear,
                        onCambiarDescripcion = onCambiarDescripcionCrear,
                        onCambiarEvidencia = onCambiarEvidenciaCrear,
                        onSeleccionarTipo = onSeleccionarTipoCrear,
                        onSeleccionarApto = onSeleccionarAptoCrear,
                        onGuardar = onGuardarNuevaMulta,
                        onCerrar = onCerrarCrear
                    )
                }
            }
        }

        when (state) {
            is MultasUiState.Loading -> {
                item {
                    EditorialLoadingState(label = "Cargando sanciones y catálogo normativo...")
                }
            }

            is MultasUiState.Error -> {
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

            is MultasUiState.Empty -> {
                if (!esAdmin) {
                    item {
                        EditorialMetricGrid(
                            items = listOf(
                                EditorialMetricItem(
                                    label = "Saldo pendiente",
                                    value = formatCurrencyCOP(0.0)
                                ),
                                EditorialMetricItem(
                                    label = "Sanciones activas",
                                    value = "0"
                                ),
                                EditorialMetricItem(
                                    label = "Resueltas",
                                    value = "0"
                                )
                            )
                        )
                    }
                    item {
                        PazYSalvoIndicadorEditorial()
                    }
                    item {
                        EditorialReportRow(
                            title = "Paz y Salvo de Convivencia",
                            subtitle = "Certificado oficial en formato PDF",
                            enabled = !descargandoPdf,
                            emphasized = true,
                            onClick = onDescargarPazYSalvoPdf
                        )
                    }
                    item {
                        PestanasResidenteMultas(
                            pestanaActiva = pestanaResidente,
                            onSeleccionar = onSeleccionarPestanaResidente
                        )
                    }
                }

                if (!esAdmin && pestanaResidente == "manual") {
                    if (tiposMulta.isEmpty()) {
                        item {
                            EditorialEmptyBlock(
                                title = "Manual normativo vacío",
                                subtitle = "Aún no hay tipos de multa registrados en el catálogo oficial."
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = tiposMulta,
                            key = { index, tipo -> "manual_tipo_${tipo.idSeguro}_$index" }
                        ) { _, tipo ->
                            ManualInfraccionCardEditorial(tipo = tipo)
                        }
                    }
                } else {
                    item {
                        EditorialEmptyBlock(
                            title = "No hay multas registradas",
                            subtitle = if (esAdmin) {
                                "No existen sanciones registradas actualmente. Puedes emitir una nueva sanción o consultar el catálogo."
                            } else {
                                "El estado de convivencia de tu apartamento se encuentra al día."
                            },
                            actionLabel = if (esAdmin && !state.crearForm.visible) "Registrar sanción" else null,
                            onAction = if (esAdmin && !state.crearForm.visible) onToggleCrear else null
                        )
                    }
                }
            }

            is MultasUiState.Success -> {
                if (esAdmin) {
                    item {
                        EditorialMetricGrid(
                            items = listOf(
                                EditorialMetricItem(
                                    label = "Total sanciones",
                                    value = state.totalMultas.toString()
                                ),
                                EditorialMetricItem(
                                    label = "Activas",
                                    value = state.activasCount.toString(),
                                    highlight = state.activasCount > 0
                                ),
                                EditorialMetricItem(
                                    label = "Monto total",
                                    value = formatCurrencyCOP(state.montoTotal)
                                )
                            )
                        )
                    }
                } else {
                    item {
                        EditorialMetricGrid(
                            items = listOf(
                                EditorialMetricItem(
                                    label = "Saldo pendiente",
                                    value = formatCurrencyCOP(state.saldoPendiente),
                                    highlight = state.pendientesCount > 0
                                ),
                                EditorialMetricItem(
                                    label = "Sanciones activas",
                                    value = state.pendientesCount.toString(),
                                    highlight = state.pendientesCount > 0
                                ),
                                EditorialMetricItem(
                                    label = "Resueltas / pagadas",
                                    value = state.resueltasCount.toString()
                                ),
                                EditorialMetricItem(
                                    label = "Monto acumulado",
                                    value = formatCurrencyCOP(state.montoTotal)
                                )
                            )
                        )
                    }

                    if (state.pendientesCount == 0) {
                        item {
                            PazYSalvoIndicadorEditorial()
                        }
                    }

                    item {
                        EditorialReportRow(
                            title = "Paz y Salvo de Convivencia",
                            subtitle = "Descargar certificado oficial en PDF",
                            enabled = !descargandoPdf,
                            emphasized = state.pendientesCount == 0,
                            onClick = onDescargarPazYSalvoPdf
                        )
                    }

                    item {
                        PestanasResidenteMultas(
                            pestanaActiva = state.pestanaResidente,
                            onSeleccionar = onSeleccionarPestanaResidente
                        )
                    }
                }

                val mostrarManual = !esAdmin && state.pestanaResidente == "manual"

                if (mostrarManual) {
                    item {
                        EditorialSectionHeader(title = "Manual de Infracciones")
                    }
                    if (state.tiposMulta.isEmpty()) {
                        item {
                            EditorialEmptyBlock(
                                title = "Manual normativo vacío",
                                subtitle = "Aún no hay tipos de multa registrados en el catálogo oficial."
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = state.tiposMulta,
                            key = { index, tipo -> "manual_tipo_${tipo.idSeguro}_$index" }
                        ) { _, tipo ->
                            ManualInfraccionCardEditorial(tipo = tipo)
                        }
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            EditorialSectionHeader(
                                title = if (esAdmin) "Registro de sanciones" else "Mis sanciones"
                            )
                            CampoBusquedaMultasEditorial(
                                valor = state.busqueda,
                                onValorChange = onCambiarBusqueda
                            )
                            EditorialFilterRow(
                                options = listOf("Todas", "Pendiente", "Resuelta", "Pagada"),
                                selected = state.filtroEstado,
                                onSelect = onSeleccionarFiltro
                            )
                        }
                    }

                    val visibles = state.multasFiltradas
                    if (visibles.isEmpty()) {
                        item {
                            EditorialEmptyBlock(
                                title = "Sin coincidencias",
                                subtitle = "No hay sanciones que coincidan con el filtro o búsqueda actual.",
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
                            key = { index, multa -> "multa_${multa.idSeguro}_$index" }
                        ) { _, multa ->
                            MultaCardEditorial(
                                multa = multa,
                                esAdmin = esAdmin,
                                guardando = state.guardando,
                                subiendoComprobante = state.subiendoComprobanteMultaId == multa.idSeguro,
                                haySubidaEnCurso = state.subiendoComprobanteMultaId != null,
                                onEditar = { onAbrirEdicion(multa) },
                                onMarcarResuelta = { onMarcarResuelta(multa) },
                                onEliminar = { onSolicitarEliminar(multa) },
                                onSubirComprobanteImagen = { onSubirComprobanteImagen(multa.idSeguro) },
                                onSubirComprobantePdf = { onSubirComprobantePdf(multa.idSeguro) },
                                onAbrirZoomComprobante = onAbrirZoomComprobante
                            )
                        }
                    }
                }
            }
        }
    }

    val pendiente = (state as? MultasUiState.Success)?.pendienteEliminar
    if (pendiente != null) {
        DialogoConfirmacion(
            titulo = "Eliminar sanción",
            mensaje = "¿Seguro que deseas eliminar la sanción #${pendiente.numeroSeguro} (${pendiente.nombreSeguro}) de ${pendiente.ubicacionTexto}? Esta acción no se puede deshacer.",
            onConfirmar = { onConfirmarEliminar(pendiente.idSeguro) },
            onDescartar = onDescartarEliminar
        )
    }

    if (esAdmin && catalogoTipos?.dialogoVisible == true) {
        DialogoCatalogoTiposMulta(
            catalogo = catalogoTipos,
            tiposMulta = tiposMulta,
            guardando = guardando,
            onDismiss = onCerrarDialogoTipos,
            onAbrirFormTipo = onAbrirFormTipo,
            onCerrarFormTipo = onCerrarFormTipo,
            onCambiarNumero = onCambiarTipoNumero,
            onCambiarDescripcion = onCambiarTipoDescripcion,
            onCambiarValor = onCambiarTipoValor,
            onCambiarEstado = onCambiarTipoEstado,
            onGuardarTipo = onGuardarTipoMulta,
            onAlternarEstado = onAlternarEstadoTipo
        )
    }

    val editarForm = (state as? MultasUiState.Success)?.editarForm
    if (esAdmin && editarForm != null && editarForm.visible) {
        DialogoEditarMulta(
            form = editarForm,
            tiposMulta = tiposMulta,
            apartamentos = apartamentos,
            guardando = guardando,
            onDismiss = onCerrarEdicion,
            onCambiarNombre = onCambiarNombreEdicion,
            onCambiarDescripcion = onCambiarDescripcionEdicion,
            onCambiarEvidencia = onCambiarEvidenciaEdicion,
            onSeleccionarTipo = onSeleccionarTipoEdicion,
            onSeleccionarApto = onSeleccionarAptoEdicion,
            onGuardar = onGuardarEdicion
        )
    }

    EditorialZoomImagenDialog(
        url = (state as? MultasUiState.Success)?.imagenZoomUrl,
        onDismiss = onCerrarZoomComprobante
    )
}

@Composable
private fun MultasHeader(
    esAdmin: Boolean,
    state: MultasUiState,
    onRefresh: () -> Unit
) {
    val refreshing = when (state) {
        is MultasUiState.Success -> state.isRefreshing
        is MultasUiState.Empty -> state.isRefreshing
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
                text = "CONVIVENCIA Y SANCIONES",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = EditorialAccent
            )
            if (state !is MultasUiState.Loading &&
                !(state is MultasUiState.Error && state.isUnauthorized)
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
            text = if (esAdmin) "Gestión de Multas" else "Mis Multas y Sanciones",
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = EditorialInk
        )
        Text(
            text = if (esAdmin) {
                "Control de sanciones y catálogo normativo por apartamento"
            } else {
                "Estado de cuenta de convivencia y manual de infracciones"
            },
            fontSize = 13.sp,
            color = EditorialInkSecondary
        )
    }
}

@Composable
private fun MultasAccionesAdmin(
    formularioVisible: Boolean,
    descargandoPdf: Boolean,
    onToggleCrear: () -> Unit,
    onAbrirTipos: () -> Unit,
    onDescargarCartera: () -> Unit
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
                text = if (formularioVisible) "Cerrar formulario" else "Nueva sanción",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onAbrirTipos,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EditorialBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = EditorialSurface,
                    contentColor = EditorialInkLabel
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
            ) {
                Text(
                    text = "Tipos de multa",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onDescargarCartera,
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
                    text = "Cartera PDF",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PazYSalvoIndicadorEditorial() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = EditorialSuccessBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, EditorialSuccess.copy(alpha = 0.3f)),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "PAZ Y SALVO DE CONVIVENCIA",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp,
                color = EditorialSuccess
            )
            Text(
                text = "Tu inmueble no presenta sanciones pendientes a la fecha.",
                fontSize = 13.sp,
                color = EditorialInk
            )
        }
    }
}

@Composable
private fun PestanasResidenteMultas(
    pestanaActiva: String,
    onSeleccionar: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            "sanciones" to "Mis Sanciones",
            "manual" to "Manual de Infracciones"
        ).forEach { (id, etiqueta) ->
            val activo = pestanaActiva == id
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
                    .clickable { onSeleccionar(id) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormularioCrearMultaCard(
    form: MultasCrearFormState,
    tiposMulta: List<TipoMultaDto>,
    apartamentos: List<ApartamentoDto>,
    guardando: Boolean,
    onCambiarNombre: (String) -> Unit,
    onCambiarDescripcion: (String) -> Unit,
    onCambiarEvidencia: (String) -> Unit,
    onSeleccionarTipo: (TipoMultaDto) -> Unit,
    onSeleccionarApto: (ApartamentoDto) -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit
) {
    var menuTipoExpandido by remember { mutableStateOf(false) }
    var menuAptoExpandido by remember { mutableStateOf(false) }
    val coloresCampo = multasTextFieldColors()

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
                        text = "NUEVA SANCIÓN",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.8.sp,
                        color = EditorialAccent
                    )
                    Text(
                        text = "Registrar multa a apartamento",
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

            OutlinedTextField(
                value = form.nombre,
                onValueChange = onCambiarNombre,
                label = { Text("Título o motivo de la sanción") },
                textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = form.descripcion,
                onValueChange = onCambiarDescripcion,
                label = { Text("Descripción detallada") },
                textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            ExposedDropdownMenuBox(
                expanded = menuTipoExpandido,
                onExpandedChange = { menuTipoExpandido = !menuTipoExpandido }
            ) {
                OutlinedTextField(
                    value = form.tipoSeleccionado?.let {
                        "Código ${it.numeroSeguro} - ${it.descripcionSegura} (${formatCurrencyCOP(it.valorSeguro)})"
                    } ?: "Selecciona tipo de multa",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Tipo de multa") },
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
                    tiposMulta.forEach { tipo ->
                        DropdownMenuItem(
                            text = {
                                Text("Código ${tipo.numeroSeguro}: ${tipo.descripcionSegura} (${formatCurrencyCOP(tipo.valorSeguro)})")
                            },
                            onClick = {
                                onSeleccionarTipo(tipo)
                                menuTipoExpandido = false
                            }
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = menuAptoExpandido,
                onExpandedChange = { menuAptoExpandido = !menuAptoExpandido }
            ) {
                OutlinedTextField(
                    value = form.aptoSeleccionado?.etiquetaCompleta ?: "Selecciona apartamento",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Apartamento infractor") },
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
                    apartamentos.forEach { apto ->
                        DropdownMenuItem(
                            text = { Text(apto.etiquetaCompleta) },
                            onClick = {
                                onSeleccionarApto(apto)
                                menuAptoExpandido = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = form.evidencia,
                onValueChange = onCambiarEvidencia,
                label = { Text("Evidencia / Observación (Opcional)") },
                textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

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
                    text = if (guardando) "Guardando..." else "Guardar sanción",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun CampoBusquedaMultasEditorial(
    valor: String,
    onValorChange: (String) -> Unit
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onValorChange,
        placeholder = {
            Text(
                text = "Buscar por motivo, descripción o apartamento",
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
        colors = multasTextFieldColors(),
        shape = RoundedCornerShape(10.dp),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ManualInfraccionCardEditorial(tipo: TipoMultaDto) {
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
                    text = "Norma #${tipo.numeroSeguro.ifBlank { tipo.idSeguro.toString() }}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialAccent
                )
                EstadoChip(estado = tipo.estado)
            }
            Text(
                text = tipo.descripcionSegura,
                fontSize = 14.sp,
                color = EditorialInk
            )
            Text(
                text = "Valor: ${formatCurrencyCOP(tipo.valorSeguro)} COP",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorialAccent
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultaCardEditorial(
    multa: MultaDto,
    esAdmin: Boolean,
    guardando: Boolean,
    subiendoComprobante: Boolean,
    haySubidaEnCurso: Boolean,
    onEditar: () -> Unit,
    onMarcarResuelta: () -> Unit,
    onEliminar: () -> Unit,
    onSubirComprobanteImagen: () -> Unit,
    onSubirComprobantePdf: () -> Unit,
    onAbrirZoomComprobante: (String) -> Unit
) {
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
                    text = "Sanción #${multa.numeroSeguro}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialAccent
                )
                EstadoChip(estado = multa.estadoSeguro)
            }

            Text(
                text = multa.nombreSeguro,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorialInk
            )

            Text(
                text = multa.descripcionSegura,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = EditorialInkSecondary
            )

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
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = multa.ubicacionTexto,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialInkLabel
                    )
                    if (!multa.descripcionTipoMulta.isNullOrBlank()) {
                        Text(
                            text = "Tipo: ${multa.descripcionTipoMulta}",
                            fontSize = 12.sp,
                            color = EditorialInkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = formatCurrencyCOP(multa.montoSeguro),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialAccent
                )
            }

            multa.urlComprobanteCompleto?.let { urlComprobante ->
                EditorialAdjuntoVisualizador(
                    urlCompleta = urlComprobante,
                    etiqueta = "Comprobante de pago",
                    onAbrirZoom = onAbrirZoomComprobante,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (esAdmin || multa.idSeguro > 0) {
                HorizontalDivider(
                    color = EditorialBorder,
                    thickness = 1.dp,
                    modifier = Modifier.padding(top = 2.dp)
                )
                if (esAdmin) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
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
                        if (!multa.estadoSeguro.equals("Resuelta", ignoreCase = true)) {
                            TextButton(
                                onClick = onMarcarResuelta,
                                enabled = !guardando,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Marcar Resuelta",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = EditorialSuccess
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
                    }
                } else {
                    if (subiendoComprobante) {
                        Text(
                            text = "Subiendo comprobante...",
                            fontSize = 12.sp,
                            color = EditorialInkSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    } else {
                        val yaTieneComprobante = !multa.urlComprobanteCompleto.isNullOrBlank()
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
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
                }
            }
        }
    }
}

@Composable
private fun DialogoCatalogoTiposMulta(
    catalogo: TiposMultaCatalogoState,
    tiposMulta: List<TipoMultaDto>,
    guardando: Boolean,
    onDismiss: () -> Unit,
    onAbrirFormTipo: (TipoMultaDto?) -> Unit,
    onCerrarFormTipo: () -> Unit,
    onCambiarNumero: (String) -> Unit,
    onCambiarDescripcion: (String) -> Unit,
    onCambiarValor: (String) -> Unit,
    onCambiarEstado: (String) -> Unit,
    onGuardarTipo: () -> Unit,
    onAlternarEstado: (TipoMultaDto) -> Unit
) {
    val coloresCampo = multasTextFieldColors()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EditorialSurface,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(
                text = "Catálogo de Tipos de Multa",
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = EditorialInk
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (catalogo.formVisible) {
                    Text(
                        text = if (catalogo.editando != null) "Editar Tipo de Multa" else "Nuevo Tipo de Multa",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = EditorialAccent
                    )
                    OutlinedTextField(
                        value = catalogo.numero,
                        onValueChange = onCambiarNumero,
                        label = { Text("Número / código") },
                        textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                        colors = coloresCampo,
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = catalogo.descripcion,
                        onValueChange = onCambiarDescripcion,
                        label = { Text("Descripción") },
                        textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                        colors = coloresCampo,
                        shape = RoundedCornerShape(10.dp),
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = catalogo.valor,
                        onValueChange = onCambiarValor,
                        label = { Text("Valor (COP)") },
                        textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                        colors = coloresCampo,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    EditorialFilterRow(
                        options = listOf("Activa", "Inactiva"),
                        selected = catalogo.estado,
                        onSelect = onCambiarEstado
                    )
                    if (!catalogo.error.isNullOrBlank()) {
                        EditorialFeedbackStrip(message = catalogo.error, isError = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onGuardarTipo,
                            enabled = !guardando,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EditorialAccent,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                        ) {
                            Text(
                                text = when {
                                    guardando -> "Guardando..."
                                    catalogo.editando != null -> "Guardar"
                                    else -> "Crear"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        TextButton(onClick = onCerrarFormTipo, enabled = !guardando) {
                            Text("Cancelar", color = EditorialInkSecondary, fontSize = 13.sp)
                        }
                    }
                } else {
                    if (tiposMulta.isEmpty()) {
                        Text(
                            text = "No hay tipos de multa registrados.",
                            fontSize = 13.sp,
                            color = EditorialInkSecondary
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = tiposMulta,
                                key = { index, tipo -> "tipo_multa_${tipo.idSeguro}_$index" }
                            ) { _, tipo ->
                                val esActiva = tipo.estado.equals("Activa", ignoreCase = true)
                                Surface(
                                    color = EditorialSurfaceMuted,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, EditorialBorder),
                                    shadowElevation = 0.dp,
                                    tonalElevation = 0.dp
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Código ${tipo.numeroSeguro} · ${formatCurrencyCOP(tipo.valorSeguro)}",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                color = EditorialAccent,
                                                modifier = Modifier.weight(1f)
                                            )
                                            EstadoChip(estado = tipo.estado)
                                        }
                                        Text(
                                            text = tipo.descripcionSegura,
                                            fontSize = 12.sp,
                                            color = EditorialInk
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = { onAbrirFormTipo(tipo) },
                                                enabled = !guardando,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "Editar",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = EditorialAccent
                                                )
                                            }
                                            TextButton(
                                                onClick = { onAlternarEstado(tipo) },
                                                enabled = !guardando,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = if (esActiva) "Inactivar" else "Activar",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (esActiva) EditorialDanger else EditorialSuccess
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { onAbrirFormTipo(null) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EditorialAccent,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Nuevo tipo de multa", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = EditorialAccent, fontWeight = FontWeight.Medium)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogoEditarMulta(
    form: MultasEditarFormState,
    tiposMulta: List<TipoMultaDto>,
    apartamentos: List<ApartamentoDto>,
    guardando: Boolean,
    onDismiss: () -> Unit,
    onCambiarNombre: (String) -> Unit,
    onCambiarDescripcion: (String) -> Unit,
    onCambiarEvidencia: (String) -> Unit,
    onSeleccionarTipo: (TipoMultaDto) -> Unit,
    onSeleccionarApto: (ApartamentoDto) -> Unit,
    onGuardar: () -> Unit
) {
    val multa = form.multa ?: return
    var menuEditTipo by remember { mutableStateOf(false) }
    var menuEditApto by remember { mutableStateOf(false) }
    val coloresCampo = multasTextFieldColors()

    AlertDialog(
        onDismissRequest = { if (!guardando) onDismiss() },
        containerColor = EditorialSurface,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(
                text = "Editar Sanción #${multa.numeroSeguro}",
                fontWeight = FontWeight.SemiBold,
                color = EditorialInk
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = form.nombre,
                    onValueChange = onCambiarNombre,
                    label = { Text("Título o motivo de la sanción") },
                    textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                    colors = coloresCampo,
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = form.descripcion,
                    onValueChange = onCambiarDescripcion,
                    label = { Text("Descripción detallada") },
                    textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                    colors = coloresCampo,
                    shape = RoundedCornerShape(10.dp),
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded = menuEditTipo,
                    onExpandedChange = { menuEditTipo = !menuEditTipo }
                ) {
                    OutlinedTextField(
                        value = form.tipoSeleccionado?.let {
                            "Código ${it.numeroSeguro} - ${it.descripcionSegura}"
                        } ?: "Selecciona tipo de multa",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tipo de multa") },
                        trailingIcon = {
                            Text(
                                text = if (menuEditTipo) "Ocultar" else "Elegir",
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
                        expanded = menuEditTipo,
                        onDismissRequest = { menuEditTipo = false }
                    ) {
                        tiposMulta.forEach { tipo ->
                            DropdownMenuItem(
                                text = {
                                    Text("Código ${tipo.numeroSeguro}: ${tipo.descripcionSegura} (${formatCurrencyCOP(tipo.valorSeguro)})")
                                },
                                onClick = {
                                    onSeleccionarTipo(tipo)
                                    menuEditTipo = false
                                }
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = menuEditApto,
                    onExpandedChange = { menuEditApto = !menuEditApto }
                ) {
                    OutlinedTextField(
                        value = form.aptoSeleccionado?.etiquetaCompleta ?: "Selecciona apartamento",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Apartamento") },
                        trailingIcon = {
                            Text(
                                text = if (menuEditApto) "Ocultar" else "Elegir",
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
                        expanded = menuEditApto,
                        onDismissRequest = { menuEditApto = false }
                    ) {
                        apartamentos.forEach { apto ->
                            DropdownMenuItem(
                                text = { Text(apto.etiquetaCompleta) },
                                onClick = {
                                    onSeleccionarApto(apto)
                                    menuEditApto = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = form.evidencia,
                    onValueChange = onCambiarEvidencia,
                    label = { Text("Evidencia / Observación") },
                    textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                    colors = coloresCampo,
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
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
private fun multasTextFieldColors() = OutlinedTextFieldDefaults.colors(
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
