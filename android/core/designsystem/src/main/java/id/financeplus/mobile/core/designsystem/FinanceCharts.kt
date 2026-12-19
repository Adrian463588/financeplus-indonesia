package id.financeplus.mobile.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

data class ChartSliceData(
    val key: String,
    val label: String,
    val amountMinor: Long,
    val shareOfSpendBps: Long,
    val shareOfIncomeBps: Long? = null,
)

data class DailyBarData(
    val date: String,
    val dayIndex: Long,
    val spentMinor: Long,
    val allowanceMinor: Long,
    val txCount: Long,
)

enum class DailyBarSeverity {
    UNDER_OR_ON_LIMIT,
    NEAR_LIMIT,
    OVER_LIMIT,
}

data class GanttBucketBarData(
    val key: String,
    val label: String,
    val budgetMinor: Long,
    val spentMinor: Long,
    val utilizationBps: Long?,
    val overageMinor: Long,
    val isOverBudget: Boolean,
)

enum class BillTimelineState {
    PAID,
    UPCOMING,
    OVERDUE,
}

data class GanttBillData(
    val id: String,
    val title: String,
    val amountMinor: Long,
    val dueDate: String,
    val windowStartDay: Long,
    val windowEndDay: Long,
    val state: BillTimelineState,
)

data class TrendGroupData(
    val label: String,
    val incomeMinor: Long,
    val livingCostMinor: Long,
    val savedInvestedMinor: Long,
)

fun classifyDailyBarSeverity(spentMinor: Long, allowanceMinor: Long): DailyBarSeverity {
    if (allowanceMinor <= 0L) return DailyBarSeverity.UNDER_OR_ON_LIMIT
    return when {
        spentMinor * 100L > allowanceMinor * 125L -> DailyBarSeverity.OVER_LIMIT
        spentMinor * 100L > allowanceMinor * 100L -> DailyBarSeverity.NEAR_LIMIT
        else -> DailyBarSeverity.UNDER_OR_ON_LIMIT
    }
}

fun hitTestDonutSlice(
    tapX: Float,
    tapY: Float,
    width: Float,
    height: Float,
    sliceSweepDegrees: List<Float>,
): Int? {
    if (sliceSweepDegrees.isEmpty()) return null
    val cx = width / 2f
    val cy = height / 2f
    val dx = tapX - cx
    val dy = tapY - cy
    val radius = minOf(cx, cy)
    val dist = hypot(dx, dy)
    if (dist < radius * 0.42f || dist > radius * 1.05f) return null
    // Angles clockwise from -90 deg (12 o'clock)
    val angle = ((atan2(dy, dx) * 180.0 / PI).toFloat() + 90f + 360f) % 360f
    var acc = 0f
    for ((idx, sweep) in sliceSweepDegrees.withIndex()) {
        if (angle >= acc && angle <= acc + sweep) return idx
        acc += sweep
    }
    return sliceSweepDegrees.lastIndex
}

fun bpsPercentLabel(bps: Long?): String {
    if (bps == null) return "—"
    val absBps = kotlin.math.abs(bps)
    val whole = absBps / 100
    val frac = (absBps % 100) / 10
    val sign = if (bps < 0) "-" else ""
    return if (frac == 0L) "$sign$whole%" else "$sign$whole,$frac%"
}

