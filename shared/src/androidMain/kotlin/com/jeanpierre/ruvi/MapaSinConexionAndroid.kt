package com.jeanpierre.ruvi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.HandlerThread
import com.jeanpierre.ruvi.domain.EstadoMapaOffline
import com.jeanpierre.ruvi.domain.EstilosMapa
import com.jeanpierre.ruvi.domain.FaseMapaOffline
import com.jeanpierre.ruvi.domain.MapaSinConexion
import com.jeanpierre.ruvi.domain.PresupuestoMapaOffline
import com.jeanpierre.ruvi.domain.RecuadroIca
import com.jeanpierre.ruvi.domain.ZoomMinimoIca
import com.jeanpierre.ruvi.domain.descargarEstilosEnOrden
import com.jeanpierre.ruvi.domain.estimarMapa
import io.ktor.http.Url
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.files.Path
import org.maplibre.compose.map.DefaultMapRuntime
import org.maplibre.compose.map.createMapRuntime
import org.maplibre.compose.offline.DownloadProgress
import org.maplibre.compose.offline.DownloadStatus
import org.maplibre.compose.offline.OfflinePack
import org.maplibre.compose.offline.OfflinePackDefinition
import org.maplibre.compose.offline.OfflineStorageState
import org.maplibre.compose.offline.offlineStorage
import org.maplibre.compose.resource.MapRequestInterceptor
import org.maplibre.compose.util.ExperimentalMaplibreComposeApi
import org.maplibre.spatialk.geojson.BoundingBox

@OptIn(ExperimentalMaplibreComposeApi::class)
class MapaSinConexionAndroid(context: Context, version: String) : MapaSinConexion {
    private val app = context.applicationContext
    private val preferencias = app.getSharedPreferences("mapa-sin-conexion", Context.MODE_PRIVATE)
    private val directorio = app.noBackupFilesDir
    private val base = Path(directorio.resolve("maplibre.db").absolutePath)
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val red = app.getSystemService(ConnectivityManager::class.java)
    private val transporte = TransporteMapaAndroid(version, ::hayEspacio, ::hayWifi)
    private val configuracion = MutableStateFlow(EstilosMapa(
        preferencias.getString("estilos", null) ?: EstilosMapa.PREDETERMINADA
    ))
    override val estilos = configuracion.asStateFlow()
    private val actual = MutableStateFlow(EstadoMapaOffline(estimacion = estimarMapa(
        zoomMaximo = preferencias.getInt("recorte", preferencias.getInt("zoom", 15))
    )))
    override val estado = actual.asStateFlow()
    private var operacion: Job? = null
    private var presupuesto = cargarPresupuesto()
    private var paquetes = emptyList<OfflinePack>()
    private var recortar = preferencias.contains("recorte")

    private val almacenamiento by lazy {
        val hilo = HandlerThread("Mapa sin conexión").apply { start() }
        createMapRuntime {
            mainDispatcher = Handler(hilo.looper).asCoroutineDispatcher()
            cacheFile = base
            // Una petición rezagada nunca vuelve al transporte HTTP nativo.
            requestInterceptor = MapRequestInterceptor(rewriteUrl = { solicitud ->
                "$PREFIJO_RED_OFFLINE${solicitud.url}"
            })
            resourceProvider = transporte.proveedor
        }.offlineStorage
    }

