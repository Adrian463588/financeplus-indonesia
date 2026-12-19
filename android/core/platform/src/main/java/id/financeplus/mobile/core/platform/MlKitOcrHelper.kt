package id.financeplus.mobile.core.platform

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class OcrImageResult(
    val rawText: String,
    val imageBytes: ByteArray,
    val mimeType: String,
    val phashHex: String = "",
    val totalBox: NormalizedRect? = null,
)

object MlKitOcrHelper {
    suspend fun recognizeFromUri(
        context: Context,
        uri: Uri,
        thermalBoost: Boolean = false,
    ): OcrImageResult = withContext(Dispatchers.IO) {
        val (decoded, jpegBytes) = ImagePreprocessHelper.decodeDownscaledFromUri(context, uri)
        val processed = if (thermalBoost) ImagePreprocessHelper.enhanceThermalContrast(decoded) else decoded
        val phash = ImagePreprocessHelper.computePerceptualHashHex(decoded)
        val (text, box) = recognizeBitmapWithBox(processed)
        if (processed !== decoded) processed.recycle()
        OcrImageResult(
            rawText = text,
            imageBytes = jpegBytes,
            mimeType = "image/jpeg",
            phashHex = phash,
            totalBox = box,
        )
    }

    suspend fun recognizeFromUrisStitched(
        context: Context,
        uris: List<Uri>,
        thermalBoost: Boolean = false,
    ): OcrImageResult = withContext(Dispatchers.IO) {
        require(uris.isNotEmpty()) { "Pilih minimal 1 gambar struk" }
        if (uris.size == 1) return@withContext recognizeFromUri(context, uris.first(), thermalBoost)
        val bitmaps = uris.take(ImagePreprocessHelper.MAX_MULTI_SHOT_SEGMENTS)
            .map { ImagePreprocessHelper.decodeDownscaledFromUri(context, it).first }
        val stitched = ImagePreprocessHelper.stitchVerticalSegments(bitmaps)
        val processed = if (thermalBoost) ImagePreprocessHelper.enhanceThermalContrast(stitched) else stitched
        val phash = ImagePreprocessHelper.computePerceptualHashHex(stitched)
        val stream = ByteArrayOutputStream()
        stitched.compress(Bitmap.CompressFormat.JPEG, 84, stream)
        val (text, box) = recognizeBitmapWithBox(processed)
        if (processed !== stitched) processed.recycle()
        bitmaps.forEach { if (it !== stitched) it.recycle() }
        OcrImageResult(
            rawText = text,
            imageBytes = stream.toByteArray(),
            mimeType = "image/jpeg",
            phashHex = phash,
            totalBox = box,
        )
    }

    suspend fun recognizeFromBitmap(bitmap: Bitmap, thermalBoost: Boolean = false): OcrImageResult =
        withContext(Dispatchers.IO) {
            val scaled = ImagePreprocessHelper.scaleDownIfNeeded(bitmap)
            val processed = if (thermalBoost) ImagePreprocessHelper.enhanceThermalContrast(scaled) else scaled
            val phash = ImagePreprocessHelper.computePerceptualHashHex(scaled)
            val stream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 86, stream)
            val (text, box) = recognizeBitmapWithBox(processed)
            if (processed !== scaled) processed.recycle()
            OcrImageResult(
                rawText = text,
                imageBytes = stream.toByteArray(),
                mimeType = "image/jpeg",
                phashHex = phash,
                totalBox = box,
            )
        }

    private suspend fun recognizeBitmapWithBox(bitmap: Bitmap): Pair<String, NormalizedRect?> =
        suspendCancellableCoroutine { cont ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val input = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(input)
                .addOnSuccessListener { result ->
                    recognizer.close()
                    val w = bitmap.width.coerceAtLeast(1).toFloat()
                    val h = bitmap.height.coerceAtLeast(1).toFloat()
                    var detectedBox: NormalizedRect? = null
                    for (block in result.textBlocks) {
                        for (line in block.lines) {
                            val lo = line.text.lowercase()
                            if (lo.contains("total") || lo.contains("bayar") || lo.contains("tagihan")) {
                                val r = line.boundingBox
                                if (r != null) {
                                    detectedBox = NormalizedRect(
                                        left = (r.left / w).coerceIn(0f, 1f),
                                        top = (r.top / h).coerceIn(0f, 1f),
                                        right = (r.right / w).coerceIn(0f, 1f),
                                        bottom = (r.bottom / h).coerceIn(0f, 1f),
                                    )
                                }
                            }
                        }
                    }
                    if (cont.isActive) cont.resume(result.text to detectedBox)
                }
                .addOnFailureListener { exc ->
                    recognizer.close()
                    if (cont.isActive) cont.resumeWithException(exc)
                }
        }
}
