package id.financeplus.mobile.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

data class ParetoBarData(
    val key: String,
    val label: String,
    val amountMinor: Long,
    val cumulativeBps: Long,
    val isVitalFew: Boolean,
)

@Composable
fun ParetoComboChart(
    entries: List<ParetoBarData>,
    hideValues: Boolean,
    selectedKey: String? = null,
    onSelect: (String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) {
        Text(
            "Belum ada pengeluaran konsumsi pada periode ini.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val semantic = LocalFinanceSemanticColors.current
    val vitalColor = semantic.expense
    val otherColor = MaterialTheme.colorScheme.primary
    val lineColor = MaterialTheme.colorScheme.onSurface
    val thresholdColor = semantic.warning
    val maxAmt = entries.maxOf { it.amountMinor }.coerceAtLeast(1L)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .semantics { contentDescription = "Grafik kombo Pareto 80/20" }
                .pointerInput(entries, selectedKey) {
                    detectTapGestures { offset ->
                        val bw = size.width / entries.size.coerceAtLeast(1)
                        val idx = (offset.x / bw).toInt().coerceIn(0, entries.lastIndex)
                        val key = entries[idx].key
                        onSelect(if (selectedKey == key) null else key)
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val padTop = 12f
            val padBottom = 14f
            val chartH = h - padTop - padBottom
            val bw = w / entries.size

            // 80% dashed threshold
            val y80 = padTop + chartH * 0.2f
            drawLine(
                color = thresholdColor,
                start = Offset(0f, y80),
                end = Offset(w, y80),
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
            )

            val path = Path()
            entries.forEachIndexed { idx, e ->
                val barW = minOf(bw * 0.62f, 120f)
                val left = idx * bw + (bw - barW) / 2f
                val bh = (e.amountMinor.toFloat() / maxAmt.toFloat()) * chartH
                val top = padTop + chartH - bh
                val baseColor = if (e.isVitalFew) vitalColor else otherColor
                val alpha = if (selectedKey != null && selectedKey != e.key) 0.32f else 0.9f
                drawRoundRect(
                    color = baseColor.copy(alpha = alpha),
                    topLeft = Offset(left, top),
                    size = Size(barW, bh.coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                val cx = idx * bw + bw / 2f
                val cy = padTop + chartH * (1f - (e.cumulativeBps / 10000f).coerceIn(0f, 1f))
                if (idx == 0) path.moveTo(cx, cy) else path.lineTo(cx, cy)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 4f, cap = StrokeCap.Round),
            )
            entries.forEachIndexed { idx, e ->
                val cx = idx * bw + bw / 2f
                val cy = padTop + chartH * (1f - (e.cumulativeBps / 10000f).coerceIn(0f, 1f))
                drawCircle(color = lineColor, radius = 5.5f, center = Offset(cx, cy))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            entries.take(5).forEach { e ->
                Text(
                    text = if (hideValues) e.label.take(6) else "${e.label.take(7)} ${bpsPercentLabel(e.cumulativeBps)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (e.isVitalFew) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

data class RunwayPointData(
    val dayIndex: Int,
    val balanceMinor: Long,
    val isCrunch: Boolean,
)

@Composable
fun CashflowRunwayChart(
    points: List<RunwayPointData>,
    minBufferMinor: Long,
    modifier: Modifier = Modifier,
) {
    if (points.size < 2) return
    val semantic = LocalFinanceSemanticColors.current
    val lineColor = MaterialTheme.colorScheme.primary
    val bufferColor = semantic.warning
    val crunchColor = semantic.expense
    val maxV = maxOf(points.maxOf { it.balanceMinor }, minBufferMinor, 1L)
    val minV = minOf(points.minOf { it.balanceMinor }, 0L)
    val span = (maxV - minV).coerceAtLeast(1L).toFloat()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(150.dp)
            .semantics { contentDescription = "Grafik proyeksi arus kas 90 hari" },
    ) {
        val w = size.width
        val h = size.height
        val pad = 10f
        val chartH = h - pad * 2
        val yBuf = pad + (1f - (minBufferMinor - minV) / span) * chartH
        drawLine(
            color = bufferColor,
            start = Offset(0f, yBuf),
            end = Offset(w, yBuf),
            strokeWidth = 2.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
        )
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = (i.toFloat() / (points.size - 1)) * w
            val y = pad + (1f - (p.balanceMinor - minV) / span) * chartH
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            if (p.isCrunch && i % 7 == 0) {
                drawCircle(color = crunchColor, radius = 5f, center = Offset(x, y))
            }
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 4.5f, cap = StrokeCap.Round))
    }
}

data class FanBandData(
    val month: Int,
    val p10Minor: Long,
    val p50Minor: Long,
    val p90Minor: Long,
)

@Composable
fun MonteCarloFanChart(
    bands: List<FanBandData>,
    modifier: Modifier = Modifier,
) {
    if (bands.size < 2) return
    val bandColor: Color = MaterialTheme.colorScheme.primary
    val maxY = bands.maxOf { it.p90Minor }.coerceAtLeast(1L)
    val minY = bands.minOf { it.p10Minor }.coerceAtMost(0L)
    val span = (maxY - minY).coerceAtLeast(1L).toFloat()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(150.dp)
            .semantics { contentDescription = "Pita proyeksi Monte Carlo P10 P50 P90" },
    ) {
        val w = size.width
        val h = size.height
        val pad = 10f
        val chartH = h - pad * 2
        val xOf: (Int) -> Float = { idx -> (idx.toFloat() / (bands.size - 1)) * w }
        val yOf: (Long) -> Float = { v -> pad + (1f - (v - minY) / span) * chartH }

        val area = Path()
        bands.forEachIndexed { idx, b ->
            val x = xOf(idx)
            val y = yOf(b.p90Minor)
            if (idx == 0) area.moveTo(x, y) else area.lineTo(x, y)
        }
        for (idx in bands.lastIndex downTo 0) {
            area.lineTo(xOf(idx), yOf(bands[idx].p10Minor))
        }
        area.close()
        drawPath(path = area, color = bandColor.copy(alpha = 0.18f))

        val mid = Path()
        bands.forEachIndexed { idx, b ->
            val x = xOf(idx)
            val y = yOf(b.p50Minor)
            if (idx == 0) mid.moveTo(x, y) else mid.lineTo(x, y)
        }
        drawPath(path = mid, color = bandColor, style = Stroke(width = 4.5f, cap = StrokeCap.Round))
    }
}
