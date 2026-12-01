package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.SincronizacionRepository
import com.jeanpierre.ruvi.domain.ZonaMapa
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconoTransporte
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.formatoDistancia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PantallaPrincipal(
    rutas: List<RutaResumen>,
    remotas: List<RutaRemota>,
    oscuro: Boolean,
    desconectado: Boolean,
    sincronizacion: SincronizacionRepository,
    cuenta: String?,
    cuentaLocal: String?,
    sesionCargando: Boolean,
    cargarPuntos: (String) -> List<PuntoGps>,
    onRutaClick: (String) -> Unit,
    onGrabar: () -> Unit
) {
    var filtros by remember { mutableStateOf(TipoTransporte.entries.toSet()) }
    var rutaSeleccionada by remember { mutableStateOf<String?>(null) }
    var altoFiltros by remember { mutableIntStateOf(0) }
    var altoAcciones by remember { mutableIntStateOf(0) }
    val densidad = LocalDensity.current
    val mapaDisponible = motorMapaDisponible()
    var zonas by remember { mutableStateOf(emptyList<ZonaMapa>()) }
    var solicitudActualizacion by remember { mutableIntStateOf(0) }
    var ultimaSolicitud by remember { mutableIntStateOf(0) }
    LaunchedEffect(zonas, desconectado, cuenta, sesionCargando, solicitudActualizacion) {
        if (zonas.isNotEmpty() && !desconectado && !sesionCargando) {
            val forzar = solicitudActualizacion != ultimaSolicitud
            if (!forzar) delay(400)
            ultimaSolicitud = solicitudActualizacion
            withContext(Dispatchers.IO) { sincronizacion.descargarMapa(zonas, cuenta, forzar) }
        }
    }
    val locales = remember(rutas, cuentaLocal) {
        rutas.map {
            RutaMapa(
                it.traza.id, it.linea, it.traza.distanciaM, cargarPuntos(it.traza.id),
                propia = it.usuarioId == null || it.usuarioId == cuentaLocal, local = true
            )
        }
    }
    val rutasMapa = remember(locales, remotas, cuentaLocal) {
        (locales + remotas.map {
            RutaMapa(
                it.id, it.linea, it.distanciaM, it.puntos,
                propia = cuentaLocal != null && it.propiaDe == cuentaLocal, local = false
            )
        }).distinctBy { it.id }
    }
    val visibles = remember(rutasMapa, filtros) {
        rutasMapa.filter { TipoTransporte.desde(it.linea.tipo) in filtros }
    }

    Box(Modifier.fillMaxSize()) {
        if (mapaDisponible) {
            MapaRutas(
                rutas = visibles,
                oscuro = oscuro,
                desconectado = desconectado,
                modifier = Modifier.fillMaxSize().semantics {
                    contentDescription = "Mapa de rutas. También puedes abrirlas desde Mis rutas."
                    // Android limita la cantidad de acciones por nodo; la lista ofrece todas.
                    customActions = visibles.asSequence().filter { it.puntos.size >= 2 }
                        .take(20)
                        .map { ruta ->
                            CustomAccessibilityAction("Ver ruta ${ruta.nombre}. ${ruta.autoria}") {
                                rutaSeleccionada = ruta.id
                                true
                            }
                        }.toList()
                },
                insets = with(densidad) {
                    PaddingValues(top = altoFiltros.toDp(), bottom = altoAcciones.toDp())
                },
                onZonasVisibles = { zonas = it },
                onRutaClick = { rutaSeleccionada = it }
            )
        } else {
            RutaCanvas(
                puntos = visibles.firstOrNull()?.puntos.orEmpty(),
                modifier = Modifier.fillMaxSize().padding(
                    top = with(densidad) { altoFiltros.toDp() },
                    bottom = with(densidad) { altoAcciones.toDp() }
                )
            )
        }

        Column(
            modifier = Modifier.align(Alignment.TopCenter)
                .onSizeChanged { altoFiltros = it.height }
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = Espacio.corto, vertical = Espacio.corto),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            if (desconectado) AvisoSinConexion()
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(Espacio.corto),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Espacio.minimo)
                ) {
                    Text(
                        "Toca un tipo para mostrarlo u ocultarlo",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Espacio.minimo, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(Espacio.minimo)
                    ) {
                        TipoTransporte.entries.forEach { tipo ->
                            val seleccionado = tipo in filtros
                            FiltroTransporte(
                                tipo = tipo,
                                oscuro = oscuro,
                                seleccionado = seleccionado,
                                onClick = { filtros = if (seleccionado) filtros - tipo else filtros + tipo }
                            )
                        }
                    }
                    if (mapaDisponible) {
                        TextButton(
                            onClick = { solicitudActualizacion++ },
                            enabled = zonas.isNotEmpty() && !desconectado && !sesionCargando,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Actualizar mapa") }
                    }
                }
            }
        }

        Button(
            onClick = onGrabar,
            modifier = Modifier.align(Alignment.BottomCenter)
                .onSizeChanged { altoAcciones = it.height }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .fillMaxWidth()
                .padding(horizontal = Espacio.normal, vertical = Espacio.corto)
                .heightIn(min = 60.dp).descripcionAccion("Abrir grabación de ruta")
        ) {
            Text("Grabar", style = MaterialTheme.typography.titleMedium)
        }
    }

    rutasMapa.firstOrNull { it.id == rutaSeleccionada }?.let { ruta ->
        ResumenRutaEnMapa(
            ruta = ruta,
            oscuro = oscuro,
            onCerrar = { rutaSeleccionada = null },
            onDetalle = {
                rutaSeleccionada = null
                onRutaClick(ruta.id)
            }
        )
    }
}

@Composable
private fun FiltroTransporte(
    tipo: TipoTransporte,
    oscuro: Boolean,
    seleccionado: Boolean,
    onClick: () -> Unit
) {
    val colores = MaterialTheme.colorScheme
    val colorTipo = tipo.color(oscuro)
    Surface(
        selected = seleccionado,
        onClick = onClick,
        modifier = Modifier.descripcionAccion(
            if (seleccionado) "Ocultar ${tipo.etiqueta}" else "Mostrar ${tipo.etiqueta}"
        ),
        shape = MaterialTheme.shapes.large,
        color = if (seleccionado) colores.secondaryContainer else colores.surface,
        contentColor = if (seleccionado) colores.onSecondaryContainer else colores.onSurface,
        border = if (seleccionado) null else BorderStroke(1.dp, colores.outline)
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = Espacio.corto),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.minimo)
        ) {
            IconoTransporte(tipo, if (seleccionado) colorTipo else colores.onSurfaceVariant)
            Text(tipo.etiqueta, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResumenRutaEnMapa(
    ruta: RutaMapa,
    oscuro: Boolean,
    onCerrar: () -> Unit,
    onDetalle: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Espacio.normal)
                .padding(bottom = Espacio.amplio),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            Text(ruta.nombre, style = MaterialTheme.typography.headlineSmall)
            Text(ruta.autoria, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TipoTransporte.desde(ruta.linea.tipo)?.let { tipo ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconoTransporte(tipo, tipo.color(oscuro))
                    Text(tipo.etiqueta, style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                "${tarifaVisible(ruta.linea.tarifa)} · ${formatoDistancia(ruta.distanciaM)}",
                style = MaterialTheme.typography.bodyLarge
            )
            if (ruta.propia && ruta.local) {
                Button(
                    onClick = onDetalle,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .descripcionAccion("Ver detalle de ${ruta.nombre}")
                ) {
                    Text("Ver detalle")
                }
            }
        }
    }
}
