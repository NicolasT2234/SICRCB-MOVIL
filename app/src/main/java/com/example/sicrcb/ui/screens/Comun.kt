package com.example.sicrcb.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.ApiService
import com.example.sicrcb.data.remote.RetrofitClient
import com.example.sicrcb.data.remote.models.*
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale

// =========================================================================
// PALETA EDITORIAL SICRCB CASA BLANCA (Warm Minimalist Craft)
// =========================================================================
val TerracottaPrimary = EditorialAccent
val TerracottaDark = EditorialAccentDark
val TerracottaAccent = EditorialAccent
val CreamBackground = EditorialBackground
val SoftSandSurface = EditorialSurfaceMuted
val SuccessGreen = EditorialSuccess
val WarningAmber = EditorialWarning
val DangerRed = EditorialDanger

// =========================================================================
// UTILIDADES COMPARTIDAS (FORMATO MONEDA Y PARSEO DE ERRORES HTTP)
// =========================================================================

fun formatCurrencyCOP(amount: Double): String {
    return try {
        val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-CO"))
        formatter.maximumFractionDigits = 0
        formatter.format(amount)
    } catch (e: Exception) {
        "$ ${amount.toLong()}"
    }
}

fun esErrorNoAutorizado(e: Throwable): Boolean = e is HttpException && e.code() == 401

fun extraerMensajeError(e: Throwable): String {
    if (e is HttpException) {
        val errorBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
        parseBackendErrorBody(errorBody)?.let { return it }
        return when (e.code()) {
            401 -> "Sesión expirada o no autorizada (401). Inicia sesión nuevamente."
            403 -> "No tienes permisos para realizar esta acción (403)."
            in 500..599 -> "Error temporal del servidor (Código ${e.code()}). Intenta nuevamente."
            else -> "Error del servidor (Código ${e.code()})"
        }
    }
    if (esErrorDeRed(e)) {
        return "No hay conexión con el servidor. Verifica tu conexión a internet e intenta nuevamente."
    }
    return e.localizedMessage?.takeIf { it.isNotBlank() }
        ?: "Ocurrió un error inesperado. Intenta nuevamente."
}

// =========================================================================
// COMPONENTES VISUALES REUTILIZABLES
// =========================================================================

@Composable
fun EstadoChip(estado: String?) {
    val seguro = estado?.takeIf { it.isNotBlank() } ?: "Pendiente"
    val normalized = seguro.trim().lowercase()
    val (bgColor, textColor) = when (normalized) {
        "pagada", "pagado", "resuelta", "confirmado", "activo", "activa", "aprobado" ->
            EditorialSuccessBg to EditorialSuccess
        "en proceso", "reservado", "pendiente" ->
            EditorialWarningBg to EditorialWarning
        "anulada", "cancelado", "rechazado", "rechazada", "inactivo", "inactiva" ->
            EditorialDangerBg to EditorialDanger
        else ->
            EditorialSurfaceMuted to EditorialAccent
    }

    Box(
        modifier = Modifier
            .padding(vertical = 2.dp)
            .background(bgColor, RoundedCornerShape(6.dp))
            .border(1.dp, textColor.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = seguro.replaceFirstChar { it.uppercase() },
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun EncabezadoModulo(
    titulo: String,
    subtitulo: String,
    onRefresh: () -> Unit,
    actionButton: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        color = EditorialSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, EditorialBorder),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = titulo,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EditorialInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitulo,
                        fontSize = 12.sp,
                        color = EditorialInkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onRefresh,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Actualizar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorialAccent
                    )
                }
            }

            if (actionButton != null) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(
                    color = EditorialBorder,
                    thickness = 1.dp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    actionButton()
                }
            }
        }
    }
}

@Composable
fun MensajeFeedbackBanner(
    mensaje: String?,
    esError: Boolean,
    onDismiss: () -> Unit
) {
    if (!mensaje.isNullOrBlank()) {
        EditorialFeedbackStrip(
            message = mensaje,
            isError = esError,
            onDismiss = onDismiss,
            modifier = Modifier.padding(bottom = 12.dp)
        )
    }
}

@Composable
fun TarjetaResumenMetricas(
    metricas: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    if (metricas.isEmpty()) return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        color = EditorialSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, EditorialBorder),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            metricas.forEach { (etiqueta, valor) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = valor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        color = EditorialInk
                    )
                    Text(etiqueta, fontSize = 11.sp, color = EditorialInkSecondary)
                }
            }
        }
    }
}

