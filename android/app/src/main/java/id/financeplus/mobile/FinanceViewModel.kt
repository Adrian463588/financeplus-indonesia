package id.financeplus.mobile

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiAccountSubtype
import id.financeplus.mobile.bridge.uniffi.FfiAllocationBucket
import id.financeplus.mobile.bridge.uniffi.FfiBucketInput
import id.financeplus.mobile.bridge.uniffi.FfiBucketType
import id.financeplus.mobile.bridge.uniffi.FfiCaptureKind
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryKind
import id.financeplus.mobile.bridge.uniffi.FfiSalaryPreset
import id.financeplus.mobile.bridge.uniffi.FfiSplitAllocation
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
import id.financeplus.mobile.core.bridge.FinanceRepository
import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode
import id.financeplus.mobile.core.platform.AppPreferencesRepository
import id.financeplus.mobile.core.platform.MlKitOcrHelper
import id.financeplus.mobile.core.platform.PdfReportGenerator
import id.financeplus.mobile.core.platform.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

class FinanceViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: AppPreferencesRepository,
) : ViewModel() {

    private val today = LocalDate.now().toString()
    private val currentYm = YearMonth.now().toString()

    private val _uiState = MutableStateFlow(
        FinanceUiState(
            reportAnchorDate = today,
            reportCustomEndDate = today,
        ),
    )
    val uiState: StateFlow<FinanceUiState> = _uiState.asStateFlow()

    @Volatile
    private var loadedWorkspaceId: String? = null

    init {
        viewModelScope.launch {
            prefsRepo.preferences.collectLatest { prefs ->
                _uiState.update {
                    it.copy(
                        prefs = prefs,
                        isLocked = if (it.isLoading && prefs.biometricLockEnabled) true else it.isLocked,
                    )
                }
                if (prefs.activeWorkspaceId.isBlank()) {
                    loadedWorkspaceId = null
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            needsOnboarding = true,
                            workspace = null,
                        )
                    }
                } else if (
                    loadedWorkspaceId != prefs.activeWorkspaceId &&
                    _uiState.value.workspace?.id != prefs.activeWorkspaceId
                ) {
                    loadedWorkspaceId = prefs.activeWorkspaceId
                    loadWorkspaceData(prefs.activeWorkspaceId)
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun unlock() {
        _uiState.update { it.copy(isLocked = false) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusBanner = null) }
    }

    fun createWorkspace(
        name: String,
        mode: FfiWorkspaceMode,
        initialWalletName: String,
        initialBalanceMinor: Long,
    ) {
        viewModelScope.launch {
            runAction {
                val slug = if (mode == FfiWorkspaceMode.PERSONAL) "pribadi" else "perusahaan"
                val wsId = "$slug-${UUID.randomUUID().toString().take(8)}"
                val ws = repo.openAndEnsureWorkspace(
                    workspaceId = wsId,
                    name = name.ifBlank { if (mode == FfiWorkspaceMode.PERSONAL) "Keuangan Pribadi" else "Perusahaan" },
                    mode = mode,
                )
                if (mode == FfiWorkspaceMode.PERSONAL && initialWalletName.isNotBlank() && initialBalanceMinor > 0) {
                    repo.createWallet(
                        workspaceId = wsId,
                        code = "1105",
                        name = initialWalletName.trim(),
                        kind = FfiAccountKind.ASSET,
                        subtype = FfiAccountSubtype.BANK,
                        openingMinor = initialBalanceMinor,
                        openingDate = today,
                    )
                }
                loadedWorkspaceId = ws.id
                prefsRepo.setActiveWorkspace(ws.id, if (mode == FfiWorkspaceMode.PERSONAL) "personal" else "business", ws.name)
                loadWorkspaceData(ws.id)
                _uiState.update { it.copy(needsOnboarding = false) }
            }
        }
    }

    fun switchWorkspace(workspaceId: String) {
        viewModelScope.launch {
            runAction {
                val ws = repo.openExisting(workspaceId)
                loadedWorkspaceId = ws.id
                prefsRepo.setActiveWorkspace(
                    ws.id,
                    if (ws.mode == FfiWorkspaceMode.PERSONAL) "personal" else "business",
                    ws.name,
                )
                loadWorkspaceData(ws.id)
            }
        }
    }

    fun startNewWorkspace() {
        _uiState.update { it.copy(needsOnboarding = true) }
    }

    fun cancelOnboardingIfActive() {
        if (_uiState.value.workspace != null) {
            _uiState.update { it.copy(needsOnboarding = false) }
        }
    }

    fun addWallet(
        code: String,
        name: String,
        kind: FfiAccountKind,
        subtype: FfiAccountSubtype,
        openingMinor: Long,
    ) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.createWallet(wsId, code, name, kind, subtype, openingMinor, today)
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Dompet $name ditambahkan") }
            }
        }
    }

    fun postQuickEntry(
        kind: FfiQuickEntryKind,
        localDate: String,
        note: String,
        walletCode: String,
        targetWalletCode: String?,
        categoryCode: String?,
        splits: List<FfiSplitAllocation>,
        totalMinor: Long,
        evidenceId: String?,
        idempotencyKey: String? = null,
        bucketOverride: FfiBucketType? = null,
        onSuccess: () -> Unit = {},
    ) {
        val current = _uiState.value
        val wsId = current.workspace?.id ?: return
        if (current.isBusy) return
        viewModelScope.launch {
            runAction {
                val created = repo.postQuickEntry(
                    workspaceId = wsId,
                    kind = kind,
                    localDate = localDate.ifBlank { today },
                    note = note,
                    walletCode = walletCode,
                    targetWalletCode = targetWalletCode,
                    categoryCode = categoryCode,
                    splits = splits,
                    totalMinor = totalMinor,
                    evidenceId = evidenceId,
                    sourceEventId = idempotencyKey ?: "mob-${UUID.randomUUID()}",
                )
                if (bucketOverride != null) {
                    repo.setJournalBucketOverride(wsId, created.id, bucketOverride)
                }
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(pendingOcr = null, statusBanner = "Transaksi tersimpan ke buku besar") }
                onSuccess()
            }
        }
    }

    fun previewSalarySplit(
        totalIncomeMinor: Long,
        preset: FfiSalaryPreset,
        customBuckets: List<FfiBucketInput>,
        cascadeEfToInvestment: Boolean,
    ): List<FfiAllocationBucket> =
        repo.previewSplit(totalIncomeMinor, preset, customBuckets, cascadeEfToInvestment)

    fun saveSalaryPlan(
        netIncomeMinor: Long,
        sideIncomeMinor: Long,
        preset: FfiSalaryPreset,
        customBuckets: List<FfiBucketInput>,
        paydayDay: UInt,
        efMultiplierMonths: UInt,
        autoCascadeEf: Boolean,
        onSuccess: () -> Unit = {},
    ) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.saveSalaryPlan(
                    workspaceId = wsId,
                    netIncomeMinor = netIncomeMinor,
                    sideIncomeMinor = sideIncomeMinor,
                    preset = preset,
                    customBuckets = customBuckets,
                    paydayDay = paydayDay,
                    efMultiplierMonths = efMultiplierMonths,
                    autoCascadeEf = autoCascadeEf,
                )
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Rencana alokasi gaji disimpan") }
                onSuccess()
            }
        }
    }

    fun setCategoryBucket(accountCode: String, bucketType: FfiBucketType) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.setCategoryBucket(wsId, accountCode, bucketType)
                loadWorkspaceData(wsId)
            }
        }
    }

    fun executePaydaySplit(sourceWalletCode: String = "1100") {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val created = repo.executePaydaySplit(wsId, today, sourceWalletCode)
                loadWorkspaceData(wsId)
                _uiState.update {
                    it.copy(
                        statusBanner = if (created.isEmpty()) {
                            "Split gajian siklus ini sudah dieksekusi"
                        } else {
                            "Split gajian dicatat (${created.size} transfer kekayaan)"
                        },
                    )
                }
            }
        }
    }

    fun payRecurringBill(reminderId: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.payRecurringBill(wsId, reminderId, today)
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Tagihan dicatat sebagai lunas") }
            }
        }
    }

    fun exportMonthlyRecapCsvToUri(context: Context, uri: Uri) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val csv = repo.exportMonthlyRecapCsv(wsId, today, 6u)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                        ?: throw IllegalStateException("Gagal menulis CSV rekapan")
                }
                _uiState.update { it.copy(statusBanner = "Rekapan bulanan CSV diekspor") }
            }
        }
    }

    fun exportMonthlyRecapJsonToUri(context: Context, uri: Uri) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val json = repo.exportMonthlyRecapJson(wsId, today, 6u)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: throw IllegalStateException("Gagal menulis JSON rekapan")
                }
                _uiState.update { it.copy(statusBanner = "Rekapan bulanan JSON diekspor") }
            }
        }
    }

    fun exportPersonalSyncV2ToUri(context: Context, uri: Uri, passphrase: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val bytes = repo.exportPersonalSyncV2Fplus(wsId, passphrase, today)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Gagal menulis paket sinkron .fplus v2")
                }
                _uiState.update { it.copy(statusBanner = "Paket sinkron pribadi .fplus v2 tersimpan") }
            }
        }
    }

    fun importPersonalSyncV2FromUri(context: Context, uri: Uri, passphrase: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Gagal membaca berkas .fplus v2")
                }
                val summary = repo.importPersonalSyncV2Fplus(wsId, passphrase, bytes)
                loadWorkspaceData(wsId)
                _uiState.update {
                    it.copy(
                        statusBanner = "Sinkron v2: rencana=${if (summary.salaryPlanUpdated) "diperbarui" else "tetap"}, map=${summary.categoryMapsApplied}, tagihan=${summary.billsApplied}, duplikat=${summary.duplicateSkipped}, konflik=${summary.conflicts}",
                    )
                }
            }
        }
    }

    fun reverseJournal(journalId: String, reason: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.reverseJournal(wsId, journalId, today, reason)
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Jurnal pembalik berhasil dicatat") }
            }
        }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runCatching { repo.listJournals(wsId, query.ifBlank { null }) }
                .onSuccess { list -> _uiState.update { it.copy(journals = list) } }
        }
    }

    fun setReportPeriod(kind: FfiPeriodKind, anchorDate: String = today, endDate: String = today) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val rep = repo.getReport(wsId, kind, anchorDate, endDate)
                _uiState.update {
                    it.copy(
                        reportPeriodKind = kind,
                        reportAnchorDate = anchorDate,
                        reportCustomEndDate = endDate,
                        report = rep,
                    )
                }
            }
        }
    }

    fun upsertBudget(categoryCode: String, limitMinor: Long) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.upsertBudget(wsId, categoryCode, currentYm, limitMinor)
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Anggaran diperbarui") }
            }
        }
    }

    fun upsertGoal(name: String, targetMinor: Long, currentMinor: Long, targetDate: String?) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.upsertGoal(wsId, null, name, targetMinor, currentMinor, targetDate?.ifBlank { null })
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Target tabungan disimpan") }
            }
        }
    }

    fun createReminder(
        title: String,
        kind: FfiQuickEntryKind,
        amountMinor: Long,
        walletCode: String,
        categoryCode: String,
        nextDueDate: String,
        cadenceDays: Long,
    ) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.createReminder(
                    wsId,
                    title,
                    kind,
                    amountMinor,
                    walletCode,
                    categoryCode,
                    nextDueDate.ifBlank { today },
                    cadenceDays.coerceAtLeast(1L),
                )
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Pengingat disimpan") }
            }
        }
    }

    fun runOcrFromUri(context: Context, uri: Uri) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val ocrRes = MlKitOcrHelper.recognizeFromUri(context, uri)
                val suggestion = repo.parseOcrPreview(ocrRes.rawText)
                val saved = repo.storeEvidence(wsId, ocrRes.mimeType, ocrRes.imageBytes, ocrRes.rawText)
                _uiState.update {
                    it.copy(
                        pendingOcr = OcrPendingDraft(
                            mime = ocrRes.mimeType,
                            bytes = ocrRes.imageBytes,
                            rawText = ocrRes.rawText,
                            suggestion = suggestion,
                            evidenceId = saved.id,
                        ),
                        statusBanner = "Periksa nominal yang terbaca sebelum menyimpan.",
                    )
                }
                loadWorkspaceData(wsId)
            }
        }
    }

    fun confirmEvidenceReview(
        evidenceId: String,
        vendor: String,
        referenceNo: String,
        docDate: String,
        totalMinor: Long,
    ) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.reviewEvidence(wsId, evidenceId, vendor, referenceNo, docDate, totalMinor)
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Bukti terverifikasi") }
            }
        }
    }

    fun clearPendingOcr() {
        _uiState.update { it.copy(pendingOcr = null) }
    }

    fun selectBranch(branchId: String) {
        _uiState.update { it.copy(selectedBranchId = branchId) }
    }

    fun saveBusinessCapture(
        kind: FfiCaptureKind,
        costCenter: String,
        counterparty: String,
        localDate: String,
        amountMinor: Long,
        accountCode: String,
        paymentAccountCode: String,
        note: String,
        evidenceId: String?,
        onSuccess: () -> Unit = {},
    ) {
        val state = _uiState.value
        val wsId = state.workspace?.id ?: return
        if (state.isBusy) return
        viewModelScope.launch {
            runAction {
                repo.saveBusinessCapture(
                    workspaceId = wsId,
                    kind = kind,
                    branchId = state.selectedBranchId,
                    costCenter = costCenter,
                    counterparty = counterparty,
                    localDate = localDate.ifBlank { today },
                    amountMinor = amountMinor,
                    accountCode = accountCode,
                    paymentAccountCode = paymentAccountCode,
                    note = note,
                    evidenceId = evidenceId,
                )
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(pendingOcr = null, statusBanner = "Draf transaksi disimpan") }
                onSuccess()
            }
        }
    }

    fun recordPosCashCount(
        localDate: String,
        openingFloatMinor: Long,
        cashSalesMinor: Long,
        cashRefundsMinor: Long,
        otherInMinor: Long,
        otherOutMinor: Long,
        physicalCountMinor: Long,
        note: String,
        onSuccess: () -> Unit = {},
    ) {
        val state = _uiState.value
        val wsId = state.workspace?.id ?: return
        if (state.isBusy) return
        viewModelScope.launch {
            runAction {
                repo.recordPosCashCount(
                    wsId,
                    state.selectedBranchId,
                    localDate.ifBlank { today },
                    openingFloatMinor,
                    cashSalesMinor,
                    cashRefundsMinor,
                    otherInMinor,
                    otherOutMinor,
                    physicalCountMinor,
                    note,
                )
                loadWorkspaceData(wsId)
                _uiState.update {
                    it.copy(statusBanner = "Hitungan kas harian disimpan")
                }
                onSuccess()
            }
        }
    }

    fun recordStockOpname(
        warehouse: String,
        localDate: String,
        sku: String,
        itemName: String,
        countedQtyMilli: Long,
        note: String,
        onSuccess: () -> Unit = {},
    ) {
        val state = _uiState.value
        val wsId = state.workspace?.id ?: return
        if (state.isBusy) return
        viewModelScope.launch {
            runAction {
                repo.recordStockOpname(
                    wsId,
                    state.selectedBranchId,
                    warehouse.ifBlank { "GUDANG-UTAMA" },
                    localDate.ifBlank { today },
                    sku,
                    itemName,
                    countedQtyMilli,
                    note,
                )
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Stok opname dicatat sebagai bukti cabang") }
                onSuccess()
            }
        }
    }

    fun exportFplusToUri(context: Context, uri: Uri, passphrase: String, isBusiness: Boolean) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val bytes = if (isBusiness) {
                    repo.exportBusinessFplus(wsId, passphrase)
                } else {
                    repo.exportPersonalFplus(wsId, passphrase)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Gagal menulis berkas .fplus")
                }
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Paket terenkripsi .fplus diekspor") }
            }
        }
    }

    fun importFplusFromUri(context: Context, uri: Uri, passphrase: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Gagal membaca berkas .fplus")
                }
                val summary = repo.importFplus(wsId, passphrase, bytes)
                loadWorkspaceData(wsId)
                _uiState.update {
                    it.copy(
                        statusBanner = "Berkas diimpor. ${summary.acksApplied} pembaruan, ${summary.duplicateSkipped} duplikat dilewati, ${summary.conflicts} perlu diperiksa.",
                    )
                }
            }
        }
    }

    fun exportCsvToUri(context: Context, uri: Uri, ledgerMode: Boolean) {
        val state = _uiState.value
        val wsId = state.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val csv = if (ledgerMode) {
                    repo.exportLedgerCsv(wsId)
                } else {
                    repo.exportReportCsv(wsId, state.reportPeriodKind, state.reportAnchorDate, state.reportCustomEndDate)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Gagal menulis CSV")
                }
                _uiState.update { it.copy(statusBanner = "CSV berhasil diekspor") }
            }
        }
    }

    fun exportPdfToUri(context: Context, uri: Uri) {
        val report = _uiState.value.report ?: return
        viewModelScope.launch {
            runAction {
                val pdfBytes = withContext(Dispatchers.Default) {
                    PdfReportGenerator.renderReportPdf(report)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(pdfBytes) }
                        ?: throw IllegalStateException("Gagal menulis PDF")
                }
                _uiState.update { it.copy(statusBanner = "Laporan PDF berhasil diekspor") }
            }
        }
    }

    fun exportBackupToUri(context: Context, uri: Uri, passphrase: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val temp = File(context.cacheDir, "backup-$wsId.fplusbak")
                try {
                    repo.exportBackup(wsId, passphrase, temp)
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            temp.inputStream().use { it.copyTo(out) }
                        } ?: throw IllegalStateException("Gagal menulis berkas cadangan")
                    }
                } finally {
                    temp.delete()
                }
                _uiState.update { it.copy(statusBanner = "Cadangan terenkripsi tersimpan") }
            }
        }
    }

    fun restoreBackupFromUri(context: Context, uri: Uri, passphrase: String) {
        viewModelScope.launch {
            runAction {
                val temp = File(context.cacheDir, "restore-in.fplusbak")
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            temp.outputStream().use { input.copyTo(it) }
                        } ?: throw IllegalStateException("Gagal membaca berkas cadangan")
                    }
                    val restoredId = repo.restoreBackup(passphrase, temp)
                    val ws = repo.openExisting(restoredId)
                    loadedWorkspaceId = ws.id
                    prefsRepo.setActiveWorkspace(
                        ws.id,
                        if (ws.mode == FfiWorkspaceMode.PERSONAL) "personal" else "business",
                        ws.name,
                    )
                    loadWorkspaceData(ws.id)
                    _uiState.update { it.copy(needsOnboarding = false, statusBanner = "Cadangan berhasil dipulihkan") }
                } finally {
                    temp.delete()
                }
            }
        }
    }

    fun deleteWorkspace(workspaceId: String) {
        viewModelScope.launch {
            runAction {
                val currentState = _uiState.value
                val deletingActive = currentState.workspace?.id == workspaceId
                val deletedName = currentState.prefs.workspaceDirectory
                    .firstOrNull { it.id == workspaceId }?.name
                    ?: if (deletingActive) currentState.workspace?.name else workspaceId

                repo.deleteWorkspaceData(workspaceId)
                val remaining = prefsRepo.removeKnownWorkspace(workspaceId)

                if (deletingActive) {
                    val nextId = resolveRemainingWorkspaceId(remaining)
                    if (nextId != null) {
                        val nextWs = repo.openExisting(nextId)
                        loadedWorkspaceId = nextWs.id
                        val nextMode = if (nextWs.mode == FfiWorkspaceMode.PERSONAL) "personal" else "business"
                        prefsRepo.setActiveWorkspace(nextWs.id, nextMode, nextWs.name)
                        loadWorkspaceData(nextWs.id)
                        _uiState.update {
                            it.copy(statusBanner = "Ruang kerja $deletedName dihapus, beralih ke ${nextWs.name}")
                        }
                    } else {
                        loadedWorkspaceId = null
                        _uiState.update { prev ->
                            FinanceUiState(
                                isLoading = false,
                                needsOnboarding = true,
                                prefs = prev.prefs.copy(
                                    activeWorkspaceId = "",
                                    knownWorkspaces = emptyList(),
                                    workspaceDirectory = emptyList(),
                                ),
                                reportAnchorDate = today,
                                reportCustomEndDate = today,
                                statusBanner = "Ruang kerja $deletedName dihapus",
                            )
                        }
                    }
                } else {
                    _uiState.update { it.copy(statusBanner = "Ruang kerja $deletedName dihapus") }
                }
            }
        }
    }

    fun setPalette(palette: BrandPalette) {
        viewModelScope.launch { prefsRepo.setPalette(palette) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicColor(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBiometricLock(enabled) }
    }

    fun toggleHideBalances() {
        val next = !_uiState.value.prefs.hideBalances
        viewModelScope.launch { prefsRepo.setHideBalances(next) }
    }

    private suspend fun loadWorkspaceData(workspaceId: String) {
        runCatching {
            val ws = repo.openExisting(workspaceId)
            val wsMode = if (ws.mode == FfiWorkspaceMode.PERSONAL) "personal" else "business"
            if (_uiState.value.prefs.workspaceDirectory.none { it.id == ws.id && it.name == ws.name && it.mode == wsMode }) {
                prefsRepo.upsertWorkspaceMeta(ws.id, wsMode, ws.name)
            }
            val accounts = repo.getAccounts(workspaceId)
            val journals = repo.listJournals(workspaceId, _uiState.value.searchQuery.ifBlank { null })
            val evidence = repo.listEvidence(workspaceId)
            val state = _uiState.value
            val report = repo.getReport(
                workspaceId,
                state.reportPeriodKind,
                state.reportAnchorDate.ifBlank { today },
                state.reportCustomEndDate.ifBlank { today },
            )
            if (ws.mode == FfiWorkspaceMode.PERSONAL) {
                val budgets = repo.listBudgets(workspaceId, currentYm)
                val goals = repo.listGoals(workspaceId)
                val reminders = repo.listReminders(workspaceId)
                val salaryPlan = repo.getSalaryPlan(workspaceId)
                val categoryBuckets = repo.listCategoryBuckets(workspaceId)
                val analytics = repo.getPersonalAnalytics(workspaceId, today)
                val recap = repo.getMonthlyRecap(workspaceId, today, 6u)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        needsOnboarding = false,
                        workspace = ws,
                        accounts = accounts,
                        journals = journals,
                        budgets = budgets,
                        goals = goals,
                        reminders = reminders,
                        salaryPlan = salaryPlan,
                        categoryBuckets = categoryBuckets,
                        personalAnalytics = analytics,
                        monthlyRecap = recap,
                        evidenceList = evidence,
                        report = report,
                    )
                }
            } else {
                val branches = repo.listBranches(workspaceId)
                val captures = repo.listBusinessCaptures(workspaceId)
                val pos = repo.listPosCashCounts(workspaceId)
                val stock = repo.listStockOpname(workspaceId)
                val snap = repo.latestSnapshot(workspaceId)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        needsOnboarding = false,
                        workspace = ws,
                        accounts = accounts,
                        journals = journals,
                        evidenceList = evidence,
                        report = report,
                        branches = branches,
                        selectedBranchId = resolveSelectedBranchId(it.selectedBranchId, branches),
                        captures = captures,
                        posCounts = pos,
                        stockItems = stock,
                        snapshot = snap,
                    )
                }
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Ruang kerja tidak dapat dibuka",
                )
            }
        }
    }

    private suspend fun runAction(block: suspend () -> Unit) {
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        try {
            block()
        } catch (err: Throwable) {
            _uiState.update { it.copy(errorMessage = err.message ?: "Operasi gagal") }
        } finally {
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    class Factory(
        private val repo: FinanceRepository,
        private val prefsRepo: AppPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FinanceViewModel(repo, prefsRepo) as T
        }
    }
}
