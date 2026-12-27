package id.financeplus.mobile

import android.content.Context
import android.content.Intent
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
import id.financeplus.mobile.bridge.uniffi.FfiExtractedReceipt
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryKind
import id.financeplus.mobile.bridge.uniffi.FfiReceiptQueueItem
import id.financeplus.mobile.bridge.uniffi.FfiReceiptSource
import id.financeplus.mobile.bridge.uniffi.FfiRolloverPolicy
import id.financeplus.mobile.bridge.uniffi.FfiSalaryPreset
import id.financeplus.mobile.bridge.uniffi.FfiSplitAllocation
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
import id.financeplus.mobile.core.bridge.FinanceRepository
import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode
import id.financeplus.mobile.core.platform.AiProcessingMode
import id.financeplus.mobile.core.platform.AppPreferencesRepository
import id.financeplus.mobile.core.platform.KeystoreManager
import id.financeplus.mobile.core.platform.MlKitOcrHelper
import id.financeplus.mobile.core.platform.OptionalCloudLlmClient
import id.financeplus.mobile.core.platform.PdfReportGenerator
import id.financeplus.mobile.core.platform.SafVaultInspection
import id.financeplus.mobile.core.platform.SafVaultManager
import id.financeplus.mobile.core.platform.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

class FinanceViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: AppPreferencesRepository,
    private val appContext: Context? = null,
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

    private val safSyncMutex = Mutex()
    private val dirtyWorkspaceIds = mutableSetOf<String>()
    private var pendingForceAllSafSync = false
    private var safSyncJob: Job? = null
    private var lastObservedPrefsSignature: String? = null

    @Volatile
    private var suppressNextSafAutoSync = false

    init {
        viewModelScope.launch {
            prefsRepo.preferences.collectLatest { prefs ->
                val nextSignature = buildSafPrefsSignature(prefs)
                val prefsChanged = lastObservedPrefsSignature != null && lastObservedPrefsSignature != nextSignature
                lastObservedPrefsSignature = nextSignature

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

                if (prefsChanged && prefs.safFolderUri.isNotBlank() && prefs.safAutoSyncEnabled && !suppressNextSafAutoSync) {
                    scheduleSafSync(forceAll = false)
                }
            }
        }
        viewModelScope.launch {
            repo.mutationEvent.drop(1).collect { (_, mutatedWsId) ->
                val prefs = _uiState.value.prefs
                if (prefs.safFolderUri.isBlank() || !prefs.safAutoSyncEnabled || suppressNextSafAutoSync) {
                    return@collect
                }
                synchronized(dirtyWorkspaceIds) {
                    if (mutatedWsId.isNullOrBlank()) {
                        pendingForceAllSafSync = true
                    } else {
                        dirtyWorkspaceIds.add(mutatedWsId)
                    }
                }
                scheduleSafSync(forceAll = mutatedWsId.isNullOrBlank())
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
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
                val bytes = repo.exportPersonalSyncV4(wsId, passphrase, today)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Gagal menulis paket sinkron .fplus v4")
                }
                _uiState.update { it.copy(statusBanner = "Paket sinkron pribadi .fplus v3 tersimpan") }
            }
        }
    }

    fun importPersonalSyncV2FromUri(context: Context, uri: Uri, passphrase: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Gagal membaca berkas .fplus")
                }
                val summary = repo.importPersonalSyncV2Fplus(wsId, passphrase, bytes)
                loadWorkspaceData(wsId)
                _uiState.update {
                    it.copy(
                        statusBanner = "Sinkron v3: rencana=${if (summary.salaryPlanUpdated) "baru" else "tetap"}, struk=${summary.receiptsApplied}, aturan=${summary.rulesApplied}, duplikat=${summary.duplicateSkipped}, konflik=${summary.conflicts}",
                    )
                }
            }
        }
    }

    fun ingestReceiptUris(
        context: Context,
        uris: List<Uri>,
        source: FfiReceiptSource,
        thermalBoost: Boolean = false,
        stitchAsSingleReceipt: Boolean = false,
    ) {
        val ws = _uiState.value.workspace ?: return
        if (uris.isEmpty()) return
        if (ws.mode == FfiWorkspaceMode.BUSINESS) {
            runOcrFromUri(context, uris.first())
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingReceipt = true, errorMessage = null) }
            runCatching {
                if (stitchAsSingleReceipt && uris.size > 1) {
                    val ocrRes = MlKitOcrHelper.recognizeFromUrisStitched(context, uris, thermalBoost)
                    val saved = repo.storeEvidence(ws.id, ocrRes.mimeType, ocrRes.imageBytes, ocrRes.rawText)
                    val qItem = repo.enqueueAndParseReceipt(ws.id, saved.id, ocrRes.rawText, ocrRes.phashHex, source, today)
                    loadWorkspaceData(ws.id)
                    qItem.extracted?.let { draft ->
                        val dup = repo.checkReceiptDuplicate(ws.id, draft.orderId, ocrRes.phashHex, draft.merchant, draft.grandTotalMinor, draft.occurredDate, draft.occurredTime)
                        val splitDefault = draft.lineItems.size >= 2
                        val impact = repo.previewReceiptImpact(ws.id, draft, today, splitDefault)
                        _uiState.update {
                            it.copy(
                                activeReceiptReview = ActiveReceiptReview(
                                    queueId = qItem.id,
                                    evidenceId = saved.id,
                                    phashHex = ocrRes.phashHex,
                                    imageBytes = ocrRes.imageBytes,
                                    totalBox = ocrRes.totalBox,
                                    draft = draft,
                                    duplicate = dup,
                                    impact = impact,
                                    splitMixedBasket = splitDefault,
                                ),
                            )
                        }
                    }
                } else {
                    var firstReview: ActiveReceiptReview? = null
                    uris.take(10).forEach { uri ->
                        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                        val ocrRes = if (mime.contains("pdf", ignoreCase = true)) {
                            val bytes = withContext(Dispatchers.IO) {
                                context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                            }
                            id.financeplus.mobile.core.platform.OcrImageResult(
                                rawText = "Dokumen PDF\nTanggal: $today",
                                imageBytes = bytes,
                                mimeType = "application/pdf",
                            )
                        } else {
                            MlKitOcrHelper.recognizeFromUri(context, uri, thermalBoost)
                        }
                        val saved = if (ocrRes.imageBytes.isNotEmpty()) {
                            repo.storeEvidence(ws.id, ocrRes.mimeType, ocrRes.imageBytes, ocrRes.rawText)
                        } else null
                        val qItem = repo.enqueueAndParseReceipt(ws.id, saved?.id, ocrRes.rawText, ocrRes.phashHex, source, today)
                        val extractedDraft = qItem.extracted
                        if (firstReview == null && extractedDraft != null) {
                            val dup = repo.checkReceiptDuplicate(ws.id, extractedDraft.orderId, ocrRes.phashHex, extractedDraft.merchant, extractedDraft.grandTotalMinor, extractedDraft.occurredDate, extractedDraft.occurredTime)
                            val splitDefault = extractedDraft.lineItems.size >= 2
                            val impact = repo.previewReceiptImpact(ws.id, extractedDraft, today, splitDefault)
                            firstReview = ActiveReceiptReview(
                                queueId = qItem.id,
                                evidenceId = saved?.id,
                                phashHex = ocrRes.phashHex,
                                imageBytes = if (ocrRes.mimeType.startsWith("image/")) ocrRes.imageBytes else null,
                                totalBox = ocrRes.totalBox,
                                draft = extractedDraft,
                                duplicate = dup,
                                impact = impact,
                                splitMixedBasket = splitDefault,
                            )
                        }
                    }
                    loadWorkspaceData(ws.id)
                    _uiState.update {
                        it.copy(
                            activeReceiptReview = firstReview,
                            statusBanner = if (uris.size > 1) "${uris.size.coerceAtMost(10)} struk masuk antrean lokal" else null,
                        )
                    }
                }
            }.onFailure { err ->
                val friendly = when (err) {
                    is SecurityException -> "Izin baca berkas tidak tersedia. Buka gambar dari Galeri melalui tombol Scan AI."
                    else -> err.message ?: "Gagal memproses struk"
                }
                _uiState.update { it.copy(errorMessage = friendly) }
            }
            _uiState.update { it.copy(isExtractingReceipt = false) }
        }
    }

    fun openQueueItemForReview(item: FfiReceiptQueueItem) {
        val wsId = _uiState.value.workspace?.id ?: return
        val draft = item.extracted ?: return
        viewModelScope.launch {
            runAction {
                val dup = repo.checkReceiptDuplicate(wsId, draft.orderId, item.phashHex, draft.merchant, draft.grandTotalMinor, draft.occurredDate, draft.occurredTime)
                val splitDefault = draft.lineItems.size >= 2
                val impact = repo.previewReceiptImpact(wsId, draft, today, splitDefault)
                _uiState.update {
                    it.copy(
                        activeReceiptReview = ActiveReceiptReview(
                            queueId = item.id,
                            evidenceId = item.evidenceId,
                            phashHex = item.phashHex,
                            draft = draft,
                            duplicate = dup,
                            impact = impact,
                            splitMixedBasket = splitDefault,
                        ),
                    )
                }
            }
        }
    }

    fun dismissQueueItem(queueId: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.deleteReceiptQueueItem(wsId, queueId)
                loadWorkspaceData(wsId)
            }
        }
    }

    fun updateActiveReviewDraft(draft: FfiExtractedReceipt, splitMixed: Boolean) {
        val wsId = _uiState.value.workspace?.id ?: return
        val current = _uiState.value.activeReceiptReview ?: return
        viewModelScope.launch {
            val validated = repo.revalidateReceiptMath(draft)
            val impact = runCatching { repo.previewReceiptImpact(wsId, validated, today, splitMixed) }.getOrNull()
            val dup = runCatching {
                repo.checkReceiptDuplicate(wsId, validated.orderId, current.phashHex, validated.merchant, validated.grandTotalMinor, validated.occurredDate, validated.occurredTime)
            }.getOrNull()
            _uiState.update {
                it.copy(
                    activeReceiptReview = current.copy(
                        draft = validated,
                        impact = impact,
                        duplicate = dup,
                        splitMixedBasket = splitMixed,
                    ),
                )
            }
        }
    }

    fun enhanceActiveReviewWithCloud(context: Context) {
        val wsId = _uiState.value.workspace?.id ?: return
        val current = _uiState.value.activeReceiptReview ?: return
        val prefs = _uiState.value.prefs
        viewModelScope.launch {
            runAction {
                val redaction = repo.redactPii(current.draft.rawTextRedacted)
                val apiKey = KeystoreManager.getOptionalCloudApiKey(context)
                val res = OptionalCloudLlmClient.enhanceLowConfidenceText(
                    mode = prefs.aiProcessingMode,
                    endpointUrl = prefs.cloudEndpointUrl,
                    apiKey = apiKey,
                    redactedText = redaction.redactedText,
                )
                if (res.succeeded) {
                    val reparsed = repo.previewReceipt(res.extractedText, FfiReceiptSource.AI_CLOUD_HYBRID, today)
                    val impact = repo.previewReceiptImpact(wsId, reparsed, today, current.splitMixedBasket)
                    _uiState.update {
                        it.copy(
                            activeReceiptReview = current.copy(draft = reparsed, impact = impact),
                            statusBanner = res.note,
                        )
                    }
                } else {
                    _uiState.update { it.copy(statusBanner = res.note) }
                }
            }
        }
    }

    fun confirmActiveReceiptReview(
        draft: FfiExtractedReceipt,
        walletCode: String,
        splitMixed: Boolean,
        learnRule: Boolean,
        note: String,
    ) {
        val wsId = _uiState.value.workspace?.id ?: return
        val review = _uiState.value.activeReceiptReview ?: return
        viewModelScope.launch {
            runAction {
                repo.confirmReceiptExpense(
                    workspaceId = wsId,
                    queueId = review.queueId,
                    evidenceId = review.evidenceId,
                    phashHex = review.phashHex,
                    draft = draft,
                    paymentWalletCode = walletCode,
                    splitMixedBasket = splitMixed,
                    learnRule = learnRule,
                    userNote = note,
                )
                loadWorkspaceData(wsId)
                _uiState.update {
                    it.copy(
                        activeReceiptReview = null,
                        statusBanner = if (draft.txType == id.financeplus.mobile.bridge.uniffi.FfiReceiptTxType.WALLET_TOPUP) {
                            "Top-up dicatat sebagai transfer (tidak dihitung biaya hidup)"
                        } else {
                            "Struk disimpan ke buku besar & analitik diperbarui"
                        },
                    )
                }
            }
        }
    }

    fun dismissActiveReceiptReview() {
        _uiState.update { it.copy(activeReceiptReview = null) }
    }

    fun deleteMerchantRule(ruleId: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.deleteMerchantRule(wsId, ruleId)
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Aturan merchant dihapus") }
            }
        }
    }

    fun refreshAiSettingsStatus(context: Context) {
        _uiState.update { it.copy(cloudByokConfigured = KeystoreManager.hasOptionalCloudApiKey(context)) }
    }

    fun setAiProcessingMode(mode: AiProcessingMode) {
        viewModelScope.launch { prefsRepo.setAiProcessingMode(mode) }
    }

    fun setPiiRedactionEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setPiiRedactionEnabled(enabled) }
    }

    fun setReceiptRetentionDays(days: Int) {
        viewModelScope.launch { prefsRepo.setReceiptRetentionDays(days) }
    }

    fun setCloudEndpointUrl(url: String) {
        viewModelScope.launch { prefsRepo.setCloudEndpointUrl(url) }
    }

    fun saveCloudByokKey(context: Context, apiKey: String) {
        KeystoreManager.saveOptionalCloudApiKey(context, apiKey)
        _uiState.update {
            it.copy(
                cloudByokConfigured = KeystoreManager.hasOptionalCloudApiKey(context),
                statusBanner = if (apiKey.isBlank()) "Kunci cloud dihapus" else "Kunci cloud disimpan terenkripsi di Keystore",
            )
        }
    }

    fun runImageRetentionCleanup() {
        val wsId = _uiState.value.workspace?.id ?: return
        val days = _uiState.value.prefs.receiptRetentionDays.toLong()
        viewModelScope.launch {
            runAction {
                val purged = repo.enforceReceiptRetention(wsId, days, System.currentTimeMillis())
                _uiState.update { it.copy(statusBanner = "Pembersihan selesai: $purged lampiran lama dihapus (data terstruktur tetap utuh)") }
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

    fun setShowOpportunityCostNudges(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setShowOpportunityCostNudges(enabled) }
    }

    fun opportunityCostFv(principalMinor: Long): Long =
        repo.opportunityCostFv(principalMinor, 700L, 10u)

    fun applyVoiceTranscript(transcript: String) {
        repo.parseVoice(transcript)
            .onSuccess { draft ->
                _uiState.update { it.copy(pendingVoiceDraft = draft, statusBanner = "Suara terbaca — periksa sebelum menyimpan") }
            }
            .onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Suara belum dapat dipahami") }
            }
    }

    fun clearVoiceDraft() {
        _uiState.update { it.copy(pendingVoiceDraft = null) }
    }

    fun saveEnvelopeConfig(categoryCode: String, policy: FfiRolloverPolicy, locked: Boolean, reserveMinor: Long) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.upsertEnvelopeConfig(wsId, categoryCode, policy, locked, reserveMinor)
                loadWorkspaceData(wsId)
            }
        }
    }

    fun saveDebt(name: String, isReceivable: Boolean, principalMinor: Long, annualRateBps: Long, minPayMinor: Long, dueDay: UInt) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.upsertDebt(wsId, null, name, isReceivable, principalMinor, annualRateBps, minPayMinor, dueDay)
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Data utang/piutang disimpan") }
            }
        }
    }

    fun deleteDebt(id: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.deleteDebt(wsId, id)
                loadWorkspaceData(wsId)
            }
        }
    }

    fun saveHolding(assetClass: String, label: String, valueMinor: Long, targetWeightBps: Long, goldWeightMg: Long) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.upsertHolding(wsId, null, assetClass, label, valueMinor, targetWeightBps, goldWeightMg)
                loadWorkspaceData(wsId)
                _uiState.update { it.copy(statusBanner = "Aset investasi disimpan") }
            }
        }
    }

    fun deleteHolding(id: String) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                repo.deleteHolding(wsId, id)
                loadWorkspaceData(wsId)
            }
        }
    }

    fun exportQifToUri(context: Context, uri: Uri) {
        val wsId = _uiState.value.workspace?.id ?: return
        viewModelScope.launch {
            runAction {
                val qif = repo.exportQif(wsId)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(qif.toByteArray(Charsets.UTF_8)) }
                }
                _uiState.update { it.copy(statusBanner = "Ekspor QIF selesai") }
            }
        }
    }

    var onWidgetRefresh: ((safeText: String, statusText: String, needsPct: Int, wantsPct: Int, efText: String) -> Unit)? = null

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
                val queue = runCatching { repo.listReceiptQueue(workspaceId) }.getOrDefault(emptyList())
                val receipts = runCatching { repo.listReceipts(workspaceId) }.getOrDefault(emptyList())
                val rules = runCatching { repo.listMerchantRules(workspaceId) }.getOrDefault(emptyList())
                val insights = runCatching { repo.computeAndSaveAiInsights(workspaceId, today) }.getOrDefault(emptyList())
                val startMonth = YearMonth.now().atDay(1).toString()
                val endMonth = YearMonth.now().atEndOfMonth().toString()
                val pareto = runCatching { repo.getParetoAnalysis(workspaceId, startMonth, endMonth) }.getOrNull()
                val envelopes = runCatching { repo.listEnvelopeConfigs(workspaceId) }.getOrDefault(emptyList())
                val debts = runCatching { repo.listDebts(workspaceId) }.getOrDefault(emptyList())
                val debtCmp = runCatching { repo.compareDebtPayoff(workspaceId, 500_000L) }.getOrNull()
                val holdings = runCatching { repo.listHoldings(workspaceId) }.getOrDefault(emptyList())
                val reb = runCatching { repo.computeRebalancing(workspaceId, 1_000_000L) }.getOrNull()
                val fc90 = runCatching { repo.getCashflowForecast90d(workspaceId, today, 1_000_000L) }.getOrNull()
                val initWealth = holdings.sumOf { it.valueMinor } + analytics.emergencyFund.currentMinor
                val mc = runCatching {
                    repo.monteCarlo(
                        seed = 20261219u,
                        initialMinor = initWealth.coerceAtLeast(0L),
                        monthlyIncomeMinor = analytics.summary.netIncomeMinor.coerceAtLeast(0L),
                        monthlyExpenseMeanMinor = analytics.summary.livingCostMinor.coerceAtLeast(0L),
                        monthlyExpenseStdMinor = (analytics.summary.livingCostMinor / 8L).coerceAtLeast(200_000L),
                        annualReturnBps = 700L,
                        annualReturnVolBps = 500L,
                        months = 12u,
                        goalMinor = analytics.emergencyFund.targetMinor.coerceAtLeast(10_000_000L),
                        runs = 1000u,
                    )
                }.getOrNull()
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
                        receiptQueue = queue,
                        receipts = receipts,
                        merchantRules = rules,
                        aiInsights = insights,
                        paretoAnalysis = pareto,
                        envelopeConfigs = envelopes,
                        debts = debts,
                        debtComparison = debtCmp,
                        holdings = holdings,
                        rebalanceReport = reb,
                        cashflowForecast90d = fc90,
                        monteCarlo = mc,
                        report = report,
                    )
                }
                val sum = analytics.summary
                val needsPct = if (sum.needsBudgetMinor > 0L) ((sum.needsSpentMinor * 100L) / sum.needsBudgetMinor).toInt() else 0
                val wantsPct = if (sum.wantsBudgetMinor > 0L) ((sum.wantsSpentMinor * 100L) / sum.wantsBudgetMinor).toInt() else 0
                val cov = analytics.emergencyFund.monthsCoveredTenths?.let { "${it / 10},${it % 10}" } ?: "0,0"
                val safeStr = id.financeplus.mobile.core.designsystem.formatIdrMinor(sum.dailySafeToSpendMinor)
                onWidgetRefresh?.invoke(safeStr, "Sisa harian aman", needsPct, wantsPct, "Dana Darurat: $cov bln")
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

    fun connectSafFolder(context: Context, treeUri: Uri, passphrase: String) {
        val trimmedPass = passphrase.trim()
        if (trimmedPass.isNotEmpty() && trimmedPass.length < 6) {
            _uiState.update { it.copy(errorMessage = "Kata sandi folder SAF minimal 6 karakter atau kosongkan untuk pemulihan otomatis.") }
            return
        }
        viewModelScope.launch {
            runAction {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
                val protected = trimmedPass.isNotEmpty()
                if (protected) {
                    KeystoreManager.saveSafPassphrase(context, trimmedPass)
                } else {
                    KeystoreManager.clearSafPassphrase(context)
                }
                val label = SafVaultManager.resolveTreeDisplayName(context, treeUri)
                suppressNextSafAutoSync = true
                try {
                    prefsRepo.setSafFolder(treeUri.toString(), label, protected)
                } finally {
                    suppressNextSafAutoSync = false
                }
                val updatedPrefs = _uiState.value.prefs.copy(
                    safFolderUri = treeUri.toString(),
                    safFolderLabel = label,
                    safPassphraseProtected = protected,
                )
                _uiState.update { it.copy(safSyncInProgress = true, safLastError = null, prefs = updatedPrefs) }
                val result = try {
                    safSyncMutex.withLock {
                        SafVaultManager.syncVault(
                            context = context.applicationContext,
                            treeUri = treeUri,
                            repo = repo,
                            prefs = updatedPrefs,
                            dirtyWorkspaceIds = null,
                            forceAll = true,
                            passphraseOverride = trimmedPass.ifBlank { null },
                        )
                    }
                } finally {
                    _uiState.update { it.copy(safSyncInProgress = false) }
                }
                synchronized(dirtyWorkspaceIds) {
                    dirtyWorkspaceIds.clear()
                    pendingForceAllSafSync = false
                }
                prefsRepo.setSafLastSyncEpochMs(result.updatedAtEpochMs)
                _uiState.update {
                    it.copy(
                        safLastError = null,
                        statusBanner = "Folder SAF terhubung · ${result.syncedWorkspaces} ruang kerja tersimpan",
                    )
                }
            }
        }
    }

    fun syncSafNow(context: Context) {
        viewModelScope.launch {
            executeSafSync(contextOverride = context, forceAll = true, showBanner = true)
        }
    }

    fun flushSafSyncNow() {
        val ctx = appContext ?: return
        val hasPending = safSyncJob?.isActive == true || synchronized(dirtyWorkspaceIds) {
            dirtyWorkspaceIds.isNotEmpty() || pendingForceAllSafSync
        }
        if (!hasPending) return
        safSyncJob?.cancel()
        viewModelScope.launch {
            withContext(NonCancellable) {
                executeSafSync(contextOverride = ctx, forceAll = false, showBanner = false)
            }
        }
    }

    fun setSafAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setSafAutoSyncEnabled(enabled)
            if (enabled && _uiState.value.prefs.safFolderUri.isNotBlank()) {
                scheduleSafSync(forceAll = false)
            }
        }
    }

    fun disconnectSafFolder(context: Context) {
        safSyncJob?.cancel()
        synchronized(dirtyWorkspaceIds) {
            dirtyWorkspaceIds.clear()
            pendingForceAllSafSync = false
        }
        viewModelScope.launch {
            KeystoreManager.clearSafPassphrase(context)
            prefsRepo.clearSafFolder()
            _uiState.update {
                it.copy(
                    safSyncInProgress = false,
                    safLastError = null,
                    statusBanner = "Sinkronisasi folder SAF diputus",
                )
            }
        }
    }

    fun inspectSafFolderForRestore(
        context: Context,
        treeUri: Uri,
        onResult: (SafVaultInspection) -> Unit,
    ) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
                .onFailure {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            treeUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                }
            val result = SafVaultManager.inspectVault(context.applicationContext, treeUri)
            onResult(result)
        }
    }

    fun restoreFromSafFolder(context: Context, treeUri: Uri, passphrase: String?) {
        viewModelScope.launch {
            runAction {
                suppressNextSafAutoSync = true
                safSyncJob?.cancel()
                try {
                    val result = safSyncMutex.withLock {
                        SafVaultManager.restoreVault(
                            context = context.applicationContext,
                            treeUri = treeUri,
                            repo = repo,
                            prefsRepo = prefsRepo,
                            passphrase = passphrase,
                        )
                    }
                    synchronized(dirtyWorkspaceIds) {
                        dirtyWorkspaceIds.clear()
                        pendingForceAllSafSync = false
                    }
                    loadedWorkspaceId = result.activeWorkspaceId
                    loadWorkspaceData(result.activeWorkspaceId)
                    _uiState.update {
                        it.copy(
                            needsOnboarding = false,
                            safLastError = null,
                            statusBanner = "Data dipulihkan dari folder SAF (${result.restoredWorkspaces} ruang kerja)",
                        )
                    }
                } finally {
                    suppressNextSafAutoSync = false
                }
            }
        }
    }

    private fun scheduleSafSync(forceAll: Boolean) {
        if (forceAll) {
            synchronized(dirtyWorkspaceIds) { pendingForceAllSafSync = true }
        }
        safSyncJob?.cancel()
        safSyncJob = viewModelScope.launch {
            delay(500L)
            executeSafSync(contextOverride = null, forceAll = false, showBanner = false)
        }
    }

    private suspend fun executeSafSync(
        contextOverride: Context?,
        forceAll: Boolean,
        showBanner: Boolean,
    ) {
        val ctx = contextOverride?.applicationContext ?: appContext ?: return
        val prefs = _uiState.value.prefs
        if (prefs.safFolderUri.isBlank()) {
            if (showBanner) _uiState.update { it.copy(errorMessage = "Belum ada folder SAF yang terhubung.") }
            return
        }
        val treeUri = runCatching { Uri.parse(prefs.safFolderUri) }.getOrNull() ?: return
        val (dirtySnapshot, effectiveForceAll) = synchronized(dirtyWorkspaceIds) {
            val ids = dirtyWorkspaceIds.toSet()
            val force = forceAll || pendingForceAllSafSync
            dirtyWorkspaceIds.clear()
            pendingForceAllSafSync = false
            ids to force
        }
        _uiState.update { it.copy(safSyncInProgress = true, safLastError = null) }
        val result = runCatching {
            safSyncMutex.withLock {
                SafVaultManager.syncVault(
                    context = ctx,
                    treeUri = treeUri,
                    repo = repo,
                    prefs = _uiState.value.prefs,
                    dirtyWorkspaceIds = if (effectiveForceAll) null else dirtySnapshot,
                    forceAll = effectiveForceAll,
                )
            }
        }
        _uiState.update { it.copy(safSyncInProgress = false) }
        result.onSuccess { syncRes ->
            prefsRepo.setSafLastSyncEpochMs(syncRes.updatedAtEpochMs)
            _uiState.update {
                it.copy(
                    safLastError = null,
                    statusBanner = if (showBanner) {
                        "Tersimpan ke folder SAF (${syncRes.syncedWorkspaces} ruang kerja)"
                    } else {
                        it.statusBanner
                    },
                )
            }
        }.onFailure { err ->
            synchronized(dirtyWorkspaceIds) {
                dirtyWorkspaceIds.addAll(dirtySnapshot)
                if (effectiveForceAll) pendingForceAllSafSync = true
            }
            val msg = err.message ?: "Gagal menyimpan ke folder SAF"
            _uiState.update {
                it.copy(
                    safLastError = msg,
                    errorMessage = if (showBanner) msg else it.errorMessage,
                )
            }
        }
    }

    private fun buildSafPrefsSignature(prefs: UserPreferences): String = buildString {
        append(prefs.activeWorkspaceId).append('|')
        append(prefs.activeWorkspaceMode).append('|')
        append(prefs.workspaceDirectory.joinToString(",") { "${it.id}:${it.name}:${it.mode}" }).append('|')
        append(prefs.palette.name).append('|')
        append(prefs.themeMode.name).append('|')
        append(prefs.useDynamicColor).append('|')
        append(prefs.hideBalances).append('|')
        append(prefs.aiProcessingMode.name).append('|')
        append(prefs.piiRedactionEnabled).append('|')
        append(prefs.receiptRetentionDays).append('|')
        append(prefs.cloudEndpointUrl).append('|')
        append(prefs.showOpportunityCostNudges)
    }

    class Factory(
        private val repo: FinanceRepository,
        private val prefsRepo: AppPreferencesRepository,
        private val appContext: Context? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FinanceViewModel(repo, prefsRepo, appContext) as T
        }
    }
}
