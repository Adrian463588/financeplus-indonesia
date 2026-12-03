package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiAccountSubtype
import id.financeplus.mobile.bridge.uniffi.FfiJournalEntry
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryKind
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.BentoMetricCard
import id.financeplus.mobile.core.designsystem.EmptyStateCard
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import java.time.LocalDate

@Composable
fun PersonalHomeScreen(
    state: FinanceUiState,
    onToggleHideBalances: () -> Unit,
    onSelectPeriod: (FfiPeriodKind) -> Unit,
    onOpenQuickEntry: () -> Unit,
    onOpenWallets: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTransactions: () -> Unit,
) {
    val semantic = LocalFinanceSemanticColors.current
    val report = state.report
    val hidden = state.prefs.hideBalances
    fun money(v: Long): String = if (hidden) "Rp ••••••" else formatIdrMinor(v)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.workspace?.name ?: "Keuangan Pribadi",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Periode ${report?.periodLabel ?: "Bulan ini"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row {
                    IconButton(
                        onClick = onOpenWallets,
                        modifier = Modifier.size(AppSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = "Dompet dan rekening")
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(AppSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Pengaturan")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                listOf(
                    FfiPeriodKind.WEEKLY to "Minggu ini",
                    FfiPeriodKind.MONTHLY to "Bulan ini",
                    FfiPeriodKind.YEARLY to "Tahun ini",
                ).forEach { (kind, label) ->
                    FilterChip(
                        selected = state.reportPeriodKind == kind,
                        onClick = { onSelectPeriod(kind) },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Total Kas & Rekening",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        IconButton(
                            onClick = onToggleHideBalances,
                            modifier = Modifier.size(AppSpacing.minTouchTarget),
                        ) {
                            Icon(
                                imageVector = if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (hidden) "Tampilkan saldo" else "Sembunyikan saldo",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Text(
                        text = money(report?.endingCashMinor ?: 0L),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "Kekayaan bersih: ${money(report?.netWorthMinor ?: 0L)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoCol = maxWidth >= 380.dp
                if (twoCol) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    ) {
                        BentoMetricCard(
                            title = "Pemasukan",
                            valueText = money(report?.incomeMinor ?: 0L),
                            accentColor = semantic.income,
                            icon = Icons.Outlined.ArrowDownward,
                            modifier = Modifier.weight(1f),
                        )
                        BentoMetricCard(
                            title = "Pengeluaran",
                            valueText = money(report?.expenseMinor ?: 0L),
                            accentColor = semantic.expense,
                            icon = Icons.Outlined.ArrowUpward,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                        BentoMetricCard(
                            title = "Pemasukan",
                            valueText = money(report?.incomeMinor ?: 0L),
                            accentColor = semantic.income,
                            icon = Icons.Outlined.ArrowDownward,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        BentoMetricCard(
                            title = "Pengeluaran",
                            valueText = money(report?.expenseMinor ?: 0L),
                            accentColor = semantic.expense,
                            icon = Icons.Outlined.ArrowUpward,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (state.budgets.isNotEmpty()) {
            item {
                Text(
                    text = "Progres Anggaran Bulan Ini",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(state.budgets.take(3), key = { it.id }) { budget ->
                val progress = if (budget.limitMinor > 0L) {
                    (budget.spentMinor.toFloat() / budget.limitMinor.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(budget.categoryName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${money(budget.spentMinor)} / ${money(budget.limitMinor)}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(MaterialTheme.shapes.small),
                        color = if (budget.spentMinor > budget.limitMinor) {
                            semantic.expense
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "5 Transaksi Terakhir",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (state.journals.isNotEmpty()) {
                    TextButton(
                        onClick = onOpenTransactions,
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) {
                        Text("Lihat semua")
                    }
                }
            }
        }

        if (state.journals.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum ada transaksi",
                    description = "Catat pengeluaran, pemasukan, atau pindai struk untuk memulai pembukuan Anda.",
                    actionLabel = "Catat Transaksi",
                    onAction = onOpenQuickEntry,
                )
            }
        } else {
            items(state.journals.take(5), key = { it.id }) { entry ->
                JournalRow(entry = entry, hideAmount = hidden, onClick = onOpenTransactions)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
            }
        }
        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
fun TransactionsScreen(
    state: FinanceUiState,
    onSearchChange: (String) -> Unit,
    onReverseJournal: (journalId: String, reason: String) -> Unit,
    onOpenQuickEntry: () -> Unit,
) {
    var selectedJournal by remember { mutableStateOf<FfiJournalEntry?>(null) }
    var reverseTarget by remember { mutableStateOf<FfiJournalEntry?>(null) }
    var reverseReason by rememberSaveable { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            label = { Text("Cari catatan atau tanggal (YYYY-MM-DD)") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
        )

        if (state.journals.isEmpty()) {
            Box(modifier = Modifier.padding(AppSpacing.screen)) {
                EmptyStateCard(
                    title = if (state.searchQuery.isBlank()) "Buku besar masih kosong" else "Tidak ada hasil cocok",
                    description = "Tambahkan transaksi baru atau ubah kata kunci pencarian.",
                    actionLabel = "Catat Transaksi",
                    onAction = onOpenQuickEntry,
                )
            }
        } else {
            val grouped = remember(state.journals) { state.journals.groupBy { it.localDate } }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                grouped.forEach { (date, itemsForDate) ->
                    item(key = "hdr-$date") {
                        Text(
                            text = date,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = AppSpacing.sm, bottom = AppSpacing.xs),
                        )
                    }
                    items(itemsForDate, key = { it.id }) { journal ->
                        JournalRow(
                            entry = journal,
                            hideAmount = state.prefs.hideBalances,
                            onClick = { selectedJournal = journal },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                    }
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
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
                    Text("${j.localDate} • ${j.note}", style = MaterialTheme.typography.titleMedium)
                    Text("Status: ${j.status} • Total: ${formatIdrMinor(j.totalMinor)}")
                    if (j.reversalOf != null) {
                        Text("Membalik jurnal: ${j.reversalOf}", color = MaterialTheme.colorScheme.primary)
                    }
                    if (linkedEvidence != null) {
                        Text(
                            "Bukti terenkripsi: ${linkedEvidence.vendor.ifBlank { linkedEvidence.mime }} (SHA-256 ${linkedEvidence.sha256.take(10)}…)",
                            style = MaterialTheme.typography.labelMedium,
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
                                style = MaterialTheme.typography.bodyMedium,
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
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Buat Jurnal Pembalik")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedJournal = null }) { Text("Tutup") }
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
                ) { Text("Catat Pembalik") }
            },
            dismissButton = {
                TextButton(onClick = { reverseTarget = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun JournalRow(
    entry: FfiJournalEntry,
    hideAmount: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Icon(
                imageVector = if (entry.evidenceId != null) Icons.AutoMirrored.Outlined.ReceiptLong else Icons.Outlined.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column {
                Text(
                    text = entry.note,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.localDate}${if (entry.reversalOf != null) " • Pembalik" else ""}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = if (hideAmount) "Rp •••" else formatIdrMinor(entry.totalMinor),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun BudgetAndGoalsScreen(
    state: FinanceUiState,
    onUpsertBudget: (categoryCode: String, limitMinor: Long) -> Unit,
    onUpsertGoal: (name: String, targetMinor: Long, currentMinor: Long, targetDate: String?) -> Unit,
    onCreateReminder: (
        title: String,
        kind: FfiQuickEntryKind,
        amountMinor: Long,
        walletCode: String,
        categoryCode: String,
        dueDate: String,
        cadenceDays: Long,
    ) -> Unit,
) {
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }

    val expenseCategories = state.accounts.filter { it.kind == FfiAccountKind.EXPENSE }
    val liabilities = state.accounts.filter { it.kind == FfiAccountKind.LIABILITY }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Anggaran Bulanan", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(
                    onClick = { showBudgetDialog = true },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Atur")
                }
            }
        }

        if (state.budgets.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum ada batas anggaran",
                    description = "Tetapkan batas bulanan per kategori beban untuk memantau pengeluaran.",
                    actionLabel = "Tambah Anggaran",
                    onAction = { showBudgetDialog = true },
                )
            }
        } else {
            items(state.budgets, key = { it.id }) { b ->
                val ratio = if (b.limitMinor > 0) (b.spentMinor.toFloat() / b.limitMinor.toFloat()).coerceIn(0f, 1f) else 0f
                val remaining = b.limitMinor - b.spentMinor
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.screen),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(b.categoryName, style = MaterialTheme.typography.titleMedium)
                            Text("Sisa ${formatIdrMinor(remaining)}", style = MaterialTheme.typography.labelLarge)
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(MaterialTheme.shapes.small),
                        )
                        Text(
                            "Terpakai ${formatIdrMinor(b.spentMinor)} dari ${formatIdrMinor(b.limitMinor)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Target Tabungan", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(
                    onClick = { showGoalDialog = true },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.Savings, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah")
                }
            }
        }
        items(state.goals, key = { it.id }) { g ->
            val pct = if (g.targetMinor > 0) (g.currentMinor.toFloat() / g.targetMinor.toFloat()).coerceIn(0f, 1f) else 0f
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(g.name, style = MaterialTheme.typography.bodyLarge)
                    Text("${formatIdrMinor(g.currentMinor)} / ${formatIdrMinor(g.targetMinor)}", style = MaterialTheme.typography.labelLarge)
                }
                LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().height(8.dp))
            }
        }

        item {
            Text("Utang & Kartu Kredit", style = MaterialTheme.typography.titleLarge)
        }
        items(liabilities, key = { it.id }) { liab ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Icon(Icons.Outlined.CreditCard, contentDescription = null)
                    Text("${liab.code} • ${liab.name}")
                }
                Text(formatIdrMinor(liab.balanceMinor), style = MaterialTheme.typography.titleMedium)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pengingat Tagihan", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(
                    onClick = { showReminderDialog = true },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.NotificationsNone, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Buat")
                }
            }
            Text(
                "Pengingat hanya menampilkan jadwal jatuh tempo; transaksi tetap memerlukan konfirmasi manual.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(state.reminders, key = { it.id }) { rem ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(rem.title, style = MaterialTheme.typography.bodyLarge)
                    Text("Jatuh tempo ${rem.nextDueDate} (tiap ${rem.cadenceDays} hari)", style = MaterialTheme.typography.labelMedium)
                }
                Text(formatIdrMinor(rem.amountMinor), style = MaterialTheme.typography.titleMedium)
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showBudgetDialog) {
        var selectedCat by remember { mutableStateOf(expenseCategories.firstOrNull()?.code ?: "6100") }
        var limitText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Atur Anggaran Bulan Ini") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        expenseCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCat == cat.code,
                                onClick = { selectedCat = cat.code },
                                label = { Text(cat.name) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it.filter(Char::isDigit) },
                        label = { Text("Batas anggaran (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        limitText.toLongOrNull()?.let { onUpsertBudget(selectedCat, it) }
                        showBudgetDialog = false
                    },
                    enabled = (limitText.toLongOrNull() ?: 0L) > 0L,
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showBudgetDialog = false }) { Text("Batal") } },
        )
    }

    if (showGoalDialog) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        var current by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Target Tabungan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama target") })
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it.filter(Char::isDigit) },
                        label = { Text("Target nominal (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = current,
                        onValueChange = { current = it.filter(Char::isDigit) },
                        label = { Text("Terkumpul saat ini (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpsertGoal(name, target.toLongOrNull() ?: 0L, current.toLongOrNull() ?: 0L, null)
                        showGoalDialog = false
                    },
                    enabled = name.isNotBlank() && (target.toLongOrNull() ?: 0L) > 0L,
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }) { Text("Batal") } },
        )
    }

    if (showReminderDialog) {
        var title by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var due by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) }
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            title = { Text("Pengingat Tagihan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nama tagihan") })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter(Char::isDigit) },
                        label = { Text("Perkiraan nominal (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(value = due, onValueChange = { due = it }, label = { Text("Tanggal jatuh tempo (YYYY-MM-DD)") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateReminder(
                            title,
                            FfiQuickEntryKind.EXPENSE,
                            amount.toLongOrNull() ?: 0L,
                            "1100",
                            "6120",
                            due,
                            30L,
                        )
                        showReminderDialog = false
                    },
                    enabled = title.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0L,
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showReminderDialog = false }) { Text("Batal") } },
        )
    }
}

