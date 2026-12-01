package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.ZonaMapa
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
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
}

internal class FuenteDescargaSupabase(private val remoto: Postgrest) : FuenteDescargaMapa {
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
            val geom = fila.getValue("geom").jsonObject
            check(geom.getValue("type").jsonPrimitive.content == "LineString")
            RutaRemota(
                fila.getValue("id").jsonPrimitive.content, linea,
                fila.getValue("distancia_m").jsonPrimitive.double,
                leerCoordenadas(geom.getValue("coordinates").jsonArray),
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

internal fun leerCoordenadas(coordenadas: JsonArray): List<PuntoGps> {
    require(coordenadas.size >= 2)
    return coordenadas.map {
        val (lon, lat) = it.jsonArray
        PuntoGps(lat.jsonPrimitive.double, lon.jsonPrimitive.double, tiempoMs = 0)
    }
}
