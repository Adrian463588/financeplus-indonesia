package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiAccountSubtype
import id.financeplus.mobile.bridge.uniffi.FfiFieldConfidence
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryKind
import id.financeplus.mobile.bridge.uniffi.FfiSplitAllocation
import id.financeplus.mobile.core.designsystem.AppSpacing
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickEntrySheet(
    state: FinanceUiState,
    onDismiss: () -> Unit,
    onPickPhoto: () -> Unit,
    onCaptureCamera: () -> Unit,
    onConfirmOcrEvidence: (evidenceId: String, vendor: String, ref: String, date: String, total: Long) -> Unit,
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
    ) -> Unit,
) {
    val wallets = state.accounts.filter {
        it.kind == FfiAccountKind.ASSET || it.subtype == FfiAccountSubtype.CREDIT_CARD
    }
    val liabilities = state.accounts.filter { it.kind == FfiAccountKind.LIABILITY }
    val expenseCategories = state.accounts.filter { it.kind == FfiAccountKind.EXPENSE }
    val incomeCategories = state.accounts.filter { it.kind == FfiAccountKind.REVENUE }

    var kind by rememberSaveable { mutableStateOf(FfiQuickEntryKind.EXPENSE) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var walletCode by rememberSaveable { mutableStateOf(wallets.firstOrNull()?.code ?: "1110") }
    var targetCode by rememberSaveable { mutableStateOf(wallets.getOrNull(1)?.code ?: "1100") }
    var categoryCode by rememberSaveable { mutableStateOf(expenseCategories.firstOrNull()?.code ?: "6100") }
    var useSplit by rememberSaveable { mutableStateOf(false) }
    var splitSecondCategory by rememberSaveable { mutableStateOf(expenseCategories.getOrNull(1)?.code ?: "6110") }
    var splitFirstAmount by rememberSaveable { mutableStateOf("") }

    var ocrVendor by rememberSaveable { mutableStateOf("") }
    var ocrRef by rememberSaveable { mutableStateOf("") }
    var ocrDate by rememberSaveable { mutableStateOf("") }
    var ocrTotal by rememberSaveable { mutableStateOf("") }
    var ocrConfirmed by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.pendingOcr) {
        val pending = state.pendingOcr ?: return@LaunchedEffect
        ocrVendor = pending.suggestion.vendor
        ocrRef = pending.suggestion.referenceNo
        ocrDate = pending.suggestion.docDate.ifBlank { LocalDate.now().toString() }
        ocrTotal = pending.suggestion.totalMinor?.toString() ?: ""
        ocrConfirmed = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Text("Catat Transaksi", style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                listOf(
                    FfiQuickEntryKind.EXPENSE to "Keluar",
                    FfiQuickEntryKind.INCOME to "Masuk",
                    FfiQuickEntryKind.TRANSFER to "Transfer",
                    FfiQuickEntryKind.REFUND to "Refund",
                    FfiQuickEntryKind.DEBT_REPAYMENT to "Bayar Utang",
                ).forEach { (k, label) ->
                    FilterChip(
                        selected = kind == k,
                        onClick = {
                            kind = k
                            categoryCode = when (k) {
                                FfiQuickEntryKind.INCOME -> incomeCategories.firstOrNull()?.code ?: "4100"
                                else -> expenseCategories.firstOrNull()?.code ?: "6100"
                            }
                            if (k == FfiQuickEntryKind.DEBT_REPAYMENT) {
                                targetCode = liabilities.firstOrNull()?.code ?: "2110"
                            }
                        },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter(Char::isDigit) },
                label = { Text("Nominal (Rp)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = if (kind == FfiQuickEntryKind.INCOME || kind == FfiQuickEntryKind.REFUND) "Dompet Tujuan" else "Dompet Sumber",
                style = MaterialTheme.typography.labelLarge,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                wallets.forEach { w ->
                    FilterChip(
                        selected = walletCode == w.code,
                        onClick = { walletCode = w.code },
                        label = { Text(w.name) },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    )
                }
            }

            if (kind == FfiQuickEntryKind.TRANSFER || kind == FfiQuickEntryKind.DEBT_REPAYMENT) {
                val targets = if (kind == FfiQuickEntryKind.DEBT_REPAYMENT) liabilities else wallets.filter { it.code != walletCode }
                Text(
                    text = if (kind == FfiQuickEntryKind.DEBT_REPAYMENT) "Akun Utang / Kartu Kredit" else "Dompet Tujuan",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    targets.forEach { t ->
                        FilterChip(
                            selected = targetCode == t.code,
                            onClick = { targetCode = t.code },
                            label = { Text(t.name) },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Split", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(6.dp))
                            Switch(checked = useSplit, onCheckedChange = { useSplit = it })
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    cats.forEach { c ->
                        FilterChip(
                            selected = categoryCode == c.code,
                            onClick = { categoryCode = c.code },
                            label = { Text(c.name) },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        )
                    }
                }
                if (useSplit && kind == FfiQuickEntryKind.EXPENSE) {
                    OutlinedTextField(
                        value = splitFirstAmount,
                        onValueChange = { splitFirstAmount = it.filter(Char::isDigit) },
                        label = { Text("Nominal kategori pertama (sisanya ke kategori kedua)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        cats.filter { it.code != categoryCode }.forEach { c ->
                            FilterChip(
                                selected = splitSecondCategory == c.code,
                                onClick = { splitSecondCategory = c.code },
                                label = { Text("Split 2: ${c.name}") },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = dateText,
                onValueChange = { dateText = it },
                label = { Text("Tanggal (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Keterangan") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                    },
                ),
                singleLine = true,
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
                    Text("Kamera Struk")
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
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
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
                            FfiFieldConfidence.UNKNOWN -> "Tidak Terbaca Otomatis — Isi Manual"
                        }
                        Text("Tinjauan OCR Lokal ($confLabel)", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(value = ocrVendor, onValueChange = { ocrVendor = it }, label = { Text("Pemasok / Toko") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = ocrRef, onValueChange = { ocrRef = it }, label = { Text("Nomor Struk (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = ocrDate, onValueChange = { ocrDate = it }, label = { Text("Tanggal Struk") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = ocrTotal,
                            onValueChange = { ocrTotal = it.filter(Char::isDigit) },
                            label = { Text("Total Struk (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            Button(
                                onClick = {
                                    val tot = ocrTotal.toLongOrNull() ?: 0L
                                    if (pending.evidenceId != null && tot > 0L && ocrVendor.isNotBlank()) {
                                        onConfirmOcrEvidence(pending.evidenceId, ocrVendor, ocrRef, ocrDate, tot)
                                        amountText = tot.toString()
                                        dateText = ocrDate
                                        if (note.isBlank()) note = "Struk $ocrVendor"
                                        ocrConfirmed = true
                                    }
                                },
                                enabled = ocrVendor.isNotBlank() && (ocrTotal.toLongOrNull() ?: 0L) > 0L,
                                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                            ) {
                                Text(if (ocrConfirmed) "Bukti Dikonfirmasi" else "Konfirmasi & Salin ke Form")
                            }
                        }
                    }
                }
            }

            val totalMinor = amountText.toLongOrNull() ?: 0L
            val splitFirst = splitFirstAmount.toLongOrNull() ?: 0L
            val splits = remember(useSplit, totalMinor, splitFirst, categoryCode, splitSecondCategory, kind) {
                if (useSplit && kind == FfiQuickEntryKind.EXPENSE && splitFirst > 0L && totalMinor > splitFirst) {
                    listOf(
                        FfiSplitAllocation(categoryCode, splitFirst),
                        FfiSplitAllocation(splitSecondCategory, totalMinor - splitFirst),
                    )
                } else {
                    emptyList()
                }
            }
            val splitValid = !useSplit || kind != FfiQuickEntryKind.EXPENSE || splits.size == 2
            val isValid = totalMinor > 0L && note.isNotBlank() && !state.isBusy && splitValid

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Batal") }
                Button(
                    onClick = {
                        onSubmit(
                            kind,
                            dateText,
                            note,
                            walletCode,
                            if (kind == FfiQuickEntryKind.TRANSFER || kind == FfiQuickEntryKind.DEBT_REPAYMENT) targetCode else null,
                            if (kind == FfiQuickEntryKind.TRANSFER || kind == FfiQuickEntryKind.DEBT_REPAYMENT || splits.isNotEmpty()) null else categoryCode,
                            splits,
                            totalMinor,
                            if (ocrConfirmed) state.pendingOcr?.evidenceId else null,
                        )
                    },
                    enabled = isValid,
                    modifier = Modifier.weight(2f).heightIn(min = AppSpacing.minTouchTarget),
                ) {
                    Text(if (state.isBusy) "Menyimpan…" else "Simpan Transaksi")
                }
            }
        }
    }
}
