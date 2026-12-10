package com.example.sicrcb

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sicrcb.data.remote.models.ActividadRecienteDto
import com.example.sicrcb.data.remote.models.AlquilerDto
import com.example.sicrcb.data.remote.models.NoticiaDto
import com.example.sicrcb.data.remote.models.NotificacionResidenteDto
import com.example.sicrcb.data.repository.AdminDashboardUiModel
import com.example.sicrcb.data.repository.ResidenteDashboardUiModel
import com.example.sicrcb.ui.screens.AdminDashboardContent
import com.example.sicrcb.ui.screens.ResidenteDashboardContent
import com.example.sicrcb.ui.theme.SICRCBTheme
import com.example.sicrcb.viewmodel.AdminDashboardUiState
import com.example.sicrcb.viewmodel.ResidenteDashboardUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas de UI para los dashboards (Residente y Administrador).
 * Usa ActivityScenario + UiAutomation (evita Espresso.onIdle() incompatible con Android 17).
 */
@RunWith(AndroidJUnit4::class)
class DashboardComposeUiTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun adminDashboardRenderizaEstadosYPermiteInteracciones() {
        var reintentoLlamado = false
        var filtroSeleccionado: String? = null
        var moduloNavegado: String? = null
        var currentState by mutableStateOf<AdminDashboardUiState>(AdminDashboardUiState.Loading)

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    SICRCBTheme {
                        AdminDashboardContent(
                            state = currentState,
                            onRefresh = {},
                            onRetry = { reintentoLlamado = true },
                            onSelectFiltroActividad = { filtroSeleccionado = it },
                            onDescargarReporte = { _, _ -> },
                            onIrAModulo = { moduloNavegado = it },
                            onDismissFeedback = {}
                        )
                    }
                }
            }

            esperarVisible("Cargando panel operativo...")

            instrumentation.runOnMainSync {
                currentState = AdminDashboardUiState.Empty(apiOk = true, dbOk = true, latenciaMs = 10)
            }
            esperarVisible("Sin indicadores operativos todavía")

            instrumentation.runOnMainSync {
                currentState = AdminDashboardUiState.Error(
                    message = "Sesión expirada (401)",
                    isUnauthorized = true
                )
            }
            esperarVisible("Sesión expirada (401)")
            assertNull(buscarNodo { it.text?.toString() == "Reintentar" })
            assertNull(buscarNodo { it.text?.toString() == "Actualizar" })

            instrumentation.runOnMainSync {
                currentState = AdminDashboardUiState.Error("Error temporal 500")
            }
            esperarVisible("Error temporal 500")
            pulsarTexto("Reintentar")
            assertTrue(reintentoLlamado)

            val modeloAdmin = AdminDashboardUiModel(
                alquileresActivos = 2,
                multasPendientes = 5,
                pqrsPendientes = 3,
                totalPropietarios = 40,
                apiOk = true,
                dbOk = true,
                latenciaMs = 14,
                actividadReciente = listOf(
                    ActividadRecienteDto(
                        id = "1",
                        tipo = "multa",
                        titulo = "Multa registrada",
                        fecha = "2026-12-08"
                    )
                ),
                estaVacio = false
            )
            instrumentation.runOnMainSync {
                currentState = AdminDashboardUiState.Success(model = modeloAdmin)
            }
            esperarVisible("Panel operativo")
            esperarVisible("API operativa · Base de datos 14 ms")
            pulsarTexto("Alquileres")
            assertEquals("Alquileres", filtroSeleccionado)

            instrumentation.runOnMainSync {
                currentState = AdminDashboardUiState.Success(
                    model = modeloAdmin,
                    filtroActividad = "Alquileres"
                )
            }
            esperarVisibleConScroll("Sin movimientos en Alquileres")
            esperarVisibleConScroll("Ver toda la actividad")
            pulsarTexto("Ver toda la actividad")
            assertEquals("Todos", filtroSeleccionado)

            instrumentation.runOnMainSync {
                currentState = AdminDashboardUiState.Success(model = modeloAdmin, filtroActividad = "Todos")
            }
            esperarVisibleConScroll("Gestionar residentes y apartamentos")
            pulsarTexto("Gestionar residentes y apartamentos")
            assertEquals("usuarios", moduloNavegado)
        }
    }

    @Test
    fun residenteDashboardRenderizaEstadosYPermiteInteracciones() {
        var reintentoLlamado = false
        var soloUrgentesSeleccionado: Boolean? = null
        var pazYSalvoLlamado = false
        var comprobanteReservaId: Int? = null
        var currentState by mutableStateOf<ResidenteDashboardUiState>(ResidenteDashboardUiState.Loading)

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    SICRCBTheme {
                        ResidenteDashboardContent(
                            state = currentState,
                            onRefresh = {},
                            onRetry = { reintentoLlamado = true },
                            onToggleSoloUrgentes = { soloUrgentesSeleccionado = it },
                            onDescargarPazYSalvo = { pazYSalvoLlamado = true },
                            onDescargarComprobanteReserva = { comprobanteReservaId = it },
                            onIrAModulo = {},
                            onDismissFeedback = {}
                        )
                    }
                }
            }

            esperarVisible("Cargando tu resumen residencial...")

            instrumentation.runOnMainSync {
                currentState = ResidenteDashboardUiState.Empty(
                    nombrePropietario = "Camila Díaz",
                    apartamento = "Torre 1 · Apto 402",
                    alDia = true
                )
            }
            esperarVisible("Sin novedades activas")

            instrumentation.runOnMainSync {
                currentState = ResidenteDashboardUiState.Error(
                    message = "Tu sesión expiró (401)",
                    isUnauthorized = true
                )
            }
            esperarVisible("Tu sesión expiró (401)")
            assertNull(buscarNodo { it.text?.toString() == "Reintentar" })
            assertNull(buscarNodo { it.text?.toString() == "Actualizar" })

            instrumentation.runOnMainSync {
                currentState = ResidenteDashboardUiState.Error("Sin conexión")
            }
            esperarVisible("Sin conexión")
            pulsarTexto("Reintentar")
            assertTrue(reintentoLlamado)

            val modeloSinPdf = ResidenteDashboardUiModel(
                nombrePropietario = "Ana Torres",
                apartamento = "Bloque 2 · Apto 304",
                alDia = true,
                multasPendientes = 0,
                multasResueltas = 1,
                reservasActivas = 1,
                pqrsActivas = 1,
                noticiasActivas = 1,
                notificaciones = listOf(
                    NotificacionResidenteDto(
                        id = "n2",
                        urgencia = "info",
                        titulo = "Asamblea ordinaria",
                        fecha = "2026-12-08"
                    )
                ),
                proximasReservas = listOf(
                    AlquilerDto(
                        id = 0,
                        descripcion = "Reserva sin id válido",
                        tipoAlquiler = "sillas",
                        cantidadSillasAlquiladas = 8,
                        horaInicio = "",
                        horaFin = "",
                        estado = "Pendiente"
                    )
                ),
                ultimasNoticias = listOf(
                    NoticiaDto(
                        id = 9,
                        titulo = "Reunión mensual",
                        fechaPublicacion = "2026-12-07"
                    )
                ),
                estaVacio = false
            )
            instrumentation.runOnMainSync {
                currentState = ResidenteDashboardUiState.Success(
                    model = modeloSinPdf,
                    soloUrgentes = true
                )
            }
            esperarVisible("Ana Torres")
            esperarVisible("Al día en convivencia")
            pulsarTexto("Certificado de Paz y Salvo (PDF)")
            assertTrue(pazYSalvoLlamado)

            esperarVisibleConScroll("Sin avisos urgentes")
            esperarVisibleConScroll("Reserva sin id válido")
            esperarVisibleConScroll("Horario por confirmar · 8 sillas")
            assertNull(buscarNodo { it.text?.toString() == "Descargar comprobante PDF" })

            pulsarTexto("Todas")
            assertEquals(false, soloUrgentesSeleccionado)

            val modeloConPdf = modeloSinPdf.copy(
                proximasReservas = listOf(
                    AlquilerDto(
                        id = 7,
                        descripcion = "Salón comunal",
                        tipoAlquiler = "salon",
                        horaInicio = "2026-12-10T14:00:00",
                        horaFin = "2026-12-10T18:00:00",
                        estado = "Confirmado"
                    )
                )
            )
            instrumentation.runOnMainSync {
                currentState = ResidenteDashboardUiState.Success(model = modeloConPdf)
            }
            esperarVisibleConScroll("Descargar comprobante PDF")
            pulsarTexto("Descargar comprobante PDF")
            assertEquals(7, comprobanteReservaId)
        }
    }

    private fun esperarVisible(texto: String) {
        val nodo = esperarNodo("texto '$texto'") { it.text?.toString() == texto }
        assertTrue("El texto '$texto' debe estar visible", nodo.isVisibleToUser)
    }

    private fun esperarVisibleConScroll(texto: String) {
        val limite = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < limite) {
            val nodo = buscarNodo { it.text?.toString() == texto }
            if (nodo != null && nodo.isVisibleToUser) return
            val scrollable = buscarNodo { it.isScrollable }
            scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            SystemClock.sleep(150)
        }
        throw AssertionError("No apareció texto '$texto' visible tras desplazarse")
    }

    private fun buscarNodo(predicado: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        raices().forEach { raiz ->
            raiz.recorrer().firstOrNull(predicado)?.let { return it }
        }
        return null
    }

    private fun pulsarTexto(texto: String) {
        val nodo = esperarNodo("texto '$texto'") { it.text?.toString() == texto }
        val clicable = generateSequence(nodo) { it.parent }
            .firstOrNull { it.isClickable && it.isEnabled }
        assertNotNull("No existe un ancestro clicable para '$texto'", clicable)
        assertTrue(
            "No se pudo pulsar '$texto'",
            clicable!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        )
    }

    private fun esperarNodo(
        descripcion: String,
        timeoutMillis: Long = 10_000,
        predicado: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo {
        val limite = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < limite) {
            raices().forEach { raiz ->
                raiz.recorrer().firstOrNull(predicado)?.let { return it }
            }
            SystemClock.sleep(100)
        }
        throw AssertionError("No apareció $descripcion en ${timeoutMillis}ms")
    }

    private fun raices(): List<AccessibilityNodeInfo> = buildList {
        instrumentation.uiAutomation.rootInActiveWindow?.let(::add)
        runCatching {
            instrumentation.uiAutomation.windows.forEach { ventana ->
                ventana.root?.let(::add)
            }
        }
    }

    private fun AccessibilityNodeInfo.recorrer(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@recorrer)
        for (indice in 0 until childCount) {
            getChild(indice)?.let { hijo -> yieldAll(hijo.recorrer()) }
        }
    }
}
