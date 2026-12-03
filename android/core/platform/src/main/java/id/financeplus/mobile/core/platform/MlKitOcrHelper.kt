package id.financeplus.mobile.core.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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

data class OcrImageResult(
    val rawText: String,
    val imageBytes: ByteArray,
    val mimeType: String,
)

object MlKitOcrHelper {
    suspend fun recognizeFromUri(context: Context, uri: Uri): OcrImageResult = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Gagal membaca berkas gambar")
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("Format gambar tidak dapat didekode (gunakan PNG/JPEG)")
        val text = recognizeBitmap(bitmap)
        OcrImageResult(rawText = text, imageBytes = bytes, mimeType = mime)
    }

    suspend fun recognizeFromBitmap(bitmap: Bitmap): OcrImageResult = withContext(Dispatchers.IO) {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
        val text = recognizeBitmap(bitmap)
        OcrImageResult(rawText = text, imageBytes = stream.toByteArray(), mimeType = "image/jpeg")
    }

    private suspend fun recognizeBitmap(bitmap: Bitmap): String =
        suspendCancellableCoroutine { cont ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val input = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(input)
                .addOnSuccessListener { result ->
                    recognizer.close()
                    if (cont.isActive) cont.resume(result.text)
                }
                .addOnFailureListener { exc ->
                    recognizer.close()
                    if (cont.isActive) cont.resumeWithException(exc)
                }
        }
}
