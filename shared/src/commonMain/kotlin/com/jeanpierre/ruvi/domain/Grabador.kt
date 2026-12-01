package com.jeanpierre.ruvi.domain

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jeanpierre.ruvi.util.FiltroGps
import com.jeanpierre.ruvi.util.distanciaTotalMetros

class Grabador(
    private val ubicacion: UbicacionProvider,
    private val borrador: BorradorGrabacion? = null
) {

    val puntos = mutableStateListOf<PuntoGps>()
    var pendiente by mutableStateOf<Ruta?>(null)
    var grabando by mutableStateOf(false)
        private set

    private val filtro = FiltroGps()

    fun iniciar() {
        puntos.clear()
        pendiente = null
        filtro.reiniciar()
        borrador?.iniciar()
        grabando = true
        ubicacion.iniciar { punto ->
            if (!filtro.aceptar(punto)) return@iniciar
            puntos.add(punto)
            borrador?.agregar(punto)
        }
    }

    fun detener() {
        ubicacion.detener()
        grabando = false
    }

    /** Descarta el borrador actual (al guardar o al descartar la ruta). */
    fun descartar() {
        puntos.clear()
        pendiente = null
        borrador?.limpiar()
    }

    fun limpiarBorrador() {
        borrador?.limpiar()
    }

    /**
     * Si quedaron puntos de una grabación anterior (proceso muerto), los carga
     * y deja la ruta en [pendiente] para que el usuario pueda guardarla.
     */
    fun recuperarBorrador() {
        if (grabando || puntos.isNotEmpty()) return
        val recuperados = borrador?.puntos().orEmpty()
        if (recuperados.size < 2) return

        puntos.addAll(recuperados)
        pendiente = Ruta(
            id = "recuperada-${recuperados.first().tiempoMs}",
            puntos = recuperados,
            distanciaM = distanciaTotalMetros(recuperados),
            duracionS = (recuperados.last().tiempoMs - recuperados.first().tiempoMs) / 1000
        )
    }

    fun distanciaM(): Double = distanciaTotalMetros(puntos)
}
