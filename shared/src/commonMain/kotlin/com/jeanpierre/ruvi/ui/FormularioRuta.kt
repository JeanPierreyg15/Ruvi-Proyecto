package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.DestinoTraza
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.Ruta
import com.jeanpierre.ruvi.domain.Sentido
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconoTransporte
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.TrazaCandidata
import com.jeanpierre.ruvi.util.formatoDistancia
import com.jeanpierre.ruvi.util.lineaDuplicada
import com.jeanpierre.ruvi.util.nombreLineaValido
import com.jeanpierre.ruvi.util.nombresDeLineaParecidos
import com.jeanpierre.ruvi.util.normalizarNombreLinea

private val TarifasRapidas = listOf(0.0, 0.50, 1.00, 1.50, 2.00)
private val TiposEnNombre = Regex(
    """(?<![\p{L}])(?:micro|combi|colectivo)s?(?![\p{L}])""",
    RegexOption.IGNORE_CASE
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularioRuta(
    ruta: Ruta,
    lineas: List<Linea>,
    coincidencia: TrazaCandidata?,
    nombreSugerido: String,
    oscuro: Boolean,
    adjuntas: SnapshotStateList<ByteArray>,
    fotosLinea: @Composable (String?, (Boolean) -> Unit) -> Unit,
    errorGuardado: String?,
    onGuardar: (DestinoTraza, Sentido?) -> Unit,
    onDescartar: () -> Unit
) {
    val sugerida = lineas.firstOrNull { it.id == coincidencia?.lineaId }
    var usaExistente by rememberSaveable(ruta.id) { mutableStateOf(sugerida != null) }
    var lineaElegidaId by rememberSaveable(ruta.id) { mutableStateOf(sugerida?.id) }
    var sentido by rememberSaveable(ruta.id) { mutableStateOf<Sentido?>(Sentido.IDA) }
    var nombre by rememberSaveable(ruta.id) { mutableStateOf(nombreSugerido) }
    var tipo by rememberSaveable(ruta.id) { mutableStateOf(TipoTransporte.COMBI) }
    var tarifaRapida by rememberSaveable(ruta.id) { mutableStateOf<Double?>(0.0) }
    var otraTarifa by rememberSaveable(ruta.id) { mutableStateOf("") }
    var confirmarDescarte by rememberSaveable(ruta.id) { mutableStateOf(false) }
    var procesandoFoto by remember(ruta.id) { mutableStateOf(false) }
    val tarifa = tarifaRapida ?: otraTarifa.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it >= 0.0 }
    val tipoContradictorio = TiposEnNombre.findAll(nombre).any {
        !it.value.lowercase().removeSuffix("s").equals(tipo.clave)
    }
    val nombreValido = nombreLineaValido(nombre)
    val lineaElegida = lineas.firstOrNull { it.id == lineaElegidaId }
    val comparar = usaExistente && sugerida != null && lineaElegidaId == sugerida.id
    val duplicada = remember(nombre, tipo, lineas, usaExistente) {
        if (usaExistente) null else lineaDuplicada(nombre, tipo.clave, lineas)
    }
    val nombreParecido = remember(nombre, tipo, lineas, usaExistente, duplicada) {
        if (usaExistente || duplicada != null) null else lineas.firstOrNull {
            it.tipo.equals(tipo.clave, ignoreCase = true) && nombresDeLineaParecidos(nombre, it.nombre)
        }
    }
    val destino = if (usaExistente) {
        lineaElegida?.let { DestinoTraza.Existente(it.id) }
    } else {
        tarifa?.takeIf { nombreValido && !tipoContradictorio }
            ?.let { DestinoTraza.Nueva(nombre.trim(), tipo.clave, it) }
    }

    ModalBottomSheet(
        onDismissRequest = { confirmarDescarte = true },
        sheetGesturesEnabled = false,
        dragHandle = null,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            confirmValueChange = { it != SheetValue.Hidden }
        )
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            Text("Guardar ruta", style = MaterialTheme.typography.headlineSmall)
            SelectorDestino(usaExistente) { usaExistente = it }
            if (comparar) {
                Text("Parece la línea ${sugerida.nombre}", style = MaterialTheme.typography.titleMedium)
            }
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                RutaCanvas(
                    ruta.puntos,
                    Modifier.fillMaxWidth().height(136.dp).descripcionAccion(
                        if (comparar) "Comparación entre la grabación y la traza sugerida" else "Vista previa de la grabación"
                    ),
                    comparacion = if (comparar) coincidencia?.puntos.orEmpty() else emptyList()
                )
            }
            if (comparar) {
                Text("Línea continua: tu grabación · Discontinua: traza de referencia")
            }
            Text(formatoDistancia(ruta.distanciaM), style = MaterialTheme.typography.titleMedium)
            if (usaExistente) {
                SelectorLineaExistente(lineas, lineaElegida, sugerida, ruta.id) { lineaElegidaId = it.id }
            } else {
                Text("Tipo de transporte", style = MaterialTheme.typography.titleMedium)
                SelectorTipo(tipo, oscuro) { tipo = it }
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre de la línea") },
                    placeholder = { Text("Ej.: Línea 12 – Ica Centro") },
                    supportingText = {
                        Text(
                            when {
                                tipoContradictorio -> "El nombre menciona otro tipo de transporte."
                                !nombreValido -> "Escribe al menos 3 caracteres y una letra o número."
                                else -> "Usa el número o nombre de la línea, sin el tipo."
                            }
                        )
                    },
                    isError = tipoContradictorio || !nombreValido,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().descripcionAccion("Nombre de la línea")
                )
                if (duplicada != null && !tipoContradictorio) {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                        Column(Modifier.padding(Espacio.corto)) {
                            Text("Ya existe «${duplicada.nombre}» de este tipo. Puedes usarla o crear una línea nueva.")
                            TextButton(
                                onClick = {
                                    lineaElegidaId = duplicada.id
                                    usaExistente = true
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Usar línea existente") }
                        }
                    }
                } else if (nombreParecido != null && !tipoContradictorio) {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            "El nombre se parece a «${nombreParecido.nombre}». Puedes usar esa línea o crear otra.",
                            Modifier.padding(Espacio.corto)
                        )
                    }
                }
                Text("Tarifa", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                    TarifasRapidas.forEach { monto ->
                        val etiqueta = tarifaVisible(monto)
                        FilterChip(
                            selected = tarifaRapida == monto,
                            onClick = { tarifaRapida = monto },
                            label = { Text(etiqueta) },
                            modifier = Modifier.heightIn(min = 48.dp).descripcionAccion(etiqueta)
                        )
                    }
                    FilterChip(
                        selected = tarifaRapida == null,
                        onClick = { tarifaRapida = null },
                        label = { Text("Otra") },
                        modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Ingresar otra tarifa")
                    )
                }
                if (tarifaRapida == null) {
                    OutlinedTextField(
                        value = otraTarifa,
                        onValueChange = { otraTarifa = it },
                        label = { Text("Tarifa en soles") },
                        isError = otraTarifa.isNotBlank() && tarifa == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().descripcionAccion("Tarifa en soles")
                    )
                }
            }
            SelectorSentido(sentido) { sentido = it }
            fotosLinea(lineaElegidaId.takeIf { usaExistente }) { procesandoFoto = it }
            errorGuardado?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = { destino?.let { onGuardar(it, sentido) } },
                enabled = destino != null && !procesandoFoto,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).descripcionAccion("Guardar ruta")
            ) { Text("Guardar ruta") }
            TextButton(
                onClick = { confirmarDescarte = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .descripcionAccion("Descartar grabación")
            ) { Text("Descartar grabación") }
        }
        if (confirmarDescarte) {
            AlertDialog(
                onDismissRequest = { confirmarDescarte = false },
                title = { Text("¿Descartar la grabación?") },
                text = {
                    Text(if (adjuntas.isEmpty()) "El recorrido grabado se borrará."
                    else "Se borrarán el recorrido grabado y las fotos por adjuntar.")
                },
                dismissButton = {
                    TextButton(
                        onClick = { confirmarDescarte = false },
                        modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Seguir editando la ruta")
                    ) { Text("Seguir editando") }
                },
                confirmButton = {
                    TextButton(
                        onClick = onDescartar,
                        modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Confirmar descarte")
                    ) {
                        Text("Descartar")
                    }
                },
            )
        }
    }
}

