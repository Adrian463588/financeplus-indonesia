package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.FinancialBalanceCard
import id.financeplus.mobile.core.designsystem.FinancialSummaryCard
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.PeriodSelector
import id.financeplus.mobile.core.designsystem.TransactionListItem
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate
import id.financeplus.mobile.core.designsystem.formatIndonesianPeriod

@Composable
fun PersonalHomeScreen(
    state: FinanceUiState,
    onToggleHideBalances: () -> Unit,
    onSelectPeriod: (FfiPeriodKind) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenQuickEntry: () -> Unit,
    onOpenWallets: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTransactions: () -> Unit,
) {
    val semantic = LocalFinanceSemanticColors.current
    val report = state.report
    val hidden = state.prefs.hideBalances
    val fontScale = LocalDensity.current.fontScale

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
                        LinearProgressIndicator(
                            progress = { ratio },
                            color = if (totalSpent > totalLimit) semantic.expense else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(MaterialTheme.shapes.small),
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
                    description = "Ketuk + untuk mencatat.",
                )
            }
        } else {
            items(state.journals.take(5), key = { it.id }) { entry ->
                val isReversal = entry.reversalOf != null
                TransactionListItem(
                    title = entry.note,
                    subtitle = "${formatIndonesianDate(entry.localDate)}${if (isReversal) " • Pembalik" else ""}",
                    amountMinor = entry.totalMinor,
                    hideAmount = hidden,
                    icon = if (entry.evidenceId != null) Icons.AutoMirrored.Outlined.ReceiptLong else Icons.Outlined.SwapHoriz,
                    iconTint = if (isReversal) semantic.warning else MaterialTheme.colorScheme.primary,
                    onClick = onOpenTransactions,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        }
    }
}
