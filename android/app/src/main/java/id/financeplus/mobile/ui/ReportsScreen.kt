package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiBillStatus
import id.financeplus.mobile.bridge.uniffi.FfiBucketType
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
    var showAccountRows by rememberSaveable { mutableStateOf(false) }
    var showExportSheet by rememberSaveable { mutableStateOf(false) }
    var selectedSliceKey by remember { mutableStateOf<String?>(null) }
    var selectedDay by remember { mutableStateOf<DailyBarData?>(null) }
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
                            "Rasio Tabungan" to if (hidden) "•••" else bpsPercentLabel(rep.savingsRateBps),
                        ),
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("Rincian Akun & Kategori", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        FilterChip(
                            selected = !showAccountRows,
                            onClick = { showAccountRows = false },
                            label = { Text("Kategori") },
                            shape = CircleShape,
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        )
                        FilterChip(
                            selected = showAccountRows,
                            onClick = { showAccountRows = true },
                            label = { Text("Akun") },
                            shape = CircleShape,
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        )
                    }
                }
            }
            val breakdownRows = rep.rows.filter { row ->
                val nonZero = row.periodDebitMinor != 0L || row.periodCreditMinor != 0L || row.endingBalanceMinor != 0L
                val isCategory = row.kind == FfiAccountKind.EXPENSE || row.kind == FfiAccountKind.REVENUE
                nonZero && if (showAccountRows) !isCategory else isCategory
            }
            if (breakdownRows.isEmpty()) {
                item {
                    Text(
                        text = if (showAccountRows) "Belum ada saldo akun aktif." else "Belum ada rincian kategori pada periode ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = AppSpacing.sm),
                    )
                }
            } else {
                items(breakdownRows) { row ->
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

            val pacingBuckets = pa.bucketPacing.filter {
                it.bucketType != FfiBucketType.EMERGENCY_FUND && it.bucketType != FfiBucketType.INVESTMENT
            }
            if (pacingBuckets.isNotEmpty() || pa.recurringBills.isNotEmpty()) {
                item {
                    FinanceChartCard(
                        title = "Timeline Pacing & Tagihan",
                        subtitle = "Posisi pemakaian anggaran & jatuh tempo siklus ini",
                    ) {
                        BudgetGanttTimeline(
                            buckets = pacingBuckets.map {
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
                }
            }
        }

        state.paretoAnalysis?.takeIf { it.totalMinor > 0L && it.entries.isNotEmpty() }?.let { pareto ->
            val topEntries = pareto.entries.take(3)
            val topShareBps = ((topEntries.sumOf { it.amountMinor } * 10_000L) / pareto.totalMinor.coerceAtLeast(1L))
            item {
                FinanceChartCard(
                    title = "Ringkasan 80/20",
                    subtitle = "${topEntries.size} kategori utama = ${bpsPercentLabel(topShareBps)} pengeluaran",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        topEntries.forEachIndexed { idx, entry ->
                            val share = entry.amountMinor.toFloat() / pareto.totalMinor.coerceAtLeast(1L).toFloat()
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${idx + 1}. ${entry.label}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        visibleIdr(entry.amountMinor, hidden),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (!hidden) {
                                    FinanceProgress(
                                        progress = share,
                                        color = MaterialTheme.colorScheme.primary,
                                        animate = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                onClick = onOpenWealthLab,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(AppSpacing.screen),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lab Kekayaan", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Analisis 80/20, aset, amplop & utang",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { showExportSheet = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(Icons.Outlined.FileDownload, contentDescription = null)
                Spacer(Modifier.width(AppSpacing.xs))
                Text("Ekspor Laporan & Cadangan")
            }
        }
    }

    if (showExportSheet) {
        val exportSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }, sheetState = exportSheetState) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Ekspor Laporan & Cadangan", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { showExportSheet = false }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Tutup")
                    }
                }
                ExportOptionRow("Ekspor PDF", "Laporan ringkas siap cetak", enabled = rep != null) {
                    showExportSheet = false
                    onExportPdf()
                }
                ExportOptionRow("CSV Ringkas", "Ringkasan per akun & kategori", enabled = rep != null) {
                    showExportSheet = false
                    onExportReportCsv()
                }
                ExportOptionRow("CSV Transaksi", "Seluruh baris jurnal periode") {
                    showExportSheet = false
                    onExportLedgerCsv()
                }
                ExportOptionRow("Rekap Bulanan CSV", "Ringkasan tren & biaya hidup") {
                    showExportSheet = false
                    onExportRecapCsv()
                }
                ExportOptionRow("Rekap Bulanan JSON", "Format terstruktur untuk olah data") {
                    showExportSheet = false
                    onExportRecapJson()
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.xs))
                ExportOptionRow("Buku Cadangan (.fplus)", "Arsip lokal terenkripsi penuh") {
                    showExportSheet = false
                    onExportFplus()
                }
                ExportOptionRow("Ekspor Sinkronisasi v4", "Paket lintas perangkat Mobile–Web–Desktop") {
                    showExportSheet = false
                    onExportSyncV2()
                }
                ExportOptionRow("Impor Sinkronisasi v2–v4", "Pulihkan atau gabungkan data dari berkas") {
                    showExportSheet = false
                    onImportSyncV2()
                }
            }
        }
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
private fun ExportOptionRow(
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
