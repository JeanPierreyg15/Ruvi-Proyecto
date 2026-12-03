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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

fun iniciarSincronizacionFotos(
    fotos: FotosRepository, auth: AuthRepository, red: Conectividad, alcance: CoroutineScope,
    reloj: Clock = Clock.System
) = iniciarColaConSesion(auth, red, alcance, reloj, fotos::recuperar, fotos::observarCola,
    { fotos.siguiente(it)?.proximo_ms }, fotos::procesar)

fun iniciarSincronizacionVotos(
    votos: VotoRepository, auth: AuthRepository, red: Conectividad, alcance: CoroutineScope,
    reloj: Clock = Clock.System
) = iniciarColaConSesion(auth, red, alcance, reloj, votos::recuperar, votos::observarCola,
    { votos.siguiente(it)?.proximo_ms }, votos::procesar)

internal fun iniciarColaConSesion(
    auth: AuthRepository, red: Conectividad, alcance: CoroutineScope, reloj: Clock,
    recuperar: () -> Unit, observar: (String) -> Flow<Unit>, proximo: (String) -> Long?,
    procesar: suspend (String) -> Unit
) = alcance.launch {
    recuperar()
    combine(auth.sesion, red.conectada) { sesion, conectada ->
        (sesion as? EstadoSesion.Autenticada)?.usuarioId?.takeIf { conectada }
    }.distinctUntilChanged().collectLatest { cuenta ->
        if (cuenta == null) return@collectLatest
        coroutineScope {
            val avisos = Channel<Unit>(Channel.CONFLATED)
            launch { observar(cuenta).collect { avisos.trySend(Unit) } }
            while (isActive) {
                val espera = proximo(cuenta)?.let { it - reloj.now().toEpochMilliseconds() }
                when {
                    espera == null -> avisos.receive()
                    espera > 0 -> withTimeoutOrNull(espera) { avisos.receive() }
                    else -> procesar(cuenta)
                }
            }
        }
    }
}
