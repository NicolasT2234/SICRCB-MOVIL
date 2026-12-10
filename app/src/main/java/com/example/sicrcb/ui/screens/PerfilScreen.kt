package com.example.sicrcb.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.PerfilUsuarioDto
import com.example.sicrcb.ui.theme.EditorialAccent
import com.example.sicrcb.ui.theme.EditorialBackground
import com.example.sicrcb.ui.theme.EditorialBorder
import com.example.sicrcb.ui.theme.EditorialInk
import com.example.sicrcb.ui.theme.EditorialInkLabel
import com.example.sicrcb.ui.theme.EditorialInkSecondary
import com.example.sicrcb.ui.theme.EditorialPlaceholder
import com.example.sicrcb.ui.theme.EditorialSurface
import com.example.sicrcb.ui.theme.EditorialSurfaceMuted
import com.example.sicrcb.viewmodel.PerfilUiState
import com.example.sicrcb.viewmodel.PerfilViewModel

@Composable
fun PerfilScreen(
    viewModel: PerfilViewModel,
    onProfileUpdated: (PerfilUsuarioDto) -> Unit,
    onVolver: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.cargar()
    }

    PerfilContent(
        state = state,
        onRefresh = { viewModel.cargar(forzar = true) },
        onRetry = { viewModel.reintentar() },
        onVolver = onVolver,
        onCambiarNombres = { viewModel.cambiarNombres(it) },
        onCambiarApellidos = { viewModel.cambiarApellidos(it) },
        onGuardarDatos = { viewModel.guardarDatosBasicos(onProfileUpdated) },
        onDismissFeedbackDatos = { viewModel.limpiarFeedbackDatos() },
        onCambiarPasswordActual = { viewModel.cambiarPasswordActual(it) },
        onCambiarNuevaPassword = { viewModel.cambiarNuevaPassword(it) },
        onCambiarConfirmarPassword = { viewModel.cambiarConfirmarPassword(it) },
        onCambiarPassword = { viewModel.cambiarPassword() },
        onDismissFeedbackPassword = { viewModel.limpiarFeedbackPassword() }
    )
}

@Composable
fun PerfilContent(
    state: PerfilUiState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onVolver: () -> Unit,
    onCambiarNombres: (String) -> Unit,
    onCambiarApellidos: (String) -> Unit,
    onGuardarDatos: () -> Unit,
    onDismissFeedbackDatos: () -> Unit,
    onCambiarPasswordActual: (String) -> Unit,
    onCambiarNuevaPassword: (String) -> Unit,
    onCambiarConfirmarPassword: (String) -> Unit,
    onCambiarPassword: () -> Unit,
    onDismissFeedbackPassword: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorialBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .imePadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            PerfilHeader(
                state = state,
                onRefresh = onRefresh,
                onVolver = onVolver
            )
        }

        when (state) {
            is PerfilUiState.Loading -> {
                item {
                    EditorialLoadingState(label = "Cargando información de tu perfil...")
                }
            }

            is PerfilUiState.Error -> {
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

            is PerfilUiState.Empty -> {
                item {
                    EditorialEmptyBlock(
                        title = "Sin información de perfil",
                        subtitle = "No se encontraron datos de cuenta disponibles en este momento.",
                        actionLabel = "Actualizar",
                        onAction = onRetry
                    )
                }
            }

            is PerfilUiState.Success -> {
                item {
                    EditorialSectionHeader(title = "Cuenta y Residencia")
                }

                item {
                    PerfilCuentaYResidenciaBlock(
                        perfil = state.perfil,
                        apartamento = state.apartamento
                    )
                }

                item {
                    EditorialSectionHeader(title = "Datos Básicos")
                }

                item {
                    PerfilDatosBasicosBlock(
                        nombres = state.nombresInput,
                        apellidos = state.apellidosInput,
                        guardando = state.guardandoDatos,
                        feedback = state.feedbackDatos,
                        feedbackIsError = state.feedbackDatosIsError,
                        onCambiarNombres = onCambiarNombres,
                        onCambiarApellidos = onCambiarApellidos,
                        onGuardar = onGuardarDatos,
                        onDismissFeedback = onDismissFeedbackDatos
                    )
                }

                item {
                    EditorialSectionHeader(title = "Seguridad y Contraseña")
                }

                item {
                    PerfilSeguridadPasswordBlock(
                        passwordActual = state.passwordActualInput,
                        nuevaPassword = state.nuevaPasswordInput,
                        confirmarPassword = state.confirmarPasswordInput,
                        cambiando = state.cambiandoPassword,
                        feedback = state.feedbackPassword,
                        feedbackIsError = state.feedbackPasswordIsError,
                        onCambiarPasswordActual = onCambiarPasswordActual,
                        onCambiarNuevaPassword = onCambiarNuevaPassword,
                        onCambiarConfirmarPassword = onCambiarConfirmarPassword,
                        onActualizarPassword = onCambiarPassword,
                        onDismissFeedback = onDismissFeedbackPassword
                    )
                }
            }
        }
    }
}

