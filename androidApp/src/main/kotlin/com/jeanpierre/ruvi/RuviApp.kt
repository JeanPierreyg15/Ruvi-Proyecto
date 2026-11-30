package com.jeanpierre.ruvi

import android.app.Application
import com.jeanpierre.ruvi.data.DriverFactory
import com.jeanpierre.ruvi.data.RutaRepository
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.Grabador

class RuviApp : Application() {
    val grabador: Grabador by lazy { Grabador(UbicacionProviderAndroid(this)) }

    val repositorio: RutaRepository by lazy {
        RutaRepository(RuviDatabase(DriverFactory(this).crear()))
    }
}

