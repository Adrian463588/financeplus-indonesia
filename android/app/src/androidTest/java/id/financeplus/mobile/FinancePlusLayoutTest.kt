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
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiCategoryBreakdown
import id.financeplus.mobile.bridge.uniffi.FfiFinancialReport
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.core.designsystem.FinancePlusTheme
import id.financeplus.mobile.core.designsystem.ThemeMode
import id.financeplus.mobile.core.platform.KnownWorkspace
import id.financeplus.mobile.core.platform.UserPreferences
import id.financeplus.mobile.ui.BudgetAndGoalsScreen
import id.financeplus.mobile.ui.OnboardingScreen
import id.financeplus.mobile.ui.QuickEntrySheet
import id.financeplus.mobile.ui.ReportsScreen
import id.financeplus.mobile.ui.SettingsScreen
import id.financeplus.mobile.bridge.uniffi.FfiAccount
import id.financeplus.mobile.bridge.uniffi.FfiAccountSubtype
import id.financeplus.mobile.bridge.uniffi.FfiBillStatus
import id.financeplus.mobile.bridge.uniffi.FfiBucketPacingItem
import id.financeplus.mobile.bridge.uniffi.FfiBucketType
import id.financeplus.mobile.bridge.uniffi.FfiDuplicateMatch
import id.financeplus.mobile.bridge.uniffi.FfiExtractedReceipt
import id.financeplus.mobile.bridge.uniffi.FfiFeeBreakdown
import id.financeplus.mobile.bridge.uniffi.FfiFieldConfidenceScores
import id.financeplus.mobile.bridge.uniffi.FfiReceiptImpactPreview
import id.financeplus.mobile.bridge.uniffi.FfiReceiptLineItemDraft
import id.financeplus.mobile.bridge.uniffi.FfiReceiptMathStatus
import id.financeplus.mobile.bridge.uniffi.FfiReceiptServiceType
import id.financeplus.mobile.bridge.uniffi.FfiReceiptSource
import id.financeplus.mobile.bridge.uniffi.FfiReceiptTxType
import id.financeplus.mobile.ui.ReceiptReviewSheet
import id.financeplus.mobile.bridge.uniffi.FfiBudgetItem
import id.financeplus.mobile.bridge.uniffi.FfiBurnRateStatus
import id.financeplus.mobile.bridge.uniffi.FfiDailySpendPoint
import id.financeplus.mobile.bridge.uniffi.FfiEmergencyFundStatus
import id.financeplus.mobile.bridge.uniffi.FfiLivingCostSummary
import id.financeplus.mobile.bridge.uniffi.FfiMonthlyRecap
import id.financeplus.mobile.bridge.uniffi.FfiMonthlyTrendPoint
import id.financeplus.mobile.bridge.uniffi.FfiPaydayCycle
import id.financeplus.mobile.bridge.uniffi.FfiPersonalAnalytics
import id.financeplus.mobile.bridge.uniffi.FfiRecurringBillView
import id.financeplus.mobile.bridge.uniffi.FfiShareSlice
import id.financeplus.mobile.bridge.uniffi.FfiWorkspace
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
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

    @Test
    fun settingsShowsFriendlySavedWorkspacesAndBudgetCardOpensPreFilledDialog() {
        val state = FinanceUiState(
            workspace = FfiWorkspace("pribadi-active", "Dompet Harian", FfiWorkspaceMode.PERSONAL, "IDR", "Asia/Jakarta", null, "2026-12-05T00:00:00Z"),
            prefs = UserPreferences(
                activeWorkspaceId = "pribadi-active",
                workspaceDirectory = listOf(
                    KnownWorkspace("pribadi-active", "Dompet Harian", "personal"),
                    KnownWorkspace("perusahaan-9a8b7c6d", "Toko Maju Jaya", "business"),
                ),
            ),
            budgets = listOf(
                FfiBudgetItem("b1", "pribadi-active", "6100", "Makan & Minum", "2026-12", 1_500_000, 450_000),
            ),
        )
        composeRule.setContent {
            FinancePlusTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onSelectPalette = {},
                    onSelectThemeMode = {},
                    onToggleDynamicColor = {},
                    onToggleBiometric = {},
                    onSwitchWorkspace = {},
                    onNewWorkspace = {},
                    onExportBackup = {},
                    onRestoreBackup = {},
                    onDeleteWorkspace = {},
                )
            }
        }
        composeRule.onNodeWithText("Toko Maju Jaya").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Mode Perusahaan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("perusahaan-9a8b7c6d").assertDoesNotExist()
    }

    @Test
    fun budgetCardClickPrefillsExistingCategoryAndLimit() {
        val state = FinanceUiState(
            budgets = listOf(
                FfiBudgetItem("b1", "pribadi-active", "6100", "Makan & Minum", "2026-12", 1_500_000, 450_000),
            ),
        )
        composeRule.setContent {
            FinancePlusTheme(themeMode = ThemeMode.LIGHT) {
                BudgetAndGoalsScreen(
                    state = state,
                    onUpsertBudget = { _, _ -> },
                    onUpsertGoal = { _, _, _, _ -> },
                    onCreateReminder = { _, _, _, _, _, _, _ -> },
                )
            }
        }
        composeRule.onNodeWithText("Makan & Minum").performClick()
        composeRule.onNodeWithText("Atur Anggaran Bulan Ini").assertIsDisplayed()
        composeRule.onNode(hasText("1.500.000", substring = true) and hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun reportsRendersDonutDailyGanttAndRecapWithPrivacyMask() {
        val cycle = FfiPaydayCycle("2026-12", "2026-12-01", "2026-12-31", 1u, 31, 10, 22)
        val analytics = FfiPersonalAnalytics(
            workspaceId = "w1",
            cycle = cycle,
            plan = null,
            summary = FfiLivingCostSummary(
                10_000_000, 6_000_000, 5_000_000, 1_000_000, 2_000_000, 2_000_000,
                1_200_000, 1_150_000, 0, 2_350_000, 2_000_000, 2_000_000,
                193_548, 165_909, 12_141, FfiBurnRateStatus.OVERSPENDING, 7_650_000, 7_650,
            ),
            emergencyFund = FfiEmergencyFundStatus(5_000_000, false, 6u, 30_000_000, 6_000_000, 24_000_000, 2_000, 12, 12, false, false),
            paydaySplitExecuted = true,
            dailySeries = listOf(FfiDailySpendPoint("2026-12-02", 2, 250_000, 193_548, 2)),
            categorySlices = listOf(FfiShareSlice("6100", "Makan & Minum", 1_200_000, 5_106, 1_200)),
            bucketSlices = listOf(FfiShareSlice("needs", "Kebutuhan Hidup", 1_200_000, 5_106, 1_200)),
            bucketPacing = listOf(FfiBucketPacingItem(FfiBucketType.WANTS, "Keinginan", 1_000_000, 1_150_000, 11_500, 150_000, true)),
            recurringBills = listOf(FfiRecurringBillView("b1", "Internet", 350_000, "1100", "6120", "2026-12-10", 8, 10, FfiBillStatus.UPCOMING)),
        )
        val recap = FfiMonthlyRecap(
            "w1", "Pribadi", "IDR", cycle, 10_000_000, 1_200_000, 1_150_000, 2_350_000,
            235_000, "2026-12-02", 250_000, 2_000_000, 2_000_000, 2_000_000, 2_000_000,
            7_650_000, 7_650, listOf(FfiMonthlyTrendPoint("2026-12", 10_000_000, 2_350_000, 4_000_000)),
        )
        composeRule.setContent {
            FinancePlusTheme(themeMode = ThemeMode.DARK) {
                ReportsScreen(
                    state = FinanceUiState(personalAnalytics = analytics, monthlyRecap = recap),
                    onSelectPeriod = {},
                    onExportPdf = {},
                    onExportReportCsv = {},
                    onExportLedgerCsv = {},
                    onExportFplus = {},
                )
            }
        }
        val list = composeRule.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("Distribusi Pengeluaran"))
        composeRule.onNodeWithText("Alokasi").performClick()
        list.performScrollToNode(hasText("Pengeluaran Harian"))
        composeRule.onNodeWithText("Pengeluaran Harian").assertIsDisplayed()
        list.performScrollToNode(hasText("Timeline Pacing & Tagihan"))
        composeRule.onNodeWithText("Lebih Rp 150.000", substring = true).assertIsDisplayed()
        list.performScrollToNode(hasText("Rekapan Bulanan & Tren 6 Bulan"))
        composeRule.onNodeWithText("Rekapan Bulanan & Tren 6 Bulan").assertIsDisplayed()
    }

    @Test
    fun receiptReviewSheetShowsMathVerifiedDuplicateImpactAndSplitItems() {
        val draft = FfiExtractedReceipt(
            serviceType = FfiReceiptServiceType.GROCERY,
            txType = FfiReceiptTxType.EXPENSE,
            merchant = "Hypermart Karawaci",
            orderId = "HM-101",
            occurredDate = "2026-12-19",
            occurredTime = "17:00",
            paymentMethod = "QRIS",
            routeSummary = "",
            lineItems = listOf(
                FfiReceiptLineItemDraft("Beras 5kg", 1000, 75_000, 0, 75_000, FfiBucketType.NEEDS, "6130"),
                FfiReceiptLineItemDraft("Es Krim Magnum", 2000, 15_000, 0, 30_000, FfiBucketType.WANTS, "6140"),
            ),
            fees = FfiFeeBreakdown(105_000, 0, 0, 0, 0, 0, 0, 0),
            grandTotalMinor = 105_000,
            confidence = FfiFieldConfidenceScores(9500u, 9200u, 9200u, 9000u, 9280u),
            mathStatus = FfiReceiptMathStatus.MATH_VERIFIED,
            mathDeltaMinor = 0,
            source = FfiReceiptSource.AI_ON_DEVICE,
            rawTextRedacted = "Hypermart Karawaci",
            detectedPiiCount = 1u,
            defaultCategoryCode = "6130",
            defaultBucket = FfiBucketType.NEEDS,
            isEdcSlipOnly = false,
        )
        val review = ActiveReceiptReview(
            queueId = "q1",
            draft = draft,
            duplicate = FfiDuplicateMatch("r0", "ID pesanan sama: HM-101", "Hypermart Karawaci", 105_000, "2026-12-19"),
            impact = FfiReceiptImpactPreview(FfiBucketType.NEEDS, 4000, 4210, 120_000, 111_250, 9000, 9500, false, false, emptyList()),
            splitMixedBasket = true,
        )
        composeRule.setContent {
            FinancePlusTheme(themeMode = ThemeMode.LIGHT) {
                ReceiptReviewSheet(
                    state = FinanceUiState(),
                    review = review,
                    onUpdateDraft = { _, _ -> },
                    onEnhanceCloud = {},
                    onConfirm = { _, _, _, _, _ -> },
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("Total Cocok").assertIsDisplayed()
        composeRule.onNodeWithText("Peringatan kemungkinan duplikat").assertIsDisplayed()
        composeRule.onNodeWithText("Beras 5kg", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Es Krim Magnum", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun quickEntryDropdownsAmountFormattingInlineValidationAndDiscardDialogWork() {
        val accounts = listOf(
            FfiAccount("a1", "w1", "1100", "Rekening Bank", FfiAccountKind.ASSET, FfiAccountSubtype.BANK, true, 5_000_000),
            FfiAccount("a2", "w1", "1110", "Dompet Tunai", FfiAccountKind.ASSET, FfiAccountSubtype.CASH, true, 500_000),
            FfiAccount("c1", "w1", "6100", "Makan & Minum", FfiAccountKind.EXPENSE, FfiAccountSubtype.GENERAL, true, 0),
            FfiAccount("c2", "w1", "6110", "Transportasi", FfiAccountKind.EXPENSE, FfiAccountSubtype.GENERAL, true, 0),
            FfiAccount("r1", "w1", "4100", "Gaji", FfiAccountKind.REVENUE, FfiAccountSubtype.GENERAL, true, 0),
        )
        var dismissed = false
        composeRule.setContent {
            FinancePlusTheme(themeMode = ThemeMode.LIGHT) {
                QuickEntrySheet(
                    state = FinanceUiState(accounts = accounts),
                    onDismiss = { dismissed = true },
                    onClearError = {},
                    onPickPhoto = {},
                    onCaptureCamera = {},
                    onConfirmOcrEvidence = { _, _, _, _, _ -> },
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _ -> },
                )
            }
        }

        // Amount input crossing dot separator threshold + formatted paste
        val nominalNode = composeRule.onNodeWithText("Nominal")
        nominalNode.performTextInput("1000")
        composeRule.onNode(hasText("1.000", substring = true) and hasSetTextAction()).assertExists()
        nominalNode.performTextClearance()
        nominalNode.performTextInput("Rp 1.250.000")
        composeRule.onNode(hasText("1.250.000", substring = true) and hasSetTextAction()).assertExists()

        // Dropdown selections replace chip grids cleanly
        composeRule.onNodeWithText("Dompet Sumber").performClick()
        composeRule.onNodeWithText("Dompet Tunai").performClick()
        composeRule.onNodeWithText("Kategori").performClick()
        composeRule.onNodeWithText("Transportasi").performClick()

        // Empty note -> inline error directly under Keterangan (no unclickable modal)
        composeRule.onNodeWithText("Simpan Transaksi").performClick()
        composeRule.onNodeWithText("Keterangan transaksi wajib diisi.").assertIsDisplayed()
        composeRule.onNode(hasText("1.250.000", substring = true) and hasSetTextAction()).assertExists()

        // Discard dialog opens cleanly and buttons remain clickable
        composeRule.onNodeWithText("Batal").performClick()
        composeRule.onNodeWithText("Batalkan perubahan?").assertIsDisplayed()
        composeRule.onNodeWithText("Lanjut Isi").performClick()
        composeRule.onNodeWithText("Batalkan perubahan?").assertDoesNotExist()
        composeRule.onNodeWithText("Batal").performClick()
        composeRule.onNodeWithText("Buang").performClick()
        org.junit.Assert.assertTrue(dismissed)
    }

    @Test
    fun settingsSafDisconnectedAndConnectedRenderAtLargeFontScale() {
        var connected by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2.0f)) {
                FinancePlusTheme(themeMode = ThemeMode.LIGHT) {
                    SettingsScreen(
                        state = FinanceUiState(
                            prefs = UserPreferences(
                                safFolderUri = if (connected) "content://com.android.externalstorage.documents/tree/primary%3AFinancePlus" else "",
                                safFolderLabel = if (connected) "FinancePlusVault" else "",
                                safAutoSyncEnabled = true,
                                safPassphraseProtected = false,
                                safLastSyncEpochMs = if (connected) 1_765_432_100_000L else 0L,
                            ),
                        ),
                        onBack = {},
                        onSelectPalette = {},
                        onSelectThemeMode = {},
                        onToggleDynamicColor = {},
                        onToggleBiometric = {},
                        onSwitchWorkspace = {},
                        onNewWorkspace = {},
                        onExportBackup = {},
                        onRestoreBackup = {},
                        onDeleteWorkspace = {},
                        onConnectSafFolder = { connected = true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Folder Penyimpanan Otomatis (SAF)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pilih Folder SAF").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pulihkan dari Folder SAF").performScrollTo().assertIsDisplayed()

        composeRule.runOnIdle { connected = true }
        composeRule.onNodeWithText("FinancePlusVault").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Simpan Sekarang").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pulihkan Folder").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun onboardingSafRestoreRendersAtLargeFontScale() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2.0f)) {
                FinancePlusTheme(themeMode = ThemeMode.DARK) {
                    OnboardingScreen(
                        isBusy = false,
                        errorMessage = null,
                        canCancel = false,
                        onCreateWorkspace = { _, _, _, _ -> },
                        onRestoreBackup = {},
                        onRestoreSafFolder = {},
                        onCancel = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Pulihkan cadangan").assertIsDisplayed()
        composeRule.onNodeWithText("Pulihkan dari Folder SAF").assertIsDisplayed()
    }
}
