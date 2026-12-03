# FinancePlus Indonesia v0.2.0 · Desktop Windows & Companion Android

## Unduh v0.2.0

### Windows 10/11 x64 (`.exe` / `.zip`)
- [Installer Setup (.exe)](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/FinancePlus-Indonesia-0.2.0-Setup-x64.exe) (`15.4 MiB`) — Instalasi per pengguna; buka pintasan **Mode Contoh** dari Start Menu untuk mencoba data sintetis.
- [ZIP Portabel (.zip)](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/FinancePlus-Indonesia-0.2.0-Windows-x64.zip) (`17.2 MiB`) — Ekstrak semua isi lalu jalankan `financeplus.exe` (termasuk model OCR lokal & contoh template).

### Android 8.0+ (`arm64-v8a` & `x86_64`)
- [Android APK (.apk)](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/FinancePlus-Mobile-0.2.0-Android.apk) (`45.0 MiB`) — Aplikasi pendamping offline (`FinancePlus Mobile`) dengan Rust core bersama (`finance-core` + `finance-ffi`).

### Integritas Berkas
- [SHA256SUMS.txt](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/SHA256SUMS.txt)

## Pembaruan Utama v0.2.0
- **Desktop Windows (`.exe`):** Panel **Pertukaran Mobile (.fplus)** di menu **Pengaturan** untuk mengekspor referensi entitas/COA ke Android dan meninjau/menyetujui capture cabang sebelum diposting ke buku besar desktop.
- **Mobile Android (`.apk`):**
  - Redesign **Professional Minimalist Fintech Design** dengan palet Light/Dark WCAG 2.2 AA, format Rupiah otomatis (`CurrencyAmountField`), adaptive `NavigationSuiteScaffold` (`Beranda`, `Catatan`, `Anggaran`, `Laporan`), dan perbaikan penuh `QuickEntrySheet` (`skipPartiallyExpanded`, sticky footer `imePadding()`, validasi mempertahankan input).
  - Pemecahan modul penyimpanan `crates/finance-core/src/storage/` dan enkripsi kunci tanda tangan perangkat (`device_identity.signing_secret_hex`) saat diam dengan ChaCha20-Poly1305 AEAD (`enc:`).

## Catatan Rilis
Gunakan data sintetis untuk pratinjau. Installer `.exe` belum ditandatangani Authenticode dan APK `.apk` ditandatangani kunci debug/pratinjau lokal. Lihat bukti verifikasi lengkap pada [specs/mobile/VERIFICATION.md](specs/mobile/VERIFICATION.md) dan [VALIDATION_REPORT.md](specs/mobile/changes/android-professional-redesign-rust-hardening/VALIDATION_REPORT.md).
