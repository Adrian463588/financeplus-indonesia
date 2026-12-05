package id.financeplus.mobile.core.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class AppPreferencesTest {
    @Test
    fun encodeAndDecodeWorkspaceDirectory_preservesSpecialCharactersAndOrder() {
        val entries = listOf(
            KnownWorkspace("pribadi-1234", "Keuangan | Pribadi, 2026", "personal"),
            KnownWorkspace("perusahaan-abcd", "Toko Maju & Co.", "business"),
        )
        val encoded = encodeWorkspaceDirectory(entries)
        val decoded = decodeWorkspaceDirectory(rawMeta = encoded, legacyCsv = null)
        assertEquals(entries, decoded)
    }

    @Test
    fun decodeWorkspaceDirectory_migratesLegacyCsvWithFriendlyFallbackNames() {
        val decoded = decodeWorkspaceDirectory(
            rawMeta = null,
            legacyCsv = "pribadi-14ad0afa,perusahaan-061b40b1",
        )
        assertEquals(
            listOf(
                KnownWorkspace("pribadi-14ad0afa", "Keuangan Pribadi", "personal"),
                KnownWorkspace("perusahaan-061b40b1", "Operasional Perusahaan", "business"),
            ),
            decoded,
        )
    }

    @Test
    fun upsertWorkspaceEntry_updatesExistingEntryWithoutDuplicating() {
        val initial = listOf(
            KnownWorkspace("pribadi-1", "Keuangan Pribadi", "personal"),
            KnownWorkspace("perusahaan-1", "Cabang Pusat", "business"),
        )
        val updated = upsertWorkspaceEntry(
            directory = initial,
            entry = KnownWorkspace("pribadi-1", "Dompet Keluarga", "personal"),
        )
        assertEquals(
            listOf(
                KnownWorkspace("pribadi-1", "Dompet Keluarga", "personal"),
                KnownWorkspace("perusahaan-1", "Cabang Pusat", "business"),
            ),
            updated,
        )
    }

    @Test
    fun removeWorkspaceEntry_dropsOnlyMatchingId() {
        val initial = listOf(
            KnownWorkspace("pribadi-1", "Dompet Keluarga", "personal"),
            KnownWorkspace("perusahaan-1", "Cabang Pusat", "business"),
        )
        val remaining = removeWorkspaceEntry(initial, "pribadi-1")
        assertEquals(listOf(KnownWorkspace("perusahaan-1", "Cabang Pusat", "business")), remaining)
    }

    @Test
    fun workspaceModeLabel_mapsKnownModes() {
        assertEquals("Pribadi", workspaceModeLabel("personal"))
        assertEquals("Perusahaan", workspaceModeLabel("business"))
    }
}
