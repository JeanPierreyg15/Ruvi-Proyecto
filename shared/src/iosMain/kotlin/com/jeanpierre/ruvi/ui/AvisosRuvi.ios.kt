package com.jeanpierre.ruvi.ui

import androidx.compose.runtime.Composable

// El arranque y la grabación en iOS se abordarán en la Fase E.
@Composable
internal actual fun sinConexion(): Boolean = false

@Composable
internal actual fun requiereAvisoDePermisos(): Boolean = false

@Composable
internal actual fun AjustarContrasteBarras(oscuro: Boolean) = Unit
