package id.financeplus.mobile

import id.financeplus.mobile.bridge.uniffi.FfiBranchInfo
import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceUiFormatTest {
    @Test
    fun formatIdrMinor_formatsPositiveZeroAndNegativeExactly() {
        assertEquals("Rp 0", formatIdrMinor(0L))
        assertEquals("Rp 125.000", formatIdrMinor(125_000L))
        assertEquals("Rp 88.000.000", formatIdrMinor(88_000_000L))
        assertEquals("-Rp 10.000", formatIdrMinor(-10_000L))
    }

    @Test
    fun defaultUiState_hasEmptyZeroSeededDataAndNeedsOnboarding() {
        val state = FinanceUiState()
        assertTrue(state.needsOnboarding)
        assertTrue(state.accounts.isEmpty())
        assertTrue(state.journals.isEmpty())
        assertTrue(state.captures.isEmpty())
        assertEquals(BrandPalette.EMERALD, state.prefs.palette)
        assertEquals(ThemeMode.SYSTEM, state.prefs.themeMode)
    }

    @Test
    fun navigationTabLabels_areConciseForBottomBarAccessibility() {
        PersonalTab.entries.forEach { tab ->
            assertTrue("Tab ${tab.label} too long", tab.label.length <= 9)
        }
        BusinessTab.entries.forEach { tab ->
            assertTrue("Tab ${tab.label} too long", tab.label.length <= 9)
        }
    }

    @Test
    fun resolveSelectedBranchId_preservesActiveBranchOrFallsBackSafely() {
        val branches = listOf(
            FfiBranchInfo(id = "PUSAT", name = "Kantor Pusat"),
            FfiBranchInfo(id = "BDG", name = "Cabang Bandung"),
        )
        assertEquals("BDG", resolveSelectedBranchId("BDG", branches))
        assertEquals("PUSAT", resolveSelectedBranchId("MISSING", branches))
        assertEquals("PUSAT", resolveSelectedBranchId("", emptyList()))
    }
}
