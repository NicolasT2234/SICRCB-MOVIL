package com.example.sicrcb

import com.example.sicrcb.data.remote.models.MiApartamentoDto
import com.example.sicrcb.data.remote.models.OperacionResponse
import com.example.sicrcb.data.remote.models.PerfilUsuarioDto
import com.example.sicrcb.data.repository.PerfilRepository
import com.example.sicrcb.data.session.SessionEvent
import com.example.sicrcb.data.session.SessionEventBus
import com.example.sicrcb.viewmodel.PerfilUiState
import com.example.sicrcb.viewmodel.PerfilViewModel
import com.example.sicrcb.viewmodel.validarCambioPassword
import com.example.sicrcb.viewmodel.validarDatosPerfil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PerfilViewModelTest {

    @get:Rule
    val mainDispatcherRule = object : TestWatcher() {
        private val dispatcher = UnconfinedTestDispatcher()
        override fun starting(description: Description) {
            Dispatchers.setMain(dispatcher)
        }

        override fun finished(description: Description) {
            Dispatchers.resetMain()
        }
    }

    private class FakePerfilRepository : PerfilRepository {
        var perfilLoader: suspend () -> PerfilUsuarioDto = {
            PerfilUsuarioDto(
                id = 10,
                email = "residente@sicrcb.com",
                rol = "Residente",
                nombres = "Ana María",
                apellidos = "Gómez Pérez",
                numeroDocumento = "10203040",
                tipoDocumento = "CC"
            )
        }
        var apartamentoLoader: suspend () -> MiApartamentoDto? = {
            MiApartamentoDto(idApartamento = 15, numeroApartamento = 301, interior = "1", bloque = "B")
        }
        var actualizarHandler: suspend (String, String) -> PerfilUsuarioDto = { nombres, apellidos ->
            PerfilUsuarioDto(
                id = 10,
                email = "residente@sicrcb.com",
                rol = "Residente",
                nombres = nombres,
                apellidos = apellidos,
                numeroDocumento = "10203040",
                tipoDocumento = "CC"
            )
        }
        var cambiarPasswordHandler: suspend (String, String) -> OperacionResponse = { _, _ ->
            OperacionResponse(message = "Contraseña actualizada exitosamente")
        }

        var obtenerPerfilCalls = 0
        val actualizarCalls = mutableListOf<Pair<String, String>>()
        val passwordCalls = mutableListOf<Pair<String, String>>()

        override suspend fun obtenerMiPerfil(): PerfilUsuarioDto {
            obtenerPerfilCalls++
            return perfilLoader()
        }

        override suspend fun obtenerMiApartamento(): MiApartamentoDto? = apartamentoLoader()

        override suspend fun actualizarDatosBasicos(nombres: String, apellidos: String): PerfilUsuarioDto {
            actualizarCalls.add(nombres to apellidos)
            return actualizarHandler(nombres, apellidos)
        }

        override suspend fun cambiarPassword(passwordActual: String, nuevaPassword: String): OperacionResponse {
            passwordCalls.add(passwordActual to nuevaPassword)
            return cambiarPasswordHandler(passwordActual, nuevaPassword)
        }
    }

    @Test
    fun cargaPerfilConApartamentoResidenteYSinApartamentoAdmin() = runTest {
        val repoResidente = FakePerfilRepository()
        val vmResidente = PerfilViewModel(repoResidente)
        assertEquals(PerfilUiState.Loading, vmResidente.uiState.value)

        vmResidente.cargar()
        val okRes = vmResidente.uiState.value as PerfilUiState.Success
        assertEquals("Ana María", okRes.nombresInput)
        assertEquals("Gómez Pérez", okRes.apellidosInput)
        assertEquals(301, okRes.apartamento?.numeroApartamento)
        assertEquals("B", okRes.apartamento?.bloque)

        val repoAdmin = FakePerfilRepository().apply {
            perfilLoader = {
                PerfilUsuarioDto(
                    id = 1,
                    email = "admin@sicrcb.com",
                    rol = "Administrador",
                    nombres = "Carlos",
                    apellidos = "Admin"
                )
            }
            apartamentoLoader = { null }
        }
        val vmAdmin = PerfilViewModel(repoAdmin)
        vmAdmin.cargar()
        val okAdmin = vmAdmin.uiState.value as PerfilUiState.Success
        assertEquals("Administrador", okAdmin.perfil.rolSeguro)
        assertNull(okAdmin.apartamento)
    }

    @Test
    fun estadoEmptyErrorDeRedYReintento() = runTest {
        var modo = "error"
        val repo = FakePerfilRepository().apply {
            perfilLoader = {
                when (modo) {
                    "error" -> throw IOException("Sin conexión")
                    "vacio" -> PerfilUsuarioDto(id = 0, email = "", nombres = "", apellidos = "")
                    else -> PerfilUsuarioDto(id = 5, email = "u@test.com", nombres = "Luis", apellidos = "Díaz")
                }
            }
        }
        val vm = PerfilViewModel(repo)
        vm.cargar()

        val err = vm.uiState.value as PerfilUiState.Error
        assertFalse(err.isUnauthorized)
        assertTrue(err.message.contains("conexión", ignoreCase = true))

        modo = "vacio"
        vm.reintentar()
        assertEquals(PerfilUiState.Empty, vm.uiState.value)

        modo = "datos"
        vm.cargar(forzar = true)
        val ok = vm.uiState.value as PerfilUiState.Success
        assertEquals("Luis", ok.perfil.nombresSeguro)
    }

    @Test
    fun validacionYActualizacionExitosaDeNombresYApellidosConCallback() = runTest {
        // Reglas puras de validación
        assertNotNull(validarDatosPerfil("   ", "Pérez"))
        assertNotNull(validarDatosPerfil("Ana", ""))
        assertNotNull(validarDatosPerfil("Ana123", "Pérez"))
        assertNotNull(validarDatosPerfil("Ana", "Pérez9"))
        assertNotNull(validarDatosPerfil("A".repeat(51), "Pérez"))
        assertNotNull(validarDatosPerfil("Ana", "B".repeat(51)))
        assertNull(validarDatosPerfil("José Ángel", "Ñañez Córdoba"))

        val repo = FakePerfilRepository()
        val vm = PerfilViewModel(repo)
        vm.cargar()

        var callbackPerfil: PerfilUsuarioDto? = null

        // Rechazo por dígitos sin llamar repositorio
        vm.cambiarNombres("Ana2")
        vm.guardarDatosBasicos { callbackPerfil = it }
        val errDigitos = vm.uiState.value as PerfilUiState.Success
        assertTrue(errDigitos.feedbackDatosIsError)
        assertNotNull(errDigitos.feedbackDatos)
        assertTrue(repo.actualizarCalls.isEmpty())
        assertNull(callbackPerfil)

        // Rechazo por vacío
        vm.cambiarNombres("   ")
        vm.guardarDatosBasicos { callbackPerfil = it }
        assertTrue((vm.uiState.value as PerfilUiState.Success).feedbackDatosIsError)
        assertTrue(repo.actualizarCalls.isEmpty())

        // Rechazo por longitud > 50
        vm.cambiarNombres("A".repeat(51))
        vm.guardarDatosBasicos { callbackPerfil = it }
        assertTrue((vm.uiState.value as PerfilUiState.Success).feedbackDatosIsError)
        assertTrue(repo.actualizarCalls.isEmpty())

        // Actualización exitosa con trim y callback onProfileUpdated
        vm.cambiarNombres("  Laura Sofía  ")
        vm.cambiarApellidos("  Martínez Ruiz  ")
        vm.guardarDatosBasicos { callbackPerfil = it }

        assertEquals(listOf("Laura Sofía" to "Martínez Ruiz"), repo.actualizarCalls)
        val ok = vm.uiState.value as PerfilUiState.Success
        assertFalse(ok.guardandoDatos)
        assertFalse(ok.feedbackDatosIsError)
        assertEquals("Datos básicos actualizados correctamente.", ok.feedbackDatos)
        assertEquals("Laura Sofía", ok.nombresInput)
        assertEquals("Martínez Ruiz", ok.apellidosInput)
        assertEquals("Laura Sofía Martínez Ruiz", callbackPerfil?.nombreMostrar)
    }

    @Test
    fun cambioDePasswordValidacionesError400SinCerrarSesionYExitoLimpiaInputs() = runTest {
        // Validaciones puras
        assertNotNull(validarCambioPassword("", "nueva123", "nueva123"))
        assertNotNull(validarCambioPassword("actual1", "12345", "12345"))
        assertNotNull(validarCambioPassword("clave123", "clave123", "clave123"))
        assertNotNull(validarCambioPassword("actual1", "nueva123", "distinta123"))
        assertNull(validarCambioPassword("actual1", "nueva123", "nueva123"))

        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }
        var unauthorizedLlamado = false
        var intento = 0

        val repo = FakePerfilRepository().apply {
            cambiarPasswordHandler = { _, _ ->
                intento++
                if (intento == 1) {
                    throw HttpException(
                        Response.error<Any>(
                            400,
                            """{"error":"La contraseña actual es incorrecta"}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                    )
                } else {
                    OperacionResponse(message = "Contraseña actualizada correctamente")
                }
            }
        }
        val vm = PerfilViewModel(repo, onUnauthorized = { unauthorizedLlamado = true })
        vm.cargar()

        // Validación preventiva local: actual vacía
        vm.cambiarPasswordActual("")
        vm.cambiarNuevaPassword("nueva123")
        vm.cambiarConfirmarPassword("nueva123")
        vm.cambiarPassword()
        assertTrue((vm.uiState.value as PerfilUiState.Success).feedbackPasswordIsError)
        assertTrue(repo.passwordCalls.isEmpty())

        // Nueva < 6
        vm.cambiarPasswordActual("actual123")
        vm.cambiarNuevaPassword("12345")
        vm.cambiarConfirmarPassword("12345")
        vm.cambiarPassword()
        assertTrue((vm.uiState.value as PerfilUiState.Success).feedbackPasswordIsError)

        // Nueva igual a actual
        vm.cambiarNuevaPassword("actual123")
        vm.cambiarConfirmarPassword("actual123")
        vm.cambiarPassword()
        assertTrue((vm.uiState.value as PerfilUiState.Success).feedbackPasswordIsError)

        // Confirmación distinta
        vm.cambiarNuevaPassword("nueva1234")
        vm.cambiarConfirmarPassword("otra1234")
        vm.cambiarPassword()
        assertTrue((vm.uiState.value as PerfilUiState.Success).feedbackPasswordIsError)
        assertTrue(repo.passwordCalls.isEmpty())

        // Backend 400 contraseña actual incorrecta -> NO cierra sesión ni emite 401
        vm.cambiarConfirmarPassword("nueva1234")
        vm.cambiarPassword()
        val tras400 = vm.uiState.value as PerfilUiState.Success
        assertFalse(tras400.cambiandoPassword)
        assertTrue(tras400.feedbackPasswordIsError)
        assertEquals("La contraseña actual es incorrecta", tras400.feedbackPassword)
        assertFalse(unauthorizedLlamado)
        assertTrue(sessionEvents.isEmpty())

        // Éxito -> limpia los 3 inputs
        vm.cambiarPasswordActual("actualReal")
        vm.cambiarPassword()
        val trasExito = vm.uiState.value as PerfilUiState.Success
        assertFalse(trasExito.cambiandoPassword)
        assertFalse(trasExito.feedbackPasswordIsError)
        assertEquals("Contraseña actualizada correctamente", trasExito.feedbackPassword)
        assertEquals("", trasExito.passwordActualInput)
        assertEquals("", trasExito.nuevaPasswordInput)
        assertEquals("", trasExito.confirmarPasswordInput)

        collectorJob.cancel()
    }

    @Test
    fun errorHttp401ViaSessionEventBusYLimpiarAlCerrarSesion() = runTest {
        val sessionEvents = mutableListOf<SessionEvent>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            SessionEventBus.events.collect { sessionEvents.add(it) }
        }

        val datosGate = CompletableDeferred<PerfilUsuarioDto>()
        var datosCancelados = false
        var unauthorizedMsg: String? = null
        var llamadasLoad = 0

        val repo = FakePerfilRepository().apply {
            perfilLoader = {
                llamadasLoad++
                if (llamadasLoad == 1) {
                    PerfilUsuarioDto(id = 10, email = "ana@test.com", rol = "Residente", nombres = "Ana", apellidos = "Gómez")
                } else {
                    throw HttpException(
                        Response.error<Any>(
                            401,
                            """{"error":"Token expirado en perfil"}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                    )
                }
            }
            actualizarHandler = { _, _ ->
                try {
                    datosGate.await()
                } catch (e: CancellationException) {
                    datosCancelados = true
                    throw e
                }
            }
        }

        val vm = PerfilViewModel(repo, onUnauthorized = { unauthorizedMsg = it })
        vm.cargar()
        vm.cambiarNombres("Laura")
        vm.guardarDatosBasicos() // Deja datosJob suspendido en datosGate
        vm.cargar(forzar = true) // Dispara 401 -> cancela datosJob y notifica

        assertTrue(datosCancelados)
        val err = vm.uiState.value as PerfilUiState.Error
        assertTrue(err.isUnauthorized)
        assertEquals("Token expirado en perfil", err.message)
        assertEquals("Token expirado en perfil", unauthorizedMsg)
        assertTrue(
            sessionEvents.any {
                it is SessionEvent.Expired && it.message == "Token expirado en perfil"
            }
        )

        val llamadasAntes = repo.obtenerPerfilCalls
        vm.cargar(forzar = false)
        assertEquals(llamadasAntes, repo.obtenerPerfilCalls)

        vm.limpiarAlCerrarSesion()
        assertEquals(PerfilUiState.Loading, vm.uiState.value)

        collectorJob.cancel()
    }
}
