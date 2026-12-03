package com.jeanpierre.ruvi.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

internal const val MAXIMO_INTENTOS_SYNC = 4L

internal fun demoraReintentoMs(intentos: Long): Long? =
    if (intentos in 1 until MAXIMO_INTENTOS_SYNC) 2_000L shl (intentos.toInt() - 1) else null

class SincronizadorRutas(
    private val repositorio: SincronizacionRepository,
    auth: AuthRepository,
    conectividad: Conectividad,
    alcance: CoroutineScope,
    private val reloj: Clock = Clock.System
) {
    private val avisos = Channel<Unit>(Channel.CONFLATED)

    init {
        alcance.launch {
            repositorio.recuperarInterrumpidos()
            val cuenta = auth.sesion.map { (it as? EstadoSesion.Autenticada)?.usuarioId }
                .distinctUntilChanged().onEach { it?.let(repositorio::adoptarInvitadas) }
            combine(cuenta, conectividad.conectada) { usuario, conectada ->
                usuario?.takeIf { conectada }
            }.distinctUntilChanged().collectLatest { usuario ->
                if (usuario != null) sincronizar(usuario)
            }
        }
    }

    fun solicitarRevision() {
        avisos.trySend(Unit)
    }

    private suspend fun sincronizar(usuario: String) {
        while (currentCoroutineContext().isActive) {
            val ahora = reloj.now().toEpochMilliseconds()
            val pendientes = repositorio.pendientes(usuario).filter { it.intentos < MAXIMO_INTENTOS_SYNC }
            val listo = pendientes.firstOrNull { it.proximoIntentoMs <= ahora }
            if (listo != null) {
                repositorio.procesar(listo, usuario)
                continue
            }
            val proximo = pendientes.minOfOrNull { it.proximoIntentoMs }
            if (proximo == null) avisos.receive()
            else withTimeoutOrNull(proximo - ahora) { avisos.receive() }
        }
    }
}
