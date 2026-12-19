package id.financeplus.mobile.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartMathTest {
    @Test
    fun classifyDailyBarSeverity_respectsThresholdBands() {
        assertEquals(DailyBarSeverity.UNDER_OR_ON_LIMIT, classifyDailyBarSeverity(100_000, 100_000))
        assertEquals(DailyBarSeverity.NEAR_LIMIT, classifyDailyBarSeverity(115_000, 100_000))
        assertEquals(DailyBarSeverity.OVER_LIMIT, classifyDailyBarSeverity(130_000, 100_000))
        assertEquals(DailyBarSeverity.UNDER_OR_ON_LIMIT, classifyDailyBarSeverity(50_000, 0))
    }

    @Test
    fun hitTestDonutSlice_selectsRingAndIgnoresCenterHole() {
        val sweeps = listOf(180f, 180f)
        assertNull(hitTestDonutSlice(100f, 100f, 200f, 200f, sweeps))
        assertEquals(0, hitTestDonutSlice(170f, 100f, 200f, 200f, sweeps))
        assertEquals(1, hitTestDonutSlice(30f, 100f, 200f, 200f, sweeps))
    }

    @Test
    fun bpsPercentLabel_formatsCleanlyAndGuardsNull() {
        assertEquals("—", bpsPercentLabel(null))
        assertEquals("75%", bpsPercentLabel(7_500))
        assertEquals("98,2%", bpsPercentLabel(9_820))
    }
}
