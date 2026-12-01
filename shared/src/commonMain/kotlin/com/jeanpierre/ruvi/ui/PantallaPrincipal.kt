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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconoTransporte
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.formatoDistancia

@Composable
fun PantallaPrincipal(
    rutas: List<RutaResumen>,
    oscuro: Boolean,
    desconectado: Boolean,
    cargarPuntos: (String) -> List<PuntoGps>,
    onRutaClick: (String) -> Unit,
    onGrabar: () -> Unit,
    onAportes: () -> Unit,
    onAjustes: () -> Unit
) {
    var filtros by remember { mutableStateOf(TipoTransporte.entries.toSet()) }
    var rutaSeleccionada by remember { mutableStateOf<String?>(null) }
    var altoFiltros by remember { mutableIntStateOf(0) }
    var altoAcciones by remember { mutableIntStateOf(0) }
    val densidad = LocalDensity.current
    val mapaDisponible = motorMapaDisponible()
    val rutasMapa = remember(rutas) {
        rutas.map { RutaMapa(it.id, nombreVisible(it), it.tipo, cargarPuntos(it.id)) }
    }
    val visibles = remember(rutasMapa, filtros) {
        rutasMapa.filter { TipoTransporte.desde(it.tipo) in filtros }
    }

    Box(Modifier.fillMaxSize()) {
        if (mapaDisponible) {
            MapaRutas(
                rutas = visibles,
                oscuro = oscuro,
                modifier = Modifier.fillMaxSize().semantics {
                    contentDescription = "Mapa de rutas. También puedes abrirlas desde Mis aportes."
                },
                insets = with(densidad) {
                    PaddingValues(top = altoFiltros.toDp(), bottom = altoAcciones.toDp())
                },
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
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter)
                .onSizeChanged { altoAcciones = it.height }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            Button(
                onClick = onGrabar,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Espacio.normal)
                    .heightIn(min = 60.dp)
            ) {
                Text("Grabar", style = MaterialTheme.typography.titleMedium)
            }
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = Espacio.corto),
                    horizontalArrangement = Arrangement.spacedBy(Espacio.minimo)
                ) {
                    AccesoPrincipal("Mis aportes", onAportes, Modifier.weight(1f))
                    AccesoPrincipal("Ajustes", onAjustes, Modifier.weight(1f))
                }
            }
        }
    }

    rutas.firstOrNull { it.id == rutaSeleccionada }?.let { ruta ->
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
        shape = MaterialTheme.shapes.large,
        color = if (seleccionado) colores.surfaceContainerHighest else colores.surface,
        border = BorderStroke(
            if (seleccionado) 2.dp else 1.dp,
            if (seleccionado) colorTipo else colores.outline
        )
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

@Composable
private fun AccesoPrincipal(etiqueta: String, onClick: () -> Unit, modifier: Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        contentPadding = PaddingValues(horizontal = Espacio.minimo)
    ) {
        Text(etiqueta, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResumenRutaEnMapa(
    ruta: RutaResumen,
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
            Text(nombreVisible(ruta), style = MaterialTheme.typography.headlineSmall)
            TipoTransporte.desde(ruta.tipo)?.let { tipo ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconoTransporte(tipo, tipo.color(oscuro))
                    Text(tipo.etiqueta, style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                "${tarifaVisible(ruta.tarifa)} · ${formatoDistancia(ruta.distanciaM)}",
                style = MaterialTheme.typography.bodyLarge
            )
            Button(onClick = onDetalle, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Ver detalle")
            }
        }
    }
}
