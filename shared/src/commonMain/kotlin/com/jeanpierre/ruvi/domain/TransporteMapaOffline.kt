package com.jeanpierre.ruvi.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

internal class LimiteMapaOffline : Exception()

/** Conserva el presupuesto al pausar, y contabiliza también el tráfico de los reintentos. */
internal class PresupuestoMapaOffline(
    private val limiteTeselas: Int = LimiteTeselasIca,
    private val limiteBytes: Long = LimiteBytesIca,
    teselasIniciales: Int = 0,
    bytesIniciales: Long = 0,
    private val guardar: (teselas: Int, bytes: Long) -> Unit = { _, _ -> }
) {
    private val acceso = Mutex()
    private var teselas = teselasIniciales
    private var bytes = bytesIniciales

    suspend fun pedirTesela() = acceso.withLock {
        if (teselas + 1 >= limiteTeselas) throw LimiteMapaOffline()
        guardar(teselas + 1, bytes)
        teselas++
    }

    suspend fun consumirBytes(cantidad: Long) = acceso.withLock {
        require(cantidad >= 0)
        if (cantidad >= limiteBytes - bytes) throw LimiteMapaOffline()
        guardar(teselas, bytes + cantidad)
        bytes += cantidad
    }

    suspend fun leerBytes(maximo: Int, leer: suspend (Int) -> Int): Int {
        val reserva = acceso.withLock {
            minOf(maximo.toLong(), limiteBytes - bytes - 1).toInt().also {
                if (it <= 0) throw LimiteMapaOffline()
                guardar(teselas, bytes + it)
                bytes += it
            }
        }
        // Si el transporte falla a mitad de una lectura, se conserva la reserva por prudencia.
        val leidos = leer(reserva)
        withContext(NonCancellable) {
            acceso.withLock { bytes -= reserva - leidos.coerceAtLeast(0) }
        }
        return leidos
    }
}

internal class SesionRedMapaOffline(private val padre: Job = SupervisorJob()) {
    private val solicitudes = Semaphore(4)

    suspend fun <T> peticion(bloque: suspend () -> T): T {
        val contexto = currentCoroutineContext()
        contexto.ensureActive()
        val trabajo = CoroutineScope(contexto + padre).async {
            solicitudes.withPermit { bloque() }
        }
        return try {
            trabajo.await()
        } finally {
            withContext(NonCancellable) { trabajo.cancelAndJoin() }
        }
    }

    suspend fun detener() = padre.cancelAndJoin()
}

internal class FalloRedMapa(val esperarMs: Long = 0) : Exception()

internal suspend fun <T> reintentarMapa(peticion: suspend () -> T): T {
    repeat(3) { intento ->
        try {
            return peticion()
        } catch (error: FalloRedMapa) {
            val espera = maxOf(1_000L shl intento, error.esperarMs)
            // Un Retry-After largo se comunica al usuario en lugar de mantener viva la descarga.
            if (intento == 2 || espera > 60_000L) throw error
            delay(espera)
        }
    }
    error("No hay más intentos")
}

internal suspend fun <T> descargarEstilosEnOrden(estilos: List<T>, descargar: suspend (T) -> Unit) {
    for (estilo in estilos) descargar(estilo)
}
