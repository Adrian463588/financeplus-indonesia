package id.financeplus.mobile

import id.financeplus.mobile.bridge.uniffi.FfiAccount
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiAccountSubtype
import id.financeplus.mobile.bridge.uniffi.FfiBranchInfo
import id.financeplus.mobile.bridge.uniffi.FfiBudgetItem
import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.platform.KnownWorkspace
import id.financeplus.mobile.ui.JournalMoneyDirection
import id.financeplus.mobile.ui.journalMoneyDirection
import id.financeplus.mobile.ui.resolveBudgetDialogInitial
import id.financeplus.mobile.ui.savingsRateLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceUiFormatTest {
    @Test
    fun moneyDirectionFollowsPostingLegs() {
        val revenue = FfiAccountKind.REVENUE
        val expense = FfiAccountKind.EXPENSE
        val asset = FfiAccountKind.ASSET
        assertEquals(JournalMoneyDirection.INCOME, journalMoneyDirection(listOf(asset to true, revenue to false)))
        assertEquals(JournalMoneyDirection.EXPENSE, journalMoneyDirection(listOf(expense to true, asset to false)))
        assertEquals(JournalMoneyDirection.INCOME, journalMoneyDirection(listOf(expense to false, asset to true)))
        assertEquals(JournalMoneyDirection.NEUTRAL, journalMoneyDirection(listOf(asset to true, asset to false)))
        assertEquals(JournalMoneyDirection.NEUTRAL, journalMoneyDirection(listOf(expense to true, revenue to false)))
        assertEquals(JournalMoneyDirection.NEUTRAL, journalMoneyDirection(listOf(null to true, revenue to false)))
    }

    @Test
    fun savingsRateUsesProvidedBasisPointsAndIndonesianDecimal() {
        assertEquals("98,2%", savingsRateLabel(9820))
        assertEquals("-12,34%", savingsRateLabel(-1234))
        assertEquals("—", savingsRateLabel(null))
    }

    @Test
    fun formatIdrMinor_formatsPositiveZeroAndNegativeExactly() {
        assertEquals("Rp 0", formatIdrMinor(0L))
        assertEquals("Rp 125.000", formatIdrMinor(125_000L))
        assertEquals("Rp 88.000.000", formatIdrMinor(88_000_000L))
        assertEquals("-Rp 10.000", formatIdrMinor(-10_000L))
        assertEquals("-Rp 9.223.372.036.854.775.808", formatIdrMinor(Long.MIN_VALUE))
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

    @Test
    fun resolveBudgetDialogInitial_prefillsTargetCategoryOrExistingLimit() {
        val categories = listOf(
            FfiAccount("1", "ws", "6100", "Makan & Minum", FfiAccountKind.EXPENSE, FfiAccountSubtype.GENERAL, true, 0),
            FfiAccount("2", "ws", "6110", "Transport", FfiAccountKind.EXPENSE, FfiAccountSubtype.GENERAL, true, 0),
        )
        val budgets = listOf(
            FfiBudgetItem("b2", "ws", "6110", "Transport", "2026-12", 750_000, 120_000),
        )
        assertEquals("6110" to "750000", resolveBudgetDialogInitial(budgets, categories, "6110"))
        assertEquals("6100" to "", resolveBudgetDialogInitial(budgets, categories, null))
    }

    @Test
    fun resolveRemainingWorkspaceId_picksFirstSurvivingWorkspace() {
        val remaining = listOf(
            KnownWorkspace("perusahaan-1", "Cabang Pusat", "business"),
        )
        assertEquals("perusahaan-1", resolveRemainingWorkspaceId(remaining))
        assertNull(resolveRemainingWorkspaceId(emptyList()))
    }
}