    init {
        DefaultMapRuntime.configure { cacheFile = base }
        alcance.launch {
            try {
                almacenamiento.state.collectLatest { almacenamientoActual ->
                    when (almacenamientoActual) {
                        is OfflineStorageState.Ready -> {
                            paquetes = almacenamientoActual.packs.filter { it.metadata.value?.decodeToString() == MARCA }
                            if (paquetes.isEmpty()) actualizar()
                            else combine(paquetes.map { it.downloadProgress }) { Unit }.collect { actualizar() }
                        }
                        is OfflineStorageState.Failed -> errorMapa("No se pudo abrir el almacenamiento del mapa.")
                        else -> Unit
                    }
                }
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (_: Exception) {
                errorMapa("No se pudo abrir el almacenamiento del mapa.")
            }
        }
    }

    override fun hayWifi(): Boolean =
        red.getNetworkCapabilities(red.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

    private fun hayEspacio() = directorio.usableSpace >= 5_000_000

    override fun iniciar(permitirSinWifi: Boolean) {
        if (operacion?.isActive == true || actual.value.fase == FaseMapaOffline.CARGANDO) return
        val capacidades = red.getNetworkCapabilities(red.activeNetwork)
        if (capacidades?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true) {
            errorMapa("No hay conexión a internet. Conéctate e inténtalo de nuevo.")
            return
        }
        if (!permitirSinWifi && !hayWifi()) {
            errorMapa("No hay Wi-Fi. Confirma antes de usar otra conexión.")
            return
        }
        if (directorio.usableSpace < actual.value.estimacion.bytes + 5_000_000) {
            errorMapa(ERROR_ESPACIO_MAPA)
            return
        }
        operacion = alcance.launch {
            actual.value = actual.value.copy(fase = FaseMapaOffline.DESCARGANDO, mensaje = null)
            try {
                if (recortar) {
                    eliminarPaquetes()
                    preferencias.edit().putInt("zoom", actual.value.estimacion.zoomMaximo).apply()
                    reiniciarPresupuesto()
                }
                val descarga = DescargaActiva(presupuesto, permitirSinWifi)
                transporte.activa.value = descarga
                try {
                    descargarEstilosEnOrden(urls()) { descargar(it) }
                    preferencias.edit().putLong("fecha", Clock.System.now().toEpochMilliseconds()).apply()
                    actualizar(FaseMapaOffline.LISTO)
                } finally {
                    transporte.activa.value = null
                    withContext(NonCancellable) { descarga.red.detener() }
                }
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (error: Exception) {
                if (error.message == ERROR_LIMITE_MAPA && actual.value.estimacion.zoomMaximo > ZoomMinimoIca) {
                    recortar = true
                    val menor = estimarMapa(zoomMaximo = actual.value.estimacion.zoomMaximo - 1)
                    preferencias.edit().putInt("recorte", menor.zoomMaximo).apply()
                    actual.value = actual.value.copy(estimacion = menor)
                    errorMapa("El mapa supera el límite. Reintenta para descargarlo con menos zoom.")
                } else errorMapa(
                    if (!hayEspacio()) ERROR_ESPACIO_MAPA
                    else (error as? ErrorDescargaMapa)?.message ?: "No se pudo guardar el mapa. Vuelve a intentarlo."
                )
            }
        }
    }

    private suspend fun descargar(estilo: String) {
        val existente = paquetes.firstOrNull { it.definition.styleUrl == estilo }
        if (existente?.completo() == true) return
        val paquete = existente ?: almacenamiento.create(
            OfflinePackDefinition.TilePyramid(
                styleUrl = estilo,
                bounds = with(RecuadroIca) { BoundingBox(west = oeste, south = sur, east = este, north = norte) },
                pixelRatio = app.resources.displayMetrics.density,
                minZoom = ZoomMinimoIca.toDouble(),
                maxZoom = actual.value.estimacion.zoomMaximo.toDouble()
            ),
            metadata = MARCA.encodeToByteArray()
        )
        val anterior = paquete.downloadProgress.value
        almacenamiento.resume(paquete)
        try {
            val resultado = withTimeoutOrNull(180_000) {
                paquete.downloadProgress.dropWhile { it === anterior }.first {
                    it is DownloadProgress.Error || it is DownloadProgress.TileLimitExceeded ||
                        (it as? DownloadProgress.Healthy)?.status == DownloadStatus.Complete
                }
            }
            when (resultado) {
                is DownloadProgress.Error -> throw ErrorDescargaMapa(resultado.message)
                is DownloadProgress.TileLimitExceeded -> throw ErrorDescargaMapa(ERROR_LIMITE_MAPA)
                null -> throw ErrorDescargaMapa("La descarga no terminó a tiempo. Revisa la conexión y reintenta.")
                else -> Unit
            }
        } finally {
            almacenamiento.pause(paquete)
        }
    }

    override fun pausar() = detener(borrar = false)

    override fun borrar() = detener(borrar = true)

    private fun detener(borrar: Boolean) {
        if (actual.value.fase == FaseMapaOffline.DETENIENDO) return
        val anterior = operacion
        actual.value = actual.value.copy(fase = FaseMapaOffline.DETENIENDO, mensaje = null)
        operacion = alcance.launch {
            anterior?.cancelAndJoin()
            if (borrar) {
                try {
                    eliminarPaquetes()
                    reiniciarPresupuesto()
                    actual.value = actual.value.copy(estimacion = estimarMapa(
                        zoomMaximo = preferencias.getInt("zoom", 15)
                    ))
                    actualizar(FaseMapaOffline.DISPONIBLE)
                } catch (cancelacion: CancellationException) {
                    throw cancelacion
                } catch (_: Exception) {
                    errorMapa("No se pudo borrar la descarga. Vuelve a intentarlo.")
                }
            } else actualizar(FaseMapaOffline.PAUSADO)
        }
    }

    private suspend fun eliminarPaquetes() {
        val existentes = almacenamiento.state.first { it !is OfflineStorageState.Loading }
        check(existentes is OfflineStorageState.Ready)
        existentes.packs.filter { it.metadata.value?.decodeToString() == MARCA }.forEach { almacenamiento.delete(it) }
        preferencias.edit().remove("fecha").apply()
        paquetes = emptyList()
    }

    override fun configurarEstilos(base: String): Boolean {
        val limpio = base.trim().trimEnd('/').ifEmpty { EstilosMapa.PREDETERMINADA }
        val url = runCatching { Url(limpio) }.getOrNull() ?: return false
        if (!limpio.startsWith("https://") || url.host.isBlank() || url.user != null || url.password != null ||
            '?' in limpio || '#' in limpio || limpio.any(Char::isWhitespace) ||
            operacion?.isActive == true || paquetes.isNotEmpty()
        ) return false
        preferencias.edit().putString("estilos", limpio).apply()
        configuracion.value = EstilosMapa(limpio)
        return true
    }

    private fun actualizar(forzar: FaseMapaOffline? = null) {
        val anterior = actual.value
        val (claro, oscuro) = urls().map { estilo -> paquetes.any { it.definition.styleUrl == estilo && it.completo() } }
        val progresos = paquetes.mapNotNull { it.downloadProgress.value as? DownloadProgress.Healthy }
        val fase = forzar ?: when {
            anterior.fase in listOf(FaseMapaOffline.DESCARGANDO, FaseMapaOffline.DETENIENDO, FaseMapaOffline.ERROR) -> anterior.fase
            claro && oscuro -> FaseMapaOffline.LISTO
            paquetes.isNotEmpty() -> FaseMapaOffline.PAUSADO
            else -> FaseMapaOffline.DISPONIBLE
        }
        val activo = progresos.firstOrNull { it.status == DownloadStatus.Downloading }
        actual.value = anterior.copy(
            fase = fase,
            claroListo = claro,
            oscuroListo = oscuro,
            hayPaquetes = paquetes.isNotEmpty(),
            teselas = progresos.sumOf { it.completedTileCount },
            bytes = progresos.sumOf { it.completedResourceBytes },
            fechaMs = preferencias.getLong("fecha", 0).takeIf { it > 0 },
            progreso = activo?.takeIf { it.isRequiredResourceCountPrecise && it.requiredResourceCount > 0 }
                ?.let { ((progresos.count { p -> p.status == DownloadStatus.Complete } +
                    it.completedResourceCount.toFloat() / it.requiredResourceCount) / 2).coerceIn(0f, 1f) }
        )
    }

    private fun urls() = with(estilos.value) { listOf(offline(false), offline(true)) }

    private fun cargarPresupuesto() = PresupuestoMapaOffline(
        teselasIniciales = preferencias.getInt("teselasSolicitadas", 0),
        bytesIniciales = preferencias.getLong("bytesReservados", 0),
        guardar = { teselas, bytes ->
            // Registrar antes de admitir la petición/lectura permite retomar tras un cierre.
            check(preferencias.edit().putInt("teselasSolicitadas", teselas)
                .putLong("bytesReservados", bytes).commit()) { ERROR_ESPACIO_MAPA }
        }
    )

    private fun reiniciarPresupuesto() {
        preferencias.edit().remove("teselasSolicitadas").remove("bytesReservados").remove("recorte").apply()
        presupuesto = cargarPresupuesto()
        recortar = false
    }

    private fun OfflinePack.completo() =
        (downloadProgress.value as? DownloadProgress.Healthy)?.status == DownloadStatus.Complete

    private fun errorMapa(mensaje: String) {
        actualizar(FaseMapaOffline.ERROR)
        actual.value = actual.value.copy(mensaje = mensaje)
    }

    private companion object {
        const val MARCA = "ruvi-ica-v1"
    }
}

private class ErrorDescargaMapa(message: String) : Exception(message)
