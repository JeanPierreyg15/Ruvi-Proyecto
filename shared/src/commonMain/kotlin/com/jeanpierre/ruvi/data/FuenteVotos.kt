package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.domain.VigenciaLinea
import com.jeanpierre.ruvi.domain.clasificarVigencia
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlin.time.Instant

internal data class VotoConfirmado(val id: String, val vigente: Boolean, val fechaMs: Long)

internal interface FuenteVotos {
    suspend fun votar(id: String, linea: String, cuenta: String, vigente: Boolean): VotoConfirmado
    suspend fun mio(linea: String, cuenta: String): VotoConfirmado?
    suspend fun vigencias(lineas: List<String>): Map<String, VigenciaLinea>
}

internal class FuenteVotosSupabase(private val remoto: Postgrest) : FuenteVotos {
    override suspend fun votar(id: String, linea: String, cuenta: String, vigente: Boolean): VotoConfirmado =
        Json.parseToJsonElement(remoto.rpc("votar_vigencia", buildJsonObject {
            put("p_id", id)
            put("p_linea_id", linea)
            put("p_usuario_id", cuenta)
            put("p_vigente", vigente)
        }).data).jsonArray.single().votoConfirmado()

    override suspend fun mio(linea: String, cuenta: String): VotoConfirmado? {
        val resultado = remoto.from("votos").select(Columns.list("id", "vigente", "creado_en")) {
            filter { eq("linea_id", linea); eq("usuario_id", cuenta) }
        }
        return Json.parseToJsonElement(resultado.data).jsonArray.singleOrNull()?.votoConfirmado()
    }

    override suspend fun vigencias(lineas: List<String>): Map<String, VigenciaLinea> =
        remoto.leerVigencias(lineas)
}

private fun JsonElement.votoConfirmado(): VotoConfirmado = with(jsonObject) {
    VotoConfirmado(
        getValue("id").jsonPrimitive.content, getValue("vigente").jsonPrimitive.boolean,
        Instant.parse(getValue("creado_en").jsonPrimitive.content).toEpochMilliseconds()
    )
}

internal suspend fun Postgrest.leerVigencias(lineas: List<String>): Map<String, VigenciaLinea> =
    lineas.distinct().chunked(100).flatMap { lote ->
        val respuesta = rpc("vigencia_de_lineas", buildJsonObject { put("p_lineas", JsonArray(lote.map(::JsonPrimitive))) })
        Json.parseToJsonElement(respuesta.data).jsonArray.map { elemento ->
            val fila = elemento.jsonObject
            val cantidad = fila.getValue("cantidad").jsonPrimitive.long
            val estado = clasificarVigencia(
                cantidad, fila.getValue("favorables").jsonPrimitive.long,
                fila.getValue("minimo_votos").jsonPrimitive.int, fila.getValue("porcentaje_minimo").jsonPrimitive.int
            )
            check(estado.clave == fila.getValue("estado").jsonPrimitive.content)
            fila.getValue("linea_id").jsonPrimitive.content to VigenciaLinea(
                estado, cantidad,
                fila.getValue("ultimo_voto").jsonPrimitive.contentOrNull?.let { Instant.parse(it).toEpochMilliseconds() },
                fila.getValue("valido_hasta").jsonPrimitive.contentOrNull?.let { Instant.parse(it).toEpochMilliseconds() }
            )
        }
    }.toMap()