@Composable
private fun PerfilHeader(
    state: PerfilUiState,
    onRefresh: () -> Unit,
    onVolver: () -> Unit
) {
    val refreshing = (state as? PerfilUiState.Success)?.isRefreshing ?: false
    val rolSubtitulo = when (state) {
        is PerfilUiState.Success -> "Rol: ${state.perfil.rolSeguro}"
        else -> "Cuenta personal y credenciales"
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
                text = "CUENTA PERSONAL",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                color = EditorialAccent
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state !is PerfilUiState.Loading &&
                    !(state is PerfilUiState.Error && state.isUnauthorized)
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
            text = "Mi Perfil",
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = EditorialInk
        )
        Text(
            text = rolSubtitulo,
            fontSize = 13.sp,
            color = EditorialInkSecondary
        )
    }
}

@Composable
private fun PerfilCuentaYResidenciaBlock(
    perfil: PerfilUsuarioDto,
    apartamento: MiApartamentoDto?
) {
    val esAdmin = perfil.rolSeguro.contains("Admin", ignoreCase = true)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PerfilReadOnlyRow(
                    etiqueta = "Rol",
                    valor = perfil.rolSeguro
                )
                HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                PerfilReadOnlyRow(
                    etiqueta = "Correo electrónico",
                    valor = perfil.emailSeguro.ifBlank { "Sin registrar" }
                )
                HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                PerfilReadOnlyRow(
                    etiqueta = "Tipo de documento",
                    valor = perfil.tipoDocumentoSeguro
                )
                HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                PerfilReadOnlyRow(
                    etiqueta = "Número de documento",
                    valor = perfil.numeroDocumentoSeguro
                )
            }
        }

        if (apartamento != null) {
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
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "FICHA DE RESIDENCIA",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.8.sp,
                        color = EditorialAccent
                    )
                    PerfilReadOnlyRow(
                        etiqueta = "Bloque",
                        valor = apartamento.bloque?.takeIf { it.isNotBlank() } ?: "-"
                    )
                    HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                    PerfilReadOnlyRow(
                        etiqueta = "Interior",
                        valor = apartamento.interior?.takeIf { it.isNotBlank() } ?: "-"
                    )
                    HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                    PerfilReadOnlyRow(
                        etiqueta = "Apartamento",
                        valor = apartamento.numeroApartamento?.takeIf { it > 0 }?.toString() ?: "-"
                    )
                }
            }
        } else if (esAdmin) {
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
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "PERFIL ADMINISTRATIVO",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.8.sp,
                        color = EditorialAccent
                    )
                    Text(
                        text = "Tu cuenta de Administrador no requiere un apartamento asignado como residencia.",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = EditorialInkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun PerfilReadOnlyRow(
    etiqueta: String,
    valor: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = etiqueta,
            fontSize = 13.sp,
            color = EditorialInkSecondary,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = valor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = EditorialInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PerfilDatosBasicosBlock(
    nombres: String,
    apellidos: String,
    guardando: Boolean,
    feedback: String?,
    feedbackIsError: Boolean,
    onCambiarNombres: (String) -> Unit,
    onCambiarApellidos: (String) -> Unit,
    onGuardar: () -> Unit,
    onDismissFeedback: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Nombres",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialInkLabel
                )
                OutlinedTextField(
                    value = nombres,
                    onValueChange = onCambiarNombres,
                    enabled = !guardando,
                    placeholder = {
                        Text(
                            text = "Ingresa tus nombres",
                            fontSize = 14.sp,
                            color = EditorialPlaceholder
                        )
                    },
                    textStyle = LocalTextStyle.current.copy(
                        color = EditorialInk,
                        fontSize = 14.sp
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    colors = perfilTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Apellidos",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorialInkLabel
                )
                OutlinedTextField(
                    value = apellidos,
                    onValueChange = onCambiarApellidos,
                    enabled = !guardando,
                    placeholder = {
                        Text(
                            text = "Ingresa tus apellidos",
                            fontSize = 14.sp,
                            color = EditorialPlaceholder
                        )
                    },
                    textStyle = LocalTextStyle.current.copy(
                        color = EditorialInk,
                        fontSize = 14.sp
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    colors = perfilTextFieldColors(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!feedback.isNullOrBlank()) {
                EditorialFeedbackStrip(
                    message = feedback,
                    isError = feedbackIsError,
                    onDismiss = onDismissFeedback
                )
            }

            Button(
                onClick = onGuardar,
                enabled = !guardando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorialAccent,
                    contentColor = Color.White,
                    disabledContainerColor = EditorialAccent.copy(alpha = 0.45f),
                    disabledContentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    disabledElevation = 0.dp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (guardando) "Guardando..." else "Guardar datos",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun PerfilSeguridadPasswordBlock(
    passwordActual: String,
    nuevaPassword: String,
    confirmarPassword: String,
    cambiando: Boolean,
    feedback: String?,
    feedbackIsError: Boolean,
    onCambiarPasswordActual: (String) -> Unit,
    onCambiarNuevaPassword: (String) -> Unit,
    onCambiarConfirmarPassword: (String) -> Unit,
    onActualizarPassword: () -> Unit,
    onDismissFeedback: () -> Unit
) {
    var mostrarActual by remember { mutableStateOf(false) }
    var mostrarNueva by remember { mutableStateOf(false) }
    var mostrarConfirmar by remember { mutableStateOf(false) }

    val camposVacios = passwordActual.isEmpty() && nuevaPassword.isEmpty() && confirmarPassword.isEmpty()
    LaunchedEffect(camposVacios) {
        if (camposVacios) {
            mostrarActual = false
            mostrarNueva = false
            mostrarConfirmar = false
        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PerfilPasswordField(
                etiqueta = "Contraseña actual",
                valor = passwordActual,
                onValueChange = onCambiarPasswordActual,
                visible = mostrarActual,
                onToggleVisible = { mostrarActual = !mostrarActual },
                enabled = !cambiando,
                imeAction = ImeAction.Next
            )

            PerfilPasswordField(
                etiqueta = "Nueva contraseña (mín. 6)",
                valor = nuevaPassword,
                onValueChange = onCambiarNuevaPassword,
                visible = mostrarNueva,
                onToggleVisible = { mostrarNueva = !mostrarNueva },
                enabled = !cambiando,
                imeAction = ImeAction.Next
            )

            PerfilPasswordField(
                etiqueta = "Confirmar nueva contraseña",
                valor = confirmarPassword,
                onValueChange = onCambiarConfirmarPassword,
                visible = mostrarConfirmar,
                onToggleVisible = { mostrarConfirmar = !mostrarConfirmar },
                enabled = !cambiando,
                imeAction = ImeAction.Done
            )

            if (!feedback.isNullOrBlank()) {
                EditorialFeedbackStrip(
                    message = feedback,
                    isError = feedbackIsError,
                    onDismiss = onDismissFeedback
                )
            }

            Button(
                onClick = onActualizarPassword,
                enabled = !cambiando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorialAccent,
                    contentColor = Color.White,
                    disabledContainerColor = EditorialAccent.copy(alpha = 0.45f),
                    disabledContentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    disabledElevation = 0.dp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (cambiando) "Actualizando..." else "Actualizar contraseña",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun PerfilPasswordField(
    etiqueta: String,
    valor: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    enabled: Boolean,
    imeAction: ImeAction
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = etiqueta,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = EditorialInkLabel
        )
        OutlinedTextField(
            value = valor,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = imeAction
            ),
            trailingIcon = {
                TextButton(
                    onClick = onToggleVisible,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (visible) "Ocultar" else "Mostrar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialInkSecondary
                    )
                }
            },
            textStyle = LocalTextStyle.current.copy(
                color = EditorialInk,
                fontSize = 14.sp
            ),
            colors = perfilTextFieldColors(),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun perfilTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = EditorialInk,
    unfocusedTextColor = EditorialInk,
    disabledTextColor = EditorialInkSecondary,
    cursorColor = EditorialAccent,
    focusedContainerColor = EditorialSurface,
    unfocusedContainerColor = EditorialSurface,
    disabledContainerColor = EditorialSurfaceMuted,
    focusedBorderColor = EditorialAccent,
    unfocusedBorderColor = EditorialBorder,
    disabledBorderColor = EditorialBorder,
    focusedLabelColor = EditorialAccent,
    unfocusedLabelColor = EditorialInkSecondary
)
