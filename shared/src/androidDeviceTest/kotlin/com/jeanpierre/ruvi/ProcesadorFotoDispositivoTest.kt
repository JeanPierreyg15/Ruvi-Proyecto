package com.jeanpierre.ruvi

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.jeanpierre.ruvi.domain.EntradaFoto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class ProcesadorFotoDispositivoTest {
    @Test
    fun eliminaGpsYReduceElJpegEnAndroid() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val procesador = ProcesadorFotoAndroid(contexto)
        val entrada = File.createTempFile("foto-con-exif", ".jpg", contexto.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(1800, 1200, Bitmap.Config.ARGB_8888)
            entrada.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            bitmap.recycle()
            ExifInterface(entrada.path).apply {
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "14/1,4/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "S")
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }
            val salida = procesador.procesar(EntradaFoto(Uri.fromFile(entrada).toString()))
            comprobarJpeg(salida)
            val imagen = BitmapFactory.decodeByteArray(salida, 0, salida.size)
            assertTrue(imagen.height > imagen.width)
            imagen.recycle()
        } finally {
            entrada.delete()
        }

        // El conjunto opcional de fotos de prueba queda fuera del repositorio.
        if (InstrumentationRegistry.getArguments().getString("medirFotos") == "true") {
            val muestras = File(contexto.filesDir, "muestras-foto").listFiles().orEmpty().sortedBy { it.name }
            assertTrue(muestras.isNotEmpty())
            val tamanos = muestras.map { archivo ->
                val salida = procesador.procesar(EntradaFoto(Uri.fromFile(archivo).toString()))
                comprobarJpeg(salida)
                salida.size
            }
            Log.i("RuviMuestrasFoto", "${tamanos.size} JPEG: $tamanos bytes; media=${tamanos.average()} bytes")
        }
    }

    private fun comprobarJpeg(salida: ByteArray) {
        assertTrue(salida.size in 1 until 300_000)
        val exif = ExifInterface(ByteArrayInputStream(salida))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        val dimensiones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(salida, 0, salida.size, dimensiones)
        assertTrue(maxOf(dimensiones.outWidth, dimensiones.outHeight) in 1..1280)
    }
}
