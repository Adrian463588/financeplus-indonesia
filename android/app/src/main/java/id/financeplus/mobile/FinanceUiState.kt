package id.financeplus.mobile

import id.financeplus.mobile.bridge.uniffi.FfiAiInsightCard
import id.financeplus.mobile.bridge.uniffi.FfiAccount
import id.financeplus.mobile.bridge.uniffi.FfiBranchInfo
import id.financeplus.mobile.bridge.uniffi.FfiBudgetItem
import id.financeplus.mobile.bridge.uniffi.FfiBusinessCapture
import id.financeplus.mobile.bridge.uniffi.FfiCashflowForecast90d
import id.financeplus.mobile.bridge.uniffi.FfiCategoryBucketMap
import id.financeplus.mobile.bridge.uniffi.FfiDebtAccount
import id.financeplus.mobile.bridge.uniffi.FfiDebtStrategyComparison
import id.financeplus.mobile.bridge.uniffi.FfiDuplicateMatch
import id.financeplus.mobile.bridge.uniffi.FfiEnvelopeConfig
import id.financeplus.mobile.bridge.uniffi.FfiEvidenceRecord
import id.financeplus.mobile.bridge.uniffi.FfiExtractedReceipt
import id.financeplus.mobile.bridge.uniffi.FfiFinancialReport
import id.financeplus.mobile.bridge.uniffi.FfiInvestmentHolding
import id.financeplus.mobile.bridge.uniffi.FfiJournalEntry
import id.financeplus.mobile.bridge.uniffi.FfiMerchantCorrectionRule
import id.financeplus.mobile.bridge.uniffi.FfiMonteCarloResult
import id.financeplus.mobile.bridge.uniffi.FfiMonthlyRecap
import id.financeplus.mobile.bridge.uniffi.FfiOcrSuggestion
import id.financeplus.mobile.bridge.uniffi.FfiParetoAnalysis
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.bridge.uniffi.FfiPersonalAnalytics
import id.financeplus.mobile.bridge.uniffi.FfiPosCashCount
import id.financeplus.mobile.bridge.uniffi.FfiRebalanceReport
import id.financeplus.mobile.bridge.uniffi.FfiVoiceExpenseDraft
import id.financeplus.mobile.bridge.uniffi.FfiReceiptImpactPreview
import id.financeplus.mobile.bridge.uniffi.FfiReceiptQueueItem
import id.financeplus.mobile.bridge.uniffi.FfiReceiptRecord
import id.financeplus.mobile.bridge.uniffi.FfiRecurringReminder
import id.financeplus.mobile.bridge.uniffi.FfiReportingSnapshot
import id.financeplus.mobile.bridge.uniffi.FfiSalaryPlan
import id.financeplus.mobile.bridge.uniffi.FfiSavingsGoal
import id.financeplus.mobile.bridge.uniffi.FfiStockOpnameItem
import id.financeplus.mobile.bridge.uniffi.FfiWorkspace
import id.financeplus.mobile.core.platform.KnownWorkspace
import id.financeplus.mobile.core.platform.NormalizedRect
import id.financeplus.mobile.core.platform.UserPreferences

enum class PersonalTab(val label: String) {
    RINGKASAN("Beranda"),
    TRANSAKSI("Catatan"),
    ANGGARAN("Anggaran"),
    LAPORAN("Laporan"),
}

enum class BusinessTab(val label: String) {
    RINGKASAN("Beranda"),
    AKTIVITAS("Aktivitas"),
    DOKUMEN("Dokumen"),
    TRANSFER("Sinkron"),
}

fun resolveSelectedBranchId(previous: String, branches: List<FfiBranchInfo>): String {
    if (branches.isEmpty()) return previous.ifBlank { "PUSAT" }
    return branches.firstOrNull { it.id == previous }?.id ?: branches.first().id
}

fun resolveRemainingWorkspaceId(remaining: List<KnownWorkspace>): String? =
    remaining.firstOrNull()?.id

data class OcrPendingDraft(
    val mime: String,
    val bytes: ByteArray,
    val rawText: String,
    val suggestion: FfiOcrSuggestion,
    val evidenceId: String? = null,
)

data class ActiveReceiptReview(
    val queueId: String? = null,
    val evidenceId: String? = null,
    val phashHex: String = "",
    val imageBytes: ByteArray? = null,
    val totalBox: NormalizedRect? = null,
    val draft: FfiExtractedReceipt,
    val duplicate: FfiDuplicateMatch? = null,
    val impact: FfiReceiptImpactPreview? = null,
    val splitMixedBasket: Boolean = false,
)

data class FinanceUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val isLocked: Boolean = false,
    val needsOnboarding: Boolean = true,
    val prefs: UserPreferences = UserPreferences(),
    val workspace: FfiWorkspace? = null,
    val accounts: List<FfiAccount> = emptyList(),
    val journals: List<FfiJournalEntry> = emptyList(),
    val budgets: List<FfiBudgetItem> = emptyList(),
    val goals: List<FfiSavingsGoal> = emptyList(),
    val reminders: List<FfiRecurringReminder> = emptyList(),
    val salaryPlan: FfiSalaryPlan? = null,
    val categoryBuckets: List<FfiCategoryBucketMap> = emptyList(),
    val personalAnalytics: FfiPersonalAnalytics? = null,
    val monthlyRecap: FfiMonthlyRecap? = null,
    val evidenceList: List<FfiEvidenceRecord> = emptyList(),
    val receiptQueue: List<FfiReceiptQueueItem> = emptyList(),
    val receipts: List<FfiReceiptRecord> = emptyList(),
    val merchantRules: List<FfiMerchantCorrectionRule> = emptyList(),
    val aiInsights: List<FfiAiInsightCard> = emptyList(),
    val activeReceiptReview: ActiveReceiptReview? = null,
    val isExtractingReceipt: Boolean = false,
    val cloudByokConfigured: Boolean = false,
    val paretoAnalysis: FfiParetoAnalysis? = null,
    val envelopeConfigs: List<FfiEnvelopeConfig> = emptyList(),
    val debts: List<FfiDebtAccount> = emptyList(),
    val debtComparison: FfiDebtStrategyComparison? = null,
    val holdings: List<FfiInvestmentHolding> = emptyList(),
    val rebalanceReport: FfiRebalanceReport? = null,
    val cashflowForecast90d: FfiCashflowForecast90d? = null,
    val monteCarlo: FfiMonteCarloResult? = null,
    val pendingVoiceDraft: FfiVoiceExpenseDraft? = null,
    val reportPeriodKind: FfiPeriodKind = FfiPeriodKind.MONTHLY,
    val reportAnchorDate: String = "",
    val reportCustomEndDate: String = "",
    val report: FfiFinancialReport? = null,
    val branches: List<FfiBranchInfo> = emptyList(),
    val selectedBranchId: String = "PUSAT",
    val captures: List<FfiBusinessCapture> = emptyList(),
    val posCounts: List<FfiPosCashCount> = emptyList(),
    val stockItems: List<FfiStockOpnameItem> = emptyList(),
    val snapshot: FfiReportingSnapshot? = null,
    val searchQuery: String = "",
    val pendingOcr: OcrPendingDraft? = null,
    val safSyncInProgress: Boolean = false,
    val safLastError: String? = null,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
)
