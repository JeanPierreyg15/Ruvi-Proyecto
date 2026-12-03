package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.TipoTransporte

@Composable
internal fun DetalleLinea(
    linea: Linea, cuenta: String?, desconectado: Boolean, fotos: ServiciosFotos, onVolver: () -> Unit
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        EncabezadoSecundario("Detalle de línea", onVolver)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
        ) {
            Text(nombreVisible(linea), style = MaterialTheme.typography.headlineMedium)
            val tipo = TipoTransporte.desde(linea.tipo)?.etiqueta ?: linea.tipo
            Text("$tipo · ${tarifaVisible(linea.tarifa)}")
            GaleriaFotos(fotos, linea.id, cuenta, desconectado)
        }
    }
}
