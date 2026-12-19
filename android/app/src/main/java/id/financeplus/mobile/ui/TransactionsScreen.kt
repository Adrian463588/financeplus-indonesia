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
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiJournalEntry
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate

@Composable
fun TransactionsScreen(
    state: FinanceUiState,
    onSearchChange: (String) -> Unit,
    onReverseJournal: (journalId: String, reason: String) -> Unit,
    onOpenQuickEntry: () -> Unit,
) {
    val accounts = remember(state.accounts) { state.accounts.associateBy { it.code } }
    val semantic = LocalFinanceSemanticColors.current
    var selectedJournal by remember { mutableStateOf<FfiJournalEntry?>(null) }
    var reverseTarget by remember { mutableStateOf<FfiJournalEntry?>(null) }
    var reverseReason by rememberSaveable { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = "Catatan Transaksi",
            subtitle = "${state.journals.size} transaksi",
            actions = {
                if (state.journals.isNotEmpty() || state.searchQuery.isNotBlank()) {
                    IconButton(onClick = onOpenQuickEntry) {
                        Icon(Icons.Outlined.Add, contentDescription = "Catat transaksi")
                    }
                }
            },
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
                    title = if (state.searchQuery.isBlank()) "Belum ada transaksi" else "Tidak ada hasil cocok",
                    description = if (state.searchQuery.isBlank()) {
                        "Catat pemasukan, pengeluaran, atau transfer pertama."
                    } else {
                        "Coba ubah kata kunci pencarian."
                    },
                    actionLabel = if (state.searchQuery.isBlank()) "Catat transaksi" else null,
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
                    bottom = AppSpacing.listEnd,
                ),
            ) {
                val dailyAllowance = state.personalAnalytics?.summary?.dailyBaselineAllowanceMinor ?: 0L
                grouped.forEach { (date, itemsForDate) ->
                    val dayExpense = itemsForDate.sumOf { entry ->
                        val isWealthTransfer = entry.lines.any { it.accountCode == "1150" || it.accountCode == "1160" }
                        if (isWealthTransfer) 0L
                        else {
                            val dir = journalMoneyDirection(entry.lines.map { accounts[it.accountCode]?.kind to (it.debitMinor > 0L) })
                            if (dir == JournalMoneyDirection.EXPENSE) entry.totalMinor else 0L
                        }
                    }
                    item(key = "header-$date") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppSpacing.md, bottom = AppSpacing.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = formatIndonesianDate(date),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (dayExpense > 0L && !state.prefs.hideBalances) {
                                val deltaText = if (dailyAllowance > 0L) {
                                    val diff = dayExpense - dailyAllowance
                                    if (diff > 0L) " (+${formatIdrMinor(diff)})" else " (-${formatIdrMinor(-diff)})"
                                } else {
                                    ""
                                }
                                Text(
                                    text = "-${formatIdrMinor(dayExpense)}$deltaText",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = if (dailyAllowance > 0L && dayExpense > dailyAllowance) semantic.expense else semantic.income,
                                )
                            }
                        }
                    }
                    items(itemsForDate, key = { it.id }) { journal ->
                        JournalListRow(
                            journal = journal,
                            accounts = accounts,
                            hideAmount = state.prefs.hideBalances,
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
                    Text("${formatIndonesianDate(j.localDate)} · ${j.note}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${journalStatusLabel(j.status)} · ${visibleIdr(j.totalMinor, state.prefs.hideBalances)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                    if (j.reversalOf != null) {
                        Text("Koreksi transaksi sebelumnya", color = MaterialTheme.colorScheme.primary)
                    }
                    if (linkedEvidence != null) {
                        Text(
                            linkedEvidence.vendor.ifBlank { "Lampiran tersimpan" },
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
                            Text(accounts[line.accountCode]?.name ?: "Akun ${line.accountCode}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                if (line.debitMinor > 0) "Debit ${visibleIdr(line.debitMinor, state.prefs.hideBalances)}" else "Kredit ${visibleIdr(line.creditMinor, state.prefs.hideBalances)}",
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
                    Text("Catatan asli akan tetap tersimpan. Buat koreksi sebesar ${visibleIdr(target.totalMinor, state.prefs.hideBalances)}.")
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
