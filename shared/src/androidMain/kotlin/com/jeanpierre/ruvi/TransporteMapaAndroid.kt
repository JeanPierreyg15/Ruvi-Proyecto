package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.FalloRedMapa
import com.jeanpierre.ruvi.domain.EstilosMapa
import com.jeanpierre.ruvi.domain.LimiteMapaOffline
import com.jeanpierre.ruvi.domain.PresupuestoMapaOffline
import com.jeanpierre.ruvi.domain.SesionRedMapaOffline
import com.jeanpierre.ruvi.domain.reintentarMapa
import com.jeanpierre.ruvi.ui.ARCHIVO_ESTILO_OSCURO
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.maplibre.compose.resource.MapResourceError
import org.maplibre.compose.resource.MapResourceKind
import org.maplibre.compose.resource.MapResourceLoad
import org.maplibre.compose.resource.MapResourceLoadRequest
import org.maplibre.compose.resource.MapResourceProvider
import ruvi.shared.generated.resources.Res

internal const val PREFIJO_RED_OFFLINE = "ruvi-offline:"
internal const val ERROR_LIMITE_MAPA = "La descarga alcanzó el límite de OpenFreeMap."
internal const val ERROR_ESPACIO_MAPA = "No hay suficiente espacio para guardar el mapa."
private const val ERROR_WIFI_MAPA = "Se perdió el Wi-Fi. Vuelve a conectarte o confirma el uso de datos."

