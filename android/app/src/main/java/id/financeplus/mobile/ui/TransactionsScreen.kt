package id.financeplus.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiJournalEntry
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.TransactionListItem
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate

@Composable
fun TransactionsScreen(
    state: FinanceUiState,
    onSearchChange: (String) -> Unit,
    onReverseJournal: (journalId: String, reason: String) -> Unit,
    onOpenQuickEntry: () -> Unit,
) {
    val semantic = LocalFinanceSemanticColors.current
    var selectedJournal by remember { mutableStateOf<FfiJournalEntry?>(null) }
    var reverseTarget by remember { mutableStateOf<FfiJournalEntry?>(null) }
    var reverseReason by rememberSaveable { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = "Catatan Transaksi",
            subtitle = "${state.journals.size} entri buku besar",
            modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
        )

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            label = { Text("Cari catatan atau tanggal") },
            placeholder = { Text("Contoh: makan atau 2026-12") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Bersihkan pencarian")
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
        )

        if (state.journals.isEmpty()) {
            Box(modifier = Modifier.padding(AppSpacing.screen)) {
                AppEmptyState(
                    title = if (state.searchQuery.isBlank()) "Buku besar masih kosong" else "Tidak ada hasil cocok",
                    description = if (state.searchQuery.isBlank()) {
                        "Belum ada jurnal tercatat pada ruang kerja ini."
                    } else {
                        "Coba ubah kata kunci pencarian."
                    },
                    actionLabel = if (state.searchQuery.isBlank()) "Catat" else null,
                    onAction = if (state.searchQuery.isBlank()) onOpenQuickEntry else null,
                )
            }
        } else {
            val grouped = state.journals.groupBy { it.localDate }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppSpacing.screen,
                    top = AppSpacing.xs,
                    end = AppSpacing.screen,
                    bottom = 96.dp,
                ),
            ) {
                grouped.forEach { (date, itemsForDate) ->
                    item(key = "header-$date") {
                        Text(
                            text = formatIndonesianDate(date),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = AppSpacing.md, bottom = AppSpacing.xs),
                        )
                    }
                    items(itemsForDate, key = { it.id }) { journal ->
                        val isReversal = journal.reversalOf != null
                        TransactionListItem(
                            title = journal.note,
                            subtitle = if (isReversal) "Jurnal pembalik • ${journal.status}" else journal.status,
                            amountMinor = journal.totalMinor,
                            hideAmount = state.prefs.hideBalances,
                            icon = if (journal.evidenceId != null) Icons.AutoMirrored.Outlined.ReceiptLong else Icons.Outlined.SwapHoriz,
                            iconTint = if (isReversal) semantic.warning else MaterialTheme.colorScheme.primary,
                            onClick = { selectedJournal = journal },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }

    selectedJournal?.let { j ->
        val linkedEvidence = state.evidenceList.firstOrNull { it.id == j.evidenceId }
        AlertDialog(
            onDismissRequest = { selectedJournal = null },
            title = { Text("Detail Jurnal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("${formatIndonesianDate(j.localDate)} • ${j.note}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Status: ${j.status} • Total: ${formatIdrMinor(j.totalMinor)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                    if (j.reversalOf != null) {
                        Text("Membalik jurnal: ${j.reversalOf}", color = MaterialTheme.colorScheme.primary)
                    }
                    if (linkedEvidence != null) {
                        Text(
                            "Lampiran terenkripsi ChaCha20: ${linkedEvidence.vendor.ifBlank { linkedEvidence.mime }} (SHA-256 ${linkedEvidence.sha256.take(10)}…)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.xs))
                    j.lines.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Akun ${line.accountCode}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (line.debitMinor > 0) "Dr ${formatIdrMinor(line.debitMinor)}" else "Cr ${formatIdrMinor(line.creditMinor)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (j.reversalOf == null) {
                    TextButton(
                        onClick = {
                            selectedJournal = null
                            reverseTarget = j
                            reverseReason = ""
                        },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Buat Jurnal Pembalik")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { selectedJournal = null },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Tutup") }
            },
        )
    }

    reverseTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reverseTarget = null },
            title = { Text("Konfirmasi Jurnal Pembalik") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("Jurnal terposting bersifat permanen. Pembalik akan membuat jurnal koreksi sebesar ${formatIdrMinor(target.totalMinor)}.")
                    OutlinedTextField(
                        value = reverseReason,
                        onValueChange = { reverseReason = it },
                        label = { Text("Alasan pembalik") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReverseJournal(target.id, reverseReason)
                        reverseTarget = null
                    },
                    enabled = reverseReason.isNotBlank(),
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Catat Pembalik") }
            },
            dismissButton = {
                TextButton(
                    onClick = { reverseTarget = null },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Batal") }
            },
        )
    }
}
