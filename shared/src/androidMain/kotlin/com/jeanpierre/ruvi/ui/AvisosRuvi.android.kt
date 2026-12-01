package com.jeanpierre.ruvi.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.jeanpierre.ruvi.ConectividadAndroid

@Composable
internal actual fun sinConexion(): Boolean {
    val contexto = LocalContext.current.applicationContext
    val conectividad = remember(contexto) { ConectividadAndroid(contexto) }
    return !conectividad.conectada.collectAsState(initial = true).value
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
