package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import kotlin.uuid.Uuid

private const val PREFIJO_BAJA = "baja_cuenta:"

internal class BajaCuentaLocal(private val db: RuviDatabase) {
    private val q = db.ruviQueries

    fun preparar(cuenta: String): String = db.transactionWithResult {
        val clave = PREFIJO_BAJA + cuenta
        q.leerPreferencia(clave).executeAsOneOrNull()
            ?: Uuid.random().toString().also { q.guardarPreferencia(clave, it) }
    }

    fun pendientes(): List<Pair<String, String>> = q.bajasPorComprobar().executeAsList().map {
        it.clave.removePrefix(PREFIJO_BAJA) to it.valor
    }

    fun confirmar(cuenta: String) = db.transaction {
        q.registrarTrazasDeCuentaBorrada(cuenta)
        q.eliminarTrazasRemotasDeCuenta(cuenta)
        q.eliminarTrazasDeCuenta(cuenta)
        q.eliminarFotosLocalesDeCuenta(cuenta)
        q.eliminarFotosPublicasDeCuenta(cuenta)
        q.eliminarVotosDeCuenta(cuenta)
        q.eliminarSolicitudesDeCuenta(cuenta)
        q.vaciarVigencias()
        q.vaciarZonasDescargadas()
        q.eliminarPreferencia(PREFIJO_BAJA + cuenta)
    }
}
