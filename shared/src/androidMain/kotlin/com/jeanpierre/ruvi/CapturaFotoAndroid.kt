package com.jeanpierre.ruvi

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.jeanpierre.ruvi.domain.CapturaFoto
import com.jeanpierre.ruvi.domain.EntradaFoto
import com.jeanpierre.ruvi.domain.SelectorFoto
import java.io.File
import java.io.IOException

class CapturaFotoAndroid : CapturaFoto {
    @Composable
    override fun preparar(alRecibir: (EntradaFoto) -> Unit, alFallar: (String) -> Unit): SelectorFoto {
        val contexto = LocalContext.current
        var destino by rememberSaveable { mutableStateOf<String?>(null) }
        val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) alRecibir(EntradaFoto(uri.toString()))
        }
        val contratoCamara = remember {
            object : ActivityResultContracts.TakePicture() {
                override fun createIntent(context: Context, input: Uri): Intent =
                    super.createIntent(context, input)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
        }
        val camara = rememberLauncherForActivityResult(contratoCamara) { guardada ->
            val referencia = destino
            destino = null
            if (referencia != null) {
                if (guardada) alRecibir(EntradaFoto(referencia, temporal = true))
                else contexto.contentResolver.delete(Uri.parse(referencia), null, null)
            }
        }
        return object : SelectorFoto {
            override fun abrirGaleria() {
                try {
                    galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (_: ActivityNotFoundException) {
                    alFallar("No se encontró un selector de fotos.")
                }
            }

            override fun abrirCamara() {
                if (destino != null) return
                val carpeta = File(contexto.cacheDir, "capturas-linea")
                val archivo = try {
                    carpeta.mkdirs()
                    carpeta.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }
                        ?.forEach { it.delete() }
                    File.createTempFile("foto-", ".jpg", carpeta)
                } catch (_: IOException) {
                    alFallar("No se pudo preparar el archivo para la cámara.")
                    return
                }
                val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.fotos", archivo)
                destino = uri.toString()
                try {
                    camara.launch(uri)
                } catch (_: ActivityNotFoundException) {
                    destino = null
                    archivo.delete()
                    alFallar("No se encontró una app de cámara.")
                }
            }
        }
    }
}
