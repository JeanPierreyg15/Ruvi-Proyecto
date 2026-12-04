package com.jeanpierre.ruvi

import android.app.Application
import com.jeanpierre.ruvi.data.AjustesRepository
import com.jeanpierre.ruvi.data.BorradorRepository
import com.jeanpierre.ruvi.data.ConfiguracionSupabase
import com.jeanpierre.ruvi.data.DriverFactory
import com.jeanpierre.ruvi.data.RutaRepository
import com.jeanpierre.ruvi.data.RepositoriosSupabase
import com.jeanpierre.ruvi.data.iniciarSincronizacionFotos
import com.jeanpierre.ruvi.data.iniciarSincronizacionVotos
import com.jeanpierre.ruvi.data.iniciarSincronizacionModeracion
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.domain.MapaSinConexion
import com.jeanpierre.ruvi.domain.SincronizadorRutas
import com.jeanpierre.ruvi.ui.Navegador
import com.jeanpierre.ruvi.ui.ServiciosFotos
import com.jeanpierre.ruvi.ui.motorMapaDisponible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import com.jeanpierre.ruvi.domain.Conectividad

class RuviApp : Application() {
    var mapaSinConexion: MapaSinConexion? = null
        private set

    override fun onCreate() {
        super.onCreate()
        if (motorMapaDisponible()) mapaSinConexion = MapaSinConexionAndroid(this, BuildConfig.VERSION_NAME)
    }

    private val db by lazy { RuviDatabase(DriverFactory(this).crear()) }
    private val borrador by lazy { BorradorRepository(db) }

    val repositorio: RutaRepository by lazy { RutaRepository(db) }
    val ajustes: AjustesRepository by lazy { AjustesRepository(db) }
    val navegador: Navegador by lazy { Navegador() }
    val configuracionSupabase = ConfiguracionSupabase(
        url = BuildConfig.SUPABASE_URL,
        claveAnon = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    )
    private val imagenes by lazy { ImagenesFotoAndroid(this) }
    private val supabase by lazy {
        RepositoriosSupabase(configuracionSupabase, db, BuildConfig.DEBUG, imagenes::limpiarMiniaturas)
    }
    val votos get() = supabase.votos
    val moderacion get() = supabase.moderacion
    val authRepository get() = supabase.auth
    val sincronizacion get() = supabase.sincronizacion
    val fotos by lazy {
        ServiciosFotos(supabase.fotos, CapturaFotoAndroid(), ProcesadorFotoAndroid(this), imagenes)
    }
    val sincronizador by lazy {
        val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val red = object : Conectividad {
            override val conectada = ConectividadAndroid(this@RuviApp).conectada
                .shareIn(alcance, SharingStarted.WhileSubscribed(), replay = 1)
        }
        iniciarSincronizacionFotos(supabase.fotos, authRepository, red, alcance)
        iniciarSincronizacionVotos(votos, authRepository, red, alcance)
        iniciarSincronizacionModeracion(moderacion, authRepository, red, alcance)
        SincronizadorRutas(sincronizacion, authRepository, red, alcance)
    }

    val grabador: Grabador by lazy {
        Grabador(UbicacionProviderAndroid(this), borrador).also { it.recuperarBorrador() }
    }
}
