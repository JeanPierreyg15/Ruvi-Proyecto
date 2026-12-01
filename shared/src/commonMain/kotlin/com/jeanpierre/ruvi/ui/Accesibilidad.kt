package com.jeanpierre.ruvi.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

internal fun Modifier.descripcionAccion(descripcion: String): Modifier =
    semantics { contentDescription = descripcion }
