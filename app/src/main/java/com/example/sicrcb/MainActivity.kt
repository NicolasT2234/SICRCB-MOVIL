package com.example.sicrcb

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.sicrcb.data.local.TokenManager
import com.example.sicrcb.data.remote.RetrofitClient
import com.example.sicrcb.data.repository.RemoteDashboardRepository
import com.example.sicrcb.data.repository.RemoteNotificacionesRepository
import com.example.sicrcb.data.repository.RemotePerfilRepository
import com.example.sicrcb.data.session.SessionEvent
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.data.session.TokenManagerSessionStore
import com.example.sicrcb.ui.screens.*
import com.example.sicrcb.ui.theme.*
import com.example.sicrcb.viewmodel.AdminDashboardViewModel
import com.example.sicrcb.viewmodel.AdminDashboardViewModelFactory
import com.example.sicrcb.viewmodel.NotificacionesViewModel
import com.example.sicrcb.viewmodel.NotificacionesViewModelFactory
import com.example.sicrcb.viewmodel.PerfilViewModel
import com.example.sicrcb.viewmodel.PerfilViewModelFactory
import com.example.sicrcb.viewmodel.ResidenteDashboardViewModel
import com.example.sicrcb.viewmodel.ResidenteDashboardViewModelFactory
import com.example.sicrcb.viewmodel.SessionUiState
import com.example.sicrcb.viewmodel.SessionViewModel
import com.example.sicrcb.viewmodel.SessionViewModelFactory
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingResetToken by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        extraerTokenDeIntent(intent)

        val moduloExtra = intent.getStringExtra("modulo_inicial")

        setContent {
            SICRCBTheme {
                SicrcbAppContainer(
                    moduloInicial = moduloExtra,
                    initialResetToken = pendingResetToken,
                    onResetTokenConsumed = { pendingResetToken = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extraerTokenDeIntent(intent)
    }

    private fun extraerTokenDeIntent(intent: Intent?) {
        val token = extractResetToken(intent?.data?.toString())
        if (token != null) {
            pendingResetToken = token
            intent?.data = null
        }
    }
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SicrcbAppContainer(
    moduloInicial: String? = null,
    initialResetToken: String? = null,
    onResetTokenConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokenManager = remember { TokenManager.getInstance(context) }
    val apiService = remember { RetrofitClient.create(context) }
    val dashboardRepository = remember(apiService) { RemoteDashboardRepository(apiService) }
    val perfilRepository = remember(apiService) { RemotePerfilRepository(apiService) }
    val notificacionesRepository = remember(apiService) { RemoteNotificacionesRepository(apiService) }
    val sessionStore = remember(tokenManager) { TokenManagerSessionStore(tokenManager) }

    val sessionViewModel: SessionViewModel = viewModel(
        factory = SessionViewModelFactory(sessionStore, dashboardRepository)
    )
    val adminDashboardViewModel: AdminDashboardViewModel = viewModel(
        factory = AdminDashboardViewModelFactory(
            repository = dashboardRepository,
            onUnauthorized = { msg -> sessionViewModel.onSessionExpired(msg) }
        )
    )
    val residenteDashboardViewModel: ResidenteDashboardViewModel = viewModel(
        factory = ResidenteDashboardViewModelFactory(
            repository = dashboardRepository,
            onUnauthorized = { msg -> sessionViewModel.onSessionExpired(msg) }
        )
    )
    val perfilViewModel: PerfilViewModel = viewModel(
        factory = PerfilViewModelFactory(
            repository = perfilRepository,
            onUnauthorized = { msg -> sessionViewModel.onSessionExpired(msg) }
        )
    )
    val notificacionesViewModel: NotificacionesViewModel = viewModel(
        factory = NotificacionesViewModelFactory(
            repository = notificacionesRepository,
            onUnauthorized = { msg -> sessionViewModel.onSessionExpired(msg) }
        )
    )

    val sessionState by sessionViewModel.uiState.collectAsState()
    val notificacionesNoLeidas by notificacionesViewModel.noLeidasCount.collectAsState()

    LaunchedEffect(Unit) {
        sessionViewModel.restoreSession(moduloInicial)
    }

    LaunchedEffect(Unit) {
        SessionEventBus.events.collect { evento ->
            when (evento) {
                is SessionEvent.Expired -> {
                    adminDashboardViewModel.limpiarAlCerrarSesion()
                    residenteDashboardViewModel.limpiarAlCerrarSesion()
                    perfilViewModel.limpiarAlCerrarSesion()
                    notificacionesViewModel.limpiarAlCerrarSesion()
                    sessionViewModel.onSessionExpired(evento.message)
                }
            }
        }
    }

    LaunchedEffect(sessionState) {
        if (sessionState !is SessionUiState.Authenticated) {
            adminDashboardViewModel.limpiarAlCerrarSesion()
            residenteDashboardViewModel.limpiarAlCerrarSesion()
            perfilViewModel.limpiarAlCerrarSesion()
            notificacionesViewModel.limpiarAlCerrarSesion()
        }
    }

    when (val estadoSesion = sessionState) {
        is SessionUiState.Checking -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EditorialBackground),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = EditorialAccent, strokeWidth = 2.dp)
            }
        }

        is SessionUiState.Unauthenticated -> {
            LoginScreen(
                apiService = apiService,
                tokenManager = tokenManager,
                onLoginSuccess = { loggedUser ->
                    sessionViewModel.onLoginSuccess(loggedUser, moduloInicial)
                },
                initialResetToken = initialResetToken,
                onResetTokenConsumed = onResetTokenConsumed,
                initialBannerMessage = estadoSesion.bannerMessage,
                initialBannerIsError = estadoSesion.isError,
                onBannerConsumed = { sessionViewModel.clearBanner() }
            )
        }

        is SessionUiState.Authenticated -> {
            val usuarioActivo = estadoSesion.user
            val esAdmin = usuarioActivo.esAdministrador

            key(usuarioActivo.idSeguro, usuarioActivo.rolSeguro) {
                LaunchedEffect(usuarioActivo.idSeguro, esAdmin) {
                    if (!esAdmin) {
                        notificacionesViewModel.cargar()
                    }
                }

                val navController = rememberNavController()
                val navItems = remember(esAdmin) {
                    buildList {
                        add(BottomNavItem("dashboard", "Inicio", Icons.Default.Dashboard))
                        add(BottomNavItem("multas", "Multas", Icons.Default.Gavel))
                        add(BottomNavItem("reservas", "Reservas", Icons.Default.EventAvailable))
                        add(BottomNavItem("pqrs", "PQRS", Icons.Default.Forum))
                        add(BottomNavItem("noticias", "Noticias", Icons.Default.Newspaper))
                        if (esAdmin) {
                            add(BottomNavItem("usuarios", "Usuarios", Icons.Default.People))
                        }
                    }
                }

                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route ?: estadoSesion.initialRoute

                fun navegarARuta(ruta: String) {
                    val destino = if (ruta == "usuarios" && !esAdmin) "dashboard" else ruta
                    if (currentRoute != destino) {
                        if (destino == "perfil" || destino == "notificaciones") {
                            navController.navigate(destino) {
                                launchSingleTop = true
                            }
                        } else {
                            navController.navigate(destino) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                }

                val enPerfil = currentRoute == "perfil"
                val enNotificaciones = currentRoute == "notificaciones"

                Scaffold(
                    containerColor = EditorialBackground,
                    topBar = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(EditorialBackground)
                                .statusBarsPadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = "SICRCB",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 2.2.sp,
                                        color = EditorialAccent
                                    )
                                    Text(
                                        text = "Casa Blanca",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EditorialInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${usuarioActivo.nombreCompleto} · ${usuarioActivo.rolSeguro}",
                                        fontSize = 12.sp,
                                        color = EditorialInkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!esAdmin) {
                                        val textoAvisos = if (notificacionesNoLeidas > 0) {
                                            "Avisos ($notificacionesNoLeidas)"
                                        } else {
                                            "Avisos"
                                        }
                                        val resaltarAvisos = enNotificaciones || notificacionesNoLeidas > 0
                                        TextButton(
                                            onClick = {
                                                if (enNotificaciones) {
                                                    val volvio = navController.popBackStack()
                                                    if (!volvio) {
                                                        navegarARuta("dashboard")
                                                    }
                                                } else {
                                                    navegarARuta("notificaciones")
                                                }
                                            },
                                            modifier = if (enNotificaciones) {
                                                Modifier.background(
                                                    color = EditorialSurfaceMuted,
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                            } else {
                                                Modifier
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = textoAvisos,
                                                fontSize = 13.sp,
                                                fontWeight = if (resaltarAvisos) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (resaltarAvisos) EditorialAccent else EditorialInkLabel,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            if (enPerfil) {
                                                val volvio = navController.popBackStack()
                                                if (!volvio) {
                                                    navegarARuta("dashboard")
                                                }
                                            } else {
                                                navegarARuta("perfil")
                                            }
                                        },
                                        modifier = if (enPerfil) {
                                            Modifier.background(
                                                color = EditorialSurfaceMuted,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                        } else {
                                            Modifier
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Perfil",
                                            fontSize = 13.sp,
                                            fontWeight = if (enPerfil) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (enPerfil) EditorialAccent else EditorialInkLabel
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            adminDashboardViewModel.limpiarAlCerrarSesion()
                                            residenteDashboardViewModel.limpiarAlCerrarSesion()
                                            perfilViewModel.limpiarAlCerrarSesion()
                                            notificacionesViewModel.limpiarAlCerrarSesion()
                                            sessionViewModel.logout()
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Salir",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = EditorialAccent
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                        }
                    },
                    bottomBar = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(EditorialSurface)
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(color = EditorialBorder, thickness = 1.dp)
                            NavigationBar(
                                containerColor = EditorialSurface,
                                tonalElevation = 0.dp
                            ) {
                                navItems.forEach { item ->
                                    val selected = currentRoute == item.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navegarARuta(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = item.label,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = item.label,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        alwaysShowLabel = true,
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = EditorialAccent,
                                            selectedTextColor = EditorialAccent,
                                            unselectedIconColor = EditorialInkSecondary,
                                            unselectedTextColor = EditorialInkSecondary,
                                            indicatorColor = EditorialSurfaceMuted
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = estadoSesion.initialRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        composable("dashboard") {
                            if (esAdmin) {
                                AdminDashboardScreen(
                                    viewModel = adminDashboardViewModel,
                                    tokenManager = tokenManager,
                                    onIrAModulo = { ruta -> navegarARuta(ruta) }
                                )
                            } else {
                                ResidenteDashboardScreen(
                                    viewModel = residenteDashboardViewModel,
                                    tokenManager = tokenManager,
                                    onIrAModulo = { ruta -> navegarARuta(ruta) },
                                    notificacionesNoLeidas = notificacionesNoLeidas,
                                    onAbrirNotificaciones = { navegarARuta("notificaciones") }
                                )
                            }
                        }
                        composable("multas") {
                            MultasScreen(apiService = apiService, esAdmin = esAdmin)
                        }
                        composable("reservas") {
                            ReservasScreen(apiService = apiService, esAdmin = esAdmin)
                        }
                        composable("pqrs") {
                            PqrsScreen(apiService = apiService, esAdmin = esAdmin)
                        }
                        composable("noticias") {
                            NoticiasScreen(apiService = apiService, esAdmin = esAdmin)
                        }
                        composable("usuarios") {
                            if (esAdmin) {
                                UsuariosAdminScreen(apiService = apiService)
                            } else {
                                ResidenteDashboardScreen(
                                    viewModel = residenteDashboardViewModel,
                                    tokenManager = tokenManager,
                                    onIrAModulo = { ruta -> navegarARuta(ruta) },
                                    notificacionesNoLeidas = notificacionesNoLeidas,
                                    onAbrirNotificaciones = { navegarARuta("notificaciones") }
                                )
                            }
                        }
                        composable("notificaciones") {
                            if (!esAdmin) {
                                NotificacionesScreen(
                                    viewModel = notificacionesViewModel,
                                    onNavegarAModulo = { ruta -> navegarARuta(ruta) },
                                    onVolver = {
                                        val volvio = navController.popBackStack()
                                        if (!volvio) {
                                            navegarARuta("dashboard")
                                        }
                                    }
                                )
                            } else {
                                AdminDashboardScreen(
                                    viewModel = adminDashboardViewModel,
                                    tokenManager = tokenManager,
                                    onIrAModulo = { ruta -> navegarARuta(ruta) }
                                )
                            }
                        }
                        composable("perfil") {
                            PerfilScreen(
                                viewModel = perfilViewModel,
                                onProfileUpdated = { actualizado ->
                                    val nuevoUser = usuarioActivo.copy(
                                        nombre = actualizado.nombresSeguro.ifBlank { usuarioActivo.nombreSeguro },
                                        apellido = actualizado.apellidosSeguro.ifBlank { usuarioActivo.apellidoSeguro }
                                    )
                                    sessionViewModel.onUserUpdated(nuevoUser)
                                    scope.launch {
                                        tokenManager.saveUserSession(
                                            userId = nuevoUser.idSeguro,
                                            nombreCompleto = nuevoUser.nombreCompleto,
                                            email = nuevoUser.emailSeguro,
                                            rol = nuevoUser.rolSeguro
                                        )
                                    }
                                },
                                onVolver = {
                                    val volvio = navController.popBackStack()
                                    if (!volvio) {
                                        navegarARuta("dashboard")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