internal class TransporteMapaAndroid(
    version: String,
    private val hayEspacio: () -> Boolean,
    private val hayWifi: () -> Boolean
) {
    private val http = HttpClient(OkHttp) {
        followRedirects = false
        expectSuccess = false
        engine { config { retryOnConnectionFailure(false) } }
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 25_000
        }
    }
    private val identificador = "Ruvi/$version"
    private val reintentarDesde = AtomicLong(0)
    val activa = MutableStateFlow<DescargaActiva?>(null)

    val proveedor = MapResourceProvider(
        accepts = { activa.value != null && it.url.startsWith(PREFIJO_RED_OFFLINE) },
        load = ::cargar
    )

    private suspend fun cargar(recurso: MapResourceLoadRequest): MapResourceLoad {
        val descarga = activa.value
        val url = recurso.url.removePrefix(PREFIJO_RED_OFFLINE)
        if (descarga == null || recurso.usage != MapResourceLoadRequest.Usage.Offline ||
            !url.startsWith("https://") || recurso.loadingMethod == MapResourceLoadRequest.LoadingMethod.CacheOnly
        ) return fallo("Solicitud de descarga no disponible.")

        if (recurso.kind == MapResourceKind.Style && url == EstilosMapa().offline(oscuro = true)) {
            return MapResourceLoad.Bytes(adaptarEstilo(Res.readBytes(ARCHIVO_ESTILO_OSCURO)))
        }
        // El motor pide todos los rangos Unicode. Se conservan letras usadas en Ica,
        // marcas diacríticas, puntuación y símbolos habituales, en URLs exclusivas del pack.
        if (recurso.kind == MapResourceKind.Glyphs && "ruvi-ica=1" in url) {
            val rango = url.substringBefore('?').substringAfterLast('/').substringBefore('-').toIntOrNull()
            if (rango != null && rango !in RangosGlifosIca) return MapResourceLoad.NoContent()
        }
        return try {
            descarga.red.peticion {
                reintentarMapa {
                    if (!descarga.permitirSinWifi && !hayWifi()) throw ErrorWifiMapa()
                    val espera = reintentarDesde.get() - Clock.System.now().toEpochMilliseconds()
                    if (espera > 0) throw FalloRedMapa(espera)
                    if (!hayEspacio()) throw ErrorEspacioMapa()
                    if (recurso.kind == MapResourceKind.Tile) descarga.presupuesto.pedirTesela()
                    obtener(url, recurso, descarga.presupuesto)
                }
            }
        } catch (_: LimiteMapaOffline) {
            fallo(ERROR_LIMITE_MAPA)
        } catch (_: ErrorEspacioMapa) {
            fallo(ERROR_ESPACIO_MAPA)
        } catch (_: ErrorWifiMapa) {
            fallo(ERROR_WIFI_MAPA)
        } catch (error: FalloRedMapa) {
            fallo(if (error.esperarMs > 0) "El servidor pide esperar antes de volver a intentar."
            else "No se pudo descargar el mapa. Revisa tu conexión e inténtalo de nuevo.")
        }
    }

    private suspend fun obtener(
        url: String,
        recurso: MapResourceLoadRequest,
        presupuesto: PresupuestoMapaOffline
    ): MapResourceLoad = try {
        http.prepareGet(url) {
            header(HttpHeaders.UserAgent, identificador)
            header(HttpHeaders.AcceptEncoding, "identity")
            recurso.priorEtag?.let { header(HttpHeaders.IfNoneMatch, it) }
            recurso.priorModified?.let {
                header(HttpHeaders.IfModifiedSince, DateTimeFormatter.RFC_1123_DATE_TIME.format(
                    java.time.Instant.ofEpochMilli(it.toEpochMilliseconds()).atZone(java.time.ZoneOffset.UTC)
                ))
            }
            recurso.range?.let { header(HttpHeaders.Range, "bytes=${it.first}-${it.last}") }
        }.execute { respuesta ->
            val codigo = respuesta.status.value
            val cabeceras = respuesta.headers
            val cache = cabeceras[HttpHeaders.CacheControl].orEmpty()
            val edad = cabeceras[HttpHeaders.Age]?.toLongOrNull() ?: 0
            val maxEdad = cache.split(',').firstNotNullOfOrNull {
                it.trim().removePrefix("max-age=").takeIf { valor -> it.trim().startsWith("max-age=") }?.toLongOrNull()
            }
            val vence = maxEdad?.let { segundos ->
                Instant.fromEpochMilliseconds(Clock.System.now().toEpochMilliseconds() +
                    (segundos - edad).coerceIn(0, 31_536_000) * 1_000)
            } ?: fechaHttp(cabeceras[HttpHeaders.Expires])
            val modificado = fechaHttp(cabeceras[HttpHeaders.LastModified])
            when {
                codigo == 429 || codigo in 500..599 -> {
                    val ahora = Clock.System.now().toEpochMilliseconds()
                    val retryAfter = cabeceras[HttpHeaders.RetryAfter]
                    val espera = retryAfter?.toLongOrNull()?.coerceIn(0, 31_536_000)?.times(1_000)
                        ?: fechaHttp(retryAfter)?.let { (it.toEpochMilliseconds() - ahora).coerceAtLeast(0) }
                        ?: if (codigo == 429) 1_000 else 0
                    reintentarDesde.accumulateAndGet(ahora + espera, ::maxOf)
                    throw FalloRedMapa(espera)
                }
                codigo == 304 -> MapResourceLoad.NotModified(modificado, vence)
                codigo == 204 || (codigo == 404 && recurso.kind == MapResourceKind.Tile) ->
                    MapResourceLoad.NoContent(modificado, vence)
                codigo == 200 || codigo == 206 -> {
                    if (recurso.range != null && codigo != 206) return@execute fallo("El servidor no aceptó el rango solicitado.")
                    val canal = respuesta.bodyAsChannel()
                    val temporal = ByteArray(8192)
                    val salida = ByteArrayOutputStream()
                    val longitud = cabeceras[HttpHeaders.ContentLength]?.toLongOrNull()?.takeIf { it >= 0 }
                    if (longitud != null) presupuesto.consumirBytes(longitud)
                    while (true) {
                        val leidos = if (longitud != null) {
                            val restantes = longitud - salida.size()
                            if (restantes == 0L) break
                            canal.readAvailable(temporal, 0, minOf(restantes, temporal.size.toLong()).toInt())
                        } else {
                            presupuesto.leerBytes(temporal.size) { maximo ->
                                canal.readAvailable(temporal, 0, maximo)
                            }
                        }
                        if (leidos < 0) break
                        salida.write(temporal, 0, leidos)
                    }
                    if (longitud != null && salida.size().toLong() != longitud) throw FalloRedMapa()
                    val bytes = salida.toByteArray()
                    val contenido = if (recurso.kind == MapResourceKind.Style) adaptarEstilo(bytes) else bytes
                    MapResourceLoad.Bytes(contenido, cabeceras[HttpHeaders.ETag],
                        cache.contains("must-revalidate") || cache.contains("no-cache"), modificado, vence)
                }
                else -> fallo("El servidor del mapa devolvió HTTP $codigo.")
            }
        }
    } catch (_: IOException) {
        throw FalloRedMapa()
    }

    private fun fallo(mensaje: String) = MapResourceLoad.Failed(MapResourceError.Other, mensaje)

    private fun adaptarEstilo(bytes: ByteArray): ByteArray {
        val estilo = Json.parseToJsonElement(bytes.decodeToString()) as JsonObject
        val glifos = (estilo["glyphs"] as? JsonPrimitive)?.contentOrNull ?: return bytes
        val separador = if ('?' in glifos) "&" else "?"
        return JsonObject(estilo + ("glyphs" to JsonPrimitive("${glifos}${separador}ruvi-ica=1")))
            .toString().encodeToByteArray()
    }

    private fun fechaHttp(valor: String?): Instant? = try {
        valor?.let { Instant.fromEpochMilliseconds(ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()) }
    } catch (_: DateTimeParseException) {
        null
    }

    private companion object {
        val RangosGlifosIca = setOf(0, 256, 512, 768, 7680, 8192, 8448, 8704, 9728)
    }
}

internal class DescargaActiva(val presupuesto: PresupuestoMapaOffline, val permitirSinWifi: Boolean) {
    val red = SesionRedMapaOffline()
}

private class ErrorEspacioMapa : Exception()
private class ErrorWifiMapa : Exception()
