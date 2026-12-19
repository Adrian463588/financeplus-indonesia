package id.financeplus.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiBucketType
import id.financeplus.mobile.bridge.uniffi.FfiFieldConfidence
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryKind
import id.financeplus.mobile.bridge.uniffi.FfiSplitAllocation
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.CurrencyAmountField
import id.financeplus.mobile.core.designsystem.ErrorBanner
import id.financeplus.mobile.core.designsystem.PrimaryActionButton
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.parseRupiahDigits
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickEntrySheet(
    state: FinanceUiState,
    onDismiss: () -> Unit,
    onClearError: () -> Unit,
    onPickPhoto: () -> Unit,
    onCaptureCamera: () -> Unit,
    onConfirmOcrEvidence: (evidenceId: String, vendor: String, ref: String, date: String, total: Long) -> Unit,
    onVoiceEntry: () -> Unit = {},
    onClearVoiceDraft: () -> Unit = {},
    opportunityCostFv: (Long) -> Long = { 0L },
    onSubmit: (
        kind: FfiQuickEntryKind,
        localDate: String,
        note: String,
        walletCode: String,
        targetWalletCode: String?,
        categoryCode: String?,
        splits: List<FfiSplitAllocation>,
        totalMinor: Long,
        evidenceId: String?,
        idempotencyKey: String,
        bucketOverride: FfiBucketType?,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val wallets = state.accounts.filter { it.kind == FfiAccountKind.ASSET }
    val liabilities = state.accounts.filter { it.kind == FfiAccountKind.LIABILITY }
    val expenseCategories = state.accounts.filter { it.kind == FfiAccountKind.EXPENSE }
    val incomeCategories = state.accounts.filter { it.kind == FfiAccountKind.REVENUE }

    var kind by rememberSaveable { mutableStateOf(FfiQuickEntryKind.EXPENSE) }
    var showSecondaryKinds by rememberSaveable { mutableStateOf(false) }
    var amountDigits by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var walletCode by rememberSaveable { mutableStateOf(wallets.firstOrNull()?.code ?: "1110") }
    var targetCode by rememberSaveable { mutableStateOf(wallets.getOrNull(1)?.code ?: "1100") }
    var categoryCode by rememberSaveable { mutableStateOf(expenseCategories.firstOrNull()?.code ?: "6100") }
    var useSplit by rememberSaveable { mutableStateOf(false) }
    var splitSecondCategory by rememberSaveable { mutableStateOf(expenseCategories.getOrNull(1)?.code ?: "6110") }
    var splitFirstDigits by rememberSaveable { mutableStateOf("") }
    var bucketOverride by rememberSaveable { mutableStateOf<FfiBucketType?>(null) }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val idempotencyKey by rememberSaveable { mutableStateOf("qe-${UUID.randomUUID()}") }

    var ocrVendor by rememberSaveable { mutableStateOf("") }
    var ocrRef by rememberSaveable { mutableStateOf("") }
    var ocrDate by rememberSaveable { mutableStateOf("") }
    var ocrTotalDigits by rememberSaveable { mutableStateOf("") }
    var ocrConfirmed by rememberSaveable { mutableStateOf(false) }

    val keyboard = LocalSoftwareKeyboardController.current
    val todayDate = LocalDate.now().toString()
    val yesterdayDate = LocalDate.now().minusDays(1).toString()

    LaunchedEffect(state.pendingOcr) {
        val pending = state.pendingOcr ?: return@LaunchedEffect
        ocrVendor = pending.suggestion.vendor
        ocrRef = pending.suggestion.referenceNo
        ocrDate = pending.suggestion.docDate.ifBlank { todayDate }
        ocrTotalDigits = pending.suggestion.totalMinor?.toString() ?: ""
        ocrConfirmed = false
    }

    LaunchedEffect(state.pendingVoiceDraft) {
        val v = state.pendingVoiceDraft ?: return@LaunchedEffect
        kind = if (v.isIncome) FfiQuickEntryKind.INCOME else FfiQuickEntryKind.EXPENSE
        if (v.amountMinor > 0L) amountDigits = v.amountMinor.toString()
        if (wallets.any { it.code == v.walletCode }) walletCode = v.walletCode
        if (v.isIncome && incomeCategories.any { it.code == v.categoryCode }) categoryCode = v.categoryCode
        else if (!v.isIncome && expenseCategories.any { it.code == v.categoryCode }) categoryCode = v.categoryCode
        note = v.note
        bucketOverride = v.bucketType
        onClearVoiceDraft()
    }

    val hasUnsavedChanges = amountDigits.isNotBlank() || note.isNotBlank() || useSplit || ocrConfirmed

    fun attemptDismiss() {
        if (state.isBusy) return
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onClearError()
            onDismiss()
        }
    }

    fun selectKind(newKind: FfiQuickEntryKind) {
        kind = newKind
        localError = null
        onClearError()
        when (newKind) {
            FfiQuickEntryKind.INCOME -> {
                if (incomeCategories.none { it.code == categoryCode }) {
                    categoryCode = incomeCategories.firstOrNull()?.code ?: "4100"
                }
            }
            FfiQuickEntryKind.EXPENSE, FfiQuickEntryKind.REFUND -> {
                if (expenseCategories.none { it.code == categoryCode }) {
                    categoryCode = expenseCategories.firstOrNull()?.code ?: "6100"
                }
            }
            FfiQuickEntryKind.TRANSFER -> {
                targetCode = wallets.firstOrNull { it.code != walletCode }?.code ?: targetCode
            }
            FfiQuickEntryKind.DEBT_REPAYMENT -> {
                targetCode = liabilities.firstOrNull()?.code ?: "2110"
            }
        }
        if (newKind != FfiQuickEntryKind.EXPENSE) useSplit = false
    }

    fun trySubmit() {
        keyboard?.hide()
        localError = null
        val totalMinor = parseRupiahDigits(amountDigits) ?: 0L
        if (totalMinor <= 0L) {
            localError = "Nominal wajib lebih dari Rp 0."
            return
        }
        if (note.trim().isEmpty()) {
            localError = "Keterangan transaksi wajib diisi."
            return
        }
        val splitFirst = parseRupiahDigits(splitFirstDigits) ?: 0L
        val splits = if (useSplit && kind == FfiQuickEntryKind.EXPENSE) {
            if (splitFirst <= 0L || splitFirst >= totalMinor) {
                localError = "Bagian pertama split harus antara Rp 1 dan total nominal."
                return
            }
            listOf(
                FfiSplitAllocation(categoryCode, splitFirst),
                FfiSplitAllocation(splitSecondCategory, totalMinor - splitFirst),
            )
        } else {
            emptyList()
        }

        val resolvedTarget = if (kind == FfiQuickEntryKind.TRANSFER || kind == FfiQuickEntryKind.DEBT_REPAYMENT) {
            targetCode
        } else {
            null
        }
        val resolvedCategory = if (kind == FfiQuickEntryKind.TRANSFER || kind == FfiQuickEntryKind.DEBT_REPAYMENT || splits.isNotEmpty()) {
            null
        } else {
            categoryCode
        }
        onSubmit(
            kind,
            dateText.ifBlank { todayDate },
            note.trim(),
            walletCode,
            resolvedTarget,
            resolvedCategory,
            splits,
            totalMinor,
            if (ocrConfirmed) state.pendingOcr?.evidenceId else null,
            idempotencyKey,
            if (kind == FfiQuickEntryKind.EXPENSE) bucketOverride else null,
        )
    }

    ModalBottomSheet(
        onDismissRequest = ::attemptDismiss,
        sheetState = sheetState,
    ) {
        BackHandler(enabled = hasUnsavedChanges && !showDiscardDialog) {
            showDiscardDialog = true
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
        ) {
            // Sticky Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.screen),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Catat Transaksi", style = MaterialTheme.typography.titleLarge)
                IconButton(
                    onClick = ::attemptDismiss,
                    modifier = Modifier.size(AppSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Tutup form transaksi")
                }
            }

            val visibleError = localError ?: state.errorMessage
            if (visibleError != null) {
                ErrorBanner(
                    message = visibleError,
                    modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
                )
            }

            // Scrollable Form Body
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                // Primary 3-way segmented selector
                val primaryKinds = listOf(
                    FfiQuickEntryKind.EXPENSE to "Keluar",
                    FfiQuickEntryKind.INCOME to "Masuk",
                    FfiQuickEntryKind.TRANSFER to "Transfer",
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    primaryKinds.forEachIndexed { idx, (k, label) ->
                        SegmentedButton(
                            selected = kind == k,
                            onClick = { selectKind(k) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = primaryKinds.size),
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                // Expandable secondary kinds (no horizontal overflow clipping)
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    TextButton(
                        onClick = { showSecondaryKinds = !showSecondaryKinds },
                        contentPadding = PaddingValues(horizontal = AppSpacing.xs),
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) {
                        Icon(
                            imageVector = if (showSecondaryKinds) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Jenis lainnya (Refund / Bayar Utang)")
                    }
                    if (showSecondaryKinds || kind == FfiQuickEntryKind.REFUND || kind == FfiQuickEntryKind.DEBT_REPAYMENT) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            listOf(
                                FfiQuickEntryKind.REFUND to "Refund",
                                FfiQuickEntryKind.DEBT_REPAYMENT to "Bayar Utang",
                            ).forEach { (k, label) ->
                                FilterChip(
                                    selected = kind == k,
                                    onClick = { selectKind(k) },
                                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CurrencyAmountField(
                        digitsValue = amountDigits,
                        onDigitsChange = {
                            amountDigits = it
                            localError = null
                            onClearError()
                        },
                        label = "Nominal",
                        imeAction = ImeAction.Next,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onVoiceEntry,
                        modifier = Modifier.size(AppSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.Mic, contentDescription = "Catat lewat suara")
                    }
                }

                val enteredMinor = parseRupiahDigits(amountDigits) ?: 0L
                val isWants = bucketOverride == FfiBucketType.WANTS || categoryCode == "6140"
                if (kind == FfiQuickEntryKind.EXPENSE && isWants && enteredMinor >= 100_000L && state.prefs.showOpportunityCostNudges) {
                    val fv10 = opportunityCostFv(enteredMinor)
                    if (fv10 > enteredMinor) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "Biaya peluang: diinvestasikan 7%/thn selama 10 thn ≈ ${formatIdrMinor(fv10)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                            )
                        }
                    }
                }

                Text(
                    text = if (kind == FfiQuickEntryKind.INCOME) "Masuk ke Dompet" else "Dompet Sumber",
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    wallets.forEach { w ->
                        FilterChip(
                            selected = walletCode == w.code,
                            onClick = { walletCode = w.code },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                            label = { Text(w.name) },
                        )
                    }
                }

                if (kind == FfiQuickEntryKind.TRANSFER || kind == FfiQuickEntryKind.DEBT_REPAYMENT) {
                    val targets = if (kind == FfiQuickEntryKind.DEBT_REPAYMENT) {
                        liabilities
                    } else {
                        wallets.filter { it.code != walletCode }
                    }
                    Text(
                        text = if (kind == FfiQuickEntryKind.DEBT_REPAYMENT) "Kartu / Liabilitas Tujuan" else "Dompet Tujuan",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        targets.forEach { t ->
                            FilterChip(
                                selected = targetCode == t.code,
                                onClick = { targetCode = t.code },
                                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                label = { Text(t.name) },
                            )
                        }
                    }
                } else {
                    val cats = if (kind == FfiQuickEntryKind.INCOME) incomeCategories else expenseCategories
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Kategori", style = MaterialTheme.typography.labelLarge)
                        if (kind == FfiQuickEntryKind.EXPENSE && expenseCategories.size >= 2) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            ) {
                                Text("Split", style = MaterialTheme.typography.labelMedium)
                                Switch(checked = useSplit, onCheckedChange = { useSplit = it })
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        cats.forEach { cat ->
                            FilterChip(
                                selected = categoryCode == cat.code,
                                onClick = { categoryCode = cat.code },
                                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                label = { Text(cat.name) },
                            )
                        }
                    }
                    if (kind == FfiQuickEntryKind.EXPENSE) {
                        Text("Pos Alokasi (opsional)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            FilterChip(
                                selected = bucketOverride == null,
                                onClick = { bucketOverride = null },
                                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                label = { Text("Otomatis") },
                            )
                            listOf(FfiBucketType.NEEDS, FfiBucketType.WANTS, FfiBucketType.GIVING).forEach { bt ->
                                FilterChip(
                                    selected = bucketOverride == bt,
                                    onClick = { bucketOverride = bt },
                                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                    label = { Text(bucketTypeLabel(bt)) },
                                )
                            }
                        }
                    }
                    if (useSplit && kind == FfiQuickEntryKind.EXPENSE) {
                        CurrencyAmountField(
                            digitsValue = splitFirstDigits,
                            onDigitsChange = { splitFirstDigits = it },
                            label = "Nominal kategori 1 (sisanya kategori 2)",
                            imeAction = ImeAction.Next,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            expenseCategories.filter { it.code != categoryCode }.forEach { cat2 ->
                                FilterChip(
                                    selected = splitSecondCategory == cat2.code,
                                    onClick = { splitSecondCategory = cat2.code },
                                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                    label = { Text("2: ${cat2.name}") },
                                )
                            }
                        }
                    }
                }

                // Quick Date selection + explicit ISO field
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        FilterChip(
                            selected = dateText == todayDate,
                            onClick = { dateText = todayDate },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                            label = { Text("Hari ini") },
                        )
                        FilterChip(
                            selected = dateText == yesterdayDate,
                            onClick = { dateText = yesterdayDate },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                            label = { Text("Kemarin") },
                        )
                    }
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Tanggal (YYYY-MM-DD)") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = {
                        note = it
                        localError = null
                        onClearError()
                    },
                    label = { Text("Keterangan") },
                    placeholder = { Text("Contoh: Makan siang tim") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    OutlinedButton(
                        onClick = onCaptureCamera,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Struk")
                    }
                    OutlinedButton(
                        onClick = onPickPhoto,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Galeri OCR")
                    }
                }

                state.pendingOcr?.let { pending ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        ) {
                            val confLabel = when (pending.suggestion.totalConfidence) {
                                FfiFieldConfidence.HIGH -> "Keyakinan Tinggi"
                                FfiFieldConfidence.LOW -> "Keyakinan Rendah — Wajib Periksa"
                                FfiFieldConfidence.UNKNOWN -> "Isi Manual"
                            }
                            Text("Tinjauan OCR ($confLabel)", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = ocrVendor,
                                onValueChange = { ocrVendor = it },
                                label = { Text("Pemasok / Toko") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = ocrRef,
                                onValueChange = { ocrRef = it },
                                label = { Text("Nomor Struk (opsional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = ocrDate,
                                onValueChange = { ocrDate = it },
                                label = { Text("Tanggal Struk") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            CurrencyAmountField(
                                digitsValue = ocrTotalDigits,
                                onDigitsChange = { ocrTotalDigits = it },
                                label = "Total Struk",
                                imeAction = ImeAction.Done,
                            )
                            val tot = parseRupiahDigits(ocrTotalDigits) ?: 0L
                            Button(
                                onClick = {
                                    if (pending.evidenceId != null && tot > 0L && ocrVendor.isNotBlank()) {
                                        onConfirmOcrEvidence(pending.evidenceId, ocrVendor, ocrRef, ocrDate, tot)
                                        amountDigits = tot.toString()
                                        dateText = ocrDate
                                        if (note.isBlank()) note = "Struk $ocrVendor"
                                        ocrConfirmed = true
                                    }
                                },
                                enabled = ocrVendor.isNotBlank() && tot > 0L,
                                modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                            ) {
                                Text(if (ocrConfirmed) "Bukti Dikonfirmasi" else "Konfirmasi & Salin ke Form")
                            }
                        }
                    }
                }
            }

            // Sticky Footer clear of System Navigation Bar & IME
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        TextButton(
                            onClick = ::attemptDismiss,
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        ) { Text("Batal") }
                        PrimaryActionButton(
                            label = if (state.isBusy) "Menyimpan…" else "Simpan Transaksi",
                            onClick = ::trySubmit,
                            loading = state.isBusy,
                            modifier = Modifier.weight(2f),
                        )
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Batalkan perubahan?") },
            text = { Text("Data transaksi yang sedang diisi belum tersimpan dan akan hilang.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        onClearError()
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Buang") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Lanjut Isi") }
            },
        )
    }
}
