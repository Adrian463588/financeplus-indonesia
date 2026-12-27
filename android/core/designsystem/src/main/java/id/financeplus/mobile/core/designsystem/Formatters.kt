package id.financeplus.mobile.core.designsystem

import java.math.BigInteger

private val INDONESIAN_MONTHS_FULL = arrayOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni",
    "Juli", "Agustus", "September", "Oktober", "November", "Desember",
)

private val INDONESIAN_MONTHS_SHORT = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
)

fun formatIdrMinor(minor: Long): String = formatIdrDigits(minor.toString())

fun formatIdrMinor(minor: BigInteger): String = formatIdrDigits(minor.toString())

private fun formatIdrDigits(signedDigits: String): String {
    val prefix = if (signedDigits.startsWith('-')) "-Rp " else "Rp "
    return prefix + groupThousandsDigits(signedDigits.removePrefix("-"))
}

fun sanitizeRupiahDigits(input: String, maxDigits: Int = 15): String {
    if (input.isEmpty() || maxDigits <= 0) return ""
    val sb = StringBuilder(input.length.coerceAtMost(maxDigits))
    for (ch in input) {
        if (ch in '0'..'9') {
            sb.append(ch)
            if (sb.length >= maxDigits) break
        }
    }
    return sb.toString()
}

data class GroupedAmountState(
    val rawDigits: String,
    val groupedText: String,
    val cursor: Int,
)

/**
 * Formats ASCII digits with dot separators and keeps the cursor aligned by digit count
 * without relying on VisualTransformation OffsetMapping inside soft keyboards.
 */
fun formatGroupedAmountInput(
    text: String,
    selectionEnd: Int,
    maxDigits: Int = 15,
): GroupedAmountState {
    val safeEnd = selectionEnd.coerceIn(0, text.length)
    var digitsBeforeCursor = 0
    for (i in 0 until safeEnd) {
        if (text[i] in '0'..'9') digitsBeforeCursor++
    }
    val raw = sanitizeRupiahDigits(text, maxDigits)
    if (raw.isEmpty()) {
        return GroupedAmountState(rawDigits = "", groupedText = "", cursor = 0)
    }
    val grouped = groupThousandsDigits(raw)
    val targetDigits = digitsBeforeCursor.coerceIn(0, raw.length)
    var cursor = 0
    var seenDigits = 0
    while (cursor < grouped.length && seenDigits < targetDigits) {
        if (grouped[cursor] in '0'..'9') seenDigits++
        cursor++
    }
    return GroupedAmountState(
        rawDigits = raw,
        groupedText = grouped,
        cursor = cursor.coerceIn(0, grouped.length),
    )
}

fun formatRupiahDigits(rawDigits: String): String {
    val clean = sanitizeRupiahDigits(rawDigits, maxDigits = Int.MAX_VALUE)
    if (clean.isEmpty()) return ""
    val normalized = clean.trimStart('0').ifEmpty { "0" }
    return groupThousandsDigits(normalized)
}

fun parseRupiahDigits(input: String): Long? {
    val clean = sanitizeRupiahDigits(input, maxDigits = 18)
    if (clean.isEmpty()) return null
    return clean.toLongOrNull()
}

fun formatIndonesianPeriod(ymOrLabel: String): String {
    val parts = ymOrLabel.trim().split('-')
    if (parts.size != 2) return ymOrLabel
    val year = parts[0].toIntOrNull() ?: return ymOrLabel
    val month = parts[1].toIntOrNull() ?: return ymOrLabel
    if (month !in 1..12) return ymOrLabel
    return "${INDONESIAN_MONTHS_FULL[month - 1]} $year"
}

fun formatIndonesianDate(isoDate: String): String {
    val parts = isoDate.trim().split('-')
    if (parts.size != 3) return isoDate
    val year = parts[0].toIntOrNull() ?: return isoDate
    val month = parts[1].toIntOrNull() ?: return isoDate
    val day = parts[2].toIntOrNull() ?: return isoDate
    if (month !in 1..12 || day !in 1..31) return isoDate
    return "$day ${INDONESIAN_MONTHS_SHORT[month - 1]} $year"
}

class RupiahGroupingMapping internal constructor(
    val grouped: String,
    private val origToTrans: IntArray,
    private val transToOrig: IntArray,
) {
    fun originalToTransformed(offset: Int): Int =
        origToTrans[offset.coerceIn(0, origToTrans.lastIndex)]

    fun transformedToOriginal(offset: Int): Int =
        transToOrig[offset.coerceIn(0, transToOrig.lastIndex)]
}

fun computeRupiahGrouping(rawDigits: String): RupiahGroupingMapping {
    val n = rawDigits.length
    if (n == 0) {
        return RupiahGroupingMapping("", intArrayOf(0), intArrayOf(0))
    }
    val out = StringBuilder(n + (n - 1) / 3)
    val origToTrans = IntArray(n + 1)
    for (i in 0 until n) {
        origToTrans[i] = out.length
        out.append(rawDigits[i])
        val remaining = n - 1 - i
        if (remaining > 0 && remaining % 3 == 0) {
            out.append('.')
        }
    }
    origToTrans[n] = out.length

    val grouped = out.toString()
    val transToOrig = IntArray(grouped.length + 1)
    var digitCount = 0
    for (t in grouped.indices) {
        transToOrig[t] = digitCount
        if (grouped[t].isDigit()) {
            digitCount++
        }
    }
    transToOrig[grouped.length] = digitCount

    return RupiahGroupingMapping(grouped, origToTrans, transToOrig)
}

private fun groupThousandsDigits(digits: String): String {
    if (digits.length <= 3) return digits
    val sb = StringBuilder(digits.length + (digits.length - 1) / 3)
    for (i in digits.indices) {
        sb.append(digits[i])
        val remaining = digits.length - 1 - i
        if (remaining > 0 && remaining % 3 == 0) {
            sb.append('.')
        }
    }
    return sb.toString()
}
