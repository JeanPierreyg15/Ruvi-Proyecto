package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.ResultadoAuth
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconosRuvi
import com.jeanpierre.ruvi.util.LONGITUD_MINIMA_CONTRASENA
import com.jeanpierre.ruvi.util.contrasenaValida
import com.jeanpierre.ruvi.util.correoValido
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import ruvi.shared.generated.resources.Res
import ruvi.shared.generated.resources.ruvi_isotipo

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
    var mostrarContrasena by remember { mutableStateOf(false) }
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
                        mostrarContrasena = false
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
        ColumnaAcceso(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = Espacio.corto),
                horizontalArrangement = Arrangement.spacedBy(Espacio.normal),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = MaterialTheme.shapes.large, color = Color(0xFF003B38)) {
                    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                        Image(painterResource(Res.drawable.ruvi_isotipo), null, Modifier.size(60.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Espacio.minimo)) {
                    Text(if (registro) "Empieza en Ruvi" else "Te damos la bienvenida", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (registro) "Crea tu cuenta para guardar y compartir rutas." else motivo,
                        color = colores.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            aviso?.let {
                Surface(
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    color = colores.secondaryContainer,
                    contentColor = colores.onSecondaryContainer,
                    shape = MaterialTheme.shapes.medium
                ) { Text(it, Modifier.padding(Espacio.normal)) }
            }
            TarjetaRuvi {
                OutlinedTextField(
                    value = correo,
                    onValueChange = { correo = it; error = null },
                    label = { Text("Correo electrónico") },
                    shape = MaterialTheme.shapes.medium,
                    leadingIcon = { Icon(IconosRuvi.Correo, null) },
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
                    shape = MaterialTheme.shapes.medium,
                    leadingIcon = { Icon(IconosRuvi.Candado, null) },
                    trailingIcon = {
                        IconButton(onClick = { mostrarContrasena = !mostrarContrasena }, enabled = !enviando) {
                            Icon(
                                if (mostrarContrasena) IconosRuvi.Ocultar else IconosRuvi.Mostrar,
                                if (mostrarContrasena) "Ocultar contraseña" else "Mostrar contraseña"
                            )
                        }
                    },
                    singleLine = true,
                    enabled = !enviando,
                    isError = contrasenaCorta,
                    supportingText = {
                        if (registro || contrasenaCorta) Text("Usa al menos $LONGITUD_MINIMA_CONTRASENA caracteres.")
                    },
                    visualTransformation = if (mostrarContrasena) VisualTransformation.None else PasswordVisualTransformation(),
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    if (enviando) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(texto)
                        }
                    } else EtiquetaAccion(if (registro) IconosRuvi.AgregarCuenta else IconosRuvi.Entrar, texto)
                }
                val alternativa = if (registro) "Ya tengo una cuenta" else "Crear una cuenta"
                OutlinedButton(
                    onClick = {
                        registro = !registro
                        contrasena = ""
                        mostrarContrasena = false
                        validar = false
                        error = null
                        aviso = null
                    },
                    enabled = !enviando,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { EtiquetaAccion(if (registro) IconosRuvi.Entrar else IconosRuvi.AgregarCuenta, alternativa) }
            }
            Spacer(Modifier.weight(1f))
            Surface(
                Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colores.surfaceContainer
            ) {
                Column(Modifier.padding(horizontal = Espacio.corto, vertical = Espacio.minimo)) {
                    EnlacesLegales()
                }
            }
        }
    }
}

@Composable
private fun ColumnaAcceso(modifier: Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight).padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto),
            content = contenido
        )
    }
}
