package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.ModeracionPendiente
import com.jeanpierre.ruvi.domain.CandidataFusion
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.RevisionPendiente
import io.github.jan.supabase.postgrest.Postgrest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal interface FuenteModeracion {
    suspend fun enviar(solicitud: ModeracionPendiente)
    suspend fun lineaActual(id: String): Linea?
    suspend fun candidatas(id: String): List<CandidataFusion>
    suspend fun esAdmin(): Boolean
    suspend fun pendientes(despues: String?): List<RevisionPendiente>
}

internal class FuenteModeracionSupabase(private val remoto: Postgrest) : FuenteModeracion {
    override suspend fun enviar(solicitud: ModeracionPendiente) {
        val fusion = solicitud.tipo == "fusion"
        remoto.rpc(if (fusion) "proponer_fusion" else "enviar_reporte", buildJsonObject {
            put("p_id", solicitud.id)
            put("p_usuario_id", solicitud.usuario_id)
            if (fusion) {
                put("p_origen", solicitud.linea_id)
                put("p_destino", solicitud.objetivo_id)
            } else {
                put("p_linea_id", solicitud.linea_id)
                put("p_objetivo_id", solicitud.objetivo_id)
                put("p_tipo", solicitud.tipo)
                put("p_motivo", solicitud.motivo)
                put("p_comentario", solicitud.comentario)
            }
        })
    }

    override suspend fun lineaActual(id: String): Linea? = remoto.leerLineaPrincipal(id)

    override suspend fun candidatas(id: String): List<CandidataFusion> =
        filas("candidatas_de_fusion", buildJsonObject { put("p_linea_id", id) }).map {
            CandidataFusion(it.texto("id"), it.texto("nombre"), it.getValue("distancia_m").jsonPrimitive.double,
                leerCoordenadas(it.getValue("geom").jsonObject.getValue("coordinates").jsonArray))
        }

    override suspend fun esAdmin() = Json.parseToJsonElement(remoto.rpc("es_admin_ruvi").data).jsonPrimitive.boolean

    override suspend fun pendientes(despues: String?): List<RevisionPendiente> =
        filas("admin_pendientes", buildJsonObject {
            if (despues == null) put("p_despues", JsonNull) else put("p_despues", despues)
        }).map {
            RevisionPendiente(it.texto("id"), it.texto("clase"), it.texto("linea"),
                it.getValue("destino").jsonPrimitive.contentOrNull, it.getValue("motivo").jsonPrimitive.contentOrNull,
                it.getValue("comentario").jsonPrimitive.contentOrNull)
        }

    private suspend fun filas(funcion: String, datos: JsonObject): List<JsonObject> =
        Json.parseToJsonElement(remoto.rpc(funcion, datos).data).jsonArray.map { it.jsonObject }

    private fun JsonObject.texto(clave: String) = getValue(clave).jsonPrimitive.content
}

internal suspend fun Postgrest.leerLineaPrincipal(id: String): Linea? {
    val respuesta = rpc("catalogo_de_linea", buildJsonObject { put("p_linea_id", id) })
    return Json.parseToJsonElement(respuesta.data).jsonArray.singleOrNull()?.jsonObject?.let {
        Linea(it.getValue("id").jsonPrimitive.content, it.getValue("nombre").jsonPrimitive.content,
            it.getValue("tipo").jsonPrimitive.content, it.getValue("tarifa").jsonPrimitive.double)
    }
}
