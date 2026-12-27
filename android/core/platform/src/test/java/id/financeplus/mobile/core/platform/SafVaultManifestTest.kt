package id.financeplus.mobile.core.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SafVaultManifestTest {

    @Test
    fun encodeAndDecode_roundTripsAllFieldsAndEscapedIndonesianStrings() {
        val original = SafVaultManifest(
            schemaVersion = 1,
            updatedAtEpochMs = 1_765_432_109_876L,
            passphraseProtected = true,
            activeWorkspaceId = "pribadi-01",
            workspaces = listOf(
                SafWorkspaceRecord(
                    id = "pribadi-01",
                    name = "Keuangan \"Rumah\" \\ 2026\nUtama",
                    mode = "personal",
                    backupFile = "workspace-pribadi-01-1765432109876.fplusbak",
                    sha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                ),
                SafWorkspaceRecord(
                    id = "perusahaan-02",
                    name = "Toko Maju — Cabang\tBandung",
                    mode = "business",
                    backupFile = "workspace-perusahaan-02-1765432109876.fplusbak",
                    sha256 = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210",
                ),
            ),
            preferences = SafPreferencesSnapshot(
                palette = "OCEAN",
                themeMode = "DARK",
                useDynamicColor = true,
                hideBalances = true,
                aiProcessingMode = "HYBRID_CLOUD_OPT_IN",
                piiRedactionEnabled = false,
                receiptRetentionDays = 365,
                cloudEndpointUrl = "https://example.id/v1/parse?mode=fast",
                showOpportunityCostNudges = false,
            ),
        )

        val encoded = encodeSafManifest(original)
        val decoded = decodeSafManifest(encoded)
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun decode_rejectsMalformedOrUnsupportedSchema() {
        assertNull(decodeSafManifest("{not valid json"))
        assertNull(decodeSafManifest("{\"schemaVersion\":1,\"updatedAtEpochMs\":1"))
        val unsupported = """
            {
              "schemaVersion": 99,
              "updatedAtEpochMs": 100,
              "passphraseProtected": false,
              "activeWorkspaceId": "a",
              "workspaces": [],
              "preferences": {}
            }
        """.trimIndent()
        assertNull(decodeSafManifest(unsupported))
    }

    @Test
    fun computeSha256Hex_matchesKnownDigest() {
        val digest = computeSha256Hex("financeplus-saf".toByteArray(Charsets.UTF_8))
        assertEquals(64, digest.length)
        assertEquals(digest, computeSha256Hex("financeplus-saf".toByteArray(Charsets.UTF_8)))
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            computeSha256Hex("abc".toByteArray(Charsets.UTF_8)),
        )
    }

    @Test
    fun findStaleBackupFileNames_onlyPrunesUnreferencedWorkspaceBackups() {
        val manifest = SafVaultManifest(
            schemaVersion = 1,
            updatedAtEpochMs = 2000L,
            passphraseProtected = false,
            activeWorkspaceId = "pribadi-1",
            workspaces = listOf(
                SafWorkspaceRecord(
                    id = "pribadi-1",
                    name = "Pribadi",
                    mode = "personal",
                    backupFile = "workspace-pribadi-1-2000.fplusbak",
                    sha256 = "a".repeat(64),
                ),
            ),
            preferences = SafPreferencesSnapshot.fromPrefs(UserPreferences()),
        )
        val existing = listOf(
            "financeplus-manifest.json",
            "financeplus-vault.key",
            "workspace-pribadi-1-2000.fplusbak",
            "workspace-pribadi-1-1000.fplusbak",
            "workspace-perusahaan-9-1500.fplusbak",
            "catatan-pribadi-lain.txt",
            "backup-manual.fplusbak",
        )

        val stale = findStaleBackupFileNames(existing, manifest)
        assertEquals(
            listOf(
                "workspace-perusahaan-9-1500.fplusbak",
                "workspace-pribadi-1-1000.fplusbak",
            ),
            stale,
        )
    }
}