@Composable
fun ReportsScreen(
    state: FinanceUiState,
    onSelectPeriod: (FfiPeriodKind) -> Unit,
    onExportPdf: () -> Unit,
    onExportReportCsv: () -> Unit,
    onExportLedgerCsv: () -> Unit,
    onExportFplus: () -> Unit,
) {
    val semantic = LocalFinanceSemanticColors.current
    val rep = state.report

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item {
            Text("Laporan Keuangan", style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier
                    .padding(top = AppSpacing.sm)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                listOf(
                    FfiPeriodKind.DAILY to "Harian",
                    FfiPeriodKind.WEEKLY to "Mingguan",
                    FfiPeriodKind.MONTHLY to "Bulanan",
                    FfiPeriodKind.QUARTERLY to "Kuartalan",
                    FfiPeriodKind.YEARLY to "Tahunan",
                ).forEach { (k, label) ->
                    FilterChip(
                        selected = state.reportPeriodKind == k,
                        onClick = { onSelectPeriod(k) },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    )
                }
            }
        }

        if (rep == null || rep.postedJournalCount == 0L) {
            item {
                EmptyStateCard(
                    title = "Belum ada jurnal pada periode ini",
                    description = "Laporan hanya dihitung dari jurnal terposting aktual dalam rentang tanggal terpilih.",
                )
            }
        } else {
            item {
                val maxVal = maxOf(rep.incomeMinor, rep.expenseMinor, 1L)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.screen),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        Text(
                            "Arus Periode: ${rep.periodLabel} (${rep.startDate} s.d. ${rep.endDate})",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text("Pemasukan: ${formatIdrMinor(rep.incomeMinor)}", color = semantic.income)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((rep.incomeMinor.toFloat() / maxVal).coerceIn(0.05f, 1f))
                                .height(12.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(semantic.income),
                        )
                        Text("Pengeluaran: ${formatIdrMinor(rep.expenseMinor)}", color = semantic.expense)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((rep.expenseMinor.toFloat() / maxVal).coerceIn(0.05f, 1f))
                                .height(12.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(semantic.expense),
                        )
                        HorizontalDivider()
                        Text("Arus Bersih Periode: ${formatIdrMinor(rep.netCashflowMinor)}")
                        Text("Saldo Kas Akhir (Kumulatif): ${formatIdrMinor(rep.endingCashMinor)}")
                        Text("Kekayaan Bersih Akhir: ${formatIdrMinor(rep.netWorthMinor)}")
                        Text(
                            "Rasio Tabungan: ${rep.savingsRateBps?.let { "${it / 100.0}%" } ?: "N/A (pendapatan 0)"}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            item {
                Text("Rincian Akun & Kategori", style = MaterialTheme.typography.titleMedium)
            }
            items(rep.rows.filter { it.periodDebitMinor != 0L || it.periodCreditMinor != 0L || it.endingBalanceMinor != 0L }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${row.accountCode} • ${row.accountName}", style = MaterialTheme.typography.bodyMedium)
                        Text("Arus periode: ${formatIdrMinor(row.netFlowMinor)}", style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        formatIdrMinor(row.endingBalanceMinor),
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
            }
        }

        item {
            Text("Ekspor Laporan & Pertukaran Data", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Button(
                        onClick = onExportPdf,
                        enabled = rep != null,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Ekspor PDF") }
                    OutlinedButton(
                        onClick = onExportReportCsv,
                        enabled = rep != null,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("CSV Ringkas") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    OutlinedButton(
                        onClick = onExportLedgerCsv,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("CSV Posting") }
                    OutlinedButton(
                        onClick = onExportFplus,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Ekspor .fplus") }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
fun WalletsScreen(
    state: FinanceUiState,
    onAddWallet: (code: String, name: String, kind: FfiAccountKind, subtype: FfiAccountSubtype, openingMinor: Long) -> Unit,
    onBack: () -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    val wallets = state.accounts.filter {
        it.kind == FfiAccountKind.ASSET || it.kind == FfiAccountKind.LIABILITY
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.screen),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Dompet & Rekening", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)) {
                    Text("Tutup")
                }
                Button(onClick = { showAdd = true }, modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)) {
                    Text("Tambah")
                }
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = AppSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            items(wallets, key = { it.id }) { acc ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.screen),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("${acc.code} • ${acc.name}", style = MaterialTheme.typography.titleMedium)
                            Text(acc.subtype.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(formatIdrMinor(acc.balanceMinor), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }

    if (showAdd) {
        var code by remember { mutableStateOf("1140") }
        var name by remember { mutableStateOf("") }
        var opening by remember { mutableStateOf("0") }
        var subtype by remember { mutableStateOf(FfiAccountSubtype.BANK) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Tambah Dompet / Rekening") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(
                            FfiAccountSubtype.CASH to "Tunai",
                            FfiAccountSubtype.BANK to "Bank",
                            FfiAccountSubtype.EWALLET to "E-Wallet",
                            FfiAccountSubtype.CREDIT_CARD to "Kartu Kredit",
                        ).forEach { (st, lbl) ->
                            FilterChip(selected = subtype == st, onClick = { subtype = st }, label = { Text(lbl) })
                        }
                    }
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Kode akun (unik)") })
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama dompet") })
                    OutlinedTextField(
                        value = opening,
                        onValueChange = { opening = it.filter(Char::isDigit) },
                        label = { Text("Saldo awal (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val kind = if (subtype == FfiAccountSubtype.CREDIT_CARD) FfiAccountKind.LIABILITY else FfiAccountKind.ASSET
                        onAddWallet(code, name, kind, subtype, opening.toLongOrNull() ?: 0L)
                        showAdd = false
                    },
                    enabled = code.isNotBlank() && name.isNotBlank(),
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Batal") } },
        )
    }
}
