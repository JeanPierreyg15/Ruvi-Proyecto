package com.jeanpierre.ruvi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.jeanpierre.ruvi.domain.CALIDAD_JPEG_FOTO
import com.jeanpierre.ruvi.domain.EntradaFoto
import com.jeanpierre.ruvi.domain.LADO_MAXIMO_FOTO
import com.jeanpierre.ruvi.domain.MAXIMO_BYTES_FOTO
import com.jeanpierre.ruvi.domain.ProcesadorFoto
import com.jeanpierre.ruvi.domain.dimensionesFoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

class ProcesadorFotoAndroid(contexto: Context) : ProcesadorFoto {
    private val medios = contexto.applicationContext.contentResolver

    override suspend fun procesar(entrada: EntradaFoto): ByteArray = withContext(Dispatchers.IO) {
        val uri = Uri.parse(entrada.referencia)
        try {
            val bitmap = if (Build.VERSION.SDK_INT >= 28) {
                // ImageDecoder aplica la orientación y reduce el tamaño durante la decodificación.
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(medios, uri)) { decoder, imagen, _ ->
                    val (ancho, alto) = dimensionesFoto(imagen.size.width, imagen.size.height)
                    decoder.setTargetSize(ancho, alto)
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                decodificarCompatible(uri)
            }
            comprimir(bitmap)
        } finally {
            if (entrada.temporal) medios.delete(uri, null, null)
        }
    }

    private fun decodificarCompatible(uri: Uri): Bitmap {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        medios.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, limites) }
        val (ancho, alto) = dimensionesFoto(limites.outWidth, limites.outHeight)
        val lado = maxOf(limites.outWidth, limites.outHeight)
        var muestra = 1
        while (lado / muestra >= 2 * LADO_MAXIMO_FOTO) muestra *= 2
        val original = checkNotNull(medios.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestra })
        })
        val reducida = Bitmap.createScaledBitmap(original, ancho, alto, true)
        if (reducida !== original) original.recycle()
        val orientacion = try {
            medios.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (_: IOException) {
            null
        }
        val matriz = Matrix().apply {
            when (orientacion) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
            }
        }
        val orientada = Bitmap.createBitmap(reducida, 0, 0, ancho, alto, matriz, true)
        if (orientada !== reducida) reducida.recycle()
        return orientada
    }

    private fun comprimir(original: Bitmap): ByteArray {
        var bitmap = original
        val salida = ByteArrayOutputStream()
        try {
            // El JPEG se genera desde los píxeles; no se copia el EXIF ni el XMP de la entrada.
            while (true) {
                for (calidad in listOf(CALIDAD_JPEG_FOTO, 74, 68)) {
                    salida.reset()
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, calidad, salida))
                    if (salida.size() < MAXIMO_BYTES_FOTO) return salida.toByteArray()
                }
                val lado = (maxOf(bitmap.width, bitmap.height) * 0.8).toInt()
                check(lado > 0)
                val (ancho, alto) = dimensionesFoto(bitmap.width, bitmap.height, lado)
                val reducida = Bitmap.createScaledBitmap(bitmap, ancho, alto, true)
                bitmap.recycle()
                bitmap = reducida
            }
        } finally {
            bitmap.recycle()
        }
    }
}
