package com.jeanpierre.ruvi

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.jeanpierre.ruvi.domain.ParametrosGps
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.UbicacionProvider

class UbicacionProviderAndroid(context: Context) : UbicacionProvider {

    private val cliente = LocationServices.getFusedLocationProviderClient(context)
    private var callback: LocationCallback? = null

    @SuppressLint("MissingPermission")
    override fun iniciar(onPunto: (PuntoGps) -> Unit) {
        if (callback != null) return

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, ParametrosGps.INTERVALO_MS)
            .setMinUpdateIntervalMillis(ParametrosGps.INTERVALO_MS)
            .setMinUpdateDistanceMeters(ParametrosGps.DISTANCIA_MINIMA_M)
            .build()

        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { loc ->
                    onPunto(
                        PuntoGps(
                            lat = loc.latitude,
                            lon = loc.longitude,
                            tiempoMs = loc.time,
                            precisionM = loc.accuracy.takeIf { loc.hasAccuracy() }
                        )
                    )
                }
            }
        }
        cliente.requestLocationUpdates(request, callback!!, Looper.getMainLooper())
    }

    override fun detener() {
        callback?.let { cliente.removeLocationUpdates(it) }
        callback = null
    }
}
