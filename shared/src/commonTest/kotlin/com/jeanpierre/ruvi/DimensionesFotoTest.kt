package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.dimensionesFoto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DimensionesFotoTest {
    @Test
    fun limitaAmbasOrientacionesSinEstirar() {
        assertEquals(1280 to 960, dimensionesFoto(4000, 3000))
        assertEquals(960 to 1280, dimensionesFoto(3000, 4000))
    }

    @Test
    fun noAmpliaNiRedondeaUnaDimensionACero() {
        assertEquals(640 to 480, dimensionesFoto(640, 480))
        assertEquals(1280 to 1, dimensionesFoto(100_000, 1))
        assertFailsWith<IllegalArgumentException> { dimensionesFoto(-1, 1) }
    }
}
