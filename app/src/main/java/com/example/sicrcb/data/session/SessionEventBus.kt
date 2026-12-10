package com.example.sicrcb.data.session

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface SessionEvent {
    data class Expired(val message: String) : SessionEvent
}

object SessionEventBus {
    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    fun notifySessionExpired(
        message: String = "Tu sesión expiró. Inicia sesión nuevamente."
    ) {
        _events.tryEmit(SessionEvent.Expired(message))
    }
}
