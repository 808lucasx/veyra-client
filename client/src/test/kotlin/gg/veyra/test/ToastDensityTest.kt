package gg.veyra.test

import gg.veyra.client.gui.toast.density
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ToastDensityTest {
    private companion object {
        const val DELTA = 1e-4f
    }

    // OneConfig lays toasts out at half the GUI scale; viewHeight is in those units
    private fun effective(guiScale: Int, windowHeight: Float): Float {
        val scale = guiScale * 0.5f
        return density(scale, windowHeight / scale) * scale
    }

    @Test
    fun `1080p at auto GUI scale is capped near 1_5x instead of 2x`() {
        assertEquals(1.5f, effective(4, 1080f), DELTA)
    }

    @Test
    fun `GUI scale 1 is lifted to 1x so text stays readable`() {
        assertEquals(1f, effective(1, 1080f), DELTA)
    }

    @Test
    fun `scales already in range are left alone`() {
        assertEquals(1f, effective(2, 1080f), DELTA)
        assertEquals(1.5f, effective(3, 1080f), DELTA)
    }

    @Test
    fun `larger windows allow a larger card`() {
        assertEquals(2f, effective(6, 1440f), DELTA)
    }

    @Test
    fun `tiny windows never drop below three quarters`() {
        assertEquals(0.75f, effective(1, 300f), DELTA)
    }

    @Test
    fun `an unset viewport leaves sizes untouched`() {
        assertEquals(1f, density(0f, 0f), DELTA)
    }
}
