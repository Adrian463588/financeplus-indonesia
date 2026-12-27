package id.financeplus.mobile.core.bridge

import id.financeplus.mobile.bridge.uniffi.FfiAiInsightCard
import id.financeplus.mobile.bridge.uniffi.FfiAccount
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiAccountSubtype
import id.financeplus.mobile.bridge.uniffi.FfiAllocationBucket
import id.financeplus.mobile.bridge.uniffi.FfiBranchInfo
import id.financeplus.mobile.bridge.uniffi.FfiBucketInput
import id.financeplus.mobile.bridge.uniffi.FfiBucketType
import id.financeplus.mobile.bridge.uniffi.FfiBudgetItem
import id.financeplus.mobile.bridge.uniffi.FfiBusinessCapture
import id.financeplus.mobile.bridge.uniffi.FfiCaptureKind
import id.financeplus.mobile.bridge.uniffi.FfiCaptureState
import id.financeplus.mobile.bridge.uniffi.FfiCategoryBucketMap
import id.financeplus.mobile.bridge.uniffi.FfiDuplicateMatch
import id.financeplus.mobile.bridge.uniffi.FfiEvidenceRecord
import id.financeplus.mobile.bridge.uniffi.FfiExtractedReceipt
import id.financeplus.mobile.bridge.uniffi.FfiFinancialReport
import id.financeplus.mobile.bridge.uniffi.FfiImportSummary
import id.financeplus.mobile.bridge.uniffi.FfiJournalEntry
import id.financeplus.mobile.bridge.uniffi.FfiMerchantCorrectionRule
import id.financeplus.mobile.bridge.uniffi.FfiMonthlyRecap
import id.financeplus.mobile.bridge.uniffi.FfiOcrSuggestion
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.bridge.uniffi.FfiPersonalAnalytics
import id.financeplus.mobile.bridge.uniffi.FfiPersonalSyncSummary
import id.financeplus.mobile.bridge.uniffi.FfiPosCashCount
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryKind
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryRequest
import id.financeplus.mobile.bridge.uniffi.FfiReceiptImpactPreview
import id.financeplus.mobile.bridge.uniffi.FfiReceiptLineItemRecord
import id.financeplus.mobile.bridge.uniffi.FfiReceiptQueueItem
import id.financeplus.mobile.bridge.uniffi.FfiReceiptRecord
import id.financeplus.mobile.bridge.uniffi.FfiReceiptSource
import id.financeplus.mobile.bridge.uniffi.FfiRecurringBillView
import id.financeplus.mobile.bridge.uniffi.FfiRecurringReminder
import id.financeplus.mobile.bridge.uniffi.FfiRedactionResult
import id.financeplus.mobile.bridge.uniffi.FfiReportingSnapshot
import id.financeplus.mobile.bridge.uniffi.FfiCashflowForecast90d
import id.financeplus.mobile.bridge.uniffi.FfiDebtAccount
import id.financeplus.mobile.bridge.uniffi.FfiDebtStrategyComparison
import id.financeplus.mobile.bridge.uniffi.FfiEnvelopeConfig
import id.financeplus.mobile.bridge.uniffi.FfiFutureValueProjection
import id.financeplus.mobile.bridge.uniffi.FfiFxRateSnapshot
import id.financeplus.mobile.bridge.uniffi.FfiInvestmentHolding
import id.financeplus.mobile.bridge.uniffi.FfiMonteCarloResult
import id.financeplus.mobile.bridge.uniffi.FfiParetoAnalysis
import id.financeplus.mobile.bridge.uniffi.FfiRebalanceReport
import id.financeplus.mobile.bridge.uniffi.FfiRolloverPolicy
import id.financeplus.mobile.bridge.uniffi.FfiVoiceExpenseDraft
import id.financeplus.mobile.bridge.uniffi.parseVoiceExpense
import id.financeplus.mobile.bridge.uniffi.previewFutureValue
import id.financeplus.mobile.bridge.uniffi.previewMonteCarlo
import id.financeplus.mobile.bridge.uniffi.previewOpportunityCostFv
import id.financeplus.mobile.bridge.uniffi.FfiSalaryPlan
import id.financeplus.mobile.bridge.uniffi.FfiSalaryPreset
import id.financeplus.mobile.bridge.uniffi.FfiSavingsGoal
import id.financeplus.mobile.bridge.uniffi.FfiSplitAllocation
import id.financeplus.mobile.bridge.uniffi.FfiStockOpnameItem
import id.financeplus.mobile.bridge.uniffi.FfiWorkspace
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
import id.financeplus.mobile.bridge.uniffi.FinanceEngine
import id.financeplus.mobile.bridge.uniffi.parseOcrTextPreview
import id.financeplus.mobile.bridge.uniffi.previewIndonesianReceipt
import id.financeplus.mobile.bridge.uniffi.previewSalarySplit
import id.financeplus.mobile.bridge.uniffi.redactPiiPreview
import id.financeplus.mobile.bridge.uniffi.restoreEncryptedBackup
import id.financeplus.mobile.bridge.uniffi.validateReceiptDraftMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class FinanceRepository(
    private val dataDir: File,
    private val masterKeyHex: String,
) {
    private val lock = Mutex()
    private var activeEngine: FinanceEngine? = null
    private var activeWorkspaceId: String = ""

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private val _mutationEvent = MutableStateFlow<Pair<Long, String?>>(0L to null)
    val mutationEvent: StateFlow<Pair<Long, String?>> = _mutationEvent.asStateFlow()

    fun hasWorkspaceDb(workspaceId: String): Boolean =
        workspaceId.isNotBlank() && File(dataDir, "workspaces/$workspaceId/ledger.sqlite").isFile

    suspend fun openAndEnsureWorkspace(
        workspaceId: String,
        name: String,
        mode: FfiWorkspaceMode,
        currency: String = "IDR",
        timezone: String = "Asia/Jakarta",
        entityId: String? = null,
    ): FfiWorkspace = withIo {
        val engine = getOrOpenEngine(workspaceId)
        val ws = engine.createWorkspace(name, mode, currency, timezone, entityId)
        bumpRevision(workspaceId)
        ws
    }

    suspend fun openExisting(workspaceId: String): FfiWorkspace = withIo {
        val engine = getOrOpenEngine(workspaceId)
        engine.getWorkspace()
    }

    suspend fun getAccounts(workspaceId: String): List<FfiAccount> = withIo {
        getOrOpenEngine(workspaceId).listAccounts()
    }

    suspend fun createWallet(
        workspaceId: String,
        code: String,
        name: String,
        kind: FfiAccountKind,
        subtype: FfiAccountSubtype,
        openingMinor: Long,
        openingDate: String,
    ): FfiAccount = withIo {
        val acc = getOrOpenEngine(workspaceId).createAccount(
            code = code,
            name = name,
            kind = kind,
            subtype = subtype,
            openingBalanceMinor = openingMinor,
            openingDate = openingDate,
        )
        bumpRevision(workspaceId)
        acc
    }

    suspend fun postQuickEntry(
        workspaceId: String,
        kind: FfiQuickEntryKind,
        localDate: String,
        note: String,
        walletCode: String,
        targetWalletCode: String?,
        categoryCode: String?,
        splits: List<FfiSplitAllocation>,
        totalMinor: Long,
        evidenceId: String?,
        sourceEventId: String = "mob-${UUID.randomUUID()}",
    ): FfiJournalEntry = withIo {
        val entry = getOrOpenEngine(workspaceId).postQuickEntry(
            FfiQuickEntryRequest(
                kind = kind,
                localDate = localDate,
                note = note,
                walletCode = walletCode,
                targetWalletCode = targetWalletCode,
                categoryCode = categoryCode,
                splits = splits,
                totalMinor = totalMinor,
                evidenceId = evidenceId,
                sourceEventId = sourceEventId,
            ),
        )
        bumpRevision(workspaceId)
        entry
    }

    suspend fun reverseJournal(
        workspaceId: String,
        journalId: String,
        reversalDate: String,
        reason: String,
    ): FfiJournalEntry = withIo {
        val entry = getOrOpenEngine(workspaceId).reverseJournal(journalId, reversalDate, reason)
        bumpRevision(workspaceId)
        entry
    }

    suspend fun listJournals(workspaceId: String, query: String? = null): List<FfiJournalEntry> =
        withIo {
            getOrOpenEngine(workspaceId).listJournals(query)
        }

    fun parseOcrPreview(rawText: String): FfiOcrSuggestion = parseOcrTextPreview(rawText)

    suspend fun storeEvidence(
        workspaceId: String,
        mime: String,
        bytes: ByteArray,
        ocrRawText: String,
    ): FfiEvidenceRecord = withIo {
        val rec = getOrOpenEngine(workspaceId).storeEvidence(mime, bytes, ocrRawText)
        bumpRevision(workspaceId)
        rec
    }

    suspend fun reviewEvidence(
        workspaceId: String,
        evidenceId: String,
        vendor: String,
        referenceNo: String,
        docDate: String,
        totalMinor: Long,
    ): FfiEvidenceRecord = withIo {
        val rec = getOrOpenEngine(workspaceId).reviewEvidence(
            evidenceId,
            vendor,
            referenceNo,
            docDate,
            totalMinor,
        )
        bumpRevision(workspaceId)
        rec
    }

    suspend fun listEvidence(workspaceId: String): List<FfiEvidenceRecord> = withIo {
        getOrOpenEngine(workspaceId).listEvidence()
    }

    suspend fun upsertBudget(
        workspaceId: String,
        categoryCode: String,
        monthYm: String,
        limitMinor: Long,
    ) = withIo {
        getOrOpenEngine(workspaceId).upsertBudget(categoryCode, monthYm, limitMinor)
        bumpRevision(workspaceId)
    }

    suspend fun listBudgets(workspaceId: String, monthYm: String): List<FfiBudgetItem> = withIo {
        getOrOpenEngine(workspaceId).listBudgets(monthYm)
    }

    suspend fun upsertGoal(
        workspaceId: String,
        id: String?,
        name: String,
        targetMinor: Long,
        currentMinor: Long,
        targetDate: String?,
    ): FfiSavingsGoal = withIo {
        val goal = getOrOpenEngine(workspaceId).upsertSavingsGoal(id, name, targetMinor, currentMinor, targetDate)
        bumpRevision(workspaceId)
        goal
    }

    suspend fun listGoals(workspaceId: String): List<FfiSavingsGoal> = withIo {
        getOrOpenEngine(workspaceId).listSavingsGoals()
    }

    suspend fun createReminder(
        workspaceId: String,
        title: String,
        kind: FfiQuickEntryKind,
        amountMinor: Long,
        walletCode: String,
        categoryCode: String,
        nextDueDate: String,
        cadenceDays: Long,
    ): FfiRecurringReminder = withIo {
        val rem = getOrOpenEngine(workspaceId).createRecurringReminder(
            title,
            kind,
            amountMinor,
            walletCode,
            categoryCode,
            nextDueDate,
            cadenceDays,
        )
        bumpRevision(workspaceId)
        rem
    }

    suspend fun listReminders(workspaceId: String): List<FfiRecurringReminder> = withIo {
        getOrOpenEngine(workspaceId).listRecurringReminders()
    }

    suspend fun getReport(
        workspaceId: String,
        kind: FfiPeriodKind,
        startDate: String,
        endDate: String,
    ): FfiFinancialReport = withIo {
        getOrOpenEngine(workspaceId).getReport(kind, startDate, endDate)
    }

    suspend fun exportReportCsv(
        workspaceId: String,
        kind: FfiPeriodKind,
        startDate: String,
        endDate: String,
    ): String = withIo {
        getOrOpenEngine(workspaceId).exportReportCsv(kind, startDate, endDate)
    }

    suspend fun exportLedgerCsv(workspaceId: String): String = withIo {
        getOrOpenEngine(workspaceId).exportLedgerCsv()
    }

    suspend fun saveBusinessCapture(
        workspaceId: String,
        kind: FfiCaptureKind,
        branchId: String,
        costCenter: String,
        counterparty: String,
        localDate: String,
        amountMinor: Long,
        accountCode: String,
        paymentAccountCode: String,
        note: String,
        evidenceId: String?,
    ): FfiBusinessCapture = withIo {
        val cap = getOrOpenEngine(workspaceId).saveBusinessCapture(
            eventId = "cap-${UUID.randomUUID()}",
            kind = kind,
            branchId = branchId,
            costCenter = costCenter,
            counterparty = counterparty,
            localDate = localDate,
            amountMinor = amountMinor,
            accountCode = accountCode,
            paymentAccountCode = paymentAccountCode,
            note = note,
            state = FfiCaptureState.REVIEWED,
            evidenceId = evidenceId,
        )
        bumpRevision(workspaceId)
        cap
    }

    suspend fun listBusinessCaptures(workspaceId: String): List<FfiBusinessCapture> = withIo {
        getOrOpenEngine(workspaceId).listBusinessCaptures()
    }

    suspend fun listBranches(workspaceId: String): List<FfiBranchInfo> = withIo {
        getOrOpenEngine(workspaceId).listBranches()
    }

    suspend fun recordPosCashCount(
        workspaceId: String,
        branchId: String,
        localDate: String,
        openingFloatMinor: Long,
        cashSalesMinor: Long,
        cashRefundsMinor: Long,
        otherInMinor: Long,
        otherOutMinor: Long,
        physicalCountMinor: Long,
        note: String,
    ): FfiPosCashCount = withIo {
        val pos = getOrOpenEngine(workspaceId).recordPosCashCount(
            branchId,
            localDate,
            openingFloatMinor,
            cashSalesMinor,
            cashRefundsMinor,
            otherInMinor,
            otherOutMinor,
            physicalCountMinor,
            note,
        )
        bumpRevision(workspaceId)
        pos
    }

    suspend fun listPosCashCounts(workspaceId: String): List<FfiPosCashCount> = withIo {
        getOrOpenEngine(workspaceId).listPosCashCounts()
    }

    suspend fun recordStockOpname(
        workspaceId: String,
        branchId: String,
        warehouse: String,
        localDate: String,
        sku: String,
        itemName: String,
        countedQtyMilli: Long,
        note: String,
    ): FfiStockOpnameItem = withIo {
        val stock = getOrOpenEngine(workspaceId).recordStockOpname(
            branchId,
            warehouse,
            localDate,
            sku,
            itemName,
            countedQtyMilli,
            note,
        )
        bumpRevision(workspaceId)
        stock
    }

    suspend fun listStockOpname(workspaceId: String): List<FfiStockOpnameItem> = withIo {
        getOrOpenEngine(workspaceId).listStockOpname()
    }

    suspend fun latestSnapshot(workspaceId: String): FfiReportingSnapshot? = withIo {
        getOrOpenEngine(workspaceId).latestSnapshot()
    }

    suspend fun exportBusinessFplus(workspaceId: String, passphrase: String): ByteArray = withIo {
        val bytes = getOrOpenEngine(workspaceId).exportBusinessFplus(passphrase)
        bumpRevision(workspaceId)
        bytes
    }

    suspend fun exportPersonalFplus(workspaceId: String, passphrase: String): ByteArray = withIo {
        getOrOpenEngine(workspaceId).exportPersonalFplus(passphrase)
    }

    suspend fun importFplus(
        workspaceId: String,
        passphrase: String,
        packageBytes: ByteArray,
    ): FfiImportSummary = withIo {
        val res = getOrOpenEngine(workspaceId).importFplus(passphrase, packageBytes)
        bumpRevision(workspaceId)
        res
    }

    suspend fun exportBackup(workspaceId: String, passphrase: String, destFile: File) = withIo {
        getOrOpenEngine(workspaceId).exportEncryptedBackup(passphrase, destFile.absolutePath)
    }

    suspend fun restoreBackup(passphrase: String, backupFile: File): String = withIo {
        activeEngine?.close()
        activeEngine = null
        activeWorkspaceId = ""
        val restoredWs = restoreEncryptedBackup(
            dataDir.absolutePath,
            passphrase,
            backupFile.absolutePath,
            masterKeyHex,
        )
        bumpRevision(restoredWs)
        restoredWs
    }

    suspend fun deleteWorkspaceData(workspaceId: String) = withIo {
        if (activeWorkspaceId == workspaceId) {
            activeEngine?.close()
            activeEngine = null
            activeWorkspaceId = ""
        }
        File(dataDir, "workspaces/$workspaceId").deleteRecursively()
        bumpRevision(workspaceId)
    }

    fun previewSplit(
        totalIncomeMinor: Long,
        preset: FfiSalaryPreset,
        customBuckets: List<FfiBucketInput>,
        cascadeEfToInvestment: Boolean,
    ): List<FfiAllocationBucket> =
        previewSalarySplit(totalIncomeMinor, preset, customBuckets, cascadeEfToInvestment)

    suspend fun saveSalaryPlan(
        workspaceId: String,
        netIncomeMinor: Long,
        sideIncomeMinor: Long,
        preset: FfiSalaryPreset,
        customBuckets: List<FfiBucketInput>,
        paydayDay: UInt,
        efMultiplierMonths: UInt,
        autoCascadeEf: Boolean,
    ): FfiSalaryPlan = withIo {
        val saved = getOrOpenEngine(workspaceId).saveSalaryPlan(
            netIncomeMinor = netIncomeMinor,
            sideIncomeMinor = sideIncomeMinor,
            preset = preset,
            customBuckets = customBuckets,
            paydayDay = paydayDay,
            efMultiplierMonths = efMultiplierMonths,
            autoCascadeEf = autoCascadeEf,
        )
        bumpRevision(workspaceId)
        saved
    }

    suspend fun getSalaryPlan(workspaceId: String): FfiSalaryPlan? = withIo {
        getOrOpenEngine(workspaceId).getSalaryPlan()
    }

    suspend fun setCategoryBucket(
        workspaceId: String,
        accountCode: String,
        bucketType: FfiBucketType,
    ) = withIo {
        getOrOpenEngine(workspaceId).setCategoryBucket(accountCode, bucketType)
        bumpRevision(workspaceId)
    }

    suspend fun listCategoryBuckets(workspaceId: String): List<FfiCategoryBucketMap> = withIo {
        getOrOpenEngine(workspaceId).listCategoryBuckets()
    }

    suspend fun setJournalBucketOverride(
        workspaceId: String,
        journalId: String,
        bucketType: FfiBucketType,
    ) = withIo {
        getOrOpenEngine(workspaceId).setJournalBucketOverride(journalId, bucketType)
        bumpRevision(workspaceId)
    }

    suspend fun executePaydaySplit(
        workspaceId: String,
        localDate: String,
        sourceWalletCode: String,
    ): List<FfiJournalEntry> = withIo {
        val entries = getOrOpenEngine(workspaceId).executePaydaySplit(localDate, sourceWalletCode)
        bumpRevision(workspaceId)
        entries
    }

    suspend fun listRecurringBills(
        workspaceId: String,
        anchorDate: String,
    ): List<FfiRecurringBillView> = withIo {
        getOrOpenEngine(workspaceId).listRecurringBills(anchorDate)
    }

    suspend fun payRecurringBill(
        workspaceId: String,
        reminderId: String,
        paidDate: String,
    ): FfiJournalEntry = withIo {
        val j = getOrOpenEngine(workspaceId).payRecurringBill(reminderId, paidDate)
        bumpRevision(workspaceId)
        j
    }

    suspend fun getPersonalAnalytics(
        workspaceId: String,
        anchorDate: String,
    ): FfiPersonalAnalytics = withIo {
        getOrOpenEngine(workspaceId).getPersonalAnalytics(anchorDate)
    }

    suspend fun getMonthlyRecap(
        workspaceId: String,
        anchorDate: String,
        trendMonths: UInt = 6u,
    ): FfiMonthlyRecap = withIo {
        getOrOpenEngine(workspaceId).getMonthlyRecap(anchorDate, trendMonths)
    }

    suspend fun exportMonthlyRecapCsv(
        workspaceId: String,
        anchorDate: String,
        trendMonths: UInt = 6u,
    ): String = withIo {
        getOrOpenEngine(workspaceId).exportMonthlyRecapCsv(anchorDate, trendMonths)
    }

    suspend fun exportMonthlyRecapJson(
        workspaceId: String,
        anchorDate: String,
        trendMonths: UInt = 6u,
    ): String = withIo {
        getOrOpenEngine(workspaceId).exportMonthlyRecapJson(anchorDate, trendMonths)
    }

    suspend fun exportPersonalSyncV2Fplus(
        workspaceId: String,
        passphrase: String,
        anchorDate: String,
    ): ByteArray = withIo {
        getOrOpenEngine(workspaceId).exportPersonalSyncV2Fplus(passphrase, anchorDate)
    }

    suspend fun exportPersonalSyncV3Fplus(
        workspaceId: String,
        passphrase: String,
        anchorDate: String,
    ): ByteArray = withIo {
        getOrOpenEngine(workspaceId).exportPersonalSyncV3Fplus(passphrase, anchorDate)
    }

    suspend fun importPersonalSyncV2Fplus(
        workspaceId: String,
        passphrase: String,
        packageBytes: ByteArray,
    ): FfiPersonalSyncSummary = withIo {
        val summary = getOrOpenEngine(workspaceId).importPersonalSyncV2Fplus(passphrase, packageBytes)
        bumpRevision(workspaceId)
        summary
    }

    fun previewReceipt(rawText: String, source: FfiReceiptSource, fallbackDate: String): FfiExtractedReceipt =
        previewIndonesianReceipt(rawText, source, fallbackDate)

    fun revalidateReceiptMath(draft: FfiExtractedReceipt): FfiExtractedReceipt =
        validateReceiptDraftMath(draft)

    fun redactPii(rawText: String): FfiRedactionResult = redactPiiPreview(rawText)

    suspend fun enqueueAndParseReceipt(
        workspaceId: String,
        evidenceId: String?,
        rawOcrText: String,
        phashHex: String,
        source: FfiReceiptSource,
        fallbackDate: String,
    ): FfiReceiptQueueItem = withIo {
        val item = getOrOpenEngine(workspaceId).enqueueAndParseReceipt(
            evidenceId,
            rawOcrText,
            phashHex,
            source,
            fallbackDate,
        )
        bumpRevision(workspaceId)
        item
    }

    suspend fun listReceiptQueue(workspaceId: String): List<FfiReceiptQueueItem> = withIo {
        getOrOpenEngine(workspaceId).listReceiptQueue()
    }

    suspend fun deleteReceiptQueueItem(workspaceId: String, queueId: String): Boolean = withIo {
        val deleted = getOrOpenEngine(workspaceId).deleteReceiptQueueItem(queueId)
        bumpRevision(workspaceId)
        deleted
    }

    suspend fun checkReceiptDuplicate(
        workspaceId: String,
        orderId: String,
        phashHex: String,
        merchant: String,
        grandTotalMinor: Long,
        occurredDate: String,
        occurredTime: String?,
    ): FfiDuplicateMatch? = withIo {
        getOrOpenEngine(workspaceId).checkReceiptDuplicate(
            orderId,
            phashHex,
            merchant,
            grandTotalMinor,
            occurredDate,
            occurredTime,
        )
    }

    suspend fun previewReceiptImpact(
        workspaceId: String,
        draft: FfiExtractedReceipt,
        anchorDate: String,
        splitMixedBasket: Boolean,
    ): FfiReceiptImpactPreview = withIo {
        getOrOpenEngine(workspaceId).previewReceiptImpact(draft, anchorDate, splitMixedBasket)
    }

    suspend fun confirmReceiptExpense(
        workspaceId: String,
        queueId: String?,
        evidenceId: String?,
        phashHex: String,
        draft: FfiExtractedReceipt,
        paymentWalletCode: String,
        splitMixedBasket: Boolean,
        learnRule: Boolean,
        userNote: String,
    ): FfiReceiptRecord = withIo {
        val rec = getOrOpenEngine(workspaceId).confirmReceiptExpense(
            queueId,
            evidenceId,
            phashHex,
            draft,
            paymentWalletCode,
            splitMixedBasket,
            learnRule,
            userNote,
        )
        bumpRevision(workspaceId)
        rec
    }

    suspend fun listReceipts(
        workspaceId: String,
        startDate: String? = null,
        endDate: String? = null,
    ): List<FfiReceiptRecord> = withIo {
        getOrOpenEngine(workspaceId).listReceipts(startDate, endDate)
    }

    suspend fun listReceiptLineItems(workspaceId: String, receiptId: String): List<FfiReceiptLineItemRecord> =
        withIo {
            getOrOpenEngine(workspaceId).listReceiptLineItems(receiptId)
        }

    suspend fun listMerchantRules(workspaceId: String): List<FfiMerchantCorrectionRule> = withIo {
        getOrOpenEngine(workspaceId).listMerchantRules()
    }

    suspend fun upsertMerchantRule(
        workspaceId: String,
        merchantPattern: String,
        itemKeyword: String,
        targetCategoryCode: String,
        targetBucket: FfiBucketType,
    ): FfiMerchantCorrectionRule = withIo {
        val r = getOrOpenEngine(workspaceId).upsertMerchantRule(
            merchantPattern,
            itemKeyword,
            targetCategoryCode,
            targetBucket,
        )
        bumpRevision(workspaceId)
        r
    }

    suspend fun deleteMerchantRule(workspaceId: String, ruleId: String): Boolean = withIo {
        val ok = getOrOpenEngine(workspaceId).deleteMerchantRule(ruleId)
        bumpRevision(workspaceId)
        ok
    }

    suspend fun computeAndSaveAiInsights(
        workspaceId: String,
        anchorDate: String,
    ): List<FfiAiInsightCard> = withIo {
        getOrOpenEngine(workspaceId).computeAndSaveAiInsights(anchorDate)
    }

    suspend fun enforceReceiptRetention(
        workspaceId: String,
        maxAgeDays: Long,
        nowEpochMs: Long,
    ): UInt = withIo {
        val removed = getOrOpenEngine(workspaceId).enforceReceiptImageRetention(maxAgeDays, nowEpochMs)
        if (removed > 0u) bumpRevision(workspaceId)
        removed
    }

    suspend fun exportPersonalSyncV4(
        workspaceId: String,
        passphrase: String,
        anchorDate: String,
    ): ByteArray = withIo {
        getOrOpenEngine(workspaceId).exportPersonalSyncV4Fplus(passphrase, anchorDate)
    }

    suspend fun getParetoAnalysis(
        workspaceId: String,
        startDate: String,
        endDate: String,
    ): FfiParetoAnalysis = withIo {
        getOrOpenEngine(workspaceId).getParetoAnalysis(startDate, endDate)
    }

    suspend fun listEnvelopeConfigs(workspaceId: String): List<FfiEnvelopeConfig> = withIo {
        getOrOpenEngine(workspaceId).listEnvelopeConfigs()
    }

    suspend fun upsertEnvelopeConfig(
        workspaceId: String,
        categoryCode: String,
        policy: FfiRolloverPolicy,
        reserveLocked: Boolean,
        fixedReserveMinor: Long,
    ): FfiEnvelopeConfig = withIo {
        val cfg = getOrOpenEngine(workspaceId).upsertEnvelopeConfig(categoryCode, policy, reserveLocked, fixedReserveMinor)
        bumpRevision(workspaceId)
        cfg
    }

    suspend fun listDebts(workspaceId: String): List<FfiDebtAccount> = withIo {
        getOrOpenEngine(workspaceId).listDebts()
    }

    suspend fun upsertDebt(
        workspaceId: String,
        id: String?,
        name: String,
        isReceivable: Boolean,
        principalMinor: Long,
        annualRateBps: Long,
        minPaymentMinor: Long,
        dueDay: UInt,
    ): FfiDebtAccount = withIo {
        val d = getOrOpenEngine(workspaceId).upsertDebt(id, name, isReceivable, principalMinor, annualRateBps, minPaymentMinor, dueDay)
        bumpRevision(workspaceId)
        d
    }

    suspend fun deleteDebt(workspaceId: String, id: String) = withIo {
        getOrOpenEngine(workspaceId).deleteDebt(id)
        bumpRevision(workspaceId)
    }

    suspend fun compareDebtPayoff(
        workspaceId: String,
        extraMonthlyMinor: Long,
    ): FfiDebtStrategyComparison = withIo {
        getOrOpenEngine(workspaceId).compareDebtPayoff(extraMonthlyMinor)
    }

    suspend fun listHoldings(workspaceId: String): List<FfiInvestmentHolding> = withIo {
        getOrOpenEngine(workspaceId).listHoldings()
    }

    suspend fun upsertHolding(
        workspaceId: String,
        id: String?,
        assetClass: String,
        label: String,
        valueMinor: Long,
        targetWeightBps: Long,
        goldWeightMg: Long,
    ): FfiInvestmentHolding = withIo {
        val h = getOrOpenEngine(workspaceId).upsertHolding(id, assetClass, label, valueMinor, targetWeightBps, goldWeightMg)
        bumpRevision(workspaceId)
        h
    }

    suspend fun deleteHolding(workspaceId: String, id: String) = withIo {
        getOrOpenEngine(workspaceId).deleteHolding(id)
        bumpRevision(workspaceId)
    }

    suspend fun computeRebalancing(
        workspaceId: String,
        nextContributionMinor: Long,
    ): FfiRebalanceReport = withIo {
        getOrOpenEngine(workspaceId).computeRebalancing(nextContributionMinor)
    }

    suspend fun getCashflowForecast90d(
        workspaceId: String,
        startDate: String,
        minBufferMinor: Long,
    ): FfiCashflowForecast90d = withIo {
        getOrOpenEngine(workspaceId).getCashflowForecast90d(startDate, minBufferMinor)
    }

    suspend fun listFxRates(workspaceId: String): List<FfiFxRateSnapshot> = withIo {
        getOrOpenEngine(workspaceId).listFxRates()
    }

    suspend fun exportQif(workspaceId: String): String = withIo {
        getOrOpenEngine(workspaceId).exportQif()
    }

    suspend fun importQif(workspaceId: String, content: String): UInt = withIo {
        val c = getOrOpenEngine(workspaceId).importQif(content)
        bumpRevision(workspaceId)
        c
    }

    fun parseVoice(transcript: String): Result<FfiVoiceExpenseDraft> = runCatching {
        parseVoiceExpense(transcript)
    }

    fun opportunityCostFv(principalMinor: Long, annualRateBps: Long = 700L, years: UInt = 10u): Long =
        previewOpportunityCostFv(principalMinor, annualRateBps, years)

    fun futureValue(
        initialMinor: Long,
        monthlyContribMinor: Long,
        annualReturnBps: Long,
        inflationBps: Long,
        years: UInt,
    ): FfiFutureValueProjection = previewFutureValue(initialMinor, monthlyContribMinor, annualReturnBps, inflationBps, years)

    fun monteCarlo(
        seed: UInt,
        initialMinor: Long,
        monthlyIncomeMinor: Long,
        monthlyExpenseMeanMinor: Long,
        monthlyExpenseStdMinor: Long,
        annualReturnBps: Long,
        annualReturnVolBps: Long,
        months: UInt,
        goalMinor: Long,
        runs: UInt,
    ): FfiMonteCarloResult = previewMonteCarlo(
        seed, initialMinor, monthlyIncomeMinor, monthlyExpenseMeanMinor,
        monthlyExpenseStdMinor, annualReturnBps, annualReturnVolBps, months, goalMinor, runs,
    )

    private fun getOrOpenEngine(workspaceId: String): FinanceEngine {
        val current = activeEngine
        if (current != null && activeWorkspaceId == workspaceId) {
            return current
        }
        current?.close()
        dataDir.mkdirs()
        val opened = FinanceEngine.open(dataDir.absolutePath, workspaceId, masterKeyHex)
        activeEngine = opened
        activeWorkspaceId = workspaceId
        return opened
    }

    private suspend fun <T> withIo(block: () -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            block()
        }
    }

    private fun bumpRevision(workspaceId: String? = null) {
        val next = _revision.value + 1L
        _revision.value = next
        _mutationEvent.value = next to workspaceId
    }
}
