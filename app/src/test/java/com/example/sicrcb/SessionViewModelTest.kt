package com.example.sicrcb

import com.example.sicrcb.data.remote.models.DashboardAdminResponse
import com.example.sicrcb.data.remote.models.DashboardResidenteResponse
import com.example.sicrcb.data.remote.models.UserData
import com.example.sicrcb.data.repository.DashboardRepository
import com.example.sicrcb.data.session.SessionStore
import com.example.sicrcb.viewmodel.SessionUiState
import com.example.sicrcb.viewmodel.SessionViewModel
import com.example.sicrcb.viewmodel.rutaInicialParaRol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {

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

    private class FakeSessionStore(var storedUser: UserData? = null) : SessionStore {
        var clearCalls = 0
        override suspend fun preload() = Unit
        override suspend fun loadUser(): UserData? = storedUser
        override suspend fun saveSession(user: UserData, token: String?) {
            storedUser = user
        }
        override suspend fun clearSession() {
            clearCalls++
            storedUser = null
        }
    }

    private class FakeSessionRepo : DashboardRepository {
        var remoteLogoutCalls = 0
        override suspend fun obtenerDashboardAdmin(): DashboardAdminResponse = DashboardAdminResponse()
        override suspend fun obtenerDashboardResidente(): DashboardResidenteResponse = DashboardResidenteResponse()
        override suspend fun cerrarSesionRemota() {
            remoteLogoutCalls++
        }
    }

    @Test
    fun rutaInicialParaRolProtegeRutasDeAdminYEnrutaCorrectamente() {
        val residente = UserData(id = 1, email = "res@test.com", rol = "Residente")
        val admin = UserData(id = 2, email = "adm@test.com", rol = "Administrador")

        assertEquals("dashboard", rutaInicialParaRol(residente, null))
        assertEquals("dashboard", rutaInicialParaRol(residente, "usuarios"))
        assertEquals("reservas", rutaInicialParaRol(residente, "reservas"))

        assertEquals("dashboard", rutaInicialParaRol(admin, "perfil"))
        assertEquals("usuarios", rutaInicialParaRol(admin, "usuarios"))
        assertEquals("multas", rutaInicialParaRol(admin, "multas"))
    }

    @Test
    fun restoreSessionYCambioDeRolEntreResidenteYAdministrador() = runTest {
        val residente = UserData(id = 10, email = "res@sicrcb.com", rol = "Propietario", nombre = "Luis")
        val admin = UserData(id = 20, email = "admin@sicrcb.com", rol = "Administrador", nombre = "Marta")
        val store = FakeSessionStore(storedUser = residente)
        val repo = FakeSessionRepo()
        val vm = SessionViewModel(store, repo)

        vm.restoreSession(moduloSolicitado = "usuarios")
        val authResidente = vm.uiState.value as SessionUiState.Authenticated
        assertFalse(authResidente.user.esAdministrador)
        assertEquals("dashboard", authResidente.initialRoute)

        vm.logout()
        assertEquals(1, repo.remoteLogoutCalls)
        assertEquals(1, store.clearCalls)
        assertTrue(vm.uiState.value is SessionUiState.Unauthenticated)

        vm.onLoginSuccess(admin, moduloSolicitado = "usuarios")
        val authAdmin = vm.uiState.value as SessionUiState.Authenticated
        assertTrue(authAdmin.user.esAdministrador)
        assertEquals("usuarios", authAdmin.initialRoute)
        assertEquals("Marta", authAdmin.user.nombreSeguro)
    }

    @Test
    fun onSessionExpiredLimpiaSesionYMuestraBannerYSeLimpia() = runTest {
        val residente = UserData(id = 1, email = "res@test.com", rol = "Residente")
        val store = FakeSessionStore(storedUser = residente)
        val vm = SessionViewModel(store, FakeSessionRepo())

        vm.restoreSession()
        assertTrue(vm.uiState.value is SessionUiState.Authenticated)

        vm.onSessionExpired("Tu sesión expiró (401)")
        assertEquals(1, store.clearCalls)
        val unauth = vm.uiState.value as SessionUiState.Unauthenticated
        assertTrue(unauth.isError)
        assertEquals("Tu sesión expiró (401)", unauth.bannerMessage)

        vm.clearBanner()
        val cleared = vm.uiState.value as SessionUiState.Unauthenticated
        assertNull(cleared.bannerMessage)
    }
}
