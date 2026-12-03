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
}