@Composable
fun DialogoConfirmacion(
    titulo: String,
    mensaje: String,
    textoConfirmar: String = "Eliminar",
    onConfirmar: () -> Unit,
    onDescartar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDescartar,
        containerColor = EditorialSurface,
        shape = RoundedCornerShape(12.dp),
        title = { Text(titulo, fontWeight = FontWeight.SemiBold, color = EditorialInk) },
        text = { Text(mensaje, fontSize = 14.sp, color = EditorialInkSecondary) },
        confirmButton = {
            Button(
                onClick = onConfirmar,
                colors = ButtonDefaults.buttonColors(containerColor = EditorialDanger),
                shape = RoundedCornerShape(10.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
            ) {
                Text(textoConfirmar, color = Color.White, fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDescartar) {
                Text("Cancelar", color = EditorialInkSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    apiService: ApiService,
    tokenManager: TokenManager,
    onLoginSuccess: (UserData) -> Unit,
    initialResetToken: String? = null,
    onResetTokenConsumed: () -> Unit = {},
    initialBannerMessage: String? = null,
    initialBannerIsError: Boolean = false,
    onBannerConsumed: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mostrarPassword by remember { mutableStateOf(false) }
    var cargando by remember { mutableStateOf(false) }
    var mensajeError by remember { mutableStateOf<String?>(null) }
    var mensajeExito by remember { mutableStateOf<String?>(null) }
    var mostrarDialogoSolicitudCorreo by remember { mutableStateOf(false) }
    var correoRecuperacionEnviado by remember { mutableStateOf(false) }
    var mensajeEnvioRecuperacion by remember { mutableStateOf<String?>(null) }
    var emailRecuperacion by remember { mutableStateOf("") }
    var cargandoSolicitud by remember { mutableStateOf(false) }
    var errorSolicitud by remember { mutableStateOf<String?>(null) }
    var tokenRecuperacionEnMemoria by remember { mutableStateOf<String?>(null) }
    var mostrarDialogoNuevaClave by remember { mutableStateOf(false) }
    var nuevaClaveRecuperacion by remember { mutableStateOf("") }
    var confirmarClaveRecuperacion by remember { mutableStateOf("") }
    var mostrarNuevaClaveRecuperacion by remember { mutableStateOf(false) }
    var mostrarConfirmarClaveRecuperacion by remember { mutableStateOf(false) }
    var cargandoNuevaClave by remember { mutableStateOf(false) }
    var errorNuevaClave by remember { mutableStateOf<String?>(null) }
    var ofrecerReenviarEnlace by remember { mutableStateOf(false) }

    LaunchedEffect(initialBannerMessage) {
        if (!initialBannerMessage.isNullOrBlank()) {
            if (initialBannerIsError) {
                mensajeError = initialBannerMessage
                mensajeExito = null
            } else {
                mensajeExito = initialBannerMessage
                mensajeError = null
            }
            onBannerConsumed()
        }
    }

    LaunchedEffect(initialResetToken) {
        val tokenExtraido = extractResetToken(initialResetToken)
        if (tokenExtraido != null) {
            tokenRecuperacionEnMemoria = tokenExtraido
            nuevaClaveRecuperacion = ""
            confirmarClaveRecuperacion = ""
            mostrarNuevaClaveRecuperacion = false
            mostrarConfirmarClaveRecuperacion = false
            errorNuevaClave = null
            ofrecerReenviarEnlace = false
            mostrarDialogoSolicitudCorreo = false
            correoRecuperacionEnviado = false
            mostrarDialogoNuevaClave = true
            onResetTokenConsumed()
        }
    }

    val fondoHueso = Color(0xFFFAF8F5)
    val terracotaEditorial = Color(0xFF8A2D00)
    val tintaPrincipal = Color(0xFF1C1917)
    val tintaSecundaria = Color(0xFF57534E)
    val etiquetaCampoColor = Color(0xFF44403C)
    val bordeReposo = Color(0xFFE5E0D8)
    val placeholderColor = Color(0xFFA8A29E)
    val coloresCampo = OutlinedTextFieldDefaults.colors(
        focusedTextColor = tintaPrincipal,
        unfocusedTextColor = tintaPrincipal,
        cursorColor = terracotaEditorial,
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color.White,
        focusedBorderColor = terracotaEditorial,
        unfocusedBorderColor = bordeReposo
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(fondoHueso)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Spacer(modifier = Modifier.height(36.dp))

            Text(
                text = "SICRCB",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.5.sp,
                color = terracotaEditorial
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Casa Blanca",
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                color = tintaPrincipal
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Conjunto Residencial",
                fontSize = 14.sp,
                color = tintaSecundaria
            )

            Spacer(modifier = Modifier.height(36.dp))

            val feedbackMsg = mensajeError ?: mensajeExito
            if (!feedbackMsg.isNullOrBlank()) {
                val esErrorBanner = mensajeError != null
                val accentColor = if (esErrorBanner) Color(0xFF991B1B) else Color(0xFF166534)
                val bgColor = if (esErrorBanner) Color(0xFFFEF2F2) else Color(0xFFF0FDF4)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .background(bgColor)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(accentColor)
                    )
                    Text(
                        text = feedbackMsg,
                        color = accentColor,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            Text(
                text = "Correo electrónico",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = etiquetaCampoColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                placeholder = {
                    Text(
                        text = "correo@ejemplo.com",
                        color = placeholderColor,
                        fontSize = 15.sp
                    )
                },
                textStyle = LocalTextStyle.current.copy(
                    color = tintaPrincipal,
                    fontSize = 15.sp
                ),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Contraseña",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = etiquetaCampoColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                trailingIcon = {
                    TextButton(
                        onClick = { mostrarPassword = !mostrarPassword },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (mostrarPassword) "Ocultar" else "Mostrar",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = tintaSecundaria
                        )
                    }
                },
                textStyle = LocalTextStyle.current.copy(
                    color = tintaPrincipal,
                    fontSize = 15.sp
                ),
                colors = coloresCampo,
                shape = RoundedCornerShape(10.dp),
                visualTransformation = if (mostrarPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (email.isBlank() || password.isBlank()) {
                        mensajeError = "Por favor ingresa tu correo y contraseña."
                        return@Button
                    }
                    cargando = true
                    mensajeError = null
                    mensajeExito = null
                    scope.launch {
                        try {
                            val respuesta = apiService.login(
                                LoginRequest(
                                    email = email.trim(),
                                    contraseña = password.trim()
                                )
                            )
                            val usuario = respuesta.user
                            if (usuario != null) {
                                respuesta.token?.let { tokenManager.saveToken(it) }
                                tokenManager.saveUserSession(
                                    userId = usuario.idSeguro,
                                    nombreCompleto = usuario.nombreCompleto,
                                    email = usuario.emailSeguro,
                                    rol = usuario.rolSeguro
                                )
                                onLoginSuccess(usuario)
                            } else {
                                mensajeError = respuesta.error ?: "Credenciales inválidas"
                            }
                        } catch (e: Exception) {
                            mensajeError = extraerMensajeError(e)
                        } finally {
                            cargando = false
                        }
                    }
                },
                enabled = !cargando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = terracotaEditorial,
                    contentColor = Color.White,
                    disabledContainerColor = terracotaEditorial.copy(alpha = 0.65f),
                    disabledContentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (cargando) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Ingresando...",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                } else {
                    Text(
                        text = "Ingresar",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            TextButton(
                onClick = {
                    emailRecuperacion = email.trim()
                    correoRecuperacionEnviado = false
                    mensajeEnvioRecuperacion = null
                    errorSolicitud = null
                    mostrarDialogoSolicitudCorreo = true
                },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "¿Olvidaste tu contraseña?",
                    fontSize = 13.sp,
                    color = tintaSecundaria
                )
            }
        }
    }

    if (mostrarDialogoSolicitudCorreo) {
        AlertDialog(
            onDismissRequest = {
                if (!cargandoSolicitud) {
                    mostrarDialogoSolicitudCorreo = false
                    correoRecuperacionEnviado = false
                }
            },
            title = {
                Text(
                    text = if (correoRecuperacionEnviado) "Revisa tu correo" else "Recuperar contraseña",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (correoRecuperacionEnviado) {
                    Text(
                        text = mensajeEnvioRecuperacion
                            ?: "Revisa tu correo y toca el enlace recibido para crear tu nueva contraseña."
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ingresa tu correo registrado y te enviaremos un enlace para restablecer tu contraseña.")
                        OutlinedTextField(
                            value = emailRecuperacion,
                            onValueChange = {
                                emailRecuperacion = it
                                errorSolicitud = null
                            },
                            label = { Text("Correo electrónico") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            enabled = !cargandoSolicitud,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        errorSolicitud?.takeIf { it.isNotBlank() }?.let { errorMsg ->
                            Text(
                                text = errorMsg,
                                color = DangerRed,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (correoRecuperacionEnviado) {
                    Button(
                        onClick = {
                            mostrarDialogoSolicitudCorreo = false
                            correoRecuperacionEnviado = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text("Entendido")
                    }
                } else {
                    Button(
                        onClick = {
                            if (cargandoSolicitud) return@Button
                            scope.launch {
                                errorSolicitud = null
                                val errorEmail = validarEmailRecuperacion(emailRecuperacion)
                                if (errorEmail != null) {
                                    errorSolicitud = errorEmail
                                    return@launch
                                }
                                cargandoSolicitud = true
                                try {
                                    val res = apiService.solicitarRecuperacion(
                                        SolicitarRecuperacionRequest(emailRecuperacion.trim())
                                    )
                                    val errorBody = res.errorSeguro
                                    if (errorBody != null) {
                                        errorSolicitud = errorBody
                                        return@launch
                                    }
                                    mensajeEnvioRecuperacion =
                                        "${res.textoMensaje}\n\nRevisa tu correo y toca el enlace recibido para crear tu nueva contraseña."
                                    correoRecuperacionEnviado = true
                                } catch (e: Exception) {
                                    errorSolicitud = extraerMensajeError(e)
                                } finally {
                                    cargandoSolicitud = false
                                }
                            }
                        },
                        enabled = !cargandoSolicitud,
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        if (cargandoSolicitud) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Enviando...")
                        } else {
                            Text("Enviar")
                        }
                    }
                }
            },
            dismissButton = if (correoRecuperacionEnviado) {
                null
            } else {
                {
                    TextButton(
                        onClick = { if (!cargandoSolicitud) mostrarDialogoSolicitudCorreo = false },
                        enabled = !cargandoSolicitud
                    ) {
                        Text("Cancelar")
                    }
                }
            }
        )
    }

    val tokenActivoEnMemoria = tokenRecuperacionEnMemoria
    if (mostrarDialogoNuevaClave && tokenActivoEnMemoria != null) {
        AlertDialog(
            onDismissRequest = {
                if (!cargandoNuevaClave) {
                    tokenRecuperacionEnMemoria = null
                    mostrarDialogoNuevaClave = false
                }
            },
            title = {
                Text(
                    text = "Restablecer contraseña",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nuevaClaveRecuperacion,
                        onValueChange = {
                            nuevaClaveRecuperacion = it
                            errorNuevaClave = null
                            ofrecerReenviarEnlace = false
                        },
                        label = { Text("Nueva contraseña") },
                        trailingIcon = {
                            IconButton(
                                onClick = { mostrarNuevaClaveRecuperacion = !mostrarNuevaClaveRecuperacion },
                                enabled = !cargandoNuevaClave
                            ) {
                                Icon(
                                    imageVector = if (mostrarNuevaClaveRecuperacion) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Mostrar u ocultar nueva contraseña"
                                )
                            }
                        },
                        visualTransformation = if (mostrarNuevaClaveRecuperacion) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        enabled = !cargandoNuevaClave,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmarClaveRecuperacion,
                        onValueChange = {
                            confirmarClaveRecuperacion = it
                            errorNuevaClave = null
                            ofrecerReenviarEnlace = false
                        },
                        label = { Text("Confirmar contraseña") },
                        trailingIcon = {
                            IconButton(
                                onClick = { mostrarConfirmarClaveRecuperacion = !mostrarConfirmarClaveRecuperacion },
                                enabled = !cargandoNuevaClave
                            ) {
                                Icon(
                                    imageVector = if (mostrarConfirmarClaveRecuperacion) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Mostrar u ocultar confirmación"
                                )
                            }
                        },
                        visualTransformation = if (mostrarConfirmarClaveRecuperacion) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        enabled = !cargandoNuevaClave,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Mínimo 6 caracteres",
                        color = Color(0xFF616161),
                        fontSize = 12.sp
                    )
                    errorNuevaClave?.takeIf { it.isNotBlank() }?.let { errorMsg ->
                        Text(
                            text = errorMsg,
                            color = DangerRed,
                            fontSize = 12.sp
                        )
                    }
                    if (ofrecerReenviarEnlace) {
                        TextButton(
                            onClick = {
                                tokenRecuperacionEnMemoria = null
                                mostrarDialogoNuevaClave = false
                                emailRecuperacion = email.trim()
                                correoRecuperacionEnviado = false
                                mensajeEnvioRecuperacion = null
                                errorSolicitud = null
                                mostrarDialogoSolicitudCorreo = true
                            },
                            enabled = !cargandoNuevaClave,
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Solicitar nuevo enlace", color = TerracottaPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (cargandoNuevaClave) return@Button
                        scope.launch {
                            errorNuevaClave = null
                            ofrecerReenviarEnlace = false
                            val errorPassword = validarNuevaPasswordRecuperacion(
                                nuevaClaveRecuperacion,
                                confirmarClaveRecuperacion
                            )
                            if (errorPassword != null) {
                                errorNuevaClave = errorPassword
                                return@launch
                            }
                            cargandoNuevaClave = true
                            try {
                                val res = apiService.restablecerPassword(
                                    RestablecerPasswordRequest(
                                        token = tokenActivoEnMemoria,
                                        nuevaPassword = nuevaClaveRecuperacion
                                    )
                                )
                                val errorBody = res.errorSeguro
                                if (errorBody != null) {
                                    errorNuevaClave = errorBody
                                    ofrecerReenviarEnlace = esErrorDeEnlaceRecuperacion(errorBody)
                                    return@launch
                                }
                                tokenRecuperacionEnMemoria = null
                                mensajeExito = "${res.textoMensaje} Ya puedes iniciar sesión con tu nueva contraseña."
                                mensajeError = null
                                mostrarDialogoNuevaClave = false
                            } catch (e: Exception) {
                                val msg = extraerMensajeError(e)
                                errorNuevaClave = msg
                                ofrecerReenviarEnlace = esErrorDeEnlaceRecuperacion(msg)
                            } finally {
                                cargandoNuevaClave = false
                            }
                        }
                    },
                    enabled = !cargandoNuevaClave,
                    colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                ) {
                    if (cargandoNuevaClave) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Guardando...")
                    } else {
                        Text("Guardar")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!cargandoNuevaClave) {
                            tokenRecuperacionEnMemoria = null
                            mostrarDialogoNuevaClave = false
                        }
                    },
                    enabled = !cargandoNuevaClave
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

fun esErrorDeRed(e: Throwable): Boolean {
    return e is IOException || (e is HttpException && e.code() >= 500)
}

/** Misma regla del backend (express-validator): solo letras y espacios */
val REGEX_SOLO_LETRAS = Regex("^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\\s]+$")

/** numeroDocumento solo admite dígitos (^\d+$ en el backend) */
val REGEX_SOLO_NUMEROS = Regex("^\\d+$")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsuariosAdminScreen(apiService: ApiService) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val tokenManager = remember { TokenManager.getInstance(context) }
    var usuarios by remember { mutableStateOf<List<UsuarioAdminDto>>(emptyList()) }
    var cargando by remember { mutableStateOf(true) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var esError by remember { mutableStateOf(false) }
    var busqueda by remember { mutableStateOf("") }
    var filtroEstado by remember { mutableStateOf("Todos") }

    var mostrarDialogoRegistro by remember { mutableStateOf(false) }
    var usuarioEditando by remember { mutableStateOf<UsuarioAdminDto?>(null) }
    var mostrarDialogoApartamento by remember { mutableStateOf(false) }
    var credencialesNuevas by remember { mutableStateOf<CredencialesProvisionalesDto?>(null) }
    var advertenciaEstado by remember { mutableStateOf<String?>(null) }

    var descargandoCenso by remember { mutableStateOf(false) }
    var mostrarDialogoEditarApto by remember { mutableStateOf(false) }
    var apartamentosEdicion by remember { mutableStateOf<List<ApartamentoDto>>(emptyList()) }
    var aptoEditando by remember { mutableStateOf<ApartamentoDto?>(null) }
    var menuAptoEditando by remember { mutableStateOf(false) }
    var editAptoNumero by remember { mutableStateOf("") }
    var editAptoEstado by remember { mutableStateOf("Activo") }
    var editAptoInterior by remember { mutableStateOf("") }
    var editAptoError by remember { mutableStateOf<String?>(null) }
    var guardandoApto by remember { mutableStateOf(false) }

    // Campos del formulario registrar / editar residente
    var formPrimerNombre by remember { mutableStateOf("") }
    var formSegundoNombre by remember { mutableStateOf("") }
    var formPrimerApellido by remember { mutableStateOf("") }
    var formSegundoApellido by remember { mutableStateOf("") }
    var formDocumento by remember { mutableStateOf("") }
    var formEmail by remember { mutableStateOf("") }
    var formRol by remember { mutableStateOf("Propietario") }
    var menuRolExpandido by remember { mutableStateOf(false) }
    var tiposDocumento by remember { mutableStateOf<List<TipoDocumentoDto>>(emptyList()) }
    var apartamentosCatalogo by remember { mutableStateOf<List<ApartamentoCatalogoDto>>(emptyList()) }
    var tipoDocSeleccionado by remember { mutableStateOf<TipoDocumentoDto?>(null) }
    var menuTipoDocExpandido by remember { mutableStateOf(false) }
    var aptosSeleccionados by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var cargandoCatalogos by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var guardando by remember { mutableStateOf(false) }

    suspend fun cargarUsuariosSuspend(search: String) {
        cargando = true
        try {
            val res = apiService.listarUsuariosAdmin(search.trim().ifBlank { null })
            usuarios = res.usuarios ?: emptyList()
        } catch (e: Exception) {
            esError = true
            mensaje = extraerMensajeError(e)
        } finally {
            cargando = false
        }
    }

    fun cargarUsuarios(search: String) {
        scope.launch {
            cargarUsuariosSuspend(search)
        }
    }

    // Búsqueda en tiempo real con debounce y cancelación automática al cambiar `busqueda`
    LaunchedEffect(busqueda) {
        delay(400)
        cargarUsuariosSuspend(busqueda)
    }

    fun abrirFormulario(usuario: UsuarioAdminDto?) {
        usuarioEditando = usuario
        formPrimerNombre = usuario?.primerNombre ?: ""
        formSegundoNombre = usuario?.segundoNombre ?: ""
        formPrimerApellido = usuario?.primerApellido ?: ""
        formSegundoApellido = usuario?.segundoApellido ?: ""
        formDocumento = usuario?.numeroDocumento ?: ""
        formEmail = usuario?.emailSeguro ?: ""
        formRol = usuario?.rolSeguro ?: "Propietario"
        aptosSeleccionados = usuario?.apartamentosSeguros?.map { it.idSeguro }?.toSet() ?: emptySet()
        formError = null
        tiposDocumento = emptyList()
        apartamentosCatalogo = emptyList()
        tipoDocSeleccionado = null
        mostrarDialogoRegistro = true
        cargandoCatalogos = true
        scope.launch {
            try {
                // GET /api/admin/usuarios/catalogos?idUsuario=... (al editar excluye los suyos ocupados)
                val cat = apiService.obtenerCatalogosAdmin(usuario?.idSeguro)
                tiposDocumento = cat.tiposDocumentoSeguros
                apartamentosCatalogo = cat.apartamentosSeguros +
                    (usuario?.apartamentosSeguros.orEmpty().map {
                        ApartamentoCatalogoDto(id = it.idSeguro, numeroApto = it.numero, interior = it.interior, bloque = it.bloque)
                    }.filter { ap -> cat.apartamentosSeguros.none { c -> c.idSeguro == ap.idSeguro } })
                tipoDocSeleccionado = tiposDocumento.firstOrNull()
            } catch (e: Exception) {
                formError = extraerMensajeError(e)
            } finally {
                cargandoCatalogos = false
            }
        }
    }

    fun guardarUsuario() {
        formError = null
        val pn = formPrimerNombre.trim()
        val sn = formSegundoNombre.trim()
        val pa = formPrimerApellido.trim()
        val sa = formSegundoApellido.trim()
        val doc = formDocumento.trim()
        val correo = formEmail.trim()
        if (pn.isBlank() || pa.isBlank()) {
            formError = "El primer nombre y el primer apellido son obligatorios."
            return
        }
        if (!REGEX_SOLO_LETRAS.matches(pn) || (sn.isNotBlank() && !REGEX_SOLO_LETRAS.matches(sn)) ||
            !REGEX_SOLO_LETRAS.matches(pa) || (sa.isNotBlank() && !REGEX_SOLO_LETRAS.matches(sa))
        ) {
            formError = "Nombres y apellidos solo admiten letras y espacios (sin números ni símbolos)."
            return
        }
        if (!REGEX_SOLO_NUMEROS.matches(doc)) {
            formError = "El número de documento solo admite dígitos numéricos."
            return
        }
        if (!correo.contains("@")) {
            formError = "Ingresa un correo electrónico válido."
            return
        }
        val tipoDoc = tipoDocSeleccionado
        if (tipoDoc == null) {
            formError = "Selecciona el tipo de documento."
            return
        }
        if (aptosSeleccionados.isEmpty()) {
            formError = "Asigna al menos un apartamento."
            return
        }
        val editando = usuarioEditando
        guardando = true
        scope.launch {
            try {
                if (editando != null) {
                    val res = apiService.actualizarUsuarioAdmin(
                        editando.idSeguro,
                        ActualizarUsuarioAdminRequest(
                            primerNombre = pn, segundoNombre = sn.ifBlank { null },
                            primerApellido = pa, segundoApellido = sa.ifBlank { null },
                            idTipoDocumento = tipoDoc.idSeguro, numeroDocumento = doc,
                            email = correo, idApartamentos = aptosSeleccionados.toList(), rol = formRol
                        )
                    )
                    esError = false
                    mensaje = res.textoMensaje
                    mostrarDialogoRegistro = false
                } else {
                    val res = apiService.crearUsuarioAdmin(
                        CrearUsuarioAdminRequest(
                            primerNombre = pn, segundoNombre = sn.ifBlank { null },
                            primerApellido = pa, segundoApellido = sa.ifBlank { null },
                            idTipoDocumento = tipoDoc.idSeguro, numeroDocumento = doc,
                            email = correo, idApartamentos = aptosSeleccionados.toList(), rol = formRol
                        )
                    )
                    esError = false
                    mensaje = res.textoMensaje
                    mostrarDialogoRegistro = false
                    // El backend devuelve credenciales.provisionales: mostrar diálogo destacado
                    res.credenciales?.let { credencialesNuevas = it }
                }
                cargarUsuarios(busqueda)
            } catch (e: Exception) {
                formError = extraerMensajeError(e)
            } finally {
                guardando = false
            }
        }
    }

    fun cambiarEstadoUsuario(usuario: UsuarioAdminDto) {
        val nuevoEstado = if (usuario.estadoSeguro.equals("Activo", ignoreCase = true)) "Inactivo" else "Activo"
        scope.launch {
            try {
                val res = apiService.cambiarEstadoUsuario(
                    usuario.idSeguro,
                    CambiarEstadoUsuarioRequest(nuevoEstado)
                )
                esError = false
                mensaje = res.textoMensaje
                if (!res.advertenciaSegura.isNullOrBlank()) {
                    advertenciaEstado = buildString {
                        append(res.advertenciaSegura)
                        if (res.ocupadosTexto.isNotEmpty()) {
                            append("\n\nApartamentos no restaurados: ${res.ocupadosTexto.joinToString(", ")}")
                        }
                    }
                }
                cargarUsuarios(busqueda)
            } catch (e: Exception) {
                esError = true
                mensaje = extraerMensajeError(e)
            }
        }
    }

    fun descargarCensoInmuebles() {
        scope.launch {
            descargandoCenso = true
            val error = descargarYAbrirPdf(
                context,
                tokenManager,
                "reportes/admin/censo-apartamentos-pdf",
                "censo_inmuebles.pdf"
            )
            descargandoCenso = false
            if (error != null) {
                esError = true
                mensaje = error
            } else {
                esError = false
                mensaje = "Censo de inmuebles descargado y abierto (censo_inmuebles.pdf)."
            }
        }
    }

    fun abrirEdicionApartamento() {
        aptoEditando = null
        editAptoNumero = ""
        editAptoEstado = "Activo"
        editAptoInterior = ""
        editAptoError = null
        apartamentosEdicion = emptyList()
        mostrarDialogoEditarApto = true
        scope.launch {
            try {
                apartamentosEdicion = apiService.listarApartamentos()
            } catch (e: Exception) {
                editAptoError = extraerMensajeError(e)
            }
        }
    }

    fun seleccionarAptoEdicion(apto: ApartamentoDto) {
        aptoEditando = apto
        editAptoNumero = (apto.numero ?: 0).toString()
        editAptoEstado = apto.estado?.takeIf { it.isNotBlank() } ?: "Activo"
        editAptoInterior = apto.interior?.filter { it.isDigit() }?.takeIf { it.isNotBlank() } ?: ""
        menuAptoEditando = false
    }

    fun guardarEdicionApartamento() {
        val apto = aptoEditando
        if (apto == null) {
            editAptoError = "Selecciona primero el apartamento a editar."
            return
        }
        val numero = editAptoNumero.trim()
        if (numero.isBlank()) {
            editAptoError = "Ingresa el número del apartamento."
            return
        }
        val idInterior = editAptoInterior.trim().toIntOrNull()
        if (idInterior == null) {
            editAptoError = "El ID del interior debe ser un número (usa el catálogo al registrar)."
            return
        }
        guardandoApto = true
        scope.launch {
            try {
                val res = apiService.actualizarApartamento(
                    apto.idSeguro,
                    ActualizarApartamentoRequest(
                        numero = numero,
                        estado = editAptoEstado,
                        idInterior = idInterior
                    )
                )
                esError = false
                mensaje = res.textoMensaje
                guardandoApto = false
                mostrarDialogoEditarApto = false
                cargarUsuarios(busqueda)
            } catch (e: Exception) {
                editAptoError = extraerMensajeError(e)
                guardandoApto = false
            }
        }
    }

    val listaFiltrada = remember(usuarios, filtroEstado) {
        usuarios.filter {
            filtroEstado == "Todos" || it.estadoSeguro.equals(filtroEstado, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
        EncabezadoModulo(
            titulo = "Registros del Administrador",
            subtitulo = "Residentes, apartamentos asignados y altas",
            onRefresh = { cargarUsuarios(busqueda) },
            actionButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        onClick = { mostrarDialogoApartamento = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SoftSandSurface,
                            contentColor = TerracottaPrimary
                        )
                    ) {
                        Icon(Icons.Default.AddHome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apto", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FilledTonalButton(
                        onClick = { abrirEdicionApartamento() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SoftSandSurface,
                            contentColor = TerracottaPrimary
                        )
                    ) {
                        Icon(Icons.Default.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Editar apto", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FilledTonalButton(
                        onClick = { descargarCensoInmuebles() },
                        enabled = !descargandoCenso,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = SoftSandSurface,
                            contentColor = TerracottaPrimary
                        )
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Censo PDF", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FilledTonalButton(
                        onClick = { abrirFormulario(null) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TerracottaPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Residente", fontSize = 13.sp)
                    }
                }
            }
        )

        TarjetaResumenMetricas(
            metricas = remember(usuarios) {
                listOf(
                    "Residentes" to usuarios.size.toString(),
                    "Activos" to usuarios.count { it.estadoSeguro.equals("Activo", ignoreCase = true) }.toString(),
                    "Inactivos" to usuarios.count { it.estadoSeguro.equals("Inactivo", ignoreCase = true) }.toString()
                )
            }
        )

        OutlinedTextField(
            value = busqueda,
            onValueChange = { busqueda = it },
            label = { Text("Buscar por nombre, correo o documento") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = TerracottaPrimary)
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Todos", "Activo", "Inactivo").forEach { estadoFiltro ->
                FilterChip(
                    selected = filtroEstado.equals(estadoFiltro, ignoreCase = true),
                    onClick = { filtroEstado = estadoFiltro },
                    label = { Text(estadoFiltro, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TerracottaPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        MensajeFeedbackBanner(
            mensaje = mensaje,
            esError = esError,
            onDismiss = { mensaje = null }
        )

            }
        }

        if (cargando) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = TerracottaPrimary)
                }
            }
        } else if (listaFiltrada.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.PeopleOutline,
                            contentDescription = null,
                            tint = TerracottaPrimary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No hay residentes registrados", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Usa el botón Residente para dar de alta el primer usuario.", fontSize = 13.sp, color = Color.Gray)
                    }
                }
            }
        } else {
            itemsIndexed(
                items = listaFiltrada,
                key = { index, usuario -> "usuario_admin_${usuario.idSeguro}_$index" }
            ) { _, usuario ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = usuario.nombreCompletoTexto,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = Color(0xFF2C1203),
                                    modifier = Modifier.weight(1f)
                                )
                                EstadoChip(estado = usuario.estadoSeguro)
                            }

                            Text(
                                text = usuario.emailSeguro,
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                            Text(
                                text = "Rol: ${usuario.rolSeguro} • ${usuario.documentoTexto}",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )

                            if (usuario.apartamentosSeguros.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    usuario.apartamentosSeguros.take(3).forEach { apto ->
                                        Surface(
                                            color = SoftSandSurface,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = apto.etiqueta,
                                                fontSize = 11.sp,
                                                color = TerracottaPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (usuario.apartamentosSeguros.size > 3) {
                                        Surface(
                                            color = SoftSandSurface,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "+${usuario.apartamentosSeguros.size - 3} más",
                                                fontSize = 11.sp,
                                                color = TerracottaPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "Sin apartamento asignado",
                                    fontSize = 12.sp,
                                    color = DangerRed
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { abrirFormulario(usuario) }) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        tint = TerracottaPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Editar", color = TerracottaPrimary, fontSize = 13.sp)
                                }
                                TextButton(onClick = { cambiarEstadoUsuario(usuario) }) {
                                    val activo = usuario.estadoSeguro.equals("Activo", ignoreCase = true)
                                    Icon(
                                        imageVector = if (activo) Icons.Default.PersonOff else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (activo) DangerRed else SuccessGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (activo) "Desactivar" else "Activar",
                                        color = if (activo) DangerRed else SuccessGreen,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }

        // ---- Diálogo registrar / editar residente ----
        if (mostrarDialogoRegistro) {
            AlertDialog(
                onDismissRequest = { if (!guardando) mostrarDialogoRegistro = false },
                title = {
                    Text(
                        text = if (usuarioEditando != null) "Editar Residente" else "Registrar Residente",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (cargandoCatalogos) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = TerracottaPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Cargando catálogos...", fontSize = 12.sp, color = Color.Gray)
                            }
                        }

                        OutlinedTextField(
                            value = formPrimerNombre,
                            onValueChange = { formPrimerNombre = it },
                            label = { Text("Primer nombre *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formSegundoNombre,
                            onValueChange = { formSegundoNombre = it },
                            label = { Text("Segundo nombre") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formPrimerApellido,
                            onValueChange = { formPrimerApellido = it },
                            label = { Text("Primer apellido *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formSegundoApellido,
                            onValueChange = { formSegundoApellido = it },
                            label = { Text("Segundo apellido") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formDocumento,
                            onValueChange = { formDocumento = it },
                            label = { Text("Número de documento *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formEmail,
                            onValueChange = { formEmail = it },
                            label = { Text("Correo electrónico *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        ExposedDropdownMenuBox(
                            expanded = menuRolExpandido,
                            onExpandedChange = { menuRolExpandido = !menuRolExpandido }
                        ) {
                            OutlinedTextField(
                                value = formRol,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Rol") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuRolExpandido) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = menuRolExpandido,
                                onDismissRequest = { menuRolExpandido = false }
                            ) {
                                listOf("Propietario", "Residente", "Administrador").forEach { rolOpcion ->
                                    DropdownMenuItem(
                                        text = { Text(rolOpcion) },
                                        onClick = {
                                            formRol = rolOpcion
                                            menuRolExpandido = false
                                        }
                                    )
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = menuTipoDocExpandido,
                            onExpandedChange = { menuTipoDocExpandido = !menuTipoDocExpandido }
                        ) {
                            OutlinedTextField(
                                value = tipoDocSeleccionado?.etiqueta ?: "Selecciona tipo de documento",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Tipo de documento *") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuTipoDocExpandido) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = menuTipoDocExpandido,
                                onDismissRequest = { menuTipoDocExpandido = false }
                            ) {
                                tiposDocumento.forEach { tipoDoc ->
                                    DropdownMenuItem(
                                        text = { Text(tipoDoc.etiqueta) },
                                        onClick = {
                                            tipoDocSeleccionado = tipoDoc
                                            menuTipoDocExpandido = false
                                        }
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Apartamentos asignados *",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TerracottaPrimary
                        )
                        apartamentosCatalogo.forEach { apto ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = aptosSeleccionados.contains(apto.idSeguro),
                                    onCheckedChange = { checked ->
                                        aptosSeleccionados = if (checked) {
                                            aptosSeleccionados + apto.idSeguro
                                        } else {
                                            aptosSeleccionados - apto.idSeguro
                                        }
                                    }
                                )
                                Text(apto.etiqueta, fontSize = 13.sp)
                            }
                        }
                        if (apartamentosCatalogo.isEmpty() && !cargandoCatalogos) {
                            Text("No hay apartamentos disponibles.", fontSize = 12.sp, color = DangerRed)
                        }

                        formError?.takeIf { it.isNotBlank() }?.let { err ->
                            Text(err, color = DangerRed, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { guardarUsuario() },
                        enabled = !guardando,
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text(if (usuarioEditando != null) "Guardar Cambios" else "Registrar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { if (!guardando) mostrarDialogoRegistro = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        // ---- Diálogo registrar nuevo apartamento (POST /api/apartamentos) ----
        if (mostrarDialogoApartamento) {
            var numeroApto by remember { mutableStateOf("") }
            var estadoApto by remember { mutableStateOf("Activo") }
            var idInteriorTexto by remember { mutableStateOf("1") }
            var errorApto by remember { mutableStateOf<String?>(null) }

            AlertDialog(
                onDismissRequest = { mostrarDialogoApartamento = false },
                title = {
                    Text(
                        "Registrar Nuevo Apartamento",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = numeroApto,
                            onValueChange = { numeroApto = it },
                            label = { Text("Número del apartamento") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Activo", "Inactivo").forEach { est ->
                                FilterChip(
                                    selected = estadoApto == est,
                                    onClick = { estadoApto = est },
                                    label = { Text(est, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TerracottaPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        OutlinedTextField(
                            value = idInteriorTexto,
                            onValueChange = { idInteriorTexto = it },
                            label = { Text("ID del interior (bloque)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        errorApto?.takeIf { it.isNotBlank() }?.let { err ->
                            Text(err, color = DangerRed, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val idInterior = idInteriorTexto.trim().toIntOrNull()
                            if (numeroApto.isBlank()) {
                                errorApto = "Ingresa el número del apartamento."
                                return@Button
                            }
                            if (idInterior == null) {
                                errorApto = "El ID del interior debe ser un número."
                                return@Button
                            }
                            scope.launch {
                                try {
                                    val res = apiService.crearApartamento(
                                        CrearApartamentoRequest(
                                            numero = numeroApto.trim(),
                                            estado = estadoApto,
                                            idInterior = idInterior
                                        )
                                    )
                                    esError = false
                                    mensaje = res.textoMensaje
                                    mostrarDialogoApartamento = false
                                } catch (e: Exception) {
                                    errorApto = extraerMensajeError(e)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text("Registrar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { mostrarDialogoApartamento = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        // ---- Diálogo destacado con las credenciales provisionales del nuevo residente ----
        credencialesNuevas?.let { cred ->
            AlertDialog(
                onDismissRequest = { credencialesNuevas = null },
                title = {
                    Text(
                        "Residente registrado",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Entrega estas credenciales provisionales al nuevo residente:",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Correo: ${cred.emailSeguro}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Contraseña provisional: ${cred.claveSegura}",
                            fontWeight = FontWeight.Bold,
                            color = DangerRed,
                            fontSize = 14.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (clipboard != null) {
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "Credenciales SICRCB",
                                        "Correo: ${cred.emailSeguro}\nContraseña: ${cred.claveSegura}"
                                    )
                                )
                                credencialesNuevas = null
                                esError = false
                                mensaje = "Credenciales copiadas al portapapeles."
                            } else {
                                credencialesNuevas = null
                                esError = true
                                mensaje = "No se pudo acceder al portapapeles del dispositivo."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text("Copiar al portapapeles")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { credencialesNuevas = null }) {
                        Text("Cerrar")
                    }
                }
            )
        }

        // ---- Advertencia del backend al activar/inactivar (apartamentos ocupados por otro activo) ----
        advertenciaEstado?.let { adv ->
            AlertDialog(
                onDismissRequest = { advertenciaEstado = null },
                title = {
                    Text("Advertencia del servidor", fontWeight = FontWeight.Bold, color = WarningAmber)
                },
                text = { Text(adv, fontSize = 14.sp) },
                confirmButton = {
                    TextButton(onClick = { advertenciaEstado = null }) {
                        Text("Entendido", color = TerracottaPrimary)
                    }
                }
            )
        }

        // ---- Diálogo editar apartamento existente (PUT /api/apartamentos/{id}) ----
        if (mostrarDialogoEditarApto) {
            AlertDialog(
                onDismissRequest = { if (!guardandoApto) mostrarDialogoEditarApto = false },
                title = {
                    Text(
                        "Editar Apartamento",
                        fontWeight = FontWeight.Bold,
                        color = TerracottaPrimary
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = menuAptoEditando,
                            onExpandedChange = { menuAptoEditando = !menuAptoEditando }
                        ) {
                            OutlinedTextField(
                                value = aptoEditando?.etiquetaCompleta ?: "Selecciona el apartamento",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Apartamento a editar") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuAptoEditando) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = menuAptoEditando,
                                onDismissRequest = { menuAptoEditando = false }
                            ) {
                                apartamentosEdicion.forEach { apto ->
                                    DropdownMenuItem(
                                        text = { Text(apto.etiquetaCompleta) },
                                        onClick = { seleccionarAptoEdicion(apto) }
                                    )
                                }
                            }
                        }
                        if (apartamentosEdicion.isEmpty()) {
                            Text("Cargando apartamentos...", fontSize = 12.sp, color = Color.Gray)
                        }
                        OutlinedTextField(
                            value = editAptoNumero,
                            onValueChange = { editAptoNumero = it },
                            label = { Text("Número del apartamento") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Activo", "Inactivo").forEach { est ->
                                FilterChip(
                                    selected = editAptoEstado == est,
                                    onClick = { editAptoEstado = est },
                                    label = { Text(est, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TerracottaPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        OutlinedTextField(
                            value = editAptoInterior,
                            onValueChange = { editAptoInterior = it },
                            label = { Text("ID del interior (bloque)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        editAptoError?.takeIf { it.isNotBlank() }?.let { err ->
                            Text(err, color = DangerRed, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { guardarEdicionApartamento() },
                        enabled = !guardandoApto,
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text("Guardar Cambios")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { if (!guardandoApto) mostrarDialogoEditarApto = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }
}

/**
 * Descarga un reporte PDF del API Gateway enviando la cookie de sesión
 * (`Cookie: sicrcb_token=<token>`), lo guarda en el cacheDir de la app y lo
 * abre con la app de PDF instalada.
 *
 * @param endpointRelativo ruta relativa al base `/api/`, p. ej.
 *   `"reportes/admin/multas-pdf"` (también acepta `"/api/reportes/..."`).
 * @param nombreArchivo nombre del archivo destino (se fuerza extensión .pdf).
 * @return `null` si el PDF se descargó y abrió correctamente; si no, el mensaje de error.
 */
suspend fun descargarYAbrirPdf(
    context: Context,
    tokenManager: TokenManager,
    endpointRelativo: String,
    nombreArchivo: String
): String? {
    return try {
        val intent = withContext(Dispatchers.IO) {
            val token = tokenManager.getToken()
                ?: return@withContext Result.failure<Intent>(IllegalStateException("No hay sesión activa. Vuelve a iniciar sesión."))

            var path = endpointRelativo.trim().trimStart('/')
            if (path.lowercase().startsWith("api/")) path = path.substring(4)
            val url = RetrofitClient.BASE_URL + path

            val client = RetrofitClient.getPdfHttpClient()
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/pdf, application/json")
                .header("Cookie", "sicrcb_token=$token")
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 401) {
                        tokenManager.clearToken()
                        SessionEventBus.notifySessionExpired()
                        return@withContext Result.failure(
                            IllegalStateException("Tu sesión expiró (HTTP 401). Inicia sesión nuevamente.")
                        )
                    }
                    val cuerpo = runCatching { response.body?.string() }.getOrNull()
                    val msgJson = parseBackendErrorBody(cuerpo)
                    return@withContext Result.failure(
                        IllegalStateException(
                            "No se pudo descargar el reporte (HTTP ${response.code})${msgJson?.let { ": $it" } ?: ""}"
                        )
                    )
                }
                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("El servidor devolvió un archivo vacío."))
                }
                val contentType = response.header("Content-Type") ?: ""
                if (contentType.contains("json", ignoreCase = true) || bytes.size < 4 ||
                    String(bytes, 0, 4, Charsets.UTF_8) != "%PDF"
                ) {
                    val msgJson = parseBackendErrorBody(String(bytes, Charsets.UTF_8))
                    return@withContext Result.failure(
                        IllegalStateException(
                            msgJson ?: "El servidor no devolvió un PDF válido (HTTP ${response.code})."
                        )
                    )
                }

                val nombre = if (nombreArchivo.endsWith(".pdf", ignoreCase = true)) {
                    nombreArchivo
                } else {
                    "$nombreArchivo.pdf"
                }
                val archivo = File(context.cacheDir, nombre)
                archivo.writeBytes(bytes)

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    archivo
                )
                Result.success(
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/pdf")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }

        val abrirIntent = intent.getOrElse { error ->
            return error.message ?: "Error inesperado al descargar el PDF."
        }

        withContext(Dispatchers.Main) {
            try {
                context.startActivity(abrirIntent)
                null
            } catch (_: Exception) {
                "El PDF se descargó en el dispositivo, pero no hay ninguna app instalada para abrir PDF."
            }
        }
    } catch (e: Exception) {
        if (esErrorDeRed(e)) "Sin conexión con el servidor para descargar el reporte."
        else e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Error inesperado al descargar el PDF."
    }
}

@Composable
fun TarjetaPorteria() {
    EditorialPorteriaBlock()
}

