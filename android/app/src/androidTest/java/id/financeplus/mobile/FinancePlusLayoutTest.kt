package id.financeplus.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiCategoryBreakdown
import id.financeplus.mobile.bridge.uniffi.FfiFinancialReport
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.core.designsystem.FinancePlusTheme
import id.financeplus.mobile.core.designsystem.ThemeMode
import id.financeplus.mobile.ui.ReportsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinancePlusLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun enlargedReportKeepsPeriodSelectionAndExpenseRowReachable() {
        val expense = FfiCategoryBreakdown("6100", "Makan & Minum", FfiAccountKind.EXPENSE, 90_000, 0, -90_000, 79_500)
        val report = FfiFinancialReport(
            workspaceId = "layout-test",
            workspaceName = "Keuangan Pribadi",
            currency = "IDR",
            periodLabel = "2026-12",
            startDate = "2026-12-01",
            endDate = "2026-12-31",
            incomeMinor = 5_000_000,
            expenseMinor = 90_000,
            netCashflowMinor = 4_910_000,
            endingCashMinor = 4_910_000,
            totalAssetsMinor = 4_910_000,
            totalLiabilitiesMinor = 0,
            netWorthMinor = 4_910_000,
            savingsRateBps = 9_820,
            postedJournalCount = 2,
            rows = listOf(expense),
        )

        composeRule.setContent {
            var period by remember { mutableStateOf(FfiPeriodKind.MONTHLY) }
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                FinancePlusTheme(themeMode = ThemeMode.DARK) {
                    Box(Modifier.width(320.dp).fillMaxHeight()) {
                        ReportsScreen(
                            state = FinanceUiState(report = report, reportPeriodKind = period),
                            onSelectPeriod = { period = it },
                            onExportPdf = {},
                            onExportReportCsv = {},
                            onExportLedgerCsv = {},
                            onExportFplus = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Tahunan").performScrollTo().performClick().assertIsSelected()
        val reportList = composeRule.onNode(hasScrollToIndexAction())
        reportList.performScrollToNode(hasText("98,2%"))
        composeRule.onNodeWithText("98,2%").assertIsDisplayed()
        reportList.performScrollToNode(hasText("Makan & Minum"))
        composeRule.onNodeWithText("Makan & Minum").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 79.500").assertIsDisplayed()
        composeRule.onNodeWithText("Arus periode", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("6100", substring = true).assertDoesNotExist()
    }
}
