package id.financeplus.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
            composeRule.onAllNodesWithText("Mulai mencatat").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Total Kas & Rekening").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Operasional Perusahaan").fetchSemanticsNodes().isNotEmpty()
        }

        // Handle pre-existing Business workspace if re-run on non-wiped device
        if (composeRule.onAllNodesWithText("Operasional Perusahaan").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithContentDescription("Pengaturan").performClick()
            composeRule.onNodeWithText("Tambah Ruang Kerja Baru").performScrollTo().performClick()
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
        composeRule.onNodeWithContentDescription("Catat transaksi").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Simpan Transaksi").fetchSemanticsNodes().isNotEmpty()
        }
        // Sticky save CTA visible without scrolling
        composeRule.onNodeWithText("Simpan Transaksi").assertIsDisplayed()
        composeRule.onNodeWithText("Nominal").performScrollTo().performTextInput("50000")

        // Submitting without Keterangan must preserve sheet + typed nominal and show inline error
        composeRule.onNodeWithText("Simpan Transaksi").performClick()
        composeRule.onNodeWithText("Keterangan transaksi wajib diisi.").assertIsDisplayed()
        composeRule.onNodeWithText("50.000", substring = true).assertExists()

        composeRule.onNodeWithText("Keterangan").performScrollTo().performTextInput("Makan siang uji")
        composeRule.onNodeWithText("Keterangan").performImeAction()
        composeRule.onNodeWithText("Simpan Transaksi").performClick()

        // 3. Verify transaction, budget, and report tabs with concise labels
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Simpan Transaksi").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText("Catatan").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Makan siang uji").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Makan siang uji").assertIsDisplayed()

        composeRule.onNodeWithText("Anggaran").performClick()
        composeRule.onNodeWithText("Anggaran Bulanan").assertIsDisplayed()

        composeRule.onNodeWithText("Laporan").performClick()
        composeRule.onNodeWithText("Laporan Keuangan").assertIsDisplayed()

        // 4. Switch via Settings -> New Business Workspace -> POS Cash Count
        composeRule.onNodeWithText("Beranda").performClick()
        composeRule.onNodeWithContentDescription("Pengaturan").performClick()
        composeRule.onNodeWithText("Tambah Ruang Kerja Baru").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Perusahaan").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Perusahaan").performClick()
        composeRule.onNodeWithText("Mulai").assertIsDisplayed().performClick()

        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText("Aksi Cepat Cabang").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Kas Harian POS").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Simpan Hitungan").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Selisih (Variance)", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Simpan Hitungan").performClick()

        composeRule.onNodeWithText("Aktivitas").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Kas POS PUSAT", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
