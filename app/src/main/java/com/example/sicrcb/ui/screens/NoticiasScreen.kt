package com.example.sicrcb.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.models.NoticiaDto
import com.example.sicrcb.data.repository.RemoteNoticiasRepository
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBackground
import com.example.sicrcb.ui.theme.EditorialBorder
import com.example.sicrcb.ui.theme.EditorialDanger
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialPlaceholder
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.viewmodel.NoticiasFormState
import com.example.sicrcb.viewmodel.NoticiasUiState
import com.example.sicrcb.viewmodel.NoticiasViewModel
import com.example.sicrcb.viewmodel.NoticiasViewModelFactory

@Composable
fun NoticiasScreen(
    apiService: ApiService,
    esAdmin: Boolean,
    viewModel: NoticiasViewModel = viewModel(
        key = "noticias_$esAdmin",
        factory = remember(apiService, esAdmin) {
            NoticiasViewModelFactory(
                repository = RemoteNoticiasRepository(apiService),
                esAdmin = esAdmin
            )
        }
    )
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val state by viewModel.uiState.collectAsState()

    val selectorImagen = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            viewModel.seleccionarImagenDesdeUri(appContext, uri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.cargar()
    }

    NoticiasContent(
        state = state,
        esAdmin = esAdmin,
        onRefresh = { viewModel.cargar(forzar = true) },
        onRetry = { viewModel.reintentar() },
        onToggleFormulario = { viewModel.alternarFormulario() },
        onCerrarFormulario = { viewModel.cerrarFormulario() },
        onAbrirEdicion = { viewModel.abrirEdicion(it) },
        onCambiarDescripcion = { viewModel.cambiarDescripcion(it) },
        onSeleccionarImagen = { selectorImagen.launch("image/*") },
        onLimpiarImagen = { viewModel.limpiarImagen() },
        onGuardar = { viewModel.guardarNoticia() },
        onSolicitarEliminar = { viewModel.solicitarEliminarNoticia(it) },
        onDescartarEliminar = { viewModel.descartarEliminarNoticia() },
        onConfirmarEliminar = { viewModel.confirmarEliminarNoticia(it) },
        onCambiarBusqueda = { viewModel.cambiarBusqueda(it) },
        onAbrirZoom = { viewModel.abrirZoomImagen(it) },
        onCerrarZoom = { viewModel.cerrarZoomImagen() },
        onDismissFeedback = { viewModel.limpiarMensaje() }
    )
}