@Composable
fun FinanceChartCard(
    title: String,
    subtitle: String? = null,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                headerAction?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun rememberChartPalette(): List<Color> {
    val scheme = MaterialTheme.colorScheme
    val semantic = LocalFinanceSemanticColors.current
    return listOf(
        scheme.primary,
        scheme.tertiary,
        semantic.warning,
        semantic.expense,
        scheme.secondary,
        Color(0xFF5E548E),
        Color(0xFF3A7CA5),
        Color(0xFF7B9E87),
    )
}

@Composable
fun FinanceDonutChart(
    slices: List<ChartSliceData>,
    selectedKey: String?,
    hideBalances: Boolean,
    centerTitle: String,
    onSelectSlice: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (slices.isEmpty()) {
        AppEmptyState(
            title = "Belum ada data grafik",
            description = "Catat transaksi untuk melihat porsi pengeluaran dan alokasi.",
        )
        return
    }
    val palette = rememberChartPalette()
    val total = slices.sumOf { it.amountMinor.coerceAtLeast(0L) }.coerceAtLeast(1L)
    val sweeps = slices.map { (it.amountMinor.coerceAtLeast(0L).toFloat() / total.toFloat()) * 360f }
    val selected = slices.firstOrNull { it.key == selectedKey }
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = MotionTokens.containerMs),
        label = "donutSweep",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(200.dp)
                .semantics {
                    contentDescription = if (hideBalances) {
                        "$centerTitle tersembunyi"
                    } else {
                        "$centerTitle total ${formatIdrMinor(total)}"
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(200.dp)
                    .pointerInput(slices, selectedKey) {
                        detectTapGestures { offset ->
                            val hit = hitTestDonutSlice(
                                tapX = offset.x,
                                tapY = offset.y,
                                width = size.width.toFloat(),
                                height = size.height.toFloat(),
                                sliceSweepDegrees = sweeps,
                            )
                            val targetKey = hit?.let { slices[it].key }
                            onSelectSlice(if (targetKey == selectedKey) null else targetKey)
                        }
                    },
            ) {
                val baseStroke = 26.dp.toPx()
                val inset = baseStroke / 2f + 6.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                var startAngle = -90f
                slices.forEachIndexed { idx, slice ->
                    val sweep = sweeps[idx] * animProgress
                    val isSel = selectedKey == slice.key
                    val adjSweep = if (slices.size == 1) sweep else (sweep - 1.5f).coerceAtLeast(1f)
                    drawArc(
                        color = palette[idx % palette.size].copy(
                            alpha = if (selectedKey == null || isSel) 1f else 0.35f,
                        ),
                        startAngle = startAngle,
                        sweepAngle = adjSweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(
                            width = if (isSel) baseStroke + 6.dp.toPx() else baseStroke,
                            cap = StrokeCap.Butt,
                        ),
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = selected?.label ?: centerTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (hideBalances) "Rp •••••••" else formatIdrMinor(selected?.amountMinor ?: total),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                if (selected != null && !hideBalances) {
                    val incTxt = selected.shareOfIncomeBps?.let { " · ${bpsPercentLabel(it)} gaji" } ?: ""
                    Text(
                        text = "${bpsPercentLabel(selected.shareOfSpendBps)}$incTxt",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            slices.forEachIndexed { idx, slice ->
                val isSel = selectedKey == slice.key
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else Color.Transparent,
                        )
                        .clickable { onSelectSlice(if (isSel) null else slice.key) }
                        .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
                        .heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    Box(Modifier.size(10.dp).background(palette[idx % palette.size], CircleShape))
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (hideBalances) "•••" else bpsPercentLabel(slice.shareOfSpendBps),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (hideBalances) "Rp •••" else formatIdrMinor(slice.amountMinor),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

@Composable
fun DailySpendBarChart(
    points: List<DailyBarData>,
    selectedDate: String?,
    hideBalances: Boolean,
    onSelectDay: (DailyBarData) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) {
        AppEmptyState(
            title = "Belum ada data harian",
            description = "Aktivitas pengeluaran per hari pada siklus ini akan tampil di sini.",
        )
        return
    }
    val semantic = LocalFinanceSemanticColors.current
    val outline = MaterialTheme.colorScheme.outline
    val maxVal = maxOf(
        points.maxOfOrNull { it.spentMinor } ?: 0L,
        points.maxOfOrNull { it.allowanceMinor } ?: 0L,
        1L,
    )
    val allowance = points.first().allowanceMinor

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        val chartHeight = 148.dp
        val sidePad = 4.dp

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val minSlot = 8.dp
            val fitToWidth = maxWidth >= minSlot * points.size + sidePad * 2
            val innerWidth = if (fitToWidth) {
                maxWidth
            } else {
                minSlot * points.size + sidePad * 2 + 48.dp
            }
            val slotDp = ((innerWidth - sidePad * 2) / points.size).coerceAtLeast(minSlot)
            val gapDp = (slotDp * 0.28f).coerceAtLeast(2.dp)
            val barWidthDp = (slotDp - gapDp).coerceAtLeast(3.dp)
            val scroll = rememberScrollState()

            val chartCanvas = @Composable {
                Canvas(
                    modifier = Modifier
                        .width(innerWidth)
                        .height(chartHeight)
                        .pointerInput(points, slotDp, sidePad) {
                            detectTapGestures { offset ->
                                val slotPx = slotDp.toPx()
                                val idx = ((offset.x - sidePad.toPx()) / slotPx).toInt()
                                if (idx in points.indices) {
                                    onSelectDay(points[idx])
                                }
                            }
                        },
                ) {
                    val bottomY = size.height - 6.dp.toPx()
                    val usableH = (bottomY - 8.dp.toPx()).coerceAtLeast(10f)
                    val slotPx = slotDp.toPx()
                    val barPx = barWidthDp.toPx()
                    val padPx = sidePad.toPx()

                    points.forEachIndexed { idx, pt ->
                        val x = padPx + idx * slotPx + (slotPx - barPx) / 2f
                        val frac = (pt.spentMinor.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                        val h = (usableH * frac).coerceAtLeast(if (pt.spentMinor > 0) 4.dp.toPx() else 2.dp.toPx())
                        val color = when (classifyDailyBarSeverity(pt.spentMinor, pt.allowanceMinor)) {
                            DailyBarSeverity.UNDER_OR_ON_LIMIT -> semantic.income
                            DailyBarSeverity.NEAR_LIMIT -> semantic.warning
                            DailyBarSeverity.OVER_LIMIT -> semantic.expense
                        }
                        val isSelected = selectedDate == pt.date
                        drawRoundRect(
                            color = if (pt.spentMinor == 0L) outline.copy(alpha = 0.25f) else color.copy(alpha = if (selectedDate == null || isSelected) 1f else 0.45f),
                            topLeft = Offset(x, bottomY - h),
                            size = Size(barPx, h),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                    }

                    if (allowance > 0L) {
                        val lineY = bottomY - usableH * (allowance.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                        drawLine(
                            color = outline,
                            start = Offset(0f, lineY),
                            end = Offset(size.width, lineY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                        )
                    }
                }
            }

            if (fitToWidth) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Grafik pengeluaran harian selama ${points.size} hari"
                        },
                ) { chartCanvas() }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scroll)
                        .semantics {
                            contentDescription = "Grafik pengeluaran harian selama ${points.size} hari"
                        },
                ) { chartCanvas() }
            }
        }
        val firstDay = points.first().dayIndex
        val lastDay = points.last().dayIndex
        val midDay = points[points.size / 2].dayIndex
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = sidePad),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Hari $firstDay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (points.size >= 5) {
                Text("Hari $midDay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Hari $lastDay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (hideBalances || allowance <= 0L) {
                    "Ketuk batang hari untuk rincian"
                } else {
                    "Garis putus: batas ${formatIdrMinor(allowance)}/hari"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                LegendDot(semantic.income, "Aman")
                LegendDot(semantic.warning, "101–125%")
                LegendDot(semantic.expense, ">125%")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BudgetGanttTimeline(
    buckets: List<GanttBucketBarData>,
    bills: List<GanttBillData>,
    elapsedDays: Long,
    totalDays: Long,
    hideBalances: Boolean,
    onPayBill: ((GanttBillData) -> Unit)? = null,
) {
    val semantic = LocalFinanceSemanticColors.current
    val primary = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.surfaceVariant
    val todayFraction = (elapsedDays.toFloat() / totalDays.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Hari 1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Hari ini ($elapsedDays/$totalDays)",
                style = MaterialTheme.typography.labelSmall,
                color = primary,
            )
            Text("Hari $totalDays", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (buckets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                buckets.forEach { item ->
                    val rawFrac = if (item.budgetMinor > 0L) item.spentMinor.toFloat() / item.budgetMinor.toFloat() else 0f
                    val fillFrac = rawFrac.coerceIn(0f, 1f)
                    val barColor = if (item.isOverBudget) semantic.expense else primary
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(item.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            val utilLabel = if (hideBalances) {
                                "•••"
                            } else if (item.isOverBudget) {
                                "${bpsPercentLabel(item.utilizationBps)} · Lebih ${formatIdrMinor(item.overageMinor)}"
                            } else {
                                bpsPercentLabel(item.utilizationBps)
                            }
                            Text(
                                utilLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = if (item.isOverBudget) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        ) {
                            drawRoundRect(
                                color = trackBg,
                                size = size,
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                            )
                            if (fillFrac > 0f) {
                                drawRoundRect(
                                    color = barColor,
                                    size = Size(size.width * fillFrac, size.height),
                                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                )
                            }
                            val markerX = size.width * todayFraction
                            drawLine(
                                color = primary,
                                start = Offset(markerX, 0f),
                                end = Offset(markerX, size.height),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                    }
                }
            }
        }

        if (bills.isNotEmpty()) {
            Text(
                "Jadwal Tagihan Rutin",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                bills.forEach { bill ->
                    val statusColor = when (bill.state) {
                        BillTimelineState.PAID -> semantic.income
                        BillTimelineState.UPCOMING -> semantic.warning
                        BillTimelineState.OVERDUE -> semantic.expense
                    }
                    val statusText = when (bill.state) {
                        BillTimelineState.PAID -> "Lunas"
                        BillTimelineState.UPCOMING -> "Akan datang"
                        BillTimelineState.OVERDUE -> "Terlambat"
                    }
                    val startFrac = ((bill.windowStartDay - 1).toFloat() / totalDays.coerceAtLeast(1L).toFloat()).coerceIn(0f, 0.94f)
                    val endFrac = (bill.windowEndDay.toFloat() / totalDays.coerceAtLeast(1L).toFloat()).coerceIn(startFrac + 0.06f, 1f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            .clickable(enabled = bill.state != BillTimelineState.PAID && onPayBill != null) {
                                onPayBill?.invoke(bill)
                            }
                            .padding(horizontal = AppSpacing.sm, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(bill.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(
                                text = "$statusText · ${if (hideBalances) "Rp •••" else formatIdrMinor(bill.amountMinor)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = statusColor,
                            )
                        }
                        Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
                            drawRoundRect(
                                color = trackBg,
                                size = size,
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                            )
                            drawRoundRect(
                                color = statusColor,
                                topLeft = Offset(size.width * startFrac, 0f),
                                size = Size(size.width * (endFrac - startFrac), size.height),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                            )
                            val markerX = size.width * todayFraction
                            drawLine(
                                color = primary,
                                start = Offset(markerX, 0f),
                                end = Offset(markerX, size.height),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SixMonthTrendBarChart(
    trends: List<TrendGroupData>,
    hideBalances: Boolean,
    modifier: Modifier = Modifier,
) {
    if (trends.isEmpty()) {
        AppEmptyState(
            title = "Belum ada tren bulanan",
            description = "Catat pemasukan dan pengeluaran untuk melihat tren 6 bulan.",
        )
        return
    }
    val semantic = LocalFinanceSemanticColors.current
    val incomeBarColor = semantic.income
    val maxVal = trends.maxOf { maxOf(it.incomeMinor, it.livingCostMinor) }.coerceAtLeast(1L)
    val monthNames = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        if (!hideBalances) {
            Text(
                text = "Skala maks: ${formatIdrMinor(maxVal)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
                .semantics {
                    contentDescription = "Grafik tren ${trends.size} bulan terakhir"
                },
        ) {
            val groupCount = trends.size.coerceAtLeast(1)
            val groupWidth = size.width / groupCount
            val barW = (groupWidth * 0.28f).coerceAtMost(18.dp.toPx())
            val gap = 4.dp.toPx()
            val usableH = (size.height - 16.dp.toPx()).coerceAtLeast(10f)
            val bottomY = size.height - 4.dp.toPx()

            drawLine(
                color = Color(0xFFCBD5E1).copy(alpha = 0.6f),
                start = Offset(0f, bottomY),
                end = Offset(size.width, bottomY),
                strokeWidth = 1.dp.toPx(),
            )
            trends.forEachIndexed { idx, t ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val values = listOf(
                    t.incomeMinor to incomeBarColor,
                    t.livingCostMinor to semantic.expense,
                )
                values.forEachIndexed { vIdx, (amt, col) ->
                    val frac = (amt.coerceAtLeast(0L).toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val h = (usableH * frac).coerceAtLeast(if (amt > 0) 4.dp.toPx() else 2.dp.toPx())
                    val x = centerX - (barW + gap / 2f) + vIdx * (barW + gap)
                    drawRoundRect(
                        color = if (amt == 0L) col.copy(alpha = 0.16f) else col,
                        topLeft = Offset(x, bottomY - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            trends.forEach { t ->
                val mNum = t.label.takeLast(2).toIntOrNull()
                val label = if (mNum != null && mNum in 1..12) monthNames[mNum - 1] else t.label.takeLast(3)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            LegendDot(incomeBarColor, "Pemasukan")
            LegendDot(semantic.expense, "Pengeluaran")
        }
    }
}
