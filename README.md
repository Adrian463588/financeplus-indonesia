# FinancePlus Indonesia

**Unduh v0.1.0 · Windows 10/11 x64**

[ZIP portabel](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.1.0/FinancePlus-Indonesia-0.1.0-Windows-x64.zip) · [Installer NSIS](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.1.0/FinancePlus-Indonesia-0.1.0-Setup-x64.exe) · [SHA-256](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.1.0/SHA256SUMS.txt) · [Catatan rilis](https://github.com/Adrian463588/financeplus-indonesia/releases/tag/v0.1.0)

## Overview

FinancePlus Indonesia adalah pratinjau edukasi pembukuan desktop offline. Unggah bukti, periksa hasil ekstraksi, posting jurnal berpasangan, dan baca laporan dari buku besar SQLite. Aplikasi memakai Rust dan Iced native, palet Emerald pastel, dan Bento pada Ringkasan. Layar di bawah berasal dari mode contoh dengan data sintetis.

Ekstrak seluruh ZIP dan buka `financeplus.exe`, atau jalankan installer. Untuk latihan, pilih pintasan **Mode Contoh** atau jalankan `financeplus.exe --demo`. Gunakan data sintetis untuk versi ini. Database dan cadangan belum terenkripsi oleh aplikasi. EXE dan installer belum ditandatangani dengan Authenticode.

## Menu dan cara pakai

### Ringkasan

Pilih tahun dan rentang. Kartu memakai aktivitas periode dan kas akhir periode. Buka antrean dari **Perlu ditinjau** atau periksa angka di **Laporan**.

![Ringkasan keuangan dengan KPI pastel dan antrean verifikasi](docs/screenshots/ringkasan.png)

### Dokumen

Pilih **Impor bukti**. XLSX dan DOCX dibaca langsung. PDF, PNG, dan JPEG memakai OCR lokal. Cocokkan pemasok, nomor, tanggal, dan total dengan bukti asli. Simpan verifikasi sebelum membuat jurnal. Format unggahan tersedia di [template Excel, Word, dan PDF](templates/README.md).

![Antrean bukti, teks hasil ekstraksi dan formulir verifikasi](docs/screenshots/dokumen.png)

### Akuntansi

Pilih **Jurnal baru** atau mulai dari bukti yang sudah diverifikasi. Isi akun debit dan kredit, tinjau jumlah, lalu posting. Buka daftar jurnal untuk melihat bukti terkait atau membuat jurnal pembalik.

![Daftar jurnal yang diposting pada entitas contoh](docs/screenshots/akuntansi.png)

### Laporan

Pilih bulan, kuartal, atau tahun. Tinjau posisi keuangan, laba rugi, dan neraca saldo. Ekspor PDF, XLSX, atau CSV. Nominal dalam XLSX disimpan sebagai teks desimal untuk menjaga presisi.

![Laporan posisi keuangan, laba rugi, neraca saldo dan tombol ekspor](docs/screenshots/laporan.png)

### Audit

Lihat aktivitas impor, verifikasi, posting, pembalik dan penguncian. Pilih **Periksa rantai hash** untuk menguji konsistensi log lokal.

![Jejak aktivitas pembukuan dengan tanggal dan hash](docs/screenshots/audit.png)

### Pengaturan

Atur nama entitas dan tema. Tinjau tanggal sebelum mengunci periode. Buat cadangan atau pilih file cadangan untuk dipulihkan sebagai salinan kerja pada sesi tersebut.

![Pengaturan entitas, periode, dan cadangan](docs/screenshots/pengaturan.png)

## Alur pengguna

```mermaid
flowchart TD
    A[Pilih atau buat pembukuan] --> B{Sumber transaksi}
    B -->|Berkas| C[Impor XLSX DOCX PDF JPG atau PNG]
    C --> D[Ekstraksi lokal dan checksum bukti]
    D --> E[Verifikasi pemasok nomor tanggal dan nominal]
    E --> F[Isi akun debit dan kredit]
    B -->|Jurnal manual| F
    F --> G{Jurnal berimbang dan periode terbuka?}
    G -->|Perlu koreksi| F
    G -->|Konfirmasi posting| H[(Posting dan audit di SQLite)]
    H --> I[Ringkasan dan laporan]
    H --> J[Cadangan terverifikasi]
    H --> K[Koreksi melalui jurnal pembalik]
```

## Entity relationship diagram

```mermaid
erDiagram
    DOCUMENT |o--o| JOURNAL : "bukti transaksi"
    JOURNAL ||--|{ POSTING : "baris debit kredit"
    ACCOUNT ||--o{ POSTING : "akun buku besar"
    JOURNAL |o--o| JOURNAL : "membalik"
    AUDIT_EVENT |o--o| AUDIT_EVENT : "hash sebelumnya"
    DOCUMENT {
        integer id PK
        string sha256 UK
        string kind
        blob original
        boolean reviewed
    }
    JOURNAL {
        integer id PK
        integer document_id FK
        integer reversal_of FK
        string business_date
        string request_key UK
    }
    POSTING {
        integer journal_id PK,FK
        integer line_no PK
        string account_code FK
        integer debit
        integer credit
    }
    ACCOUNT {
        string code PK
        string name
        string kind
    }
    AUDIT_EVENT {
        integer seq PK
        string action
        string previous_hash
        string hash UK
    }
```

## Pengembangan dan status

Gunakan Rust dengan target MSVC Windows x64 serta Visual Studio C++ Build Tools. Jalankan `cargo test --locked` dan `cargo run --locked -- --demo`. Model OCR tersedia di bundel Windows. Skrip paket memakai NSIS lokal. Output versi disimpan di `output/v<versi>/`.

CI memakai satu job Windows dengan hak akses baca. Job memeriksa format, Clippy, tes, RustSec, dan secret scan. Lingkup pratinjau dan gate Sprint 00–11 ditelusuri dalam [verifikasi](specs/VERIFICATION.md). Lihat juga [panduan](PANDUAN.md), [desain](DESIGN.md), [arsitektur target](ARCHITECTURE.md), [roadmap](ROADMAP.md), dan [batas regulasi](COMPLIANCE.md).

## FinancePlus Mobile (Android + Shared Rust Core)

Pendamping Android offline-first (`android/`) yang berbagi domain akuntansi Rust (`crates/finance-core` + `crates/finance-ffi` via UniFFI & `cargo-ndk`):

- **Mode Pribadi (Mandiri Offline):** dompet tunai/bank/e-wallet/kartu kredit, entri cepat berpasangan, split kategori, transfer tanpa menggandakan pemasukan/beban, anggaran bulanan, target tabungan, pengingat tagihan manual, OCR struk lokal (CameraX + ML Kit on-device + tinjauan manusia), laporan harian–tahunan, ekspor PDF/CSV/terenkripsi `.fplus`, serta cadangan & pemulihan terenkripsi `.fplusbak` (Argon2id + ChaCha20-Poly1305).
- **Mode Perusahaan (Companion Cabang):** pencatatan biaya/reimbursement/draf faktur cabang, hitung kas harian POS dengan pelacakan selisih (*variance*), stok opname, brankas bukti terenkripsi, dan pertukaran berkas offline `.fplus` (bertanda tangan Ed25519 + AEAD) terhubung langsung ke panel **Pertukaran Mobile (.fplus)** di menu **Pengaturan** aplikasi desktop Windows (`src/mobile_exchange.rs`).
- **Build & Uji:**
  - Rust workspace: `cargo test --workspace --locked` dan `cargo clippy --workspace --all-targets --locked -- -D warnings`
  - Android JNI & UniFFI: `powershell -ExecutionPolicy Bypass -File scripts/build-android-rust.ps1` (target `arm64-v8a` & `x86_64`, 16 KB ELF alignment)
  - Android Gradle: `cd android; .\gradlew.bat :core:platform:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` (`:app:connectedDebugAndroidTest` untuk UI test Compose offline)
  - Dokumentasi & bukti verifikasi: [Panduan Pengguna Mobile](docs/MOBILE_USER_GUIDE.md), [specs/mobile/spec.md](specs/mobile/spec.md), dan [specs/mobile/VERIFICATION.md](specs/mobile/VERIFICATION.md).

## Author

Dibuat oleh [Adrian463588](https://github.com/Adrian463588).
