package com.jeanpierre.ruvi

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as RuviApp

        // A6: el botón atrás navega en la pila y solo cierra la app en la raíz.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!app.navegador.atras()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        setContent {
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { permisos ->
                if (permisos[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
                    iniciarServicio()
                }
            }

            App(
                grabador = app.grabador,
                repositorio = app.repositorio,
                ajustes = app.ajustes,
                auth = app.authRepository,
                sincronizacion = app.sincronizacion,
                votos = app.votos,
                moderacion = app.moderacion,
                fotos = app.fotos,
                mapaSinConexion = app.mapaSinConexion,
                onRevisarSincronizacion = app.sincronizador::solicitarRevision,
                navegador = app.navegador,
                onIniciar = { launcher.launch(permisosNecesarios()) },
                onDetener = { detenerServicio() },
                onAbrirAjustesBateria = { abrirAjustesBateria() }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        (application as RuviApp).sincronizador.solicitarRevision()
    }

    private fun permisosNecesarios(): Array<String> {
        val lista = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= 33) lista += Manifest.permission.POST_NOTIFICATIONS
        return lista.toTypedArray()
    }

    private fun iniciarServicio() {
        ContextCompat.startForegroundService(this, Intent(this, GrabacionService::class.java))
    }

    private fun detenerServicio() {
        startService(
            Intent(this, GrabacionService::class.java).setAction(GrabacionService.ACCION_DETENER)
        )
    }

    private fun abrirAjustesBateria() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            // Respaldo: abrir los ajustes de la app si el fabricante no expone la lista.
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (_: Exception) {
                // Sin acción posible.
            }
        }
    }
}
