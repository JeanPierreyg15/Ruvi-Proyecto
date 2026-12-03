package com.jeanpierre.ruvi.domain

import androidx.compose.runtime.Composable

data class EntradaFoto(val referencia: String, val temporal: Boolean = false)

interface CapturaFoto {
    @Composable
    fun preparar(alRecibir: (EntradaFoto) -> Unit, alFallar: (String) -> Unit): SelectorFoto
}

interface SelectorFoto {
    fun abrirGaleria()
    fun abrirCamara()
}
