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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.TextButton
import id.financeplus.mobile.bridge.uniffi.FfiAiInsightCard
import id.financeplus.mobile.bridge.uniffi.FfiAiInsightSeverity
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiBillStatus
import id.financeplus.mobile.bridge.uniffi.FfiPeriodKind
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.BillTimelineState
import id.financeplus.mobile.core.designsystem.BudgetGanttTimeline
import id.financeplus.mobile.core.designsystem.ChartSliceData
import id.financeplus.mobile.core.designsystem.DailyBarData
import id.financeplus.mobile.core.designsystem.DailySpendBarChart
import id.financeplus.mobile.core.designsystem.FinanceChartCard
import id.financeplus.mobile.core.designsystem.FinanceDonutChart
import id.financeplus.mobile.core.designsystem.FinanceMetricStrip
import id.financeplus.mobile.core.designsystem.FinancePanel
import id.financeplus.mobile.core.designsystem.FinanceProgress
import id.financeplus.mobile.core.designsystem.GanttBillData
import id.financeplus.mobile.core.designsystem.GanttBucketBarData
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.PeriodSelector
import id.financeplus.mobile.core.designsystem.SixMonthTrendBarChart
import id.financeplus.mobile.core.designsystem.TrendGroupData
import id.financeplus.mobile.core.designsystem.bpsPercentLabel
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate
import id.financeplus.mobile.core.designsystem.formatIndonesianPeriod

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: FinanceUiState,
    onSelectPeriod: (FfiPeriodKind) -> Unit,
    onExportPdf: () -> Unit,
    onExportReportCsv: () -> Unit,
    onExportLedgerCsv: () -> Unit,
    onExportFplus: () -> Unit,
    onExportRecapCsv: () -> Unit = {},
    onExportRecapJson: () -> Unit = {},
    onExportSyncV2: () -> Unit = {},
    onImportSyncV2: () -> Unit = {},
    onPayBill: (String) -> Unit = {},
    onOpenWealthLab: () -> Unit = {},
) {
    val semantic = LocalFinanceSemanticColors.current
    val rep = state.report
    val hidden = state.prefs.hideBalances
    var donutByBucket by rememberSaveable { mutableStateOf(false) }
    var selectedSliceKey by remember { mutableStateOf<String?>(null) }
    var selectedDay by remember { mutableStateOf<DailyBarData?>(null) }
    var inspectingInsight by remember { mutableStateOf<FfiAiInsightCard?>(null) }
    val accounts = remember(state.accounts) { state.accounts.associateBy { it.code } }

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

        state.personalAnalytics?.let { pa ->
            item {
                val activeSlices = if (donutByBucket) pa.bucketSlices else pa.categorySlices
                FinanceChartCard(
                    title = "Distribusi Pengeluaran",
                    subtitle = if (donutByBucket) "Berdasarkan pos alokasi (termasuk tabungan/investasi)" else "Pengeluaran konsumsi per kategori",
                    headerAction = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = !donutByBucket,
                                onClick = {
                                    donutByBucket = false
                                    selectedSliceKey = null
                                },
                                label = { Text("Kategori") },
                            )
                            FilterChip(
                                selected = donutByBucket,
                                onClick = {
                                    donutByBucket = true
                                    selectedSliceKey = null
                                },
                                label = { Text("Alokasi") },
                            )
                        }
                    },
                ) {
                    FinanceDonutChart(
                        slices = activeSlices.map {
                            ChartSliceData(it.key, it.label, it.amountMinor, it.shareOfSpendBps, it.shareOfIncomeBps)
                        },
                        selectedKey = selectedSliceKey,
                        hideBalances = hidden,
                        centerTitle = if (donutByBucket) "Total Alokasi" else "Total Konsumsi",
                        onSelectSlice = { selectedSliceKey = it },
                    )
                }
            }

            item {
                FinanceChartCard(
                    title = "Pengeluaran Harian",
                    subtitle = "${formatIndonesianDate(pa.cycle.startDate)} – ${formatIndonesianDate(pa.cycle.endDate)}",
                ) {
                    DailySpendBarChart(
                        points = pa.dailySeries.map {
                            DailyBarData(it.date, it.dayIndex, it.livingSpentMinor, it.allowanceMinor, it.txCount)
                        },
                        selectedDate = selectedDay?.date,
                        hideBalances = hidden,
                        onSelectDay = { selectedDay = it },
                    )
                }
            }

            if (pa.bucketPacing.isNotEmpty() || pa.recurringBills.isNotEmpty()) {
                item {
                    FinanceChartCard(
                        title = "Timeline Pacing & Tagihan",
                        subtitle = "Posisi pemakaian anggaran & jatuh tempo siklus ini",
                    ) {
                        BudgetGanttTimeline(
                            buckets = pa.bucketPacing.map {
                                GanttBucketBarData(
                                    key = it.bucketType.name,
                                    label = it.label,
                                    budgetMinor = it.budgetMinor,
                                    spentMinor = it.spentMinor,
                                    utilizationBps = it.utilizationBps,
                                    overageMinor = it.overageMinor,
                                    isOverBudget = it.isOverBudget,
                                )
                            },
                            bills = pa.recurringBills.map {
                                GanttBillData(
                                    id = it.reminderId,
                                    title = it.title,
                                    amountMinor = it.amountMinor,
                                    dueDate = it.dueDate,
                                    windowStartDay = it.windowStartDay,
                                    windowEndDay = it.windowEndDay,
                                    state = when (it.status) {
                                        FfiBillStatus.PAID -> BillTimelineState.PAID
                                        FfiBillStatus.OVERDUE -> BillTimelineState.OVERDUE
                                        FfiBillStatus.UPCOMING -> BillTimelineState.UPCOMING
                                    },
                                )
                            },
                            elapsedDays = pa.cycle.elapsedDays,
                            totalDays = pa.cycle.totalDays,
                            hideBalances = hidden,
                            onPayBill = { bill -> onPayBill(bill.id) },
                        )
                    }
                }
            }
        }

        state.monthlyRecap?.let { recap ->
            item {
                FinanceChartCard(
                    title = "Rekapan Bulanan & Tren 6 Bulan",
                    subtitle = formatIndonesianPeriod(recap.cycle.cycleLabel),
                ) {
                    FinanceMetricStrip(
                        listOf(
                            "Kebutuhan Pokok" to visibleIdr(recap.baselineNeedsMinor, hidden),
                            "Rata-rata/Hari" to visibleIdr(recap.dailyAverageSpendMinor, hidden),
                            "Rasio Tabungan" to if (hidden) "•••" else bpsPercentLabel(recap.netSavingsRateBps),
                        ),
                    )
                    recap.highestSpendDate?.let { hd ->
                        if (!hidden) {
                            Text(
                                "Hari tertinggi: ${formatIndonesianDate(hd)} (${formatIdrMinor(recap.highestSpendMinor)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    SixMonthTrendBarChart(
                        trends = recap.trends.map {
                            TrendGroupData(it.cycleLabel, it.incomeMinor, it.livingCostMinor, it.savedInvestedMinor)
                        },
                        hideBalances = hidden,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        OutlinedButton(
                            onClick = onExportRecapCsv,
                            modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        ) { Text("Rekap CSV") }
                        OutlinedButton(
                            onClick = onExportRecapJson,
                            modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        ) { Text("Rekap JSON") }
                    }
                }
            }
        }

        if (state.aiInsights.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    Text("Coach Keuangan (Data Pasti)", style = MaterialTheme.typography.titleMedium)
                    state.aiInsights.forEach { card ->
                        val bg = when (card.severity) {
                            FfiAiInsightSeverity.GOOD -> semantic.incomeContainer
                            FfiAiInsightSeverity.WARNING -> semantic.warningContainer
                            FfiAiInsightSeverity.INFO -> MaterialTheme.colorScheme.surfaceContainerLow
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = bg),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(card.title, style = MaterialTheme.typography.titleSmall)
                                val displaySummary = remember(card.summary) {
                                    Regex("""BRI (\d+) bps""").replace(card.summary) { m ->
                                        "laju ${bpsPercentLabel(m.groupValues[1].toLongOrNull())}"
                                    }
                                }
                                Text(
                                    if (hidden) "Buka mode nominal terlihat untuk melihat rincian angka." else displaySummary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${card.primaryMetricLabel}: ${visibleIdr(card.primaryMetricMinor, hidden)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    TextButton(onClick = { inspectingInsight = card }) {
                                        Text("Angka Pasti")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Text("Ekspor & Sinkronisasi (.fplus v3)", style = MaterialTheme.typography.titleMedium)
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
                    ) { Text("Buku .fplus") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    OutlinedButton(
                        onClick = onExportSyncV2,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Ekspor Sync v3") }
                    OutlinedButton(
                        onClick = onImportSyncV2,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Impor Sync v2/v3") }
                }
            }
        }

        item {
            FinancePanel {
                Text("Lab Kekayaan & Pareto 80/20", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Buka analisis Vital Few, kebijakan roll-over amplop, komparator Avalanche vs Snowball, proyeksi 90 hari & Monte Carlo, serta ekspor QIF.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onOpenWealthLab,
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Buka Lab Kekayaan") }
            }
        }
    }

    inspectingInsight?.let { card ->
        AlertDialog(
            onDismissRequest = { inspectingInsight = null },
            title = { Text(card.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        "Seluruh angka dihitung deterministik dari SQLite lokal (tanpa kalkulasi LLM).",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        if (hidden) "Nominal disembunyikan." else card.factsJson,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingInsight = null }) { Text("Tutup") }
            },
        )
    }

    selectedDay?.let { day ->
        val dayJournals = state.journals.filter { it.localDate == day.date }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { selectedDay = null }, sheetState = sheetState) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.screen),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Text("Transaksi ${formatIndonesianDate(day.date)}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Total konsumsi: ${visibleIdr(day.spentMinor, hidden)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (dayJournals.isEmpty()) {
                    Text("Tidak ada catatan transaksi pada tanggal ini.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    dayJournals.forEach { j ->
                        JournalListRow(
                            journal = j,
                            accounts = accounts,
                            hideAmount = hidden,
                            context = journalStatusLabel(j.status),
                            onClick = {},
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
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
