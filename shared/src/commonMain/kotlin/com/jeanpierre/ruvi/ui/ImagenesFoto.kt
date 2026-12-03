package com.jeanpierre.ruvi.ui

import androidx.compose.ui.graphics.ImageBitmap

interface ImagenesFoto {
    suspend fun miniatura(jpeg: ByteArray): ImageBitmap?
    suspend fun miniaturaEnCache(id: String, cargar: suspend () -> ByteArray?): ImageBitmap?
}
