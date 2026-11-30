package com.jeanpierre.ruvi

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val grabador = (application as RuviApp).grabador

        setContent {
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { permisos ->
                if (permisos[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
                    iniciarServicio()
                }
            }

            App(
                grabador = grabador,
                repositorio = (application as RuviApp).repositorio,
                onIniciar = { launcher.launch(permisosNecesarios()) },
                onDetener = { detenerServicio() }
            )
        }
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
}