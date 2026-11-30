package com.jeanpierre.ruvi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.domain.Ruta
import com.jeanpierre.ruvi.util.distanciaTotalMetros
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class GrabacionService : Service() {

    private val grabador: Grabador
        get() = (application as RuviApp).grabador

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACCION_DETENER) {
            detenerTodo()
        } else {
            iniciar()
        }
        return START_NOT_STICKY
    }

    private fun iniciar() {
        crearCanal()
        val notificacion = construirNotificacion()

        // Debe llamarse pronto tras startForegroundService
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID_NOTIFICACION, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(ID_NOTIFICACION, notificacion)
        }

        if (!grabador.grabando) grabador.iniciar()
    }

    private fun detenerTodo() {
        val app = application as RuviApp
        if (grabador.grabando) {
            val pts = grabador.puntos.toList()
            if (pts.size >= 2) {
                val ahora = System.currentTimeMillis()
                val nombre = "Ruta " + SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(ahora))
                val ruta = Ruta(
                    id = UUID.randomUUID().toString(),
                    puntos = pts,
                    distanciaM = distanciaTotalMetros(pts),
                    duracionS = (pts.last().tiempoMs - pts.first().tiempoMs) / 1000
                )
                app.repositorio.guardar(ruta, nombre, "combi", ahora)
            }
            grabador.detener()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (grabador.grabando) grabador.detener()
        super.onDestroy()
    }

    private fun crearCanal() {
        if (Build.VERSION.SDK_INT >= 26) {
            val canal = NotificationChannel(
                CANAL_ID, "Grabación de ruta", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        }
    }

    private fun construirNotificacion(): Notification {
        val abrirApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val detener = PendingIntent.getService(
            this, 1,
            Intent(this, GrabacionService::class.java).setAction(ACCION_DETENER),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CANAL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Ruvi")
            .setContentText("Grabando tu ruta…")
            .setOngoing(true)
            .setContentIntent(abrirApp)
            .addAction(android.R.drawable.ic_media_pause, "Detener", detener)
            .build()
    }

    companion object {
        const val ACCION_DETENER = "com.jeanpierre.ruvi.DETENER"
        private const val CANAL_ID = "grabacion"
        private const val ID_NOTIFICACION = 1
    }
}

