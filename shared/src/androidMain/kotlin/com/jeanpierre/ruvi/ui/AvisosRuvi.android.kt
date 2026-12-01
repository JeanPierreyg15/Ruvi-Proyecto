package com.jeanpierre.ruvi.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.view.View
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

@Composable
internal actual fun sinConexion(): Boolean {
    val contexto = LocalContext.current.applicationContext
    val gestor = remember(contexto) { contexto.getSystemService(ConnectivityManager::class.java) }
    var desconectado by remember(gestor) { mutableStateOf(false) }
    DisposableEffect(gestor) {
        if (gestor == null) return@DisposableEffect onDispose {}

        fun actualizar() {
            val red = gestor.activeNetwork
            desconectado = gestor.getNetworkCapabilities(red)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true
        }

        val observador = object : ConnectivityManager.NetworkCallback() {
            private var redPredeterminada: Network? = null

            override fun onAvailable(network: Network) {
                redPredeterminada = network
            }

            override fun onLost(network: Network) {
                if (network == redPredeterminada) {
                    redPredeterminada = null
                    desconectado = true
                }
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (network == redPredeterminada) {
                    desconectado = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                }
            }
        }
        gestor.registerDefaultNetworkCallback(observador)
        actualizar()
        onDispose { gestor.unregisterNetworkCallback(observador) }
    }
    return desconectado
}

@Composable
internal actual fun requiereAvisoDePermisos(): Boolean {
    val contexto = LocalContext.current
    return !contexto.tienePermiso(Manifest.permission.ACCESS_FINE_LOCATION) ||
        (Build.VERSION.SDK_INT >= 33 && !contexto.tienePermiso(Manifest.permission.POST_NOTIFICATIONS))
}

private fun Context.tienePermiso(permiso: String): Boolean =
    checkSelfPermission(permiso) == PackageManager.PERMISSION_GRANTED

@Composable
@Suppress("DEPRECATION")
internal actual fun AjustarContrasteBarras(oscuro: Boolean) {
    val actividad = LocalContext.current as? Activity ?: return
    val vista = LocalView.current
    DisposableEffect(actividad, vista, oscuro) {
        if (Build.VERSION.SDK_INT >= 30) {
            val barras = actividad.window.insetsController ?: return@DisposableEffect onDispose {}
            val mascara = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            val anterior = barras.systemBarsAppearance
            barras.setSystemBarsAppearance(if (oscuro) 0 else mascara, mascara)
            onDispose { barras.setSystemBarsAppearance(anterior, mascara) }
        } else {
            val decoracion = actividad.window.decorView
            val anterior = decoracion.systemUiVisibility
            val mascara = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
            decoracion.systemUiVisibility = if (oscuro) anterior and mascara.inv() else anterior or mascara
            onDispose { decoracion.systemUiVisibility = anterior }
        }
    }
}
