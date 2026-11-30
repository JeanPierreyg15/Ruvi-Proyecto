package com.jeanpierre.ruvi

import android.app.Application
import com.jeanpierre.ruvi.domain.Grabador

class RuviApp : Application() {
    val grabador: Grabador by lazy {
        Grabador(UbicacionProviderAndroid(this))
    }
}

