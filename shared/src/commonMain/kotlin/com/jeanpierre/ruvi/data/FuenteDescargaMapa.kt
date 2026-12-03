package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.Sentido
import com.jeanpierre.ruvi.domain.VigenciaLinea
import com.jeanpierre.ruvi.domain.ZonaMapa
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal data class TrazaBorrada(val id: String, val orden: Long)

internal interface FuenteDescargaMapa {
    suspend fun trazas(zona: ZonaMapa, cuenta: String?, despues: String?, limite: Int): List<RutaRemota>
    suspend fun borrados(desde: Long, limite: Int): List<TrazaBorrada>
    suspend fun vigencias(lineas: List<String>): Map<String, VigenciaLinea> = emptyMap()
    suspend fun trazasDeLinea(linea: Linea, despues: String?, limite: Int): List<RutaRemota> = emptyList()
    suspend fun lineaActual(linea: Linea): Linea = linea
}

internal class FuenteDescargaSupabase(private val remoto: Postgrest) : FuenteDescargaMapa {
    override suspend fun lineaActual(linea: Linea): Linea = try {
        remoto.leerLineaPrincipal(linea.id) ?: linea
    } catch (error: PostgrestRestException) {
        // El detalle de C1 sigue funcionando mientras la migración de C2 no esté aplicada.
        if (error.code != "PGRST202") throw error
        linea
    }
    override suspend fun vigencias(lineas: List<String>): Map<String, VigenciaLinea> = remoto.leerVigencias(lineas)

    override suspend fun trazasDeLinea(linea: Linea, despues: String?, limite: Int): List<RutaRemota> {
        val resultado = remoto.rpc("trazas_de_linea", buildJsonObject {
            put("p_linea_id", linea.id)
            put("p_despues", despues?.let(::JsonPrimitive) ?: JsonNull)
            put("p_maximo", limite)
        })
        return Json.parseToJsonElement(resultado.data).jsonArray.map {
            val fila = it.jsonObject
            RutaRemota(fila.getValue("id").jsonPrimitive.content, linea,
                fila.getValue("distancia_m").jsonPrimitive.double, leerGeometria(fila.getValue("geom")),
                propiaDe = null, sentido = Sentido.desde(fila.getValue("sentido").jsonPrimitive.contentOrNull))
        }
    }

    override suspend fun trazas(zona: ZonaMapa, cuenta: String?, despues: String?, limite: Int): List<RutaRemota> {
        val (oeste, sur, este, norte) = zona.recuadro
        val resultado = remoto.rpc("trazas_en_recuadro", buildJsonObject {
            put("oeste", oeste)
            put("sur", sur)
            put("este", este)
            put("norte", norte)
            put("tolerancia", zona.tolerancia)
            put("maximo", limite)
            put("despues", despues?.let(::JsonPrimitive) ?: JsonNull)
            put("cuenta", cuenta?.let(::JsonPrimitive) ?: JsonNull)
        })
        return Json.parseToJsonElement(resultado.data).jsonArray.map {
            val fila = it.jsonObject
            val linea = Linea(
                fila.getValue("linea_id").jsonPrimitive.content,
                fila.getValue("nombre").jsonPrimitive.content,
                fila.getValue("tipo").jsonPrimitive.content,
                fila.getValue("tarifa").jsonPrimitive.double
            )
            RutaRemota(
                fila.getValue("id").jsonPrimitive.content, linea,
                fila.getValue("distancia_m").jsonPrimitive.double,
                leerGeometria(fila.getValue("geom")),
                cuenta.takeIf { fila.getValue("es_tuya").jsonPrimitive.boolean }
            )
        }
    }

    override suspend fun borrados(desde: Long, limite: Int): List<TrazaBorrada> {
        val resultado = remoto.from("trazas_borradas").select(Columns.list("orden", "traza_id")) {
            filter { gt("orden", desde) }
            order("orden", Order.ASCENDING)
            limit(limite.toLong())
        }
        return Json.parseToJsonElement(resultado.data).jsonArray.map {
            val fila = it.jsonObject
            TrazaBorrada(fila.getValue("traza_id").jsonPrimitive.content, fila.getValue("orden").jsonPrimitive.long)
        }
    }
}

private fun leerGeometria(elemento: kotlinx.serialization.json.JsonElement): List<PuntoGps> {
    val geom = elemento.jsonObject
    check(geom.getValue("type").jsonPrimitive.content == "LineString")
    return leerCoordenadas(geom.getValue("coordinates").jsonArray)
}

internal fun leerCoordenadas(coordenadas: JsonArray): List<PuntoGps> {
    require(coordenadas.size >= 2)
    return coordenadas.map {
        val (lon, lat) = it.jsonArray
        PuntoGps(lat.jsonPrimitive.double, lon.jsonPrimitive.double, tiempoMs = 0)
    }
}