@Composable
fun NoticiasContent(
    state: NoticiasUiState,
    esAdmin: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onToggleFormulario: () -> Unit,
    onCerrarFormulario: () -> Unit,
    onAbrirEdicion: (NoticiaDto) -> Unit,
    onCambiarDescripcion: (String) -> Unit,
    onSeleccionarImagen: () -> Unit,
    onLimpiarImagen: () -> Unit,
    onGuardar: () -> Unit,
    onSolicitarEliminar: (NoticiaDto) -> Unit,
    onDescartarEliminar: () -> Unit,
    onConfirmarEliminar: (Int) -> Unit,
    onCambiarBusqueda: (String) -> Unit,
    onAbrirZoom: (String) -> Unit,
    onCerrarZoom: () -> Unit,
    onDismissFeedback: () -> Unit
) {
    val formActual = when (state) {
        is NoticiasUiState.Success -> state.form
        is NoticiasUiState.Empty -> state.form
        else -> null
    }
    val guardando = when (state) {
        is NoticiasUiState.Success -> state.guardando
        is NoticiasUiState.Empty -> state.guardando
        else -> false
    }
    val feedbackMessage = when (state) {
        is NoticiasUiState.Success -> state.feedbackMessage
        is NoticiasUiState.Empty -> state.feedbackMessage
        else -> null
    }
    val feedbackIsError = when (state) {
        is NoticiasUiState.Success -> state.feedbackIsError
        is NoticiasUiState.Empty -> state.feedbackIsError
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
            NoticiasHeader(
                state = state,
                onRefresh = onRefresh
            )
        }

        if (esAdmin && (state is NoticiasUiState.Success || state is NoticiasUiState.Empty)) {
            item {
                Button(
                    onClick = onToggleFormulario,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (formActual?.visible == true) EditorialInkLabel else EditorialAccent,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = if (formActual?.visible == true) "Cerrar formulario" else "Publicar comunicado",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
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

        if (esAdmin && formActual != null) {
            item {
                AnimatedVisibility(
                    visible = formActual.visible,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    FormularioNoticiaCard(
                        form = formActual,
                        guardando = guardando,
                        onCambiarDescripcion = onCambiarDescripcion,
                        onSeleccionarImagen = onSeleccionarImagen,
                        onLimpiarImagen = onLimpiarImagen,
                        onGuardar = onGuardar,
                        onCerrar = onCerrarFormulario
                    )
                }
            }
        }

        when (state) {
            is NoticiasUiState.Loading -> {
                item {
                    EditorialLoadingState(label = "Cargando cartelera informativa...")
                }
            }

            is NoticiasUiState.Error -> {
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

            is NoticiasUiState.Empty -> {
                item {
                    EditorialEmptyBlock(
                        title = "No hay comunicados publicados",
                        subtitle = if (esAdmin) {
                            "Publica el primer comunicado oficial para los residentes del conjunto."
                        } else {
                            "Las noticias y avisos de la administración aparecerán en esta sección."
                        },
                        actionLabel = if (esAdmin && !state.form.visible) "Publicar comunicado" else null,
                        onAction = if (esAdmin && !state.form.visible) onToggleFormulario else null
                    )
                }
            }

            is NoticiasUiState.Success -> {
                item {
                    EditorialMetricGrid(
                        items = listOf(
                            EditorialMetricItem(
                                label = "Comunicados",
                                value = state.totalComunicados.toString()
                            ),
                            EditorialMetricItem(
                                label = "Con imagen",
                                value = state.conImagenCount.toString()
                            ),
                            EditorialMetricItem(
                                label = "Este mes",
                                value = state.esteMesCount.toString()
                            )
                        )
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialSectionHeader(title = "Cartelera oficial")
                        CampoBusquedaNoticiasEditorial(
                            valor = state.busqueda,
                            onValorChange = onCambiarBusqueda
                        )
                    }
                }

                val visibles = state.noticiasFiltradas
                if (visibles.isEmpty()) {
                    item {
                        EditorialEmptyBlock(
                            title = "Sin resultados para “${state.busqueda}”",
                            subtitle = "Prueba con otra palabra del contenido, título o fecha.",
                            actionLabel = "Limpiar búsqueda",
                            onAction = { onCambiarBusqueda("") }
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibles,
                        key = { index, noticia -> "noticia_${noticia.idSeguro}_$index" }
                    ) { _, noticia ->
                        NoticiaCardEditorial(
                            noticia = noticia,
                            esAdmin = esAdmin,
                            guardando = state.guardando,
                            onEditar = { onAbrirEdicion(noticia) },
                            onEliminar = { onSolicitarEliminar(noticia) },
                            onImagenClick = { url -> onAbrirZoom(url) }
                        )
                    }
                }
            }
        }
    }

    val pendiente = (state as? NoticiasUiState.Success)?.pendienteEliminar
    if (pendiente != null) {
        DialogoConfirmacion(
            titulo = "Eliminar comunicado",
            mensaje = "¿Seguro que deseas eliminar el comunicado #${pendiente.idSeguro}? Esta acción no se puede deshacer.",
            onConfirmar = { onConfirmarEliminar(pendiente.idSeguro) },
            onDescartar = onDescartarEliminar
        )
    }

    val zoomUrl = (state as? NoticiasUiState.Success)?.imagenZoom
    if (!zoomUrl.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onCerrarZoom,
            containerColor = EditorialSurface,
            shape = RoundedCornerShape(12.dp),
            confirmButton = {
                TextButton(onClick = onCerrarZoom) {
                    Text(
                        text = "Cerrar",
                        color = EditorialAccent,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            text = {
                AsyncImage(
                    model = zoomUrl,
                    contentDescription = "Imagen ampliada del comunicado",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                )
            }
        )
    }
}

@Composable
private fun NoticiasHeader(
    state: NoticiasUiState,
    onRefresh: () -> Unit
) {
    val refreshing = when (state) {
        is NoticiasUiState.Success -> state.isRefreshing
        is NoticiasUiState.Empty -> state.isRefreshing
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
                text = "CARTELERA INFORMATIVA",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = EditorialAccent
            )
            if (state !is NoticiasUiState.Loading &&
                !(state is NoticiasUiState.Error && state.isUnauthorized)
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
            text = "Noticias y Comunicados",
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = EditorialInk
        )
        Text(
            text = "Cartelera informativa Casa Blanca P.H.",
            fontSize = 13.sp,
            color = EditorialInkSecondary
        )
    }
}

@Composable
private fun FormularioNoticiaCard(
    form: NoticiasFormState,
    guardando: Boolean,
    onCambiarDescripcion: (String) -> Unit,
    onSeleccionarImagen: () -> Unit,
    onLimpiarImagen: () -> Unit,
    onGuardar: () -> Unit,
    onCerrar: () -> Unit
) {
    val coloresCampo = noticiasTextFieldColors()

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
                            "EDITAR COMUNICADO #${form.editingNoticia?.idSeguro ?: 0}"
                        } else {
                            "NUEVO COMUNICADO"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.8.sp,
                        color = EditorialAccent
                    )
                    Text(
                        text = if (form.esEdicion) {
                            "Actualizar comunicado oficial"
                        } else {
                            "Publicar comunicado oficial"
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

            OutlinedTextField(
                value = form.descripcion,
                onValueChange = onCambiarDescripcion,
                label = { Text("Contenido del comunicado o noticia") },
                textStyle = LocalTextStyle.current.copy(color = EditorialInk, fontSize = 14.sp),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSeleccionarImagen,
                    enabled = !guardando,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EditorialBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = EditorialSurface,
                        contentColor = EditorialAccent
                    )
                ) {
                    Text(
                        text = if (form.imagenUri != null || form.imagenBytes != null) {
                            "Cambiar imagen"
                        } else {
                            "Adjuntar imagen (máx. 5 MB)"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (form.imagenUri != null || form.imagenBytes != null) {
                    TextButton(
                        onClick = onLimpiarImagen,
                        enabled = !guardando
                    ) {
                        Text(
                            text = "Quitar imagen",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = EditorialDanger
                        )
                    }
                }
            }

            if (!form.imagenNombre.isNullOrBlank()) {
                Text(
                    text = "Archivo: ${form.imagenNombre}",
                    fontSize = 12.sp,
                    color = EditorialInkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val preview = form.previewModel
            if (preview != null) {
                AsyncImage(
                    model = preview,
                    contentDescription = "Vista previa de la imagen del comunicado",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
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
                        form.esEdicion -> "Guardar cambios"
                        else -> "Publicar ahora"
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
private fun CampoBusquedaNoticiasEditorial(
    valor: String,
    onValorChange: (String) -> Unit
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onValorChange,
        placeholder = {
            Text(
                text = "Buscar comunicados por texto, título o fecha",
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
        colors = noticiasTextFieldColors(),
        shape = RoundedCornerShape(10.dp),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoticiaCardEditorial(
    noticia: NoticiaDto,
    esAdmin: Boolean,
    guardando: Boolean,
    onEditar: () -> Unit,
    onEliminar: () -> Unit,
    onImagenClick: (String) -> Unit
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Comunicado #${noticia.idSeguro}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorialAccent
                )
                Text(
                    text = noticia.fechaSegura,
                    fontSize = 12.sp,
                    color = EditorialInkSecondary
                )
            }

            noticia.urlImagenCompleta?.let { urlImagen ->
                AsyncImage(
                    model = urlImagen,
                    contentDescription = "Imagen del comunicado #${noticia.idSeguro}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onImagenClick(urlImagen) }
                )
            }

            Text(
                text = noticia.textoPrincipal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = EditorialInk
            )

            if (esAdmin) {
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
            }
        }
    }
}

@Composable
private fun noticiasTextFieldColors() = OutlinedTextFieldDefaults.colors(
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
