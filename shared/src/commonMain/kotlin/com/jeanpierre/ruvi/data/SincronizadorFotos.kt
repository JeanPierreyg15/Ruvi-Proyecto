package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.Conectividad
import com.jeanpierre.ruvi.domain.EstadoSesion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

fun iniciarSincronizacionFotos(
    fotos: FotosRepository, auth: AuthRepository, red: Conectividad, alcance: CoroutineScope,
    reloj: Clock = Clock.System
) = alcance.launch {
    fotos.recuperar()
    combine(auth.sesion, red.conectada) { sesion, conectada ->
        (sesion as? EstadoSesion.Autenticada)?.usuarioId?.takeIf { conectada }
    }.distinctUntilChanged().collectLatest { cuenta ->
        if (cuenta == null) return@collectLatest
        coroutineScope {
            val avisos = Channel<Unit>(Channel.CONFLATED)
            launch { fotos.observarCola(cuenta).collect { avisos.trySend(Unit) } }
            while (isActive) {
                val siguiente = fotos.siguiente(cuenta)
                val espera = siguiente?.let { it.proximo_ms - reloj.now().toEpochMilliseconds() }
                when {
                    espera == null -> avisos.receive()
                    espera > 0 -> withTimeoutOrNull(espera) { avisos.receive() }
                    else -> fotos.procesar(cuenta)
                }
            }
        }
    }
}
