package id.financeplus.mobile.core.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class CloudAssistResponse(
    val succeeded: Boolean,
    val extractedText: String,
    val note: String,
)

/**
 * Strictly opt-in (default OFF) BYOK cloud fallback for low-confidence receipts.
 * Enforces PII redaction before egress and falls back gracefully to Tier 1 on any error.
 */
object OptionalCloudLlmClient {
    suspend fun enhanceLowConfidenceText(
        mode: AiProcessingMode,
        endpointUrl: String,
        apiKey: String?,
        redactedText: String,
    ): CloudAssistResponse = withContext(Dispatchers.IO) {
        if (mode != AiProcessingMode.HYBRID_CLOUD_OPT_IN) {
            return@withContext CloudAssistResponse(
                succeeded = false,
                extractedText = redactedText,
                note = "Mode Offline-Only aktif; tetap menggunakan hasil lokal.",
            )
        }
        val cleanUrl = endpointUrl.trim()
        if (apiKey.isNullOrBlank() || (!cleanUrl.startsWith("https://"))) {
            return@withContext CloudAssistResponse(
                succeeded = false,
                extractedText = redactedText,
                note = "BYOK API key atau endpoint HTTPS belum diatur; kembali ke hasil lokal.",
            )
        }
        runCatching {
            val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
            val body = JSONObject().apply {
                put("response_mime_type", "application/json")
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "text",
                            "Normalize Indonesian receipt OCR text (keep exact numbers, key:value lines, no invented totals):\n$redactedText",
                        ),
                    ),
                )
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(body.toString())
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext CloudAssistResponse(
                    succeeded = false,
                    extractedText = redactedText,
                    note = "Cloud fallback tidak tersedia (HTTP $code); tetap memakai hasil lokal.",
                )
            }
            val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val normalized = runCatching {
                JSONObject(responseText).optString("normalized_text", redactedText)
            }.getOrDefault(redactedText).ifBlank { redactedText }
            CloudAssistResponse(
                succeeded = true,
                extractedText = normalized,
                note = "Hasil diperkaya dengan mode hybrid (PII tersamarkan).",
            )
        }.getOrElse {
            CloudAssistResponse(
                succeeded = false,
                extractedText = redactedText,
                note = "Gagal terhubung ke cloud fallback; kembali ke ekstraksi lokal.",
            )
        }
    }
}
