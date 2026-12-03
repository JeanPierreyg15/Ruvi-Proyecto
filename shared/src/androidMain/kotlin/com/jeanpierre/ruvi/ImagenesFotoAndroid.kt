package com.jeanpierre.ruvi

import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.jeanpierre.ruvi.ui.ImagenesFoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.uuid.Uuid

class ImagenesFotoAndroid(contexto: Context) : ImagenesFoto {
    private val directorio = File(contexto.cacheDir, "fotos-lineas")
    private val bloqueo = Mutex()

    override suspend fun miniatura(jpeg: ByteArray) = withContext(Dispatchers.IO) { decodificar(jpeg) }

    override suspend fun miniaturaEnCache(id: String, cargar: suspend () -> ByteArray?) = withContext(Dispatchers.IO) {
        val archivo = File(directorio, "${Uuid.parse(id)}.jpg")
        val jpeg = bloqueo.withLock {
            if (archivo.isFile) {
                archivo.setLastModified(System.currentTimeMillis())
                try { archivo.readBytes() } catch (_: IOException) { null }
            } else null
        }
        jpeg?.let(::decodificar)?.let { return@withContext it }
        val descargada = cargar() ?: return@withContext null
        val imagen = decodificar(descargada) ?: return@withContext null
        bloqueo.withLock {
            directorio.mkdirs()
            val atomico = AtomicFile(archivo)
            try {
                val salida = atomico.startWrite()
                try {
                    salida.write(descargada)
                    atomico.finishWrite(salida)
                } catch (error: IOException) {
                    atomico.failWrite(salida)
                    throw error
                }
                var acumulado = 0L
                directorio.listFiles()?.filter { it.extension == "jpg" }?.sortedByDescending { it.lastModified() }
                    ?.forEach {
                        acumulado += it.length()
                        if (acumulado > 24_000_000L) it.delete()
                    }
            } catch (_: IOException) {
                // Un fallo de caché no impide mostrar la miniatura descargada.
            }
        }
        imagen
    }

    private fun decodificar(jpeg: ByteArray): ImageBitmap? {
        val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opciones)
        if (opciones.outWidth <= 0 || opciones.outHeight <= 0) return null
        val lado = maxOf(opciones.outWidth, opciones.outHeight)
        opciones.inJustDecodeBounds = false
        opciones.inSampleSize = 1
        while (lado / opciones.inSampleSize > 480) opciones.inSampleSize *= 2
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opciones)?.asImageBitmap()
    }
}
