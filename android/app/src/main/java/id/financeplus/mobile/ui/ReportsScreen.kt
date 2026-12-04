package id.financeplus.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.FinanceMetricStrip
import id.financeplus.mobile.core.designsystem.FinancePanel
import id.financeplus.mobile.core.designsystem.FinanceProgress
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.PeriodSelector
import id.financeplus.mobile.core.designsystem.formatIndonesianDate
import id.financeplus.mobile.core.designsystem.formatIndonesianPeriod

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
    val hidden = state.prefs.hideBalances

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
                title = "Laporan Keuangan",
                subtitle = rep?.periodLabel?.let { formatIndonesianPeriod(it) } ?: "Ringkasan arus kas",
            )
            PeriodSelector(
                options = listOf(
                    FfiPeriodKind.DAILY to "Harian",
                    FfiPeriodKind.WEEKLY to "Mingguan",
                    FfiPeriodKind.MONTHLY to "Bulanan",
                    FfiPeriodKind.QUARTERLY to "Kuartalan",
                    FfiPeriodKind.YEARLY to "Tahunan",
                ),
                selected = state.reportPeriodKind,
                onSelect = onSelectPeriod,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
        }

        if (rep == null || rep.postedJournalCount == 0L) {
            item {
                AppEmptyState(
                    title = "Belum ada transaksi pada periode ini",
                    description = "Pilih periode lain untuk melihat transaksi yang sudah tercatat.",
                )
            }
        } else {
            item {
                val comparisonMax = maxOf(rep.incomeMinor, rep.expenseMinor, 1L)
                FinancePanel {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        Text("Arus Bersih", style = MaterialTheme.typography.titleSmall)
                        Text(
                            visibleIdr(rep.netCashflowMinor, hidden),
                            style = MaterialTheme.typography.displaySmall,
                        )
                        Text(
                            "${formatIndonesianDate(rep.startDate)} – ${formatIndonesianDate(rep.endDate)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val sideBySide = maxWidth >= 252.dp && LocalDensity.current.fontScale < 1.4f
                        if (sideBySide) {
                            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                                CashComparison("Pemasukan", rep.incomeMinor, comparisonMax, hidden, semantic.income, Modifier.weight(1f))
                                CashComparison("Pengeluaran", rep.expenseMinor, comparisonMax, hidden, semantic.expense, Modifier.weight(1f))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                                CashComparison("Pemasukan", rep.incomeMinor, comparisonMax, hidden, semantic.income)
                                CashComparison("Pengeluaran", rep.expenseMinor, comparisonMax, hidden, semantic.expense)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FinanceMetricStrip(
                        listOf(
                            "Saldo Kas Akhir" to visibleIdr(rep.endingCashMinor, hidden),
                            "Kekayaan Bersih" to visibleIdr(rep.netWorthMinor, hidden),
                            "Rasio Tabungan" to if (hidden) "•••" else savingsRateLabel(rep.savingsRateBps),
                        ),
                    )
                }
            }

            item {
                Text("Rincian Akun & Kategori", style = MaterialTheme.typography.titleMedium)
            }
            items(rep.rows.filter { it.periodDebitMinor != 0L || it.periodCreditMinor != 0L || it.endingBalanceMinor != 0L }) { row ->
                val marker = when (row.kind) {
                    FfiAccountKind.EXPENSE -> semantic.expense
                    FfiAccountKind.REVENUE -> semantic.income
                    else -> MaterialTheme.colorScheme.outline
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    Box(Modifier.size(8.dp).background(marker, CircleShape))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(row.accountName, style = MaterialTheme.typography.titleSmall)
                        if (!hidden && row.netFlowMinor != row.endingBalanceMinor) {
                            Text(
                                "Arus periode · ${visibleIdr(row.netFlowMinor, hidden)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        visibleIdr(row.endingBalanceMinor, hidden),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(0.72f),
                        textAlign = TextAlign.End,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text("Ekspor laporan", style = MaterialTheme.typography.titleMedium)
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
                    ) { Text("CSV Transaksi") }
                    OutlinedButton(
                        onClick = onExportFplus,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Ekspor .fplus") }
                }
            }
        }
    }
}

@Composable
private fun CashComparison(
    label: String,
    amount: Long,
    maximum: Long,
    hidden: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            visibleIdr(amount, hidden),
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            color = color,
        )
        if (!hidden) FinanceProgress(amount.toFloat() / maximum, color, animate = false)
    }
}
