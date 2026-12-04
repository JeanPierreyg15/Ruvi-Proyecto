package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.ResultadoAuth
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.util.LONGITUD_MINIMA_CONTRASENA
import com.jeanpierre.ruvi.util.contrasenaValida
import com.jeanpierre.ruvi.util.correoValido
import kotlinx.coroutines.launch

@Composable
internal fun PantallaAcceso(
    auth: AuthRepository,
    motivo: String,
    onAcceso: () -> Unit,
    onVolver: () -> Unit
) {
    var registro by rememberSaveable { mutableStateOf(false) }
    var correo by rememberSaveable { mutableStateOf("") }
    var contrasena by remember { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }
    var validar by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    val foco = LocalFocusManager.current
    val alcance = rememberCoroutineScope()

    fun enviar() {
        if (enviando) return
        validar = true
        error = null
        if (!correoValido(correo) || !contrasenaValida(contrasena)) return

        foco.clearFocus()
        enviando = true
        aviso = null
        alcance.launch {
            try {
                val resultado = if (registro) auth.registrarse(correo, contrasena)
                else auth.iniciarSesion(correo, contrasena)
                when (resultado) {
                    ResultadoAuth.Exito -> onAcceso()
                    ResultadoAuth.ConfirmarCorreo -> {
                        registro = false
                        contrasena = ""
                        validar = false
                        aviso = "Revisa tu correo para confirmar la cuenta. Luego vuelve e inicia sesión."
                    }
                    is ResultadoAuth.Error -> error = resultado.mensaje
                }
            } finally {
                enviando = false
            }
        }
    }

    val correoIncorrecto = validar && !correoValido(correo)
    val contrasenaCorta = validar && !contrasenaValida(contrasena)
    val colores = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
    ) {
        EncabezadoSecundario(if (registro) "Crear cuenta" else "Iniciar sesión", onVolver)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
        ) {
            Text(motivo, style = MaterialTheme.typography.titleMedium)
            aviso?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    color = colores.secondaryContainer,
                    contentColor = colores.onSecondaryContainer,
                    shape = MaterialTheme.shapes.medium
                ) { Text(it, Modifier.padding(Espacio.normal)) }
            }
            OutlinedTextField(
                value = correo,
                onValueChange = { correo = it; error = null },
                label = { Text("Correo electrónico") },
                singleLine = true,
                enabled = !enviando,
                isError = correoIncorrecto,
                supportingText = { if (correoIncorrecto) Text("Ingresa un correo electrónico válido.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().descripcionAccion("Correo electrónico")
            )
            OutlinedTextField(
                value = contrasena,
                onValueChange = { contrasena = it; error = null },
                label = { Text("Contraseña") },
                singleLine = true,
                enabled = !enviando,
                isError = contrasenaCorta,
                supportingText = {
                    if (registro || contrasenaCorta) Text("Usa al menos $LONGITUD_MINIMA_CONTRASENA caracteres.")
                },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { enviar() }),
                modifier = Modifier.fillMaxWidth().descripcionAccion("Contraseña")
            )
            error?.let {
                Text(it, color = colores.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            val accion = if (registro) "Crear cuenta" else "Iniciar sesión"
            val texto = if (!enviando) accion else if (registro) "Creando cuenta…" else "Iniciando sesión…"
            Button(
                onClick = ::enviar,
                enabled = !enviando,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).descripcionAccion(texto)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (enviando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(texto)
                }
            }
            val alternativa = if (registro) "Ya tengo una cuenta" else "Crear una cuenta"
            TextButton(
                onClick = {
                    registro = !registro
                    contrasena = ""
                    validar = false
                    error = null
                    aviso = null
                },
                enabled = !enviando,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).descripcionAccion(alternativa)
            ) { Text(alternativa) }
            if (registro) Text("Antes de crear una cuenta, puedes consultar la Política de privacidad y los Términos de uso.")
            EnlacesLegales()
        }
    }
}
