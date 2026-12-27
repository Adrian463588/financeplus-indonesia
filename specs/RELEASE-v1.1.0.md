# FinancePlus Indonesia v1.1.0 · SAF Persistent Vault & Quick Entry Redesign

Rilis **v1.1.0** (`versionCode 9`, `versionName "1.1.0"`) menambahkan **Folder Penyimpanan Otomatis (SAF)** agar seluruh data keuangan, lampiran terenkripsi, dan pengaturan pengguna tetap aman dan dapat dipulihkan setelah **crash** maupun **uninstall/reinstall**, serta memperbaiki *crash* input nominal dan mengganti formulir **Catat Transaksi** menjadi layar penuh berbasis dropdown Material 3.

## Unduh v1.1.0

- **Windows 10/11 x64 NSIS Installer (`.exe`)**: `FinancePlus-Indonesia-1.1.0-Setup-x64.exe` (`15.5 MiB`) · SHA-256: `c8e478bc0a9685838a2aaf62847d5e4534bd5191783639e0f45bb2a64af4a86f`
- **Windows 10/11 x64 Bundel Portabel (`.zip`, berisi `financeplus.exe`)**: `FinancePlus-Indonesia-1.1.0-Windows-x64.zip` (`17.3 MiB`) · SHA-256: `e13f7abbfa1dc8f6dba29c06ba27a868a6d228b8103a10130ef7eeaf4e51c7f6`
- **Android 8.0+ Release APK (`.apk`)**: `FinancePlus-Mobile-1.1.0-Android.apk` (`47.5 MiB`) · SHA-256: `11dddcb77bafbdaa56545829108b0a0b11d37be92ad38d5daaa038c99172d329`
- **Android 8.0+ Debug APK (`.apk`, QA/Uji)**: `FinancePlus-Mobile-1.1.0-Android-Debug.apk` (`54.5 MiB`) · SHA-256: `4d703e7420621a8141480f06a6b71601a3096ada4c8125e86ca7457de0ffae59`
- **Checksum gabungan**: `SHA256SUMS.txt`

## Pembaruan Utama v1.1.0

- **Folder Penyimpanan Otomatis (SAF) — Aman Crash & Reinstall:**
  - Sinkronisasi otomatis (`500 ms` debounce + flush saat `onStop()`) untuk seluruh ruang kerja melalui kontainer terenkripsi `FPBAK1` (WAL-safe `rusqlite::backup`, `PRAGMA integrity_check(1)`, dan *re-wrapping* otomatis ke `AndroidKeyStore` baru saat dipulihkan setelah reinstall).
  - Penulisan atomik dengan nama berkas unik `workspace-<id>-<epochMs>.fplusbak`, verifikasi SHA-256 saat restore, dan pembaruan `financeplus-manifest.json` terakhir agar berkas lama tidak rusak bila crash terjadi.
  - Pilihan **pemulihan otomatis 1 ketuk** (`financeplus-vault.key` acak `SecureRandom`) atau **sandi kustom** (`>= 6` karakter, disimpan terbungkus di `AndroidKeyStore`).
  - Tombol **Pulihkan dari Folder SAF** tersedia langsung di layar awal (`OnboardingScreen`) dan bagian **Folder Penyimpanan Otomatis (SAF)** di `SettingsScreen`.
- **Perbaikan Crash Input Nominal & Redesign Dropdown Catat Transaksi:**
  - `CurrencyAmountField` diperkuat dengan `TextFieldValue` internal (`composition = null`) dan `sanitizeRupiahDigits` / `formatGroupedAmountInput` untuk menghilangkan crash `OffsetMapping`.
  - Formulir `QuickEntrySheet` dipindahkan dari `ModalBottomSheet` ke layar penuh `Scaffold` dengan dropdown Material 3 (`FinanceDropdownField`), tanggal `DatePickerDialog`, validasi inline keterangan kosong, dan tombol `Simpan Transaksi` *sticky*.
- **Windows Desktop (`v1.1.0`):** Build ulang rilis `financeplus.exe`, NSIS installer (`.exe`), bundel portabel (`.zip`), serta pembaruan seluruh 6 screenshot menu desktop (`Windows · Offline · v1.1.0`).

## Ringkasan Verifikasi

- **Rust workspace (`1.1.0`):** `cargo test --workspace` lulus (**25 lulus, 0 gagal, 1 diabaikan**: `local_onnx_reads_pdf_and_raster_images`).
- **Paritas Rust ↔ Web TS:** `node --test web/tests/golden-parity.test.ts` lulus (`0` minor-unit drift).
- **Android (`versionCode 9`, `versionName "1.1.0"`):** `29/29` unit test lulus (termasuk `SafVaultManifestTest` 4/4 dan `FormattersTest` 6/6), `:app:lintDebug` lulus, Release & Debug APK sukses dibangun.
- **Perangkat ADB Fisik (`QSWSEMRKNFZ9LJRC`, `2412DPC0AG`, `1220×2712`):** `adb install -r -d` sukses (`Success`), `FinancePlusLayoutTest` + `FinancePlusComposeTest` lulus **`OK (9 tests)` dalam `20.494s`** (termasuk `QuickEntrySheet` dropdown/nominal/validasi inline serta `SettingsScreen` & `OnboardingScreen` SAF pada `fontScale = 2.0f`), cold start `840 ms`, **0 crash** di `logcat`.
  - *Catatan screenshot mobile:* Samsung `SM-G988B` (`RRCN3008VYE`) & `QSWSEMRKNFZ9LJRC` tidak terpasang saat tahap pembaruan dokumentasi akhir, sehingga 19 screenshot mobile di `docs/screenshots/mobile/` tetap dipertahankan utuh (tidak ada yang dihapus) dan seluruh 6 screenshot desktop diperbarui ke `v1.1.0`.
