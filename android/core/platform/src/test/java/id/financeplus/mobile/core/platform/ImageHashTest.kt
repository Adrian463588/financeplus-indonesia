package id.financeplus.mobile.core.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ImageHashTest {
    @Test
    fun computeDHashHexFromGrid9x8_isDeterministicAndSensitiveToGradientFlip() {
        val descending = IntArray(72) { idx -> 255 - (idx % 9) * 20 }
        val ascending = IntArray(72) { idx -> (idx % 9) * 20 }
        val hDesc = computeDHashHexFromGrid9x8(descending)
        val hAsc = computeDHashHexFromGrid9x8(ascending)
        assertEquals(16, hDesc.length)
        assertEquals("ffffffffffffffff", hDesc)
        assertEquals("0000000000000000", hAsc)
        assertNotEquals(hDesc, hAsc)
    }

    @Test
    fun computeInSampleSize_capsLargeCameraPhotosAt1600px() {
        assertEquals(1, ImagePreprocessHelper.computeInSampleSize(1200, 900, 1600))
        assertEquals(2, ImagePreprocessHelper.computeInSampleSize(4000, 3000, 1600))
        assertEquals(4, ImagePreprocessHelper.computeInSampleSize(8000, 6000, 1600))
    }
}
