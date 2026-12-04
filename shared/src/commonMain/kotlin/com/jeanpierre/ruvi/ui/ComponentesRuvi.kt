package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconosRuvi

@Composable
internal fun TarjetaRuvi(contenido: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(
            Modifier.padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto),
            content = contenido
        )
    }
}

@Composable
internal fun EtiquetaAccion(icono: ImageVector, texto: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icono, null, Modifier.size(18.dp))
        Text(texto)
    }
}

@Composable
internal fun AccionTonal(texto: String, icono: ImageVector, onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
        EtiquetaAccion(icono, texto)
    }
}

@Composable
internal fun FilaAjuste(
    texto: String,
    icono: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(), color = Color.Transparent
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = Espacio.corto, vertical = Espacio.minimo),
            horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tinta = if (enabled) color else color.copy(alpha = 0.38f)
            Icon(icono, null, tint = tinta)
            Text(texto, Modifier.weight(1f), color = tinta, style = MaterialTheme.typography.bodyMedium)
            Icon(IconosRuvi.Chevron, null, Modifier.size(18.dp), tint = tinta)
        }
    }
}

@Composable
internal fun MenuOpciones(contenido: @Composable ColumnScope.(cerrar: () -> Unit) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { abierto = true }) { Icon(IconosRuvi.Mas, "Más opciones") }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            contenido { abierto = false }
        }
    }
}

@Composable
internal fun BannerRuvi(texto: String, icono: ImageVector) {
    val colores = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = colores.secondaryContainer, contentColor = colores.onSecondaryContainer
    ) {
        Row(
            Modifier.padding(Espacio.normal), horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icono, null, Modifier.size(20.dp))
            Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
