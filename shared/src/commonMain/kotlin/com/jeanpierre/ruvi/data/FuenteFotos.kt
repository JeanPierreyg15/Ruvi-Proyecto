package com.jeanpierre.ruvi.data

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.StorageRestException
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal data class FotoRemota(val id: String, val usuario: String) {
    val ruta: String get() = "$usuario/$id.jpg"
}

internal interface FuenteFotos {
    suspend fun subir(foto: FotoRemota, linea: String, jpeg: ByteArray)
    suspend fun borrar(foto: FotoRemota)
    suspend fun listar(linea: String): List<FotoRemota>
    suspend fun descargar(foto: FotoRemota): ByteArray
}

internal class FuenteFotosSupabase(private val cliente: SupabaseClient) : FuenteFotos {
    private val bucket = cliente.storage.from("fotos-lineas")
    private val tabla = cliente.postgrest.from("fotos_linea")

    override suspend fun subir(foto: FotoRemota, linea: String, jpeg: ByteArray) {
        comprobarCuenta(foto)
        tabla.upsert(JsonArray(listOf(buildJsonObject {
            put("id", foto.id)
            put("linea_id", linea)
            put("usuario_id", foto.usuario)
        }))) { ignoreDuplicates = true }
        comprobarCuenta(foto)
        bucket.upload(foto.ruta, jpeg) {
            upsert = true
            contentType = ContentType.Image.JPEG
        }
        comprobarCuenta(foto)
        val confirmada = tabla.update(buildJsonObject { put("publicada", true) }) {
            select(Columns.list("id"))
            filter { eq("id", foto.id); eq("usuario_id", foto.usuario) }
        }
        check(Json.parseToJsonElement(confirmada.data).jsonArray.size == 1)
        comprobarCuenta(foto)
    }

    override suspend fun borrar(foto: FotoRemota) {
        comprobarCuenta(foto)
        try {
            bucket.delete(foto.ruta)
        } catch (error: StorageRestException) {
            if (error.statusCode != 404) throw error
        }
        comprobarCuenta(foto)
        tabla.delete { filter { eq("id", foto.id); eq("usuario_id", foto.usuario) } }
        val restante = tabla.select(Columns.list("id")) {
            filter { eq("id", foto.id); eq("usuario_id", foto.usuario) }
        }
        check(Json.parseToJsonElement(restante.data).jsonArray.isEmpty())
        comprobarCuenta(foto)
    }

    override suspend fun listar(linea: String): List<FotoRemota> {
        val fotos = mutableListOf<FotoRemota>()
        val limite = 100
        do {
            val cursor = fotos.lastOrNull()?.id
            val respuesta = tabla.select(Columns.list("id", "usuario_id")) {
                filter {
                    eq("linea_id", linea)
                    eq("publicada", true)
                    if (cursor != null) gt("id", cursor)
                }
                order("id", Order.ASCENDING)
                limit(limite.toLong())
            }
            val pagina = Json.parseToJsonElement(respuesta.data).jsonArray
            fotos += pagina.map {
                val fila = it.jsonObject
                FotoRemota(fila.getValue("id").jsonPrimitive.content, fila.getValue("usuario_id").jsonPrimitive.content)
            }
        } while (pagina.size == limite)
        return fotos
    }

    override suspend fun descargar(foto: FotoRemota): ByteArray = bucket.downloadPublic(foto.ruta)

    private fun comprobarCuenta(foto: FotoRemota) {
        check(cliente.auth.currentUserOrNull()?.id == foto.usuario)
    }
}
