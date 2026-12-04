package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.FaseMapaOffline
import com.jeanpierre.ruvi.domain.MapaSinConexion
import com.jeanpierre.ruvi.ui.tema.IconosRuvi

@Composable
internal fun ControlesMapaSinConexion(mapa: MapaSinConexion) {
    val estado by mapa.estado.collectAsState()
    val estilos by mapa.estilos.collectAsState()
    var confirmarDatos by remember { mutableStateOf(false) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    var editarEstilo by remember { mutableStateOf(false) }
    var base by remember(estilos) { mutableStateOf(estilos.base) }
    var errorEstilo by remember { mutableStateOf(false) }
    val estimacion = estado.estimacion
    val fase = estado.fase
    val accion = Modifier.fillMaxWidth().heightIn(min = 48.dp)

    Text("Ciudad de Ica · zoom 10–${estimacion.zoomMaximo} · claro y oscuro")
    Text("Hasta ${estimacion.teselas} teselas estimadas · aprox. ${megabytes(estimacion.bytes)} MB")
    when (fase) {
        FaseMapaOffline.CARGANDO -> Text("Comprobando la descarga…")
        FaseMapaOffline.DESCARGANDO -> {
            Text("Descargando · ${estado.teselas} teselas")
            val progreso = estado.progreso
            if (progreso == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { progreso }, modifier = Modifier.fillMaxWidth())
            Button(onClick = mapa::pausar, modifier = accion) { EtiquetaAccion(IconosRuvi.Pausar, "Pausar") }
        }
        FaseMapaOffline.DETENIENDO -> Text("Deteniendo la descarga…")
        FaseMapaOffline.LISTO -> Text("Disponible sin conexión")
        else -> {
            if (fase == FaseMapaOffline.PAUSADO) Text("Descarga pausada")
            Button(
                onClick = { if (mapa.hayWifi()) mapa.iniciar(false) else confirmarDatos = true },
                modifier = accion
            ) {
                EtiquetaAccion(IconosRuvi.Descargar, when (fase) {
                    FaseMapaOffline.PAUSADO -> "Continuar descarga"
                    FaseMapaOffline.ERROR -> "Reintentar"
                    else -> "Descargar"
                })
            }
        }
    }
    if (estado.hayPaquetes || fase == FaseMapaOffline.DESCARGANDO) {
        Text("${megabytes(estado.bytes)} MB guardados · ${estado.teselas} teselas")
        estado.fechaMs?.let { Text("Descargado: ${fechaRuta(it)}") }
        FilaAjuste(
            if (fase == FaseMapaOffline.DESCARGANDO) "Cancelar descarga" else "Borrar descarga",
            IconosRuvi.Eliminar,
            onClick = { confirmarBorrado = true },
            enabled = fase != FaseMapaOffline.DETENIENDO,
            color = MaterialTheme.colorScheme.error
        )
    } else if (fase != FaseMapaOffline.CARGANDO && fase != FaseMapaOffline.DETENIENDO) {
        FilaAjuste("Cambiar proveedor de estilos", IconosRuvi.Mapa, onClick = {
            editarEstilo = true
            errorEstilo = false
        })
    }
    estado.mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error) }

    if (confirmarDatos) AlertDialog(
        onDismissRequest = { confirmarDatos = false },
        title = { Text("¿Descargar sin Wi-Fi?") },
        text = { Text("La descarga puede usar tus datos móviles.") },
        dismissButton = { OutlinedButton(onClick = { confirmarDatos = false }) { Text("Volver") } },
        confirmButton = {
            Button(onClick = { confirmarDatos = false; mapa.iniciar(true) }) { Text("Descargar") }
        }
    )
    if (confirmarBorrado) AlertDialog(
        onDismissRequest = { confirmarBorrado = false },
        title = { Text("¿Borrar el mapa descargado?") },
        text = { Text("Tus rutas guardadas se conservan.") },
        dismissButton = { OutlinedButton(onClick = { confirmarBorrado = false }) { Text("Volver") } },
        confirmButton = {
            Button(onClick = { confirmarBorrado = false; mapa.borrar() }) { Text("Borrar") }
        }
    )
    if (editarEstilo) AlertDialog(
        onDismissRequest = { editarEstilo = false },
        title = { Text("Proveedor de estilos") },
        text = {
            OutlinedTextField(
                value = base,
                onValueChange = { base = it; errorEstilo = false },
                label = { Text("URL base HTTPS") },
                supportingText = {
                    Text(if (errorEstilo) "Escribe una URL HTTPS válida sin credenciales ni parámetros."
                    else "Solo usa un proveedor que permita descargas offline. Vacío restaura OpenFreeMap.")
                },
                singleLine = true,
                isError = errorEstilo
            )
        },
        dismissButton = { OutlinedButton(onClick = { editarEstilo = false }) { Text("Volver") } },
        confirmButton = {
            Button(onClick = {
                if (mapa.configurarEstilos(base)) editarEstilo = false else errorEstilo = true
            }) { Text("Guardar") }
        }
    )
}

private fun megabytes(bytes: Long): String {
    val centesimas = (bytes + 5_000) / 10_000
    return "${centesimas / 100},${(centesimas % 100).toString().padStart(2, '0')}"
}
