package id.financeplus.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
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
import id.financeplus.mobile.core.designsystem.FinanceDropdownField
import id.financeplus.mobile.core.designsystem.PrimaryActionButton
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate
import id.financeplus.mobile.core.designsystem.parseRupiahDigits
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

private val QUICK_ENTRY_KIND_OPTIONS = listOf(
    FfiQuickEntryKind.EXPENSE to "Pengeluaran",
    FfiQuickEntryKind.INCOME to "Pemasukan",
    FfiQuickEntryKind.TRANSFER to "Transfer",
    FfiQuickEntryKind.REFUND to "Refund",
    FfiQuickEntryKind.DEBT_REPAYMENT to "Bayar Utang",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    @Suppress("UNUSED_PARAMETER") opportunityCostFv: (Long) -> Long = { 0L },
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
    val wallets = remember(state.accounts) { state.accounts.filter { it.kind == FfiAccountKind.ASSET } }
    val liabilities = remember(state.accounts) { state.accounts.filter { it.kind == FfiAccountKind.LIABILITY } }
    val expenseCategories = remember(state.accounts) { state.accounts.filter { it.kind == FfiAccountKind.EXPENSE } }
    val incomeCategories = remember(state.accounts) { state.accounts.filter { it.kind == FfiAccountKind.REVENUE } }

    val hideBalances = state.prefs.hideBalances
    val todayDate = remember { LocalDate.now().toString() }

    var kind by rememberSaveable { mutableStateOf(FfiQuickEntryKind.EXPENSE) }
    var amountDigits by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var dateText by rememberSaveable { mutableStateOf(todayDate) }
    var walletCode by rememberSaveable { mutableStateOf(wallets.firstOrNull()?.code ?: "1110") }
    var targetCode by rememberSaveable { mutableStateOf(wallets.getOrNull(1)?.code ?: "1100") }
    var categoryCode by rememberSaveable { mutableStateOf(expenseCategories.firstOrNull()?.code ?: "6100") }
    var useSplit by rememberSaveable { mutableStateOf(false) }
    var splitSecondCategory by rememberSaveable { mutableStateOf(expenseCategories.getOrNull(1)?.code ?: "6110") }
    var splitFirstDigits by rememberSaveable { mutableStateOf("") }
    var bucketOverride by rememberSaveable { mutableStateOf<FfiBucketType?>(null) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    var amountError by rememberSaveable { mutableStateOf<String?>(null) }
    var noteError by rememberSaveable { mutableStateOf<String?>(null) }
    var splitError by rememberSaveable { mutableStateOf<String?>(null) }

    val idempotencyKey by rememberSaveable { mutableStateOf("qe-${UUID.randomUUID()}") }

    var ocrVendor by rememberSaveable { mutableStateOf("") }
    var ocrRef by rememberSaveable { mutableStateOf("") }
    var ocrDate by rememberSaveable { mutableStateOf("") }
    var ocrTotalDigits by rememberSaveable { mutableStateOf("") }
    var ocrConfirmed by rememberSaveable { mutableStateOf(false) }

    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val amountFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }
    val amountBringIntoView = remember { BringIntoViewRequester() }
    val noteBringIntoView = remember { BringIntoViewRequester() }
    val splitBringIntoView = remember { BringIntoViewRequester() }

    LaunchedEffect(state.pendingOcr) {
        val pending = state.pendingOcr ?: return@LaunchedEffect
        ocrVendor = pending.suggestion.vendor
        ocrRef = pending.suggestion.referenceNo
        ocrDate = pending.suggestion.docDate.ifBlank { todayDate }
        ocrTotalDigits = pending.suggestion.totalMinor?.toString() ?: ""
        ocrConfirmed = false
        showAdvanced = true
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
        amountError = null
        noteError = null
        onClearVoiceDraft()
    }

    val hasUnsavedChanges = amountDigits.isNotBlank() || note.isNotBlank() || useSplit || ocrConfirmed

    fun clearErrors() {
        amountError = null
        noteError = null
        splitError = null
        onClearError()
    }

    fun attemptDismiss() {
        if (state.isBusy) return
        keyboard?.hide()
        focusManager.clearFocus()
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            clearErrors()
            onDismiss()
        }
    }

    fun selectKind(newKind: FfiQuickEntryKind) {
        kind = newKind
        clearErrors()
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
        if (newKind != FfiQuickEntryKind.EXPENSE) {
            useSplit = false
            splitError = null
        }
    }

    fun trySubmit() {
        if (state.isBusy) return
        amountError = null
        noteError = null
        splitError = null

        val totalMinor = parseRupiahDigits(amountDigits) ?: 0L
        if (totalMinor <= 0L) {
            amountError = "Nominal wajib lebih dari Rp 0."
            scope.launch {
                amountBringIntoView.bringIntoView()
                runCatching { amountFocus.requestFocus() }
            }
            return
        }
        if (note.trim().isEmpty()) {
            noteError = "Keterangan transaksi wajib diisi."
            scope.launch {
                noteBringIntoView.bringIntoView()
                runCatching { noteFocus.requestFocus() }
            }
            return
        }
        val splitFirst = parseRupiahDigits(splitFirstDigits) ?: 0L
        val splits = if (useSplit && kind == FfiQuickEntryKind.EXPENSE) {
            if (splitFirst <= 0L || splitFirst >= totalMinor) {
                splitError = "Nominal bagian pertama harus antara Rp 1 dan total nominal."
                showAdvanced = true
                scope.launch { splitBringIntoView.bringIntoView() }
                return
            }
            listOf(
                FfiSplitAllocation(categoryCode, splitFirst),
                FfiSplitAllocation(splitSecondCategory, totalMinor - splitFirst),
            )
        } else {
            emptyList()
        }

        keyboard?.hide()
        focusManager.clearFocus()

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

    BackHandler(enabled = !showDiscardDialog && !showDatePicker) {
        attemptDismiss()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            modifier = Modifier.weight(1f),
                        ) {
                            IconButton(
                                onClick = ::attemptDismiss,
                                modifier = Modifier.size(AppSpacing.minTouchTarget),
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Tutup form transaksi")
                            }
                            Text("Catat Transaksi", style = MaterialTheme.typography.titleLarge)
                        }
                        IconButton(
                            onClick = {
                                keyboard?.hide()
                                onCaptureCamera()
                            },
                            modifier = Modifier.size(AppSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = "Scan struk")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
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
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            state.errorMessage?.let { serverErr ->
                ErrorBanner(
                    message = serverErr,
                    onDismiss = onClearError,
                )
            }

            FinanceDropdownField(
                label = "Jenis Transaksi",
                selectedValue = kind,
                options = QUICK_ENTRY_KIND_OPTIONS,
                onSelect = ::selectKind,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(amountBringIntoView),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalAlignment = Alignment.Top,
            ) {
                CurrencyAmountField(
                    digitsValue = amountDigits,
                    onDigitsChange = {
                        amountDigits = it
                        amountError = null
                        onClearError()
                    },
                    label = "Nominal",
                    imeAction = ImeAction.Next,
                    isError = amountError != null,
                    supportingText = amountError,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(amountFocus),
                )
                IconButton(
                    onClick = {
                        keyboard?.hide()
                        onVoiceEntry()
                    },
                    modifier = Modifier
                        .padding(top = AppSpacing.xs)
                        .size(AppSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.Mic, contentDescription = "Catat lewat suara")
                }
            }

            val walletOptions = remember(wallets) { wallets.map { it.code to it.name } }
            val walletSubtitles = remember(wallets, hideBalances) {
                if (hideBalances) emptyMap()
                else wallets.associate { it.code to "Saldo ${formatIdrMinor(it.balanceMinor)}" }
            }
            FinanceDropdownField(
                label = if (kind == FfiQuickEntryKind.INCOME) "Masuk ke Dompet" else "Dompet Sumber",
                selectedValue = walletCode,
                options = walletOptions,
                optionSubtitles = walletSubtitles,
                onSelect = { selected ->
                    walletCode = selected
                    if (kind == FfiQuickEntryKind.TRANSFER && targetCode == selected) {
                        targetCode = wallets.firstOrNull { it.code != selected }?.code ?: targetCode
                    }
                },
            )

            if (kind == FfiQuickEntryKind.TRANSFER || kind == FfiQuickEntryKind.DEBT_REPAYMENT) {
                val targetList = remember(kind, wallets, liabilities, walletCode) {
                    if (kind == FfiQuickEntryKind.DEBT_REPAYMENT) liabilities
                    else wallets.filter { it.code != walletCode }
                }
                val targetOptions = remember(targetList) { targetList.map { it.code to it.name } }
                val targetSubtitles = remember(targetList, hideBalances) {
                    if (hideBalances) emptyMap()
                    else targetList.associate { it.code to "Saldo ${formatIdrMinor(it.balanceMinor)}" }
                }
                val validTarget = targetOptions.firstOrNull { it.first == targetCode }?.first
                    ?: targetOptions.firstOrNull()?.first
                    ?: targetCode
                LaunchedEffect(validTarget) {
                    if (targetCode != validTarget) targetCode = validTarget
                }
                FinanceDropdownField(
                    label = if (kind == FfiQuickEntryKind.DEBT_REPAYMENT) "Kartu / Liabilitas Tujuan" else "Dompet Tujuan",
                    selectedValue = validTarget,
                    options = targetOptions,
                    optionSubtitles = targetSubtitles,
                    onSelect = { targetCode = it },
                )
            } else {
                val activeCats = if (kind == FfiQuickEntryKind.INCOME) incomeCategories else expenseCategories
                val catOptions = remember(activeCats) { activeCats.map { it.code to it.name } }
                val validCat = catOptions.firstOrNull { it.first == categoryCode }?.first
                    ?: catOptions.firstOrNull()?.first
                    ?: categoryCode
                LaunchedEffect(validCat) {
                    if (categoryCode != validCat) categoryCode = validCat
                }
                FinanceDropdownField(
                    label = if (useSplit && kind == FfiQuickEntryKind.EXPENSE) "Kategori 1" else "Kategori",
                    selectedValue = validCat,
                    options = catOptions,
                    onSelect = { selected ->
                        categoryCode = selected
                        if (splitSecondCategory == selected) {
                            splitSecondCategory = expenseCategories.firstOrNull { it.code != selected }?.code ?: splitSecondCategory
                        }
                    },
                )
            }

            Surface(
                onClick = {
                    keyboard?.hide()
                    showDatePicker = true
                },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppSpacing.minTouchTarget),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tanggal",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatIndonesianDate(dateText),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = "Pilih tanggal",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = {
                    note = it
                    noteError = null
                    onClearError()
                },
                label = { Text("Keterangan") },
                placeholder = { Text("Contoh: Makan siang tim") },
                isError = noteError != null,
                supportingText = noteError?.let { msg -> { Text(msg) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(noteBringIntoView)
                    .focusRequester(noteFocus),
            )

            // Progressive disclosure for secondary options
            Surface(
                onClick = { showAdvanced = !showAdvanced },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppSpacing.minTouchTarget),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Opsi tambahan (Split, Pos Alokasi, Struk)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    if (kind == FfiQuickEntryKind.EXPENSE) {
                        val bucketOptions = remember {
                            listOf(
                                null to "Otomatis",
                                FfiBucketType.NEEDS to bucketTypeLabel(FfiBucketType.NEEDS),
                                FfiBucketType.WANTS to bucketTypeLabel(FfiBucketType.WANTS),
                                FfiBucketType.GIVING to bucketTypeLabel(FfiBucketType.GIVING),
                            )
                        }
                        FinanceDropdownField(
                            label = "Pos Alokasi (opsional)",
                            selectedValue = bucketOverride,
                            options = bucketOptions,
                            onSelect = { bucketOverride = it },
                        )

                        if (expenseCategories.size >= 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Bagi 2 kategori (Split)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = useSplit,
                                    onCheckedChange = {
                                        useSplit = it
                                        splitError = null
                                    },
                                )
                            }
                            if (useSplit) {
                                val secondOptions = remember(expenseCategories, categoryCode) {
                                    expenseCategories.filter { it.code != categoryCode }.map { it.code to it.name }
                                }
                                val validSecond = secondOptions.firstOrNull { it.first == splitSecondCategory }?.first
                                    ?: secondOptions.firstOrNull()?.first
                                    ?: splitSecondCategory
                                LaunchedEffect(validSecond) {
                                    if (splitSecondCategory != validSecond) splitSecondCategory = validSecond
                                }
                                Column(
                                    modifier = Modifier.bringIntoViewRequester(splitBringIntoView),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                ) {
                                    CurrencyAmountField(
                                        digitsValue = splitFirstDigits,
                                        onDigitsChange = {
                                            splitFirstDigits = it
                                            splitError = null
                                        },
                                        label = "Nominal kategori 1",
                                        isError = splitError != null,
                                        supportingText = splitError ?: "Sisanya otomatis masuk ke kategori 2.",
                                        imeAction = ImeAction.Done,
                                    )
                                    FinanceDropdownField(
                                        label = "Kategori 2",
                                        selectedValue = validSecond,
                                        options = secondOptions,
                                        onSelect = { splitSecondCategory = it },
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        OutlinedButton(
                            onClick = {
                                keyboard?.hide()
                                onCaptureCamera()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Scan Struk")
                        }
                        OutlinedButton(
                            onClick = {
                                keyboard?.hide()
                                onPickPhoto()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Galeri OCR")
                        }
                    }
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
                            .padding(AppSpacing.screen),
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
                                    amountError = null
                                    dateText = ocrDate.ifBlank { todayDate }
                                    if (note.isBlank()) {
                                        note = "Struk $ocrVendor"
                                        noteError = null
                                    }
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
    }

    if (showDatePicker) {
        val initialMillis = remember(dateText) {
            runCatching {
                LocalDate.parse(dateText).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrNull()
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            dateText = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Batal") }
            },
        ) {
            DatePicker(state = pickerState)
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
                        clearErrors()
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
