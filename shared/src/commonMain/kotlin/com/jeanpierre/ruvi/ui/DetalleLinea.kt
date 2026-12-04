package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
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
import com.jeanpierre.ruvi.ui.tema.IconosRuvi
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
        EncabezadoSecundario("Detalle de línea", onVolver) {
            MenuOpciones { cerrar ->
                DropdownMenuItem(
                    text = { Text("Reportar línea") },
                    leadingIcon = { Icon(IconosRuvi.Reportar, null) },
                    onClick = { cerrar(); reportar(ObjetivoReporte.LINEA, linea.id) }
                )
                DropdownMenuItem(
                    text = { Text("Proponer fusión") },
                    leadingIcon = { Icon(IconosRuvi.Fusion, null) },
                    onClick = { cerrar(); if (cuenta == null) onPedirAcceso() else fusion = true },
                    enabled = referenciaFusion != null
                )
                val hayError = errorLinea != null || errorMiVoto != null
                DropdownMenuItem(
                    text = { Text(if (hayError) "Reintentar consulta" else "Actualizar línea") },
                    leadingIcon = { Icon(IconosRuvi.Actualizar, null) },
                    onClick = { cerrar(); revision++ },
                    enabled = !desconectado && !actualizando
                )
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                    Text(nombreVisible(linea), style = MaterialTheme.typography.headlineMedium)
                    val tipo = TipoTransporte.desde(linea.tipo)?.etiqueta ?: linea.tipo
                    Text("$tipo · ${tarifaVisible(linea.tarifa)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TarjetaRuvi {
                        Text("¿Esta línea sigue vigente?", style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                            verticalArrangement = Arrangement.spacedBy(Espacio.minimo)
                        ) {
                            ChipVigencia(vigencia?.estado ?: EstadoVigencia.SIN_CONFIRMAR)
                            if (vigencia != null) {
                                val cantidad = vigencia.cantidad
                                Text(
                                    if (cantidad == 1L) "1 voto reciente" else "$cantidad votos recientes",
                                    Modifier.align(Alignment.CenterVertically),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        val resumen = when {
                            vigencia == null -> "Sin resumen reciente de votos."
                            vigencia.ultimoMs != null -> "Último voto: ${fechaRuta(vigencia.ultimoMs)}"
                            else -> "Todavía no hay votos recientes."
                        }
                        Text(resumen, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        PanelVoto(miVoto, desconectado, onVotar) {
                            if (cuenta != null) votos.reintentar(linea.id, cuenta)
                        }
                    }
                    when {
                        desconectado -> Text("Sin conexión. Se muestran los datos guardados.")
                        actualizando -> Text("Actualizando línea…")
                        errorLinea != null || errorMiVoto != null -> {
                            errorLinea?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            errorMiVoto?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            item {
                Text("Recorridos", style = MaterialTheme.typography.titleLarge)
                val opciones = listOf(null to "Todos") + Sentido.entries.map { it.clave to it.etiqueta } +
                    listOf("sin_sentido" to "Sin sentido")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                    items(opciones.size) { indice ->
                        val (clave, nombre) = opciones[indice]
                        FilterChip(
                            selected = sentido == clave,
                            onClick = { sentido = clave; seleccionado = null },
                            label = { Text(nombre) },
                            leadingIcon = { Icon(iconoSentido(clave), null, Modifier.size(18.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (traza == null) Text("No hay recorridos guardados para esta selección.")
                else {
                    val marco = Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.large)
                    if (!desconectado && motorMapaDisponible()) MapaRuta(traza.puntos, oscuro, marco)
                    else RutaCanvas(traza.puntos, marco)
                }
            }
            itemsIndexed(filtrados, key = { _, recorrido -> recorrido.id }) { indice, recorrido ->
                TarjetaRecorrido(
                    indice, recorrido, recorrido.id == traza?.id,
                    onClick = { seleccionado = recorrido.id },
                    onReportar = if (recorrido.publicado) ({ reportar(ObjetivoReporte.TRAZA, recorrido.id) }) else null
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
            confirmButton = { Button(onClick = { confirmacion = false }) { Text("Entendido") } }
        )
    }
}

private fun iconoSentido(clave: String?) = when (clave) {
    "ida" -> IconosRuvi.Ida
    "vuelta" -> IconosRuvi.Vuelta
    "circular" -> IconosRuvi.Actualizar
    null -> IconosRuvi.Sentidos
    else -> IconosRuvi.Ruta
}

@Composable
private fun TarjetaRecorrido(
    indice: Int,
    recorrido: RecorridoLinea,
    activo: Boolean,
    onClick: () -> Unit,
    onReportar: (() -> Unit)?
) {
    val colores = MaterialTheme.colorScheme
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { selected = activo },
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(if (activo) 2.dp else 1.dp, if (activo) colores.primary else colores.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = if (activo) colores.primaryContainer else colores.surface)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(Espacio.normal),
            horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(iconoSentido(recorrido.sentido?.clave ?: "sin_sentido"), null, tint = colores.primary)
            Column(Modifier.weight(1f)) {
                Text("${indice + 1}. ${recorrido.sentido?.etiqueta ?: "Sin sentido"}", style = MaterialTheme.typography.titleSmall)
                Text(formatoDistancia(recorrido.distanciaM), style = MaterialTheme.typography.bodySmall)
            }
            if (activo) Icon(IconosRuvi.Vigente, null, Modifier.size(18.dp))
            if (onReportar != null) {
                IconButton(onClick = onReportar) { Icon(IconosRuvi.Reportar, "Reportar recorrido ${indice + 1}") }
            }
        }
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
        Row(
            Modifier.padding(horizontal = Espacio.corto, vertical = Espacio.minimo),
            horizontalArrangement = Arrangement.spacedBy(Espacio.minimo),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val icono = when (estado) {
                EstadoVigencia.VIGENTE -> IconosRuvi.Vigente
                EstadoVigencia.DUDOSA -> IconosRuvi.Alerta
                EstadoVigencia.SIN_CONFIRMAR -> IconosRuvi.Informacion
            }
            Icon(icono, null, Modifier.size(16.dp))
            Text(estado.etiqueta, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PanelVoto(miVoto: MiVoto?, desconectado: Boolean, onVotar: (Boolean) -> Unit, onReintentar: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
        listOf(true to "Sigue vigente", false to "Ya no").forEach { (vigente, etiqueta) ->
            FilterChip(
                selected = miVoto?.vigente == vigente,
                onClick = { onVotar(vigente) },
                label = { Text(etiqueta) },
                leadingIcon = { Icon(if (vigente) IconosRuvi.Vigente else IconosRuvi.NoVigente, null, Modifier.size(18.dp)) },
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
            AccionTonal("Reintentar voto", IconosRuvi.Actualizar, onReintentar)
        }
    }
}
