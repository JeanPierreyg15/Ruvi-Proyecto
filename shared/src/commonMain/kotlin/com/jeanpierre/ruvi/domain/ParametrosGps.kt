package com.jeanpierre.ruvi.domain

internal object ParametrosGps {
    const val PRECISION_BUENA_M = 15f
    const val PRECISION_INICIAL_M = PRECISION_BUENA_M
    const val PRECISION_MAXIMA_M = 20f
    const val ESPERA_PRECISION_INICIAL_MS = 10_000L
    const val DISTANCIA_MINIMA_M = 5f
    const val INTERVALO_MS = 2_000L
    const val VELOCIDAD_MAXIMA_M_S = 40.0
    const val SALTOS_PARA_REANCLAR = 3
    const val VIGENCIA_INDICADOR_MS = 12_000L

    // Una primera ancla más precisa reduce zigzags; ajustar estos límites con grabaciones reales.
}
