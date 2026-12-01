package com.jeanpierre.ruvi.data

class ConfiguracionSupabase(
    val url: String,
    /** Publishable key de Supabase. El nombre del parámetro se conserva para el cliente común. */
    val claveAnon: String
) {
    val disponible: Boolean
        get() = url.isNotBlank() && claveAnon.isNotBlank()
}
