package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.ModeracionRepository
import com.jeanpierre.ruvi.domain.CandidataFusion
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.MAXIMO_COMENTARIO_REPORTE
import com.jeanpierre.ruvi.domain.MotivoReporte
import com.jeanpierre.ruvi.domain.ObjetivoReporte
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.ResultadoSolicitud
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.caracteresDeComentario
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.util.distanciaMetros
import com.jeanpierre.ruvi.util.formatoDistancia
import com.jeanpierre.ruvi.util.nombresDeLineaParecidos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class ContenidoReportable(val tipo: ObjetivoReporte, val id: String)

@Composable
internal fun FormularioReporte(
    tipo: ObjetivoReporte, onCerrar: () -> Unit, onEnviar: (MotivoReporte, String) -> ResultadoSolicitud,
    onConfirmado: () -> Unit
) {
    var motivo by remember {
        mutableStateOf<MotivoReporte?>(MotivoReporte.FOTO_INAPROPIADA.takeIf { tipo == ObjetivoReporte.FOTO })
    }
    var comentario by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val caracteres = caracteresDeComentario(comentario)
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(when (tipo) {
            ObjetivoReporte.LINEA -> "Reportar línea"
            ObjetivoReporte.TRAZA -> "Reportar recorrido"
            ObjetivoReporte.FOTO -> "Reportar foto"
        }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                Text("Selecciona un motivo. Tu cuenta solo es visible para la administración.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                    MotivoReporte.entries.forEach { opcion ->
                        FilterChip(selected = motivo == opcion, onClick = { motivo = opcion; error = null },
                            label = { Text(opcion.etiqueta) }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
                OutlinedTextField(
                    value = comentario, onValueChange = { comentario = it; error = null },
                    label = { Text("Comentario (opcional)") },
                    supportingText = { Text("$caracteres/$MAXIMO_COMENTARIO_REPORTE") },
                    isError = caracteres > MAXIMO_COMENTARIO_REPORTE, maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (val resultado = onEnviar(checkNotNull(motivo), comentario)) {
                        ResultadoSolicitud.Guardada -> onConfirmado()
                        is ResultadoSolicitud.Error -> error = resultado.mensaje
                    }
                },
                enabled = motivo != null && caracteres <= MAXIMO_COMENTARIO_REPORTE
            ) { Text("Enviar reporte") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}

@Composable
internal fun FormularioFusion(
    linea: Linea, origen: List<PuntoGps>, remotas: List<RutaRemota>, desconectado: Boolean, oscuro: Boolean,
    moderacion: ModeracionRepository, onCerrar: () -> Unit,
    onEnviar: (String) -> ResultadoSolicitud, onConfirmado: () -> Unit
) {
    var candidatas by remember { mutableStateOf<List<CandidataFusion>>(emptyList()) }
    var elegidaId by remember { mutableStateOf<String?>(null) }
    var cargando by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var errorConsulta by remember { mutableStateOf<String?>(null) }
    var errorGuardar by remember { mutableStateOf<String?>(null) }
    val elegida = candidatas.firstOrNull { it.id == elegidaId }

    LaunchedEffect(linea.id, desconectado, revision, remotas) {
        cargando = true
        errorConsulta = null
        try {
            val lista = withContext(Dispatchers.IO) {
                if (desconectado) candidatasGuardadas(linea, origen, remotas) else moderacion.candidatas(linea.id)
            }
            candidatas = lista.sortedWith(compareBy<CandidataFusion> { !nombresDeLineaParecidos(linea.nombre, it.nombre) }
                .thenBy { it.distanciaM })
        } catch (cancelacion: CancellationException) {
            throw cancelacion
        } catch (error: Exception) {
            errorConsulta = moderacion.mensaje(error)
        } finally {
            cargando = false
        }
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Proponer fusión") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                Text("Elige la línea que debería conservarse. La administración revisará la propuesta antes de fusionarlas.")
                if (cargando) Text("Buscando líneas cercanas…")
                else if (candidatas.isEmpty() && errorConsulta == null) Text("No hay líneas cercanas disponibles.")
                errorConsulta?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { revision++ }) { Text("Reintentar búsqueda") }
                }
                if (elegida != null) {
                    Text("Continua: ${linea.nombre} · Discontinua: ${elegida.nombre}")
                    val marco = Modifier.fillMaxWidth().height(180.dp)
                    if (!desconectado && motorMapaDisponible()) MapaRuta(origen, oscuro, marco, elegida.puntos)
                    else RutaCanvas(origen, marco, comparacion = elegida.puntos)
                }
                candidatas.forEach { candidata ->
                    FilterChip(
                        selected = elegidaId == candidata.id,
                        onClick = { elegidaId = candidata.id; errorGuardar = null },
                        label = { Text("${candidata.nombre} · ${formatoDistancia(candidata.distanciaM)}") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    )
                }
                errorGuardar?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                when (val resultado = onEnviar(checkNotNull(elegida).id)) {
                    ResultadoSolicitud.Guardada -> onConfirmado()
                    is ResultadoSolicitud.Error -> errorGuardar = resultado.mensaje
                }
            }, enabled = elegida != null && !cargando) { Text("Enviar propuesta") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}

private fun candidatasGuardadas(linea: Linea, origen: List<PuntoGps>, remotas: List<RutaRemota>): List<CandidataFusion> =
    remotas.asSequence().filter { it.linea.id != linea.id && it.linea.tipo == linea.tipo && it.puntos.size >= 2 }
        .mapNotNull { ruta ->
            val distancia = minOf(ruta.puntos.minOf { distanciaMetros(origen.first(), it) },
                ruta.puntos.minOf { distanciaMetros(origen.last(), it) })
            if (distancia <= 1200) CandidataFusion(ruta.linea.id, ruta.linea.nombre, distancia, ruta.puntos) else null
        }.sortedBy { it.distanciaM }.distinctBy { it.id }.take(30).toList()
