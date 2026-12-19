package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccount
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiBillStatus
import id.financeplus.mobile.bridge.uniffi.FfiBudgetItem
import id.financeplus.mobile.bridge.uniffi.FfiQuickEntryKind
import id.financeplus.mobile.core.designsystem.StatusPill
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.CurrencyAmountField
import id.financeplus.mobile.core.designsystem.FinanceProgress
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.formatIndonesianDate
import id.financeplus.mobile.core.designsystem.parseRupiahDigits
import java.time.LocalDate
import kotlin.math.roundToLong

fun resolveBudgetDialogInitial(
    budgets: List<FfiBudgetItem>,
    categories: List<FfiAccount>,
    targetCategoryCode: String?,
): Pair<String, String> {
    val selectedCode = targetCategoryCode ?: categories.firstOrNull()?.code ?: "6100"
    val existing = budgets.firstOrNull { it.categoryCode == selectedCode }?.limitMinor
    val initialDigits = if (existing != null && existing > 0L) existing.toString() else ""
    return selectedCode to initialDigits
}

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
    onOpenSalarySetup: () -> Unit = {},
    onPayBill: (reminderId: String) -> Unit = {},
) {
    val semantic = LocalFinanceSemanticColors.current
    var showBudgetDialog by remember { mutableStateOf(false) }
    var editingBudgetCategory by remember { mutableStateOf<String?>(null) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showAllBudgets by remember { mutableStateOf(false) }

    val expenseCategories = state.accounts.filter { it.kind == FfiAccountKind.EXPENSE }
    val activeLiabilities = state.accounts.filter { it.kind == FfiAccountKind.LIABILITY && it.balanceMinor != 0L }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.screen,
            top = AppSpacing.sm,
            end = AppSpacing.screen,
            bottom = AppSpacing.listEnd,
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
            val plan = state.salaryPlan
            val ef = state.personalAnalytics?.emergencyFund
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (plan == null) "Rencana Alokasi Gaji" else "${salaryPresetLabel(plan.preset)} · Gaji ${visibleIdr(plan.totalIncomeMinor, state.prefs.hideBalances)}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (plan == null) {
                                "Atur gaji bersih dan siklus bulanan."
                            } else {
                                "Gajian tgl ${plan.paydayDay} · Target dana darurat ${ef?.multiplierMonths ?: plan.efMultiplierMonths} bln"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = onOpenSalarySetup,
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text(if (plan == null) "Atur" else "Ubah") }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Anggaran Bulanan", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (state.budgets.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            editingBudgetCategory = null
                            showBudgetDialog = true
                        },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Atur") }
                }
            }
        }

        if (state.budgets.isEmpty()) {
            item {
                AppEmptyState(
                    title = "Belum ada batas anggaran",
                    description = "Tetapkan batas pengeluaran bulanan untuk tiap kategori.",
                    actionLabel = "Tambah anggaran",
                    onAction = {
                        editingBudgetCategory = null
                        showBudgetDialog = true
                    },
                )
            }
        } else {
            val visibleBudgets = if (showAllBudgets) state.budgets else state.budgets.take(3)
            items(visibleBudgets, key = { it.id }) { b ->
                val ratio = if (b.limitMinor > 0) b.spentMinor.toDouble() / b.limitMinor else 0.0
                val remaining = b.limitMinor - b.spentMinor
                Card(
                    onClick = {
                        editingBudgetCategory = b.categoryCode
                        showBudgetDialog = true
                    },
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
                            Text(
                                b.categoryName,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            if (!state.prefs.hideBalances) {
                                Text(
                                    "${(ratio * 100).roundToLong()}%",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = if (remaining < 0L) semantic.expense else semantic.income,
                                )
                            }
                        }
                        if (!state.prefs.hideBalances) {
                            FinanceProgress(
                                progress = ratio.toFloat(),
                                color = if (remaining < 0L) semantic.expense else MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            "Terpakai ${visibleIdr(b.spentMinor, state.prefs.hideBalances)} dari ${visibleIdr(b.limitMinor, state.prefs.hideBalances)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (remaining < 0L && !state.prefs.hideBalances) {
                            Text(
                                "Melebihi anggaran",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.expense,
                            )
                        }
                    }
                }
            }
            if (state.budgets.size > 3) {
                item {
                    TextButton(
                        onClick = { showAllBudgets = !showAllBudgets },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text(if (showAllBudgets) "Tampilkan Ringkas" else "Lihat Semua (${state.budgets.size})") }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Target Tabungan", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (state.goals.isNotEmpty()) {
                    TextButton(
                        onClick = { showGoalDialog = true },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("+ Buat Target") }
                }
            }
        }
        if (state.goals.isEmpty()) {
            item {
                AppEmptyState(
                    title = "Belum ada target tabungan",
                    description = "Buat target untuk melacak progres tabungan secara bertahap.",
                    actionLabel = "+ Buat Target",
                    onAction = { showGoalDialog = true },
                )
            }
        }
        items(state.goals, key = { it.id }) { g ->
            val pct = if (g.targetMinor > 0) (g.currentMinor.toFloat() / g.targetMinor.toFloat()).coerceIn(0f, 1f) else 0f
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(g.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${visibleIdr(g.currentMinor, state.prefs.hideBalances)} / ${visibleIdr(g.targetMinor, state.prefs.hideBalances)}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
                if (!state.prefs.hideBalances) {
                    FinanceProgress(pct, MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Utang & Tagihan", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { showReminderDialog = true },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("+ Tagihan") }
            }
        }
        if (activeLiabilities.isEmpty() && state.debts.isEmpty() && state.reminders.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Text(
                        "Tidak ada utang aktif",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(AppSpacing.screen),
                    )
                }
            }
        }
        items(activeLiabilities, key = { it.id }) { liab ->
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
                    Text(liab.name, modifier = Modifier.weight(1f, fill = false))
                }
                Text(
                    visibleIdr(liab.balanceMinor, state.prefs.hideBalances),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
        items(state.debts, key = { it.id }) { debt ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(AppSpacing.screen),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (debt.isReceivable) "${debt.name} (Piutang)" else debt.name,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "Bunga ${id.financeplus.mobile.core.designsystem.bpsPercentLabel(debt.annualRateBps)}/thn · Min ${visibleIdr(debt.minPaymentMinor, state.prefs.hideBalances)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        visibleIdr(debt.principalMinor, state.prefs.hideBalances),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
        val billViews = state.personalAnalytics?.recurringBills.orEmpty()
        items(state.reminders, key = { it.id }) { rem ->
            val billView = billViews.firstOrNull { it.reminderId == rem.id }
            val (badgeBg, badgeFg, badgeTxt) = when (billView?.status) {
                FfiBillStatus.PAID -> Triple(semantic.incomeContainer, semantic.income, "Lunas")
                FfiBillStatus.OVERDUE -> Triple(semantic.expenseContainer, semantic.expense, "Terlambat")
                else -> Triple(semantic.warningContainer, semantic.warning, "Akan datang")
            }
            val badgeIcon = when (billView?.status) {
                FfiBillStatus.PAID -> Icons.Outlined.CheckCircleOutline
                FfiBillStatus.OVERDUE -> Icons.Outlined.ErrorOutline
                else -> Icons.Outlined.PendingActions
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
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
                        visibleIdr(rem.amountMinor, state.prefs.hideBalances),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(label = badgeTxt, icon = badgeIcon, containerColor = badgeBg, contentColor = badgeFg)
                    if (billView?.status != FfiBillStatus.PAID) {
                        TextButton(
                            onClick = { onPayBill(rem.id) },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        ) { Text("Catat Bayar") }
                    }
                }
            }
        }
    }

    if (showBudgetDialog) {
        val (initialCat, initialDigits) = remember(editingBudgetCategory, state.budgets, expenseCategories) {
            resolveBudgetDialogInitial(state.budgets, expenseCategories, editingBudgetCategory)
        }
        var selectedCat by remember(initialCat) { mutableStateOf(initialCat) }
        var limitDigits by remember(initialDigits) { mutableStateOf(initialDigits) }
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
                                onClick = {
                                    selectedCat = cat.code
                                    limitDigits = resolveBudgetDialogInitial(state.budgets, expenseCategories, cat.code).second
                                },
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
