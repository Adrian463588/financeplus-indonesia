package id.financeplus.mobile.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    val topColor = semantic.expense
    val otherColor = MaterialTheme.colorScheme.primary
    val lineColor = MaterialTheme.colorScheme.onSurface
    val thresholdColor = semantic.warning
    val maxAmt = entries.maxOf { it.amountMinor }.coerceAtLeast(1L)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .semantics { contentDescription = "Grafik analisis pengeluaran 80/20" }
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
            val padBottom = 10f
            val chartH = h - padTop - padBottom
            val bw = w / entries.size

            // 80% dashed benchmark line
            val y80 = padTop + chartH * 0.2f
            drawLine(
                color = thresholdColor,
                start = Offset(0f, y80),
                end = Offset(w, y80),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
            )

            val path = Path()
            entries.forEachIndexed { idx, e ->
                val barW = minOf(bw * 0.56f, 96f)
                val left = idx * bw + (bw - barW) / 2f
                val bh = (e.amountMinor.toFloat() / maxAmt.toFloat()) * chartH
                val top = padTop + chartH - bh
                val baseColor = if (e.isVitalFew) topColor else otherColor
                val alpha = if (selectedKey != null && selectedKey != e.key) 0.3f else 0.92f
                drawRoundRect(
                    color = baseColor.copy(alpha = alpha),
                    topLeft = Offset(left, top),
                    size = Size(barW, bh.coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                val cx = idx * bw + bw / 2f
                val cy = padTop + chartH * (1f - (e.cumulativeBps / 10000f).coerceIn(0f, 1f))
                if (idx == 0) path.moveTo(cx, cy) else path.lineTo(cx, cy)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
            entries.forEachIndexed { idx, e ->
                val cx = idx * bw + bw / 2f
                val cy = padTop + chartH * (1f - (e.cumulativeBps / 10000f).coerceIn(0f, 1f))
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(cx, cy))
            }
        }

        // Numbered axis indices — zero label overlap at any font scale
        Row(modifier = Modifier.fillMaxWidth()) {
            entries.forEachIndexed { idx, e ->
                Text(
                    text = "${idx + 1}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selectedKey == e.key) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (e.isVitalFew) topColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Clean vertical ranked legend with horizontal bars
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            entries.forEachIndexed { idx, e ->
                val isSelected = selectedKey == e.key
                val accent = if (e.isVitalFew) topColor else otherColor
                val barFrac = (e.amountMinor.toFloat() / maxAmt.toFloat()).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent)
                        .clickable { onSelect(if (isSelected) null else e.key) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(accent.copy(alpha = 0.14f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = accent,
                            )
                        }
                        Text(
                            text = e.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (hideValues) "Rp •••" else "${formatIdrMinor(e.amountMinor)} · ${bpsPercentLabel(e.cumulativeBps)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!hideValues) {
                        FinanceProgress(progress = barFrac, color = accent, animate = false)
                    }
                }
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
            .height(140.dp)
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
            .height(140.dp)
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
