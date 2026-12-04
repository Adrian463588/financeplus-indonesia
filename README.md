# FinancePlus Indonesia

**Pembukuan offline untuk Windows dan Android**

---

## Unduh dan pasang

Pilih paket sesuai perangkat Anda. [Rilis Android v0.2.1](https://github.com/Adrian463588/financeplus-indonesia/releases/tag/v0.2.1) · [Rilis Windows v0.2.0](https://github.com/Adrian463588/financeplus-indonesia/releases/tag/v0.2.0)

| Platform | Berkas Unduhan | Ukuran | Cara Menggunakan |
|---|---|---|---|
| **Windows 10/11 x64** *(Installer)* | [FinancePlus-Indonesia-0.2.0-Setup-x64.exe](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/FinancePlus-Indonesia-0.2.0-Setup-x64.exe) | `15.4 MiB` | Jalankan `.exe` untuk instalasi per pengguna (tidak memerlukan hak admin). Buka pintasan **Mode Contoh** dari Start Menu untuk mencoba data sintetis. |
| **Windows 10/11 x64** *(Portabel)* | [FinancePlus-Indonesia-0.2.0-Windows-x64.zip](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/FinancePlus-Indonesia-0.2.0-Windows-x64.zip) | `17.2 MiB` | Ekstrak seluruh arsip ZIP ke satu folder, lalu jalankan `financeplus.exe` (atau `financeplus.exe --demo` lewat terminal). |
| **Android 8.0+** *(`arm64-v8a` / `x86_64`)* | [FinancePlus-Mobile-0.2.1-Android.apk](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.1/FinancePlus-Mobile-0.2.1-Android.apk) | `≈45 MiB` | Buka APK dari pengelola berkas. Izinkan pemasangan dari sumber tersebut bila diminta Android. |
| **SHA-256** | [Android v0.2.1](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.1/SHA256SUMS.txt) · [Windows v0.2.0](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/SHA256SUMS.txt) | | Cocokkan hash unduhan dengan `Get-FileHash` atau `sha256sum`. |

> [!NOTE]
> APK Android memakai kunci pratinjau. EXE dan installer Windows belum memakai Authenticode. SQLite Android berada di sandbox aplikasi. Kunci tanda tangan perangkat, lampiran bukti, berkas pertukaran `.fplus`, dan cadangan `.fplusbak` memakai proteksi terpisah sesuai jenis berkasnya. Database Windows pada rilis ini belum terenkripsi penuh.

---

## Ringkasan Ekosistem

FinancePlus Indonesia menggabungkan **aplikasi pembukuan desktop Windows (`financeplus.exe`)** berbasis Rust + Iced native dengan **aplikasi mobile Android (`FinancePlus Mobile .apk`)** berbasis Jetpack Compose yang berbagi domain akuntansi inti (`crates/finance-core` & `crates/finance-ffi` lewat UniFFI):

- **Desktop Windows (`.exe`):** Impor bukti XLSX/DOCX/PDF/gambar dengan OCR lokal `ocrs`, verifikasi bukti, posting jurnal berpasangan, koreksi pembalik, penguncian periode, ekspor laporan PDF/XLSX/CSV, pemeriksaan rantai hash audit, dan panel **Pertukaran Mobile (`.fplus`)**.
- **Mobile Android (`.apk`):** Mendukung **Mode Pribadi** (dompet, catat transaksi cepat & split kategori, anggaran bulanan, tabungan, pengingat tagihan, laporan harian–tahunan, PDF/CSV, cadangan terenkripsi `.fplusbak`) serta **Mode Perusahaan** (capture cabang, tutup kasir POS + variance, stok opname, brankas bukti OCR ML Kit, dan pertukaran `.fplus` terenkripsi AEAD & bertanda tangan Ed25519 ke desktop).

---

## Menu & Screenshot — Desktop Windows (`financeplus.exe`)

### 1. Ringkasan (`F1`)
Pilih tahun buku dan rentang waktu (`Tahunan`, `Kuartalan`, `Bulanan`). Menampilkan KPI `Pendapatan`, `Laba periode`, `Kas & bank per akhir periode`, `Beban dan HPP`, grafik ringkas, serta antrean **Perlu ditinjau**.

![Menu Ringkasan Desktop Windows](docs/screenshots/ringkasan.png)

### 2. Dokumen (`F2`)
Klik **Impor bukti** untuk membaca XLSX dan DOCX secara langsung atau memindai PDF/PNG/JPEG dengan OCR lokal. Cocokkan pemasok, nomor bukti, tanggal, dan nominal sebelum klik **Simpan verifikasi**. Format contoh tersedia di [template Excel, Word, dan PDF](templates/README.md).

![Menu Dokumen Desktop Windows](docs/screenshots/dokumen.png)

### 3. Akuntansi (`F3`)
Buat **Jurnal baru** secara manual atau dari bukti terverifikasi dengan validasi debit = kredit otomatis. Klik entri pada daftar untuk melihat rincian baris posting atau membuat **Jurnal pembalik**.

![Menu Akuntansi Desktop Windows](docs/screenshots/akuntansi.png)

### 4. Laporan (`F4`)
Tinjau **Posisi keuangan**, **Laba rugi**, dan **Neraca saldo** sesuai rentang periode. Ekspor laporan ke **CSV**, **XLSX** (angka presisi desimal), maupun **PDF**.

![Menu Laporan Desktop Windows](docs/screenshots/laporan.png)

### 5. Audit (`F5`)
Menampilkan log kronologis impor bukti, verifikasi, posting jurnal, koreksi, dan penguncian periode. Klik **Periksa rantai hash** untuk memverifikasi integritas urutan hash lokal.

![Menu Audit Desktop Windows](docs/screenshots/audit.png)

### 6. Pengaturan & Pertukaran Mobile `.fplus` (`F6`)
Ubah nama entitas, tema terang/gelap, kunci periode penutupan, buat/pulihkan cadangan lokal, dan kelola **Pertukaran Mobile (.fplus)** untuk sinkronisasi luring dua arah dengan Android (`Ekspor Referensi` & `Impor & Tinjau`).

![Menu Pengaturan Desktop Windows](docs/screenshots/pengaturan.png)

---

## Menu & Screenshot — Mobile Android (`FinancePlus-Mobile.apk`)

Tangkapan di bawah berasal dari build QA Android `v0.2.1` pada Samsung Galaxy S20 Ultra dengan Android 13. Pembukuan tangkapan dimulai dari kondisi kosong. [Panduan pengguna](docs/MOBILE_USER_GUIDE.md) · [Catatan rilis Android](specs/RELEASE-v0.2.1.md)

### Mode Pribadi & Onboarding

| Mulai mencatat | Beranda Pribadi |
|---|---|
| <img src="docs/screenshots/mobile/01_onboarding.png" width="220" alt="Pemilihan ruang kerja dan rekening awal"/> | <img src="docs/screenshots/mobile/02_personal_beranda.png" width="220" alt="Ringkasan pembukuan pribadi"/> |
| Pilih **Pribadi** atau **Perusahaan**, atur rekening awal, atau pulihkan cadangan. | Lihat saldo dan aktivitas. Buka **Catat transaksi** atau **Dompet & Rekening** dari sini. |

| Catat transaksi | Catatan |
|---|---|
| <img src="docs/screenshots/mobile/03_personal_quick_entry.png" width="220" alt="Formulir cepat untuk input transaksi"/> | <img src="docs/screenshots/mobile/04_personal_catatan.png" width="220" alt="Daftar dan pencarian transaksi pribadi"/> |
| Isi nominal, dompet dan kategori. Gunakan kamera atau galeri untuk membaca struk dan tinjau hasilnya. | Cari transaksi menurut keterangan, lihat rincian, atau buat pembalik. |

| Anggaran | Laporan |
|---|---|
| <img src="docs/screenshots/mobile/05_personal_anggaran.png" width="220" alt="Anggaran bulanan dan tujuan tabungan"/> | <img src="docs/screenshots/mobile/06_personal_laporan.png" width="220" alt="Pemilih periode dan opsi ekspor laporan"/> |
| Buat batas per kategori, tujuan tabungan, atau pengingat tagihan. | Pilih harian, mingguan, bulanan, kuartalan, atau tahunan. Ekspor PDF, CSV, atau `.fplus`. |

| Dompet & Rekening | Pengaturan |
|---|---|
| <img src="docs/screenshots/mobile/07_personal_dompet.png" width="220" alt="Saldo dan kategori dompet serta rekening"/> | <img src="docs/screenshots/mobile/12_pengaturan.png" width="220" alt="Pengaturan tema dan keamanan Android"/> |
| Lihat saldo kas, bank, dompet digital, piutang, dan utang. Gunakan tombol tambah untuk membuka dompet baru. | Ubah tema, aktifkan kunci aplikasi, pilih ruang kerja, atau buat cadangan. |

### Mode Perusahaan

| Beranda Cabang | Aktivitas |
|---|---|
| <img src="docs/screenshots/mobile/08_business_beranda.png" width="220" alt="Beranda cabang dengan impor dan aksi cepat"/> | <img src="docs/screenshots/mobile/09_business_aktivitas.png" width="220" alt="Antrean aktivitas dan pencatatan cabang"/> |
| Pilih cabang, impor ringkasan desktop, atau buka formulir hitung kas POS dan stok opname. | Periksa draf biaya, faktur, hitung kas, dan catatan stok opname. |

| Dokumen | Sinkron |
|---|---|
| <img src="docs/screenshots/mobile/10_business_dokumen.png" width="220" alt="Dokumen bukti dengan pilihan kamera dan galeri"/> | <img src="docs/screenshots/mobile/11_business_sinkron.png" width="220" alt="Impor dan ekspor paket FinancePlus"/> |
| Pilih **Ambil foto** atau **Pilih foto**. Tinjau tanggal dan nominal sebelum menyimpan bukti. | Ekspor antrean terenkripsi untuk ditinjau di Windows. Impor balasan dan ringkasan terbaru lewat `.fplus`. |

---

## Alur pengguna dan skema data

Alur Android

```mermaid
flowchart LR
    A[Pilih ruang kerja] -->|Pribadi| B[Catat transaksi atau periksa OCR struk]
    B --> C[(Jurnal lokal)]
    C --> D[Saldo dan laporan]
    A -->|Perusahaan| E[Catat biaya, hitung kas, atau stok opname]
    E --> F[Ekspor antrean .fplus]
    F --> G[Tinjau dan posting di Windows]
    G --> H[Impor balasan dan ringkasan ke Android]
```

Alur Windows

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

---

## Pengembangan, Build & Verifikasi

- **Desktop Windows (`.exe`):** Gunakan Rust (`edition = "2024"`) target `x86_64-pc-windows-msvc` serta Visual Studio C++ Build Tools.
  - Uji workspace: `cargo fmt --all -- --check`, `cargo clippy --workspace --all-targets --locked -- -D warnings`, `cargo test --workspace --locked`, dan `./scripts/security.ps1`.
  - Jalankan demo: `cargo run --release --locked -- --demo` atau `powershell -ExecutionPolicy Bypass -File scripts/package.ps1 -MakeNsis <path\to\makensis.exe> -Version 0.2.0`.
- **Android JNI & APK (`.apk`):**
  - Build library native `.so` & binding UniFFI: `powershell -ExecutionPolicy Bypass -File scripts/build-android-rust.ps1` (`arm64-v8a` & `x86_64`, 16 KB ELF alignment).
  - Unit test, lint & build APK: `cd android; .\gradlew.bat :core:designsystem:testDebugUnitTest :core:platform:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleRelease`.
- **Dokumen & Laporan Audit:** [Rilis v0.2.0](specs/RELEASE-v0.2.0.md), [Panduan Desktop](PANDUAN.md), [Panduan Mobile](docs/MOBILE_USER_GUIDE.md), [Arsitektur](ARCHITECTURE.md), [Batas Regulasi](COMPLIANCE.md), [Verifikasi Mobile](specs/mobile/VERIFICATION.md), [Laporan Validasi UI/UX & Rust Hardening](specs/mobile/changes/android-professional-redesign-rust-hardening/VALIDATION_REPORT.md).

## Author

Dibuat oleh [Adrian463588](https://github.com/Adrian463588).
