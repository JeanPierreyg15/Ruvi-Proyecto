package com.jeanpierre.ruvi.domain

import kotlinx.coroutines.flow.Flow

interface Conectividad {
    val conectada: Flow<Boolean>
}
