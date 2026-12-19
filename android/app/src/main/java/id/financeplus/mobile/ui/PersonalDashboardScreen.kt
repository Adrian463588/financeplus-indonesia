package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiBurnRateStatus
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.FinanceProgress
import id.financeplus.mobile.core.designsystem.FinancialBalanceCard
import id.financeplus.mobile.core.designsystem.FinancialSummaryCard
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.PeriodSelector
import id.financeplus.mobile.core.designsystem.StatusPill
import id.financeplus.mobile.core.designsystem.bpsPercentLabel
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate
import id.financeplus.mobile.core.designsystem.formatIndonesianPeriod
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.ui.text.font.FontWeight

@Composable
fun PersonalHomeScreen(
    state: FinanceUiState,
    onToggleHideBalances: () -> Unit,
    onSelectPeriod: (FfiPeriodKind) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenQuickEntry: () -> Unit,
    onOpenWallets: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenSalarySetup: () -> Unit = {},
    onExecutePaydaySplit: () -> Unit = {},
    onOpenReceiptScanner: () -> Unit = {},
    onReviewQueueItem: (id.financeplus.mobile.bridge.uniffi.FfiReceiptQueueItem) -> Unit = {},
) {
    val semantic = LocalFinanceSemanticColors.current
    val accounts = remember(state.accounts) { state.accounts.associateBy { it.code } }
    val report = state.report
    val hidden = state.prefs.hideBalances
    val fontScale = LocalDensity.current.fontScale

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
                title = state.workspace?.name ?: "Keuangan Pribadi",
                subtitle = report?.periodLabel?.let { formatIndonesianPeriod(it) } ?: "Periode aktif",
                actions = {
                    IconButton(
                        onClick = onOpenWallets,
                        modifier = Modifier.size(AppSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = "Dompet & Rekening")
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(AppSpacing.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Pengaturan")
                    }
                },
            )
        }

        item {
            PeriodSelector(
                options = listOf(
                    FfiPeriodKind.WEEKLY to "Minggu ini",
                    FfiPeriodKind.MONTHLY to "Bulan ini",
                    FfiPeriodKind.YEARLY to "Tahun ini",
                ),
                selected = state.reportPeriodKind,
                onSelect = onSelectPeriod,
            )
        }

        item {
            FinancialBalanceCard(
                title = "Total Kas & Rekening",
                balanceMinor = report?.endingCashMinor ?: 0L,
                netWorthMinor = report?.netWorthMinor ?: 0L,
                hideBalances = hidden,
                onToggleHideBalances = onToggleHideBalances,
            )
        }

        item {
            if (fontScale >= 1.5f) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Button(
                        onClick = onOpenQuickEntry,
                        modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(AppSpacing.xs))
                        Text("Catat transaksi")
                    }
                    OutlinedButton(
                        onClick = onOpenReceiptScanner,
                        modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null)
                        Spacer(Modifier.width(AppSpacing.xs))
                        Text("Scan AI")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Button(
                        onClick = onOpenQuickEntry,
                        modifier = Modifier.weight(1.3f).heightIn(min = AppSpacing.minTouchTarget),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(AppSpacing.xs))
                        Text("Catat transaksi")
                    }
                    OutlinedButton(
                        onClick = onOpenReceiptScanner,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null)
                        Spacer(Modifier.width(AppSpacing.xs))
                        Text("Scan AI")
                    }
                }
            }
        }

        if (state.receiptQueue.isNotEmpty()) {
            item {
                val firstItem = state.receiptQueue.first()
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${state.receiptQueue.size} struk menunggu tinjauan",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                firstItem.extracted?.merchant ?: "Siap diperiksa secara offline",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                            )
                        }
                        TextButton(onClick = { onReviewQueueItem(firstItem) }) {
                            Text("Tinjau")
                        }
                    }
                }
            }
        }

        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoCol = maxWidth >= 300.dp && fontScale < 1.6f
                if (twoCol) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    ) {
                        FinancialSummaryCard(
                            label = "Pemasukan",
                            amountMinor = report?.incomeMinor ?: 0L,
                            hideBalances = hidden,
                            accentColor = semantic.income,
                            icon = Icons.Outlined.ArrowDownward,
                            modifier = Modifier.weight(1f),
                        )
                        FinancialSummaryCard(
                            label = "Pengeluaran",
                            amountMinor = report?.expenseMinor ?: 0L,
                            hideBalances = hidden,
                            accentColor = semantic.expense,
                            icon = Icons.Outlined.ArrowUpward,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        FinancialSummaryCard(
                            label = "Pemasukan",
                            amountMinor = report?.incomeMinor ?: 0L,
                            hideBalances = hidden,
                            accentColor = semantic.income,
                            icon = Icons.Outlined.ArrowDownward,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FinancialSummaryCard(
                            label = "Pengeluaran",
                            amountMinor = report?.expenseMinor ?: 0L,
                            hideBalances = hidden,
                            accentColor = semantic.expense,
                            icon = Icons.Outlined.ArrowUpward,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        state.personalAnalytics?.let { pa ->
            item {
                val sum = pa.summary
                val ef = pa.emergencyFund
                val (briBg, briFg, briText) = when (sum.burnRateStatus) {
                    FfiBurnRateStatus.ON_TRACK -> Triple(semantic.incomeContainer, semantic.income, "Hemat")
                    FfiBurnRateStatus.ON_PACE -> Triple(semantic.warningContainer, semantic.warning, "Sesuai ritme")
                    FfiBurnRateStatus.OVERSPENDING -> Triple(semantic.expenseContainer, semantic.expense, "Waspada")
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (pa.plan == null) "Alokasi Gaji Belum Diatur" else "Aman Dibelanjakan Hari Ini",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (pa.plan != null) {
                                    Text(
                                        text = if (hidden) "Rp •••••••" else "${formatIdrMinor(sum.dailySafeToSpendMinor)}/hari",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                }
                            }
                            if (pa.plan != null) {
                                val briIcon = when (sum.burnRateStatus) {
                                    FfiBurnRateStatus.ON_TRACK -> Icons.Outlined.CheckCircleOutline
                                    FfiBurnRateStatus.ON_PACE -> Icons.Outlined.PendingActions
                                    FfiBurnRateStatus.OVERSPENDING -> Icons.Outlined.ErrorOutline
                                }
                                StatusPill(
                                    label = "$briText${sum.burnRateBps?.let { " · ${bpsPercentLabel(it)}" } ?: ""}",
                                    icon = briIcon,
                                    containerColor = briBg,
                                    contentColor = briFg,
                                )
                            } else {
                                TextButton(onClick = onOpenSalarySetup) { Text("Atur Gaji") }
                            }
                        }
                        if (pa.plan != null && !hidden) {
                            Text(
                                text = "Biaya hidup ${formatIdrMinor(sum.livingCostMinor)} (Kebutuhan ${formatIdrMinor(sum.needsSpentMinor)}) · Tabungan & Investasi terpisah",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (ef.targetMinor > 0L) {
                                val cov = ef.monthsCoveredTenths?.let { "${it / 10},${it % 10}" } ?: "0,0"
                                val eta = when {
                                    ef.isFunded -> "Tercapai · disarankan alihkan % ke Investasi"
                                    ef.estimatedMonthsToFull != null -> "Est. ${ef.estimatedMonthsToFull} bln lagi"
                                    else -> ""
                                }
                                Text(
                                    text = "Dana Darurat: $cov / ${ef.multiplierMonths} bln${if (eta.isNotBlank()) " · $eta" else ""}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (ef.isFunded) semantic.income else MaterialTheme.colorScheme.primary,
                                )
                            }
                            val showSplitBtn = !pa.paydaySplitExecuted && (sum.emergencyBudgetMinor > 0L || sum.investmentBudgetMinor > 0L)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                            ) {
                                if (showSplitBtn) {
                                    Button(
                                        onClick = onExecutePaydaySplit,
                                        modifier = Modifier.weight(1.3f).heightIn(min = AppSpacing.minTouchTarget),
                                    ) { Text("Eksekusi Split Gajian") }
                                }
                                OutlinedButton(
                                    onClick = onOpenSalarySetup,
                                    modifier = Modifier.weight(if (showSplitBtn) 0.9f else 1f).heightIn(min = AppSpacing.minTouchTarget),
                                ) { Text("Ubah Split") }
                            }
                        }
                    }
                }
            }
        }

        if (state.budgets.isNotEmpty()) {
            item {
                val totalLimit = state.budgets.sumOf { it.limitMinor }.coerceAtLeast(1L)
                val totalSpent = state.budgets.sumOf { it.spentMinor }
                val ratio = (totalSpent.toFloat() / totalLimit.toFloat()).coerceIn(0f, 1f)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Anggaran Terpakai (${state.budgets.size} kategori)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (hidden) "Rp •••" else "${formatIdrMinor(totalSpent)} / ${formatIdrMinor(totalLimit)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (totalSpent > totalLimit) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!hidden) {
                            FinanceProgress(
                                progress = ratio,
                                color = if (totalSpent > totalLimit) semantic.expense else MaterialTheme.colorScheme.primary,
                            )
                        }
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
                Text(
                    text = "Transaksi Terbaru",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (state.journals.isNotEmpty()) {
                    TextButton(onClick = onOpenTransactions) {
                        Text("Lihat Semua")
                    }
                }
            }
        }

        if (state.journals.isEmpty()) {
            item {
                AppEmptyState(
                    title = "Belum ada transaksi",
                    description = "Pemasukan dan pengeluaran terbaru akan tampil di sini.",
                )
            }
        } else {
            items(state.journals.take(5), key = { it.id }) { entry ->
                JournalListRow(
                    journal = entry,
                    accounts = accounts,
                    hideAmount = hidden,
                    context = formatIndonesianDate(entry.localDate),
                    onClick = onOpenTransactions,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        }
    }
}
