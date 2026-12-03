package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.VotoRepository
import com.jeanpierre.ruvi.data.ModeracionRepository
import com.jeanpierre.ruvi.domain.EstadoVigencia
import com.jeanpierre.ruvi.domain.EstadoVoto
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.MiVoto
import com.jeanpierre.ruvi.domain.ObjetivoReporte
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.ResultadoDescargaMapa
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.Sentido
import com.jeanpierre.ruvi.domain.SincronizacionRepository
import com.jeanpierre.ruvi.domain.VigenciaLinea
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.formatoDistancia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class RecorridoLinea(
    val id: String, val sentido: Sentido?, val distanciaM: Double, val puntos: List<PuntoGps>, val publicado: Boolean
)

@Composable
internal fun DetalleLinea(
    linea: Linea,
    recorridos: List<RecorridoLinea>,
    vigencia: VigenciaLinea?,
    cuenta: String?,
    cuentaVerificada: String?,
    desconectado: Boolean,
    oscuro: Boolean,
    fotos: ServiciosFotos,
    votos: VotoRepository,
    moderacion: ModeracionRepository,
    remotas: List<RutaRemota>,
    sincronizacion: SincronizacionRepository,
    onVotar: (Boolean) -> Unit,
    onPedirAcceso: () -> Unit,
    onVolver: () -> Unit
) {
    var sentido by rememberSaveable(linea.id) { mutableStateOf<String?>(null) }
    var seleccionado by rememberSaveable(linea.id) { mutableStateOf<String?>(null) }
    var revision by remember(linea.id) { mutableIntStateOf(0) }
    var actualizando by remember(linea.id) { mutableStateOf(false) }
    var errorLinea by remember(linea.id) { mutableStateOf<String?>(null) }
    var errorMiVoto by remember(linea.id, cuentaVerificada) { mutableStateOf<String?>(null) }
    val consulta = remember(linea.id, cuenta, votos) { cuenta?.let { votos.observarMiVoto(linea.id, it) } }
    val miVoto = consulta?.collectAsState(null)?.value
    val filtrados = remember(recorridos, sentido) {
        recorridos.filter { sentido == null || (it.sentido?.clave ?: "sin_sentido") == sentido }
    }
    val traza = filtrados.firstOrNull { it.id == seleccionado } ?: filtrados.firstOrNull()
    val referenciaFusion = traza?.takeIf { it.publicado && it.puntos.size >= 2 }
        ?: recorridos.firstOrNull { it.publicado && it.puntos.size >= 2 }
    var reporte by remember(linea.id) { mutableStateOf<ContenidoReportable?>(null) }
    var fusion by remember(linea.id) { mutableStateOf(false) }
    var confirmacion by remember(linea.id) { mutableStateOf(false) }

    fun reportar(tipo: ObjetivoReporte, id: String) {
        if (cuenta == null) onPedirAcceso() else reporte = ContenidoReportable(tipo, id)
    }

    fun confirmarEnvio() {
        reporte = null
        fusion = false
        confirmacion = true
    }

    LaunchedEffect(linea.id, desconectado, revision) {
        if (desconectado) {
            actualizando = false
            return@LaunchedEffect
        }
        actualizando = true
        errorLinea = null
        val resultado = withContext(Dispatchers.IO) { sincronizacion.descargarLinea(linea) }
        errorLinea = when (resultado) {
            ResultadoDescargaMapa.Exito -> null
            ResultadoDescargaMapa.NoConfigurada -> "La descarga de líneas no está configurada."
            is ResultadoDescargaMapa.Error -> resultado.mensaje
        }
        actualizando = false
    }
    LaunchedEffect(linea.id, cuentaVerificada, desconectado, revision) {
        if (!desconectado && cuentaVerificada != null) {
            errorMiVoto = withContext(Dispatchers.IO) { votos.actualizarMiVoto(linea.id, cuentaVerificada) }
        }
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        EncabezadoSecundario("Detalle de línea", onVolver)
        LazyColumn(
            contentPadding = PaddingValues(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                    Text(nombreVisible(linea), style = MaterialTheme.typography.headlineMedium)
                    val tipo = TipoTransporte.desde(linea.tipo)?.etiqueta ?: linea.tipo
                    Text("$tipo · ${tarifaVisible(linea.tarifa)}")
                    ChipVigencia(vigencia?.estado ?: EstadoVigencia.SIN_CONFIRMAR)
                    if (vigencia == null) {
                        Text("Sin resumen reciente de votos.")
                    } else {
                        val cantidad = vigencia.cantidad
                        Text(if (cantidad == 1L) "1 voto reciente" else "$cantidad votos recientes")
                        Text(vigencia.ultimoMs?.let { "Último voto: ${fechaRuta(it)}" } ?: "Todavía no hay votos recientes.")
                    }
                    PanelVoto(miVoto, desconectado, onVotar) {
                        if (cuenta != null) votos.reintentar(linea.id, cuenta)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.minimo)) {
                        TextButton(onClick = { reportar(ObjetivoReporte.LINEA, linea.id) },
                            modifier = Modifier.heightIn(min = 48.dp)) { Text("Reportar línea") }
                        TextButton(
                            onClick = { if (cuenta == null) onPedirAcceso() else fusion = true },
                            enabled = referenciaFusion != null,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Proponer fusión") }
                    }
                    when {
                        desconectado -> Text("Sin conexión. Se muestran los datos guardados.")
                        actualizando -> Text("Actualizando línea…")
                        errorLinea != null || errorMiVoto != null -> {
                            errorLinea?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            errorMiVoto?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            TextButton(onClick = { revision++ }) { Text("Reintentar consulta") }
                        }
                        else -> TextButton(
                            onClick = { revision++ }, modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Actualizar línea") }
                    }
                }
            }
            item {
                Text("Recorridos", style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.minimo)) {
                    val opciones = listOf(null to "Todos") + Sentido.entries.map { it.clave to it.etiqueta } +
                        listOf("sin_sentido" to "Sin sentido")
                    opciones.forEach { (clave, nombre) ->
                        FilterChip(
                            selected = sentido == clave,
                            onClick = { sentido = clave; seleccionado = null },
                            label = { Text(nombre) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (traza == null) Text("No hay recorridos guardados para esta selección.")
                else {
                    val marco = Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.large)
                    if (!desconectado && motorMapaDisponible()) MapaRuta(traza.puntos, oscuro, marco)
                    else RutaCanvas(traza.puntos, marco)
                    if (traza.publicado) TextButton(
                        onClick = { reportar(ObjetivoReporte.TRAZA, traza.id) }, modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Reportar recorrido") }
                }
            }
            itemsIndexed(filtrados, key = { _, recorrido -> recorrido.id }) { indice, recorrido ->
                FilterChip(
                    selected = recorrido.id == traza?.id,
                    onClick = { seleccionado = recorrido.id },
                    label = { Text("${indice + 1}. ${recorrido.sentido?.etiqueta ?: "Sin sentido"} · ${formatoDistancia(recorrido.distanciaM)}") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                )
            }
            item {
                GaleriaFotos(fotos, linea.id, cuenta, desconectado,
                    onReportar = { reportar(ObjetivoReporte.FOTO, it) })
            }
        }
    }
    reporte?.let { contenido ->
        FormularioReporte(contenido.tipo, onCerrar = { reporte = null }, onEnviar = { motivo, comentario ->
            moderacion.reportar(cuenta, linea.id, contenido.tipo, contenido.id, motivo, comentario)
        }, onConfirmado = ::confirmarEnvio)
    }
    if (fusion && referenciaFusion != null) {
        FormularioFusion(
            linea, referenciaFusion.puntos, remotas, desconectado, oscuro, moderacion,
            onCerrar = { fusion = false }, onEnviar = { moderacion.proponer(cuenta, linea.id, it) },
            onConfirmado = ::confirmarEnvio
        )
    }
    if (confirmacion) {
        AlertDialog(
            onDismissRequest = { confirmacion = false },
            title = { Text("Gracias, lo revisaremos") },
            text = { Text("Tu solicitud quedó guardada para enviarse con conexión. Puedes ver su estado en Ajustes → Cuenta → Mis solicitudes.") },
            confirmButton = { TextButton(onClick = { confirmacion = false }) { Text("Entendido") } }
        )
    }
}

@Composable
internal fun ChipVigencia(estado: EstadoVigencia) {
    val colores = MaterialTheme.colorScheme
    val (fondo, texto) = when (estado) {
        EstadoVigencia.VIGENTE -> colores.primaryContainer to colores.onPrimaryContainer
        EstadoVigencia.DUDOSA -> colores.tertiaryContainer to colores.onTertiaryContainer
        EstadoVigencia.SIN_CONFIRMAR -> colores.surfaceVariant to colores.onSurfaceVariant
    }
    Surface(shape = MaterialTheme.shapes.small, color = fondo, contentColor = texto) {
        Text(estado.etiqueta, Modifier.padding(horizontal = Espacio.corto, vertical = Espacio.minimo),
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PanelVoto(miVoto: MiVoto?, desconectado: Boolean, onVotar: (Boolean) -> Unit, onReintentar: () -> Unit) {
    Text("¿Esta línea sigue vigente?", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
        listOf(true to "Sigue vigente", false to "Ya no").forEach { (vigente, etiqueta) ->
            FilterChip(
                selected = miVoto?.vigente == vigente,
                onClick = { onVotar(vigente) },
                label = { Text(etiqueta) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
    if (miVoto != null) {
        val estado = when (miVoto.estado) {
            EstadoVoto.PENDIENTE -> if (desconectado) "Voto pendiente hasta recuperar la conexión." else "Voto pendiente de sincronizar."
            EstadoVoto.SUBIENDO -> "Enviando voto…"
            EstadoVoto.SUBIDO -> "Tu voto está registrado."
            EstadoVoto.ERROR -> miVoto.mensaje ?: "No se pudo enviar el voto."
        }
        Text(estado, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (miVoto.estado == EstadoVoto.ERROR && !miVoto.permanente) {
            TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reintentar voto") }
        }
    }
}
