package id.financeplus.mobile.core.platform

import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PreferencesModelTest {
    @Test
    fun defaultUserPreferences_areSecureAndOfflineSafe() {
        val prefs = UserPreferences()
        assertEquals("", prefs.activeWorkspaceId)
        assertEquals(BrandPalette.EMERALD, prefs.palette)
        assertEquals(ThemeMode.SYSTEM, prefs.themeMode)
        assertFalse(prefs.useDynamicColor)
        assertFalse(prefs.biometricLockEnabled)
        assertFalse(prefs.hideBalances)
    }
}
