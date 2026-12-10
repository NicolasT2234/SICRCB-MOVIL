package com.example.sicrcb

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sicrcb.data.local.TokenManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Verifica el flujo principal Compose de MainActivity (login y recuperación simplificada). */
@RunWith(AndroidJUnit4::class)
class SicrcbComposeE2ETest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Before
    fun setUp() {
        val tokenManager = TokenManager.getInstance(instrumentation.targetContext)
        runBlocking { tokenManager.clearSession() }
    }

    @Test
    fun loginComposeSolicitaCredenciales() {
        ActivityScenario.launch(MainActivity::class.java).use {
            verificarVisible("SICRCB")
            verificarVisible("Casa Blanca")
            verificarVisible("Conjunto Residencial")
            verificarVisible("Correo electrónico")
            verificarVisible("Contraseña")
            verificarVisible("Mostrar")
            verificarVisible("Ingresar")
        }
    }

    @Test
    fun loginComposeMuestraDialogoRecuperacionSimplificado() {
        ActivityScenario.launch(MainActivity::class.java).use {
            pulsarTexto("¿Olvidaste tu contraseña?")

            verificarVisible("Recuperar contraseña")
            verificarVisible("Enviar")
            verificarVisible("Cancelar")
            assertNull(buscarNodo { it.text?.toString()?.contains("Paso 1 de 2") == true })

            pulsarTexto("Cancelar")
        }
    }

    @Test
    fun appLinkAbreDialogoNuevaContrasenaEnMainActivitySinMostrarToken() {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://sicrcb.dpdns.org/restablecer-password?token=token_secreto_123")
        )
            .setClass(instrumentation.targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val activity = instrumentation.startActivitySync(intent)
        try {
            verificarVisible("Restablecer contraseña")
            verificarVisible("Mínimo 6 caracteres")
            verificarVisible("Guardar")
            verificarVisible("Cancelar")
            assertNull(buscarNodo { it.text?.toString()?.contains("token_secreto_123") == true })

            pulsarTexto("Cancelar")
            verificarVisible("Ingresar")
        } finally {
            instrumentation.runOnMainSync {
                if (!activity.isFinishing) activity.finish()
            }
        }
    }

    private fun verificarVisible(texto: String) {
        val nodo = esperarTexto(texto)
        assertTrue("El texto '$texto' debe estar visible", nodo.isVisibleToUser)
    }

    private fun pulsarTexto(texto: String) {
        val nodo = esperarTexto(texto)
        val clicable = generateSequence(nodo) { it.parent }
            .firstOrNull { it.isClickable && it.isEnabled }
        assertNotNull("No existe un ancestro clicable para '$texto'", clicable)
        assertTrue(
            "No se pudo pulsar '$texto'",
            clicable!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        )
    }

    private fun esperarTexto(texto: String): AccessibilityNodeInfo =
        esperarNodo("texto '$texto'") { it.text?.toString() == texto }

    private fun esperarNodo(
        descripcion: String,
        timeoutMillis: Long = 10_000,
        predicado: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo {
        val limite = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < limite) {
            buscarNodo(predicado)?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("No apareció $descripcion en ${timeoutMillis}ms")
    }

    private fun buscarNodo(predicado: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        raices().forEach { raiz ->
            raiz.recorrer().firstOrNull(predicado)?.let { return it }
        }
        return null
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
