package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.ui.tema.Espacio

private enum class DocumentoLegal(val titulo: String, val secciones: List<Pair<String, String>>) {
    PRIVACIDAD("Política de privacidad", listOf(
        "Quién gestiona Ruvi" to "Ruvi es un proyecto de Jean Pierre para compartir información de transporte en Ica, Perú.",
        "Qué datos usa Ruvi" to "Puedes consultar el mapa y grabar sin cuenta. El GPS registra el recorrido mientras " +
            "tú decides grabar, incluso con la pantalla apagada. Los puntos con hora y precisión se guardan en el teléfono. " +
            "Al publicar se envía el recorrido y su duración, sin la hora ni la precisión de cada punto.",
        "Cuenta y aportes" to "Supabase gestiona el acceso por correo y contraseña y almacena los aportes. " +
            "Los recorridos y fotos publicados se ven en el mapa. Ruvi retira los metadatos de las fotos que prepara " +
            "para subir; revisa lo que se ve en la imagen. El correo y el voto individual no son públicos. " +
            "Los reportes y las propuestas los pueden consultar quien los envió y el equipo de moderación.",
        "Mapa y conexión" to "Al cargar el mapa, Ruvi solicita estilos y teselas a OpenFreeMap. " +
            "Supabase y OpenFreeMap reciben datos técnicos de conexión, como tu dirección IP, al atender estas solicitudes.",
        "Eliminar datos" to "En Ajustes → Cuenta → Eliminar cuenta puedes confirmar la baja con tu contraseña. " +
            "Se eliminan tu cuenta, recorridos, fotos, votos y solicitudes de Ruvi. El catálogo de líneas, el registro " +
            "de recorridos retirados y las decisiones de moderación pueden conservarse sin el vínculo con tu cuenta. " +
            "En el teléfono que solicita la baja se quitan los datos guardados de esa cuenta; los datos sin cuenta se " +
            "gestionan desde Mis rutas o borrando los datos de la aplicación en Android. Las copias descargadas por " +
            "otros dispositivos se actualizan al volver a conectarse.",
        "Responsable" to "Puedes localizar a Jean Pierre en el perfil enlazado abajo. " +
            "No publiques tu correo, contraseña ni datos de ubicación en un espacio público."
    )),
    TERMINOS("Términos de uso", listOf(
        "Información comunitaria" to "Ruvi muestra recorridos compartidos por la comunidad. " +
            "Las rutas, tarifas y su vigencia pueden cambiar. Confirma la información antes de viajar.",
        "Tus aportes" to "Comparte únicamente información de transporte público y fotos que tengas derecho a publicar. " +
            "Evita incluir domicilios particulares, rostros identificables, documentos u otros datos personales. " +
            "Al publicar permites que Ruvi muestre y distribuya el aporte en su mapa y lo ajuste al organizar el catálogo.",
        "Moderación" to "Puedes reportar contenido inapropiado o inexacto desde el detalle de una línea. " +
            "Ruvi puede resolver reportes, retirar contenido y reunir líneas duplicadas. Usa los votos y reportes de buena fe.",
        "Tu cuenta" to "Protege tus credenciales. Puedes dejar de usar el servicio y eliminar tu cuenta desde Ajustes."
    ))
}

@Composable
internal fun EnlacesLegales() {
    var documento by rememberSaveable { mutableStateOf<DocumentoLegal?>(null) }
    DocumentoLegal.entries.forEach { opcion ->
        TextButton(
            onClick = { documento = opcion },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text(opcion.titulo) }
    }
    documento?.let { actual ->
        val enlaces = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { documento = null },
            title = { Text(actual.titulo) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Espacio.corto)
                ) {
                    actual.secciones.forEach { (titulo, contenido) ->
                        Text(titulo, style = MaterialTheme.typography.titleSmall)
                        Text(contenido)
                    }
                    if (actual == DocumentoLegal.PRIVACIDAD) {
                        TextButton(onClick = {
                            enlaces.openUri("https://github.com/JeanPierreyg15")
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Perfil de Jean Pierre") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { documento = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cerrar")
                }
            }
        )
    }
}
