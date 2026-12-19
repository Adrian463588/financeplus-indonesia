package id.financeplus.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinancePlusComposeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun offlinePersonalAndBusinessEndToEndFlow() {
        composeRule.waitUntil(timeoutMillis = 30_000) {
            runCatching {
                composeRule.onAllNodesWithText("Mulai mencatat").fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithText("Total Kas & Rekening").fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithText("Operasional Perusahaan").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }

        // Handle pre-existing Business workspace if re-run on non-wiped device
        if (composeRule.onAllNodesWithText("Operasional Perusahaan").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithContentDescription("Pengaturan").performClick()
            composeRule.onNodeWithText("+ Tambah Ruang Kerja").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText("Pribadi").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Pribadi").performClick()
        }

        // 1. Personal onboarding if fresh install or switched from Business
        if (composeRule.onAllNodesWithText("Mulai mencatat").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Saldo awal (opsional)").performScrollTo().performTextInput("1000000")
            composeRule.onNodeWithText("Saldo awal (opsional)").performImeAction()
            composeRule.onNodeWithText("Mulai").assertIsDisplayed().performClick()
        }

        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText("Total Kas & Rekening").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Total Kas & Rekening").assertIsDisplayed()

        // 2. Quick Entry validation guard + expense Rp 50.000
        composeRule.onNodeWithText("Catat Transaksi").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Simpan Transaksi").fetchSemanticsNodes().isNotEmpty()
        }
        // Sticky save CTA visible without scrolling
        composeRule.onNodeWithText("Simpan Transaksi").assertIsDisplayed()
        composeRule.onNodeWithText("Nominal").performScrollTo().performTextInput("50000")

        // Submitting without Keterangan must preserve sheet + typed nominal and show inline error
        composeRule.onNodeWithText("Simpan Transaksi").performClick()
        composeRule.onNodeWithText("Keterangan transaksi wajib diisi.").assertIsDisplayed()
        composeRule.onNode(hasText("50.000", substring = true) and hasSetTextAction()).assertExists()

        composeRule.onNodeWithText("Keterangan").performScrollTo().performTextInput("Makan siang uji")
        composeRule.onNodeWithText("Keterangan").performImeAction()
        composeRule.onNodeWithText("Simpan Transaksi").performClick()

        // 3. Verify transaction, budget, and report tabs with concise labels
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("Simpan Transaksi").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithText("Menyimpan…").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText("Catatan").performClick()
        val entryRow = hasText("Makan siang uji") and androidx.compose.ui.test.hasSetTextAction().not()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(entryRow).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(entryRow).onFirst().assertIsDisplayed().assertTextContains("- Rp 50.000")
        composeRule.onAllNodes(entryRow).onFirst().assertTextContains("Tercatat", substring = true)
        composeRule.onNodeWithText("posted").assertDoesNotExist()

        composeRule.onNodeWithText("Beranda").performClick()
        composeRule.onNodeWithContentDescription("Dompet & Rekening").performClick()
        composeRule.onNodeWithText("Kekayaan Bersih").assertIsDisplayed()
        composeRule.onNodeWithText("Kas & Bank").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Kembali").performClick()

        composeRule.onNodeWithText("Anggaran").performClick()
        composeRule.onNodeWithText("Anggaran Bulanan").assertIsDisplayed()

        composeRule.onNodeWithText("Laporan").performClick()
        composeRule.onNodeWithText("Laporan Keuangan").assertIsDisplayed()
        composeRule.onNodeWithText("Catat Transaksi").assertDoesNotExist()
        composeRule.onNodeWithText("Tahunan").performScrollTo().performClick().assertIsSelected()
        composeRule.onNodeWithText("Arus Bersih").assertIsDisplayed()

        // 4. Switch via Settings -> New Business Workspace -> POS Cash Count
        composeRule.onNodeWithText("Beranda").performClick()
        composeRule.onNodeWithContentDescription("Pengaturan").performClick()
        composeRule.onNodeWithText("+ Tambah Ruang Kerja").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Perusahaan").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Perusahaan").performClick()
        composeRule.onNodeWithText("Mulai").assertIsDisplayed().performClick()

        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText("Aksi Cepat Cabang").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Impor file .fplus").performScrollTo().performClick()
        composeRule.onNodeWithText("Kata sandi paket (min. 6 karakter)").assertIsDisplayed()
        composeRule.onNodeWithText("Batal").performClick()
        composeRule.onNodeWithText("Dokumen").performClick()
        composeRule.onNodeWithText("Belum ada dokumen").assertIsDisplayed()
        composeRule.onNodeWithText("Ambil foto").assertIsDisplayed()
        composeRule.onNodeWithText("Beranda").performClick()
        composeRule.onNodeWithText("Kas Harian POS").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Simpan Hitungan").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Selisih:", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Simpan Hitungan").performClick()

        composeRule.onNodeWithText("Aktivitas").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Kas POS PUSAT", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