@Composable
private fun SelectorDestino(usaExistente: Boolean, onElegir: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = usaExistente,
            onClick = { onElegir(true) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Usar una línea existente"),
            icon = {}
        ) { Text("Línea existente") }
        SegmentedButton(
            selected = !usaExistente,
            onClick = { onElegir(false) },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Crear línea nueva"),
            icon = {}
        ) { Text("Nueva") }
    }
}

@Composable
private fun SelectorLineaExistente(
    lineas: List<Linea>,
    elegida: Linea?,
    sugerida: Linea?,
    idGrabacion: String,
    onElegir: (Linea) -> Unit
) {
    if (lineas.isEmpty()) {
        Text("No hay líneas guardadas en este teléfono. Elige «Nueva» para crear una.")
        return
    }
    var consulta by rememberSaveable(idGrabacion) { mutableStateOf("") }
    var filtro by rememberSaveable(idGrabacion) { mutableStateOf<TipoTransporte?>(null) }
    val visibles = remember(lineas, consulta, filtro, sugerida?.id) {
        val texto = normalizarNombreLinea(consulta)
        lineas.filter {
            (filtro == null || TipoTransporte.desde(it.tipo) == filtro) &&
                normalizarNombreLinea(it.nombre).contains(texto)
        }.sortedByDescending { it.id == sugerida?.id }
    }
    OutlinedTextField(
        value = consulta,
        onValueChange = { consulta = it },
        label = { Text("Buscar línea por nombre") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().descripcionAccion("Buscar línea por nombre")
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.minimo)) {
        (listOf(null) + TipoTransporte.entries).forEach { tipo ->
            val etiqueta = tipo?.etiqueta ?: "Todos"
            FilterChip(
                selected = filtro == tipo,
                onClick = { filtro = tipo },
                label = { Text(etiqueta) },
                modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Filtrar líneas: $etiqueta")
            )
        }
    }
    if (visibles.isEmpty()) {
        Text("No hay líneas que coincidan con la búsqueda y el filtro.")
    } else {
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 208.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Espacio.minimo)
        ) {
            items(visibles, key = { it.id }) { linea ->
                val seleccionada = linea.id == elegida?.id
                val colores = MaterialTheme.colorScheme
                Surface(
                    selected = seleccionada,
                    onClick = { onElegir(linea) },
                    modifier = Modifier.descripcionAccion("Elegir ${linea.nombre}"),
                    shape = MaterialTheme.shapes.small,
                    color = if (seleccionada) colores.secondaryContainer else colores.surface,
                    border = if (seleccionada) null else BorderStroke(1.dp, colores.outlineVariant)
                ) {
                    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(Espacio.corto)) {
                        Text(linea.nombre, style = MaterialTheme.typography.labelLarge)
                        val tipo = TipoTransporte.desde(linea.tipo)?.etiqueta ?: linea.tipo
                        val etiqueta = if (linea.id == sugerida?.id) "Sugerida · $tipo" else tipo
                        Text(etiqueta)
                    }
                }
            }
        }
    }
    if (elegida != null) {
        Text("Línea elegida: ${elegida.nombre}")
        Text("Tarifa actual: ${tarifaVisible(elegida.tarifa)}", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SelectorSentido(sentido: Sentido?, onElegir: (Sentido?) -> Unit) {
    Text("Sentido del recorrido (opcional)", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
        (Sentido.entries + listOf(null)).forEach { opcion ->
            val etiqueta = opcion?.etiqueta ?: "Sin especificar"
            FilterChip(
                selected = opcion == sentido,
                onClick = { onElegir(opcion) },
                label = { Text(etiqueta) },
                modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Sentido: $etiqueta")
            )
        }
    }
}

@Composable
private fun SelectorTipo(tipo: TipoTransporte, oscuro: Boolean, onElegir: (TipoTransporte) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 288.dp || LocalDensity.current.fontScale >= 1.5f) {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Espacio.minimo)) {
                TipoTransporte.entries.forEach { opcion ->
                    Surface(
                        selected = tipo == opcion,
                        onClick = { onElegir(opcion) },
                        modifier = Modifier.descripcionAccion("Tipo ${opcion.etiqueta}"),
                        shape = MaterialTheme.shapes.medium,
                        color = if (tipo == opcion) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Espacio.normal),
                            horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconoTransporte(opcion, opcion.color(oscuro))
                            Text(opcion.etiqueta)
                        }
                    }
                }
            }
        } else {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TipoTransporte.entries.forEachIndexed { indice, opcion ->
                    SegmentedButton(
                        selected = tipo == opcion,
                        onClick = { onElegir(opcion) },
                        shape = SegmentedButtonDefaults.itemShape(indice, TipoTransporte.entries.size),
                        modifier = Modifier.heightIn(min = 56.dp).descripcionAccion("Tipo ${opcion.etiqueta}"),
                        icon = {}
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconoTransporte(opcion, opcion.color(oscuro))
                            Text(opcion.etiqueta, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
