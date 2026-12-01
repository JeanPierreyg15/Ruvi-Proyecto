package com.jeanpierre.ruvi

import android.app.Application
import com.jeanpierre.ruvi.data.AjustesRepository
import com.jeanpierre.ruvi.data.BorradorRepository
import com.jeanpierre.ruvi.data.ConfiguracionSupabase
import com.jeanpierre.ruvi.data.DriverFactory
import com.jeanpierre.ruvi.data.RutaRepository
import com.jeanpierre.ruvi.data.RepositoriosSupabase
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.domain.SincronizadorRutas
import com.jeanpierre.ruvi.ui.Navegador
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class RuviApp : Application() {
    private val db by lazy { RuviDatabase(DriverFactory(this).crear()) }
    private val borrador by lazy { BorradorRepository(db) }

    val repositorio: RutaRepository by lazy { RutaRepository(db) }
    val ajustes: AjustesRepository by lazy { AjustesRepository(db) }
    val navegador: Navegador by lazy { Navegador() }
    val configuracionSupabase = ConfiguracionSupabase(
        url = BuildConfig.SUPABASE_URL,
        claveAnon = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    )
    private val supabase by lazy { RepositoriosSupabase(configuracionSupabase, db) }
    val authRepository get() = supabase.auth
    val sincronizacion get() = supabase.sincronizacion
    val sincronizador by lazy {
        SincronizadorRutas(
            sincronizacion, authRepository, ConectividadAndroid(this),
            CoroutineScope(SupervisorJob() + Dispatchers.IO)
        )
    }

    val grabador: Grabador by lazy {
        Grabador(UbicacionProviderAndroid(this), borrador).also { it.recuperarBorrador() }
    }
}
