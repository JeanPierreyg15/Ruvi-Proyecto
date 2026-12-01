package com.jeanpierre.ruvi

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.jeanpierre.ruvi.domain.Conectividad
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

class ConectividadAndroid(contexto: Context) : Conectividad {
    private val gestor = contexto.applicationContext.getSystemService(ConnectivityManager::class.java)

    override val conectada = callbackFlow {
        if (gestor == null) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val bloqueo = Any()
        var redActual: Network? = null
        val observador = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                synchronized(bloqueo) { redActual = network }
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                synchronized(bloqueo) {
                    if (network == redActual) trySend(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                }
            }

            override fun onLost(network: Network) {
                synchronized(bloqueo) {
                    if (network == redActual) {
                        redActual = null
                        trySend(false)
                    }
                }
            }
        }
        synchronized(bloqueo) {
            gestor.registerDefaultNetworkCallback(observador)
            redActual = gestor.activeNetwork
            val capacidades = gestor.getNetworkCapabilities(redActual)
            trySend(capacidades?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
        }
        awaitClose { gestor.unregisterNetworkCallback(observador) }
    }.distinctUntilChanged()
}
