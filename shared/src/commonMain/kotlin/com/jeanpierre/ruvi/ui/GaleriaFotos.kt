package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.FotoLinea
import com.jeanpierre.ruvi.data.FotosRepository
import com.jeanpierre.ruvi.data.MAXIMO_FOTOS_POR_LINEA
import com.jeanpierre.ruvi.domain.CapturaFoto
import com.jeanpierre.ruvi.domain.ProcesadorFoto
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconosRuvi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ServiciosFotos(
    val repositorio: FotosRepository, val captura: CapturaFoto,
    val procesador: ProcesadorFoto, val imagenes: ImagenesFoto
) {
    private var borradorId: Pair<String, String?>? = null
    private var adjuntas = mutableStateListOf<ByteArray>()

    internal fun adjuntasDe(ruta: String, cuenta: String?): SnapshotStateList<ByteArray> {
        val id = ruta to cuenta
        if (id != borradorId) {
            adjuntas = mutableStateListOf()
            borradorId = id
        }
        return adjuntas
    }

    internal fun limpiarAdjuntas() {
        adjuntas = mutableStateListOf()
        borradorId = null
    }
}

@Composable
internal fun GaleriaFotos(
    servicios: ServiciosFotos,
    linea: String?,
    cuenta: String?,
    desconectado: Boolean,
    adjuntas: SnapshotStateList<ByteArray>? = null,
    onProcesando: (Boolean) -> Unit = {},
    onReportar: ((String) -> Unit)? = null
) {
    val repositorio = servicios.repositorio
    val consulta = remember(linea, cuenta, repositorio) { linea?.let { repositorio.observar(it, cuenta) } }
    val fotos = consulta?.collectAsState(emptyList())?.value.orEmpty()
    val alcance = rememberCoroutineScope()
    var error by remember(linea, cuenta) { mutableStateOf<String?>(null) }
    var errorCarga by remember(linea) { mutableStateOf(false) }
    var revision by remember(linea) { mutableStateOf(0) }
    var procesando by remember { mutableStateOf(false) }
    var confirmar by remember(cuenta, linea) { mutableStateOf<FotoLinea?>(null) }
    val cupo = fotos.count { it.usuarioId == cuenta } + (adjuntas?.size ?: 0) < MAXIMO_FOTOS_POR_LINEA

    LaunchedEffect(linea, desconectado, revision) {
        if (linea != null && !desconectado) {
            errorCarga = false
            try {
                withContext(Dispatchers.IO) { repositorio.actualizar(linea) }
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (_: Exception) {
                errorCarga = true
            }
        }
    }

    val selector = servicios.captura.preparar(alRecibir = { entrada ->
        alcance.launch {
            procesando = true
            onProcesando(true)
            error = null
            try {
                val jpeg = servicios.procesador.procesar(entrada)
                if (cuenta == null || !cupo) {
                    error = "La foto no se agregó. Comprueba tu sesión y el límite de tres."
                } else if (adjuntas != null) {
                    adjuntas.add(jpeg)
                } else if (linea != null && !repositorio.agregar(linea, cuenta, jpeg)) {
                    error = "Ya tienes tres fotos en esta línea."
                }
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (_: Exception) {
                error = "No se pudo preparar la foto. Prueba con otra imagen."
            } finally {
                procesando = false
                onProcesando(false)
            }
        }
    }, alFallar = { error = it })

    TarjetaRuvi {
        Text(if (adjuntas != null) "Fotos de la línea (opcional)" else "Fotos de la línea",
            style = MaterialTheme.typography.titleMedium)
        Text("Fotografía el letrero o la unidad. Evita incluir rostros y placas.")
        if (fotos.isNotEmpty() || !adjuntas.isNullOrEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                items(adjuntas.orEmpty()) { jpeg ->
                    Column(Modifier.width(144.dp)) {
                        val imagen by produceState<ImageBitmap?>(null, jpeg) { value = servicios.imagenes.miniatura(jpeg) }
                        MiniaturaFoto(imagen, "Foto por adjuntar")
                        Text("Se agregará al guardar")
                        OutlinedButton(onClick = { adjuntas?.remove(jpeg) }) { EtiquetaAccion(IconosRuvi.Eliminar, "Quitar foto") }
                    }
                }
                items(fotos, key = { it.id }) { foto ->
                    TarjetaFoto(
                        foto, cuenta, desconectado, servicios,
                        onBorrar = { confirmar = foto },
                        onReintentar = { if (cuenta != null) repositorio.reintentar(foto.id, cuenta) },
                        onReportar = onReportar?.let { reportar -> { reportar(foto.id) } }
                    )
                }
            }
        } else if (adjuntas == null) {
            val colores = MaterialTheme.colorScheme
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = colores.surfaceContainer
            ) {
                Column(
                    Modifier.padding(Espacio.normal),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Espacio.corto)
                ) {
                    Icon(IconosRuvi.Foto, null, Modifier.size(36.dp), tint = colores.primary)
                    Text(
                        if (desconectado) "Sin conexión · fotos no disponibles en este teléfono" else "Aún no hay fotos guardadas.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        when {
            cuenta == null -> Text("Inicia sesión para agregar fotos.")
            procesando -> Text("Preparando foto…")
            !cupo -> Text("Hasta tres fotos por cuenta y por línea.")
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                AccionTonal("Tomar foto", IconosRuvi.Camara, selector::abrirCamara)
                OutlinedButton(onClick = selector::abrirGaleria, modifier = Modifier.heightIn(min = 48.dp)) {
                    EtiquetaAccion(IconosRuvi.Foto, "Elegir foto")
                }
            }
        }
        if (errorCarga && !desconectado) {
            Text("No se pudo actualizar la galería.", color = MaterialTheme.colorScheme.error)
            AccionTonal("Reintentar galería", IconosRuvi.Actualizar, onClick = { revision++ })
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }

    confirmar?.let { foto ->
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("¿Eliminar esta foto?") },
            text = { Text("Si la foto llegó a la nube, se borrará al sincronizar con tu cuenta.") },
            confirmButton = {
                Button(onClick = {
                    confirmar = null
                    if (cuenta != null && !repositorio.solicitarBorrado(foto.id, cuenta)) {
                        error = "Solo puedes eliminar tus propias fotos."
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { OutlinedButton(onClick = { confirmar = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun TarjetaFoto(
    foto: FotoLinea, cuenta: String?, desconectado: Boolean, servicios: ServiciosFotos,
    onBorrar: () -> Unit, onReintentar: () -> Unit, onReportar: (() -> Unit)?
) {
    var errorImagen by remember(foto.id, desconectado, foto.estado, foto.borrar) { mutableStateOf(false) }
    val imagen by produceState<ImageBitmap?>(null, foto, desconectado, cuenta) {
        value = null
        if (!foto.borrar) {
            try {
                value = withContext(Dispatchers.IO) {
                    if (foto.publica) servicios.imagenes.miniaturaEnCache(foto.id) {
                        servicios.repositorio.imagen(foto, cuenta, !desconectado)
                    } else servicios.repositorio.imagen(foto, cuenta, false)?.let { servicios.imagenes.miniatura(it) }
                }
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (_: Exception) {
                errorImagen = !desconectado
            }
        }
    }
    val propia = cuenta != null && cuenta == foto.usuarioId
    Column(Modifier.width(144.dp)) {
        MiniaturaFoto(imagen, "Foto de la línea")
        if (errorImagen && !desconectado) Text("Miniatura no disponible")
        if (propia) {
            val estado = when {
                foto.borrar && foto.estado == "error" -> "Error al borrar"
                foto.borrar && foto.estado == "subiendo" -> "Borrando…"
                foto.borrar -> "Borrado pendiente"
                foto.estado == "subiendo" -> "Subiendo…"
                foto.estado == "subida" -> "Subida"
                foto.estado == "error" -> foto.mensaje ?: "Error al subir"
                else -> "Pendiente"
            }
            Text(estado)
            if (foto.estado == "error") AccionTonal("Reintentar", IconosRuvi.Actualizar, onReintentar)
            if (!foto.borrar) OutlinedButton(onClick = onBorrar) { EtiquetaAccion(IconosRuvi.Eliminar, "Eliminar foto") }
        } else if (foto.publica && onReportar != null) {
            OutlinedButton(onClick = onReportar, modifier = Modifier.heightIn(min = 48.dp)) {
                EtiquetaAccion(IconosRuvi.Reportar, "Reportar foto")
            }
        }
    }
}

@Composable
private fun MiniaturaFoto(imagen: ImageBitmap?, descripcion: String) {
    Surface(Modifier.size(width = 144.dp, height = 108.dp), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        if (imagen == null) {
            Box(contentAlignment = Alignment.Center) { Icon(IconosRuvi.Foto, "Foto") }
        } else {
            Image(imagen, descripcion, Modifier.fillMaxWidth(), contentScale = ContentScale.Crop)
        }
    }
}
