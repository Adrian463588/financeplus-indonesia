package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryKind
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.CurrencyAmountField
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate
import id.financeplus.mobile.core.designsystem.parseRupiahDigits
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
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
    val semantic = LocalFinanceSemanticColors.current
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }

    val expenseCategories = state.accounts.filter { it.kind == FfiAccountKind.EXPENSE }
    val liabilities = state.accounts.filter { it.kind == FfiAccountKind.LIABILITY }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.screen,
            top = AppSpacing.sm,
            end = AppSpacing.screen,
            bottom = 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item {
            AppTopBar(
                title = "Anggaran & Target",
                subtitle = "Kontrol batas pengeluaran bulanan",
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Anggaran Bulanan", style = MaterialTheme.typography.titleMedium)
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
                AppEmptyState(
                    title = "Belum ada batas anggaran",
                    description = "Tetapkan batas bulanan per kategori untuk memantau arus keluar.",
                    actionLabel = "Tambah",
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
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.screen),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(b.categoryName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Sisa ${formatIdrMinor(remaining)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = if (remaining < 0L) semantic.expense else semantic.income,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            color = if (remaining < 0L) semantic.expense else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(MaterialTheme.shapes.small),
                        )
                        Text(
                            "Terpakai ${formatIdrMinor(b.spentMinor)} dari ${formatIdrMinor(b.limitMinor)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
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
                Text("Target Tabungan", style = MaterialTheme.typography.titleMedium)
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
                    Text(
                        "${formatIdrMinor(g.currentMinor)} / ${formatIdrMinor(g.targetMinor)}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(MaterialTheme.shapes.small),
                )
            }
        }

        item {
            Text("Utang & Kartu Kredit", style = MaterialTheme.typography.titleMedium)
        }
        items(liabilities, key = { it.id }) { liab ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Icon(Icons.Outlined.CreditCard, contentDescription = null)
                    Text("${liab.code} • ${liab.name}")
                }
                Text(
                    formatIdrMinor(liab.balanceMinor),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Pengingat Tagihan", style = MaterialTheme.typography.titleMedium)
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
        }
        items(state.reminders, key = { it.id }) { rem ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(rem.title, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Jatuh tempo ${formatIndonesianDate(rem.nextDueDate)} (tiap ${rem.cadenceDays} hari)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    formatIdrMinor(rem.amountMinor),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }

    if (showBudgetDialog) {
        var selectedCat by remember { mutableStateOf(expenseCategories.firstOrNull()?.code ?: "6100") }
        var limitDigits by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Atur Anggaran Bulan Ini") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        expenseCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCat == cat.code,
                                onClick = { selectedCat = cat.code },
                                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                label = { Text(cat.name) },
                            )
                        }
                    }
                    CurrencyAmountField(
                        digitsValue = limitDigits,
                        onDigitsChange = { limitDigits = it },
                        label = "Batas anggaran",
                        imeAction = ImeAction.Done,
                    )
                }
            },
            confirmButton = {
                val limit = parseRupiahDigits(limitDigits) ?: 0L
                Button(
                    onClick = {
                        onUpsertBudget(selectedCat, limit)
                        showBudgetDialog = false
                    },
                    enabled = limit > 0L,
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBudgetDialog = false },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Batal") }
            },
        )
    }

    if (showGoalDialog) {
        var name by remember { mutableStateOf("") }
        var targetDigits by remember { mutableStateOf("") }
        var currentDigits by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Target Tabungan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama target") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CurrencyAmountField(
                        digitsValue = targetDigits,
                        onDigitsChange = { targetDigits = it },
                        label = "Target nominal",
                    )
                    CurrencyAmountField(
                        digitsValue = currentDigits,
                        onDigitsChange = { currentDigits = it },
                        label = "Terkumpul saat ini",
                        imeAction = ImeAction.Done,
                    )
                }
            },
            confirmButton = {
                val targetVal = parseRupiahDigits(targetDigits) ?: 0L
                val currentVal = parseRupiahDigits(currentDigits) ?: 0L
                Button(
                    onClick = {
                        onUpsertGoal(name, targetVal, currentVal, null)
                        showGoalDialog = false
                    },
                    enabled = name.isNotBlank() && targetVal > 0L,
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showGoalDialog = false },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Batal") }
            },
        )
    }

    if (showReminderDialog) {
        var title by remember { mutableStateOf("") }
        var amountDigits by remember { mutableStateOf("") }
        var due by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) }
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            title = { Text("Pengingat Tagihan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nama tagihan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CurrencyAmountField(
                        digitsValue = amountDigits,
                        onDigitsChange = { amountDigits = it },
                        label = "Perkiraan nominal",
                    )
                    OutlinedTextField(
                        value = due,
                        onValueChange = { due = it },
                        label = { Text("Tanggal jatuh tempo (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                val amountVal = parseRupiahDigits(amountDigits) ?: 0L
                Button(
                    onClick = {
                        onCreateReminder(
                            title,
                            FfiQuickEntryKind.EXPENSE,
                            amountVal,
                            "1100",
                            "6120",
                            due,
                            30L,
                        )
                        showReminderDialog = false
                    },
                    enabled = title.isNotBlank() && amountVal > 0L,
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showReminderDialog = false },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Batal") }
            },
        )
    }
}
