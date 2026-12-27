package id.financeplus.mobile.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {

    @Test
    fun formatRupiahDigits_formatsGroupingWithoutPrefix() {
        assertEquals("", formatRupiahDigits(""))
        assertEquals("0", formatRupiahDigits("0"))
        assertEquals("500", formatRupiahDigits("500"))
        assertEquals("1.500", formatRupiahDigits("1500"))
        assertEquals("1.500.000", formatRupiahDigits("1500000"))
        assertEquals("88.000.000", formatRupiahDigits("0088000000"))
    }

    @Test
    fun parseRupiahDigits_extractsExactLongOrNull() {
        assertNull(parseRupiahDigits(""))
        assertNull(parseRupiahDigits("   "))
        assertEquals(0L, parseRupiahDigits("0"))
        assertEquals(1_500_000L, parseRupiahDigits("Rp 1.500.000"))
        assertEquals(50_000L, parseRupiahDigits("50000"))
    }

    @Test
    fun formatIndonesianPeriod_formatsYearMonthAndKeepsNonIsoLabels() {
        assertEquals("Januari 2026", formatIndonesianPeriod("2026-01"))
        assertEquals("Desember 2026", formatIndonesianPeriod("2026-12"))
        assertEquals("Agustus 2025", formatIndonesianPeriod("2025-08"))
        assertEquals("Minggu Ini", formatIndonesianPeriod("Minggu Ini"))
    }

    @Test
    fun formatIndonesianDate_formatsIsoDatesCleanly() {
        assertEquals("3 Des 2026", formatIndonesianDate("2026-12-03"))
        assertEquals("15 Jan 2026", formatIndonesianDate("2026-01-15"))
        assertEquals("Hari ini", formatIndonesianDate("Hari ini"))
    }

    @Test
    fun rupiahGroupingOffsets_mapMonotonicallyWithoutOutOfBounds() {
        val mapping = computeRupiahGrouping("1500000")
        assertEquals("1.500.000", mapping.grouped)
        // Transformed offsets 0..grouped.length stay within 0..digits.length
        for (t in 0..mapping.grouped.length) {
            val o = mapping.transformedToOriginal(t)
            assertTrue("transformed $t -> $o out of range", o in 0..7)
        }
        // Original offsets 0..digits.length stay within 0..grouped.length and round-trip
        for (o in 0..7) {
            val t = mapping.originalToTransformed(o)
            assertTrue("orig $o -> $t out of range", t in 0..mapping.grouped.length)
            assertEquals(o, mapping.transformedToOriginal(t))
        }
        val empty = computeRupiahGrouping("")
        assertEquals("", empty.grouped)
        assertEquals(0, empty.originalToTransformed(0))
        assertEquals(0, empty.transformedToOriginal(0))
    }

    @Test
    fun formatGroupedAmountInput_handlesEdgeCasesAndCursorSafely() {
        // Empty input
        assertEquals(GroupedAmountState("", "", 0), formatGroupedAmountInput("", 0))
        // Dot insertion threshold 3 -> 4 digits
        assertEquals(GroupedAmountState("1000", "1.000", 5), formatGroupedAmountInput("1000", 4))
        // Cursor inserted in middle before dot
        assertEquals(GroupedAmountState("12345", "12.345", 2), formatGroupedAmountInput("1.2345", 3))
        // Paste with Rp prefix and punctuation
        assertEquals(GroupedAmountState("1500000", "1.500.000", 9), formatGroupedAmountInput("Rp 1.500.000", 12))
        // Non-ASCII digits and letters stripped safely (Arabic-Indic U+0660 ignored)
        assertEquals(GroupedAmountState("50", "50", 2), formatGroupedAmountInput("abc5\u06600", 6))
        // Max 15 digits capped cleanly with safe cursor
        val capped = formatGroupedAmountInput("1234567890123456789", 19)
        assertEquals("123456789012345", capped.rawDigits)
        assertEquals("123.456.789.012.345", capped.groupedText)
        assertEquals(capped.groupedText.length, capped.cursor)
        // Out-of-bounds selectionEnd safely clamped
        assertEquals(GroupedAmountState("50000", "50.000", 0), formatGroupedAmountInput("50000", -5))
        assertEquals(GroupedAmountState("50000", "50.000", 6), formatGroupedAmountInput("50000", 99))
    }
}
