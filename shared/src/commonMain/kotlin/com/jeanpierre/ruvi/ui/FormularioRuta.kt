package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.Ruta
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconoTransporte
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.formatoDistancia
import com.jeanpierre.ruvi.util.formatoSoles

private val TarifasRapidas = listOf(0.0, 0.50, 1.00, 1.50, 2.00)
private val TiposEnNombre = Regex(
    """(?<![\p{L}])(?:micro|combi|colectivo)s?(?![\p{L}])""",
    RegexOption.IGNORE_CASE
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormularioRuta(
    ruta: Ruta,
    nombreSugerido: String,
    oscuro: Boolean,
    onGuardar: (nombre: String, tipo: String, tarifa: Double) -> Unit,
    onDescartar: () -> Unit
) {
    var nombre by rememberSaveable(ruta.id) { mutableStateOf(nombreSugerido) }
    var tipo by rememberSaveable(ruta.id) { mutableStateOf(TipoTransporte.COMBI) }
    var tarifaRapida by rememberSaveable(ruta.id) { mutableStateOf<Double?>(0.0) }
    var otraTarifa by rememberSaveable(ruta.id) { mutableStateOf("") }
    var confirmarDescarte by rememberSaveable(ruta.id) { mutableStateOf(false) }
    val tarifa = tarifaRapida ?: otraTarifa.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it >= 0.0 }
    val tipoContradictorio = TiposEnNombre.findAll(nombre).any {
        !it.value.lowercase().removeSuffix("s").equals(tipo.clave)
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
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                RutaCanvas(ruta.puntos, Modifier.fillMaxWidth().height(116.dp))
            }
            Text(formatoDistancia(ruta.distanciaM), style = MaterialTheme.typography.titleMedium)
            Text("Tipo de transporte", style = MaterialTheme.typography.titleMedium)
            SelectorTipo(tipo, oscuro) { tipo = it }
            OutlinedTextField(
                value = nombre,
                onValueChange = { nombre = it },
                label = { Text("Nombre de la línea") },
                supportingText = {
                    Text(
                        if (tipoContradictorio) "El nombre menciona otro tipo de transporte."
                        else "Usa el número o nombre de la línea, sin el tipo."
                    )
                },
                isError = tipoContradictorio,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().descripcionAccion("Nombre de la línea")
            )
            Text("Tarifa", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                TarifasRapidas.forEach { monto ->
                    val etiqueta = if (monto == 0.0) "Sin tarifa" else formatoSoles(monto)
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
            Button(
                onClick = { tarifa?.let { onGuardar(nombre.trim(), tipo.clave, it) } },
                enabled = nombre.isNotBlank() && !tipoContradictorio && tarifa != null,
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
                text = { Text("El recorrido grabado se borrará.") },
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
