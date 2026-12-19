package id.financeplus.mobile.core.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure JVM helper to compute a 64-bit difference hash (dHash) from a 9x8 grayscale grid.
 * Returns a 16-character lowercase hexadecimal string suitable for Hamming distance dedup.
 */
fun computeDHashHexFromGrid9x8(luminance: IntArray): String {
    require(luminance.size == 72) { "Expected 9x8 (72) luminance samples" }
    var hash = 0UL
    var bit = 0
    for (y in 0 until 8) {
        val rowOffset = y * 9
        for (x in 0 until 8) {
            if (luminance[rowOffset + x] > luminance[rowOffset + x + 1]) {
                hash = hash or (1UL shl bit)
            }
            bit++
        }
    }
    return hash.toString(16).padStart(16, '0')
}

object ImagePreprocessHelper {
    const val MAX_LONG_EDGE_PX = 1600
    const val MAX_MULTI_SHOT_SEGMENTS = 4
    private const val MAX_STITCHED_HEIGHT_PX = 4800

    fun decodeDownscaledFromUri(
        context: Context,
        uri: Uri,
        maxLongEdge: Int = MAX_LONG_EDGE_PX,
    ): Pair<Bitmap, ByteArray> {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Gagal membaca berkas gambar")
        return decodeDownscaledFromBytes(rawBytes, maxLongEdge)
    }

    fun decodeDownscaledFromBytes(
        bytes: ByteArray,
        maxLongEdge: Int = MAX_LONG_EDGE_PX,
    ): Pair<Bitmap, ByteArray> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) {
            throw IllegalStateException("Format gambar tidak dapat didekode (gunakan PNG/JPEG)")
        }
        val sample = computeInSampleSize(srcW, srcH, maxLongEdge)
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: throw IllegalStateException("Gambar gagal dimuat ke memori")
        val scaled = scaleDownIfNeeded(decoded, maxLongEdge)
        if (scaled !== decoded) decoded.recycle()
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
        return scaled to out.toByteArray()
    }

    fun scaleDownIfNeeded(bitmap: Bitmap, maxLongEdge: Int = MAX_LONG_EDGE_PX): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxLongEdge) return bitmap
        val ratio = maxLongEdge.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun enhanceThermalContrast(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val contrast = 1.45f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix().apply {
            setSaturation(0f)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /**
     * Vertically stitches up to [MAX_MULTI_SHOT_SEGMENTS] long-receipt captures
     * while capping total height to prevent OOM on 4GB RAM devices.
     */
    fun stitchVerticalSegments(segments: List<Bitmap>): Bitmap {
        require(segments.isNotEmpty()) { "Minimal 1 foto struk diperlukan" }
        val limited = segments.take(MAX_MULTI_SHOT_SEGMENTS)
        if (limited.size == 1) return limited.first()
        val targetWidth = limited.minOf { it.width }.coerceAtMost(MAX_LONG_EDGE_PX)
        val resized = limited.map { bmp ->
            if (bmp.width == targetWidth) bmp
            else {
                val h = (bmp.height.toFloat() * (targetWidth.toFloat() / bmp.width.toFloat())).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bmp, targetWidth, h, true)
            }
        }
        val rawTotalH = resized.sumOf { it.height }
        val heightScale = if (rawTotalH > MAX_STITCHED_HEIGHT_PX) {
            MAX_STITCHED_HEIGHT_PX.toFloat() / rawTotalH.toFloat()
        } else 1f
        val finalW = (targetWidth * heightScale).roundToInt().coerceAtLeast(1)
        val finalH = (rawTotalH * heightScale).roundToInt().coerceAtLeast(1)
        val stitched = Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(stitched)
        canvas.drawColor(Color.WHITE)
        var y = 0f
        resized.forEach { bmp ->
            val segH = bmp.height * heightScale
            val dst = android.graphics.RectF(0f, y, finalW.toFloat(), y + segH)
            canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            y += segH
        }
        return stitched
    }

    fun computePerceptualHashHex(bitmap: Bitmap): String {
        val tiny = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        val grid = IntArray(72)
        for (y in 0 until 8) {
            for (x in 0 until 9) {
                val px = tiny.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                grid[y * 9 + x] = (r * 30 + g * 59 + b * 11) / 100
            }
        }
        if (tiny !== bitmap) tiny.recycle()
        return computeDHashHexFromGrid9x8(grid)
    }

    fun computeInSampleSize(srcW: Int, srcH: Int, reqLongEdge: Int): Int {
        var inSample = 1
        var longest = max(srcW, srcH)
        while (longest / (inSample * 2) >= reqLongEdge) {
            inSample *= 2
        }
        return inSample.coerceAtLeast(1)
    }
}
