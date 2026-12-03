package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.PeriodSelector
import id.financeplus.mobile.core.designsystem.formatIdrMinor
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
                    title = "Belum ada jurnal pada periode ini",
                    description = "Laporan dihitung dari jurnal terposting aktual pada rentang terpilih.",
                )
            }
        } else {
            item {
                val maxVal = maxOf(rep.incomeMinor, rep.expenseMinor, 1L)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.screen),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        Text(
                            "Arus Periode: ${formatIndonesianPeriod(rep.periodLabel)} (${rep.startDate} s.d. ${rep.endDate})",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "Pemasukan: ${formatIdrMinor(rep.incomeMinor)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = semantic.income,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((rep.incomeMinor.toFloat() / maxVal).coerceIn(0.05f, 1f))
                                .height(10.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(semantic.income),
                        )
                        Text(
                            "Pengeluaran: ${formatIdrMinor(rep.expenseMinor)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = semantic.expense,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((rep.expenseMinor.toFloat() / maxVal).coerceIn(0.05f, 1f))
                                .height(10.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(semantic.expense),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            "Arus Bersih Periode: ${formatIdrMinor(rep.netCashflowMinor)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            "Saldo Kas Akhir (Kumulatif): ${formatIdrMinor(rep.endingCashMinor)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            "Kekayaan Bersih Akhir: ${formatIdrMinor(rep.netWorthMinor)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            "Rasio Tabungan: ${rep.savingsRateBps?.let { "${it / 100.0}%" } ?: "N/A (pendapatan 0)"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        Text(
                            "Arus periode: ${formatIdrMinor(row.netFlowMinor)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        formatIdrMinor(row.endingBalanceMinor),
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
        }

        item {
            Text("Ekspor & Pertukaran Data", style = MaterialTheme.typography.titleMedium)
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
    }
}
