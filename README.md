<p align="center">
  <img src="docs/banner.png" alt="FinancePlus Indonesia — Aplikasi Pembukuan Offline Windows dan Android" width="100%" />
</p>

<h1 align="center">FinancePlus Indonesia</h1>

<p align="center">
  <strong>Pembukuan berpasangan (<em>double-entry</em>) offline untuk Windows dan Android.</strong><br />
  Catat pemasukan, pengeluaran, anggaran, piutang/utang, dan laporan keuangan langsung di perangkat Anda—tanpa akun cloud, tanpa langganan.
</p>

<p align="center">
  <a href="#unduh-dan-pasang">Unduh (.exe, .zip &amp; .apk)</a> ·
  <a href="#fitur-utama">Fitur Utama</a> ·
  <a href="#mulai-dalam-3-langkah">Cara Mulai</a> ·
  <a href="#tampilan-desktop-windows">Menu Desktop</a> ·
  <a href="#tampilan-mobile-android">Menu Android</a> ·
  <a href="#web-expense-studio-w14w16">Web Studio</a> ·
  <a href="#panduan-pengembang">Untuk Pengembang</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-v1.1.0-1B5E43?style=flat-square" alt="Versi v1.1.0" />
  <img src="https://img.shields.io/badge/platform-Windows%20x64%20%7C%20Android%208%2B-166534?style=flat-square" alt="Platform Windows dan Android" />
  <img src="https://img.shields.io/badge/architecture-Offline--First%20%C2%B7%20Rust%20%2B%20Compose-475569?style=flat-square" alt="Offline-First Rust dan Compose" />
</p>

---

## Unduh dan Pasang

Rilis terbaru **`v1.1.0`** menghadirkan **Folder Penyimpanan Otomatis (SAF)** agar seluruh data ruang kerja, lampiran terenkripsi, dan preferensi aman saat *crash* maupun *uninstall/reinstall*, perombakan formulir **Catat Transaksi** layar penuh berbasis dropdown Material 3 (tahan *crash* saat input nominal & validasi inline bebas modal macet), serta pembaruan paket rilis **Windows x64** (`v1.1.0`) dan **Android** (`versionCode 9`).

Pilih berkas sesuai perangkat Anda dari halaman [Rilis v1.1.0](https://github.com/Adrian463588/financeplus-indonesia/releases/tag/v1.1.0) atau unduh langsung melalui tautan berikut:

| Perangkat | Berkas Unduhan | Ukuran | Cara Menggunakan |
|---|---|---|---|
| **Windows 10/11 (64-bit)**<br />*NSIS Installer `.exe`* | [FinancePlus-Indonesia-1.1.0-Setup-x64.exe](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v1.1.0/FinancePlus-Indonesia-1.1.0-Setup-x64.exe) | `15.5 MiB` | **Disarankan.** Jalankan `.exe` installer NSIS, lalu buka pintasan **Mode Contoh** dari Start Menu untuk langsung mencoba data latihan. |
| **Windows 10/11 (64-bit)**<br />*Bundel Portabel `.zip` (`financeplus.exe`)* | [FinancePlus-Indonesia-1.1.0-Windows-x64.zip](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v1.1.0/FinancePlus-Indonesia-1.1.0-Windows-x64.zip) | `17.3 MiB` | Ekstrak seluruh folder `.zip`, lalu jalankan `financeplus.exe` langsung tanpa instalasi (sudah termasuk model OCR & templat). |
| **Android 8.0+ (Release)**<br />*(`arm64-v8a` / `x86_64`)* | [FinancePlus-Mobile-1.1.0-Android.apk](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v1.1.0/FinancePlus-Mobile-1.1.0-Android.apk) | `47.5 MiB` | **Disarankan untuk penggunaan harian.** Unduh, izinkan instalasi dari sumber tepercaya, lalu pasang **FinancePlus Mobile**. |
| **Android 8.0+ (Debug)**<br />*(`arm64-v8a` / `x86_64`, QA/Uji)* | [FinancePlus-Mobile-1.1.0-Android-Debug.apk](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v1.1.0/FinancePlus-Mobile-1.1.0-Android-Debug.apk) | `54.5 MiB` | Build **Debug** khusus pengujian/ADB langsung (dilengkapi debug symbol untuk inspeksi Logcat & UIAutomator). |
| **Verifikasi SHA-256** | [SHA256SUMS.txt](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v1.1.0/SHA256SUMS.txt) | — | Pastikan integritas unduhan lewat `certutil -hashfile <berkas> SHA256` (Windows) atau `sha256sum -c SHA256SUMS.txt`. |

> [!NOTE]
> Berkas `.exe` dan `.apk` memakai penandatanganan lokal untuk pratinjau rilis terbuka, bukan sertifikat komersial berbayar. Saat Windows SmartScreen atau Android Play Protect meminta konfirmasi pertama kali, pilih jalankan/pasang bila checksum cocok dengan `SHA256SUMS.txt` atau bangun langsung dari kode sumber di repo ini.

---

## Fitur Utama

- **Pembukuan Berpasangan Offline-First:** Transfer antar-dompet, tabungan **Dana Darurat**, maupun **Investasi** tidak pernah menggandakan biaya hidup bulanan.
- **Penyimpanan Otomatis Folder SAF (Android `v1.1.0`):** Cerminkan seluruh ruang kerja SQLite, lampiran struk terenkripsi, kunci perangkat, dan preferensi ke folder SAF pilihan pengguna secara otomatis & atomik (tahan *crash* dan dapat dipulihkan langsung setelah *uninstall/reinstall* lewat 1 ketuk atau sandi kustom).
- **Formulir Catat Transaksi Dropdown (`v1.1.0`):** Formulir layar penuh dengan dropdown Material 3, format nominal Rupiah tahan *crash*, tombol **Simpan Transaksi** *sticky*, dan validasi inline bebas modal macet.
- **Alokasi Gaji Hamilton & Dana Darurat:** Preset `80/20`, `50/30/20`, `50/20/20/10`, `70/20/10`, dan `Kustom` dengan pembulatan *largest remainder* tepat 0 selisih.
- **AI Scan Struk Indonesia (Offline-First):** Mendukung Gojek, JakLingko, MRT Jakarta, GoFood, ShopeeFood, Dining PB1, dan Hypermart (split `Kebutuhan` vs `Keinginan` otomatis), deteksi duplikat, penyamaran PII, serta BYOK Keystore opsional.
- **Lab Kekayaan (`v1.0.0`):** Diringkas menjadi 2 tab fokus (**Analisis 80/20** dengan batang bernomor `1–5` + legenda vertikal & simulasi hemat 15%, serta **Aset & Utang** untuk portofolio emas/investasi, kebijakan amplop `Reset | Carry+ | Carry± | Sweep`, dan daftar utang dengan komparator Avalanche vs Snowball otomatis saat utang aktif `≥ 2`). Proyeksi 90 hari & Monte Carlo tetap tersedia di `finance-core` dan Web Studio.
- **Mode Perusahaan / Cabang:** Pencatatan biaya cabang, hitung kasir POS harian, stok opname, dan sinkronisasi **`.fplus` v4** (kompatibel mundur `v1–v3`) ke desktop Windows.

---

## Mulai dalam 3 Langkah

1. **Pilih perangkat Anda**
   - Di **Windows**, buka **FinancePlus Indonesia** untuk pencatatan lengkap perusahaan/UMKM, impor nota/Excel/PDF, neraca, laba rugi, audit, dan ekspor ke spreadsheet.
   - Di **Android**, pilih mode **Pribadi** (dompet harian, anggaran, target tabungan, pengingat tagihan) atau mode **Perusahaan** (catat transaksi cabang, tutup kasir POS harian, dan stok opname lapangan).
2. **Catat transaksi dengan cepat**
   - Gunakan tombol **Catat transaksi** atau **Scan Struk / OCR** secara offline tanpa mengunggah bukti foto ke server pihak ketiga.
   - Pembukuan berpasangan memastikan transfer antar-dompet tidak dihitung ganda sebagai pemasukan atau pengeluaran.
3. **Cadangkan atau tukar data tanpa internet**
   - Buat file cadangan terenkripsi **`.fplusbak`** dengan kata sandi pilihan Anda kapan saja melalui menu **Pengaturan**.
   - Jika memakai Windows dan Android bersamaan, gunakan kontainer terenkripsi **`.fplus` v4** (kompatibel mundur `v1–v3`) di menu **Pengaturan / Laporan / Sinkron** untuk memindahkan catatan cabang, alokasi gaji, metadata struk, amplop, utang, hingga aset investasi via kabel, flashdisk, atau Bluetooth.

<details>
<summary>Checklist kode checksum SHA-256 rilis v1.1.0</summary>

```text
c8e478bc0a9685838a2aaf62847d5e4534bd5191783639e0f45bb2a64af4a86f  FinancePlus-Indonesia-1.1.0-Setup-x64.exe
e13f7abbfa1dc8f6dba29c06ba27a868a6d228b8103a10130ef7eeaf4e51c7f6  FinancePlus-Indonesia-1.1.0-Windows-x64.zip
11dddcb77bafbdaa56545829108b0a0b11d37be92ad38d5daaa038c99172d329  FinancePlus-Mobile-1.1.0-Android.apk
4d703e7420621a8141480f06a6b71601a3096ada4c8125e86ca7457de0ffae59  FinancePlus-Mobile-1.1.0-Android-Debug.apk
```

</details>

---

## Tampilan Desktop Windows

Aplikasi desktop memiliki 6 menu utama yang bisa dibuka langsung lewat sidebar kiri atau tombol **`F1`–`F6`**.

### 1. Ringkasan (`F1`) & Dokumen (`F2`)

| Ringkasan (`F1`) | Dokumen (`F2`) |
|---|---|
| ![Ringkasan Desktop](docs/screenshots/ringkasan.png) | ![Dokumen Desktop](docs/screenshots/dokumen.png) |
| Menampilkan kas & bank akhir, pendapatan, laba periode, beban, ringkasan grafik batang, dan dokumen yang perlu ditinjau. | Mengimpor PDF, gambar struk, Word (`.docx`), dan Excel (`.xlsx`), membaca nominal/tanggal secara offline dengan OCR lokal (`ocrs`), dan menyimpan bukti asli agar siap dipakai ke jurnal. |

### 2. Akuntansi (`F3`) & Laporan (`F4`)

| Akuntansi (`F3`) | Laporan (`F4`) |
|---|---|
| ![Akuntansi Desktop](docs/screenshots/akuntansi.png) | ![Laporan Desktop](docs/screenshots/laporan.png) |
| Menyusun jurnal debit/kredit seimbang, memperingatkan jika beban atau modal tercatat terbalik, mendukung jurnal pembalik, dan menampilkan daftar akun. | Menyajikan Laba Rugi, Neraca, serta Arus Kas & ekuitas berdasarkan periode tahunan, kuartalan, atau bulanan, lengkap dengan ekspor ke PDF dan spreadsheet (`.xlsx`). |

### 3. Audit (`F5`) & Pengaturan (`F6`)

| Audit (`F5`) | Pengaturan (`F6`) |
|---|---|
| ![Audit Desktop](docs/screenshots/audit.png) | ![Pengaturan Desktop](docs/screenshots/pengaturan.png) |
| Menampilkan riwayat jurnal terkunci, dokumen pendukung tiap transaksi, dan informasi akun/periode sehingga penelusuran bukti tetap mudah. | Mengatur nama usaha, tema terang/gelap, penguncian periode tutup buku, cadangan database lokal, dan panel **Pertukaran Mobile (`.fplus`)** untuk sinkronisasi dengan Android. |

---

## Tampilan Mobile Android

Panduan lengkap penggunaan sehari-hari juga tersedia di [Panduan Pengguna Mobile](docs/MOBILE_USER_GUIDE.md).

### A. Memulai & Mode Pribadi

<table>
  <tr>
    <td width="25%" align="center">
      <strong>1. Mulai Mencatat</strong><br />
      <img src="docs/screenshots/mobile/01_onboarding.png" alt="Layar awal pilih mode Pribadi atau Perusahaan" width="220" /><br />
      <sub>Pilih mode Pribadi atau Perusahaan, isi saldo awal, atau pulihkan data dari file <code>.fplusbak</code> / <strong>Folder SAF</strong>.</sub>
    </td>
    <td width="25%" align="center">
      <strong>2. Beranda Pribadi</strong><br />
      <img src="docs/screenshots/mobile/02_personal_beranda.png" alt="Beranda pribadi saldo, arus kas, sisa anggaran harian, dan transaksi terbaru" width="220" /><br />
      <sub>Pantau saldo, <strong>Sisa Anggaran Harian</strong>, pemasukan/pengeluaran, dan 3 transaksi terbaru.</sub>
    </td>
    <td width="25%" align="center">
      <strong>3. Catat &amp; Scan Struk</strong><br />
      <img src="docs/screenshots/mobile/03_personal_quick_entry.png" alt="Formulir catat transaksi cepat dan scan struk" width="220" /><br />
      <sub>Formulir layar penuh dengan dropdown Material 3, format nominal Rupiah aman, validasi inline, dan Scan Struk / OCR.</sub>
    </td>
    <td width="25%" align="center">
      <strong>4. Daftar Catatan</strong><br />
      <img src="docs/screenshots/mobile/04_personal_catatan.png" alt="Daftar riwayat transaksi dan pencarian" width="220" /><br />
      <sub>Cari transaksi berdasarkan kata kunci atau tanggal dan buka rincian untuk membuat jurnal koreksi.</sub>
    </td>
  </tr>
  <tr>
    <td width="25%" align="center">
      <strong>5. Anggaran &amp; Tagihan</strong><br />
      <img src="docs/screenshots/mobile/05_personal_anggaran.png" alt="Anggaran bulanan, target tabungan, dan utang aktif" width="220" /><br />
      <sub>Ringkasan alokasi gaji, edit anggaran bulanan, target tabungan, dan daftar utang &amp; tagihan aktif.</sub>
    </td>
    <td width="25%" align="center">
      <strong>6. Laporan Keuangan</strong><br />
      <img src="docs/screenshots/mobile/06_personal_laporan.png" alt="Laporan arus bersih, rasio tabungan, dan rincian kategori atau akun" width="220" /><br />
      <sub>Lihat arus bersih, <strong>Rasio Tabungan</strong> konsisten, dan filter rincian <strong>Kategori</strong> vs <strong>Akun</strong>.</sub>
    </td>
    <td width="25%" align="center">
      <strong>7. Dompet &amp; Rekening</strong><br />
      <img src="docs/screenshots/mobile/07_personal_dompet.png" alt="Daftar dompet tunai, rekening bank, e-wallet, dan utang" width="220" /><br />
      <sub>Kelompokkan tunai, rekening bank, e-wallet, Dana Darurat, Investasi, dan utang.</sub>
    </td>
    <td width="25%" align="center">
      <strong>12. Pengaturan &amp; Backup</strong><br />
      <img src="docs/screenshots/mobile/12_pengaturan.png" alt="Pengaturan tampilan, biometrik, kelola ruang kerja, dan cadangan" width="220" /><br />
      <sub>Atur palet warna, tema, kunci biometrik, kelola ruang kerja, <strong>Folder Penyimpanan Otomatis (SAF)</strong>, serta cadangan <code>.fplusbak</code>.</sub>
    </td>
  </tr>
  <tr>
    <td width="25%" align="center">
      <strong>13. Rencana Alokasi Gaji</strong><br />
      <img src="docs/screenshots/mobile/13_salary_setup.png" alt="Wizard rencana alokasi gaji dan pratinjau distribusi" width="220" /><br />
      <sub>Pilih preset (80/20, 50/30/20, 50/20/20/10, 70/20/10, Kustom), tanggal gajian, dan pratinjau distribusi otomatis.</sub>
    </td>
    <td width="25%" align="center">
      <strong>14. Grafik Harian &amp; Gantt</strong><br />
      <img src="docs/screenshots/mobile/14_personal_charts_timeline.png" alt="Grafik pengeluaran harian dan timeline pacing anggaran" width="220" /><br />
      <sub>Pantau batas pengeluaran harian (garis putus) serta <em>Timeline Pacing &amp; Tagihan</em> (tanpa bar statis 100%).</sub>
    </td>
    <td width="25%" align="center">
      <strong>15. Tren, 80/20 &amp; Ekspor</strong><br />
      <img src="docs/screenshots/mobile/15_personal_recap_trend.png" alt="Rekapan bulanan tren 6 bulan, ringkasan 80/20, Lab Kekayaan, dan sheet ekspor" width="220" /><br />
      <sub>Tren 6 bulan (<code>Jul–Des</code>), <strong>Ringkasan 80/20</strong>, akses <strong>Lab Kekayaan</strong>, dan satu tombol <strong>Ekspor Laporan &amp; Cadangan</strong>.</sub>
    </td>
    <td width="25%" align="center">
      <strong>16. AI, SAF &amp; Privasi (v1.1.0)</strong><br />
      <img src="docs/screenshots/mobile/16_ai_settings_privacy.png" alt="Pengaturan AI offline-only, penyamaran PII, retensi struk, dan cadangan terenkripsi" width="220" /><br />
      <sub>Segmented <em>Offline Saja | Hybrid Opt-In</em>, penyamaran PII, retensi foto 30/90/365 hari, <strong>auto-save SAF</strong>, dan cadangan terenkripsi kontras WCAG 2.2 AA.</sub>
    </td>
  </tr>
  <tr>
    <td width="25%" align="center">
      <strong>17. Analisis 80/20 (v1.0.0)</strong><br />
      <img src="docs/screenshots/mobile/17_pareto_80_20.png" alt="Grafik Pareto 80/20 batang bernomor dengan legenda vertikal" width="220" /><br />
      <sub>Batang bernomor <code>1–5</code> + legenda vertikal bebas tabrakan label, garis batas 80%, dan simulasi hemat 15%.</sub>
    </td>
    <td width="25%" align="center">
      <strong>18. Aset, Amplop &amp; Utang</strong><br />
      <img src="docs/screenshots/mobile/18_envelopes_debts.png" alt="Portofolio aset, kebijakan roll-over amplop tanpa overlap, dan daftar utang" width="220" /><br />
      <sub>Portofolio emas/aset, kebijakan amplop stacked (<code>Reset</code>, <code>Carry+</code>, <code>Carry±</code>, <code>Sweep</code>), dan daftar utang aktif.</sub>
    </td>
    <td width="25%" align="center">
      <strong>19. Arsip Proyeksi (v0.6.0)</strong><br />
      <img src="docs/screenshots/mobile/19_forecast_mc.png" alt="Arsip tampilan proyeksi 90 hari dan Monte Carlo v0.6.0" width="220" /><br />
      <sub>Arsip visual <code>v0.6.0</code> (disederhanakan keluar dari UI mobile harian di <code>v1.0.0</code>; mesin tetap aktif di <code>finance-core</code> &amp; Web Studio).</sub>
    </td>
    <td width="25%" align="center">
      <strong>Widget Layar Utama</strong><br />
      <sub>2 widget Android native tersedia dari menu widget launcher: <strong>Aman Hari Ini</strong> (<em>+ Catat, Scan AI, Suara</em>) dan <strong>Progres Amplop &amp; Dana Darurat</strong>.</sub>
    </td>
  </tr>
</table>

### B. Mode Perusahaan & Sinkronisasi Windows ↔ Android

<table>
  <tr>
    <td width="25%" align="center">
      <strong>8. Beranda Perusahaan</strong><br />
      <img src="docs/screenshots/mobile/08_business_beranda.png" alt="Beranda perusahaan dan ringkasan cabang" width="220" /><br />
      <sub>Pilih cabang, pantau jumlah antrean transaksi lapangan, atau jalankan hitung kasir POS &amp; stok opname.</sub>
    </td>
    <td width="25%" align="center">
      <strong>9. Aktivitas Cabang</strong><br />
      <img src="docs/screenshots/mobile/09_business_aktivitas.png" alt="Daftar capture biaya dan tutup kasir POS" width="220" /><br />
      <sub>Tinjau draf biaya, faktur, dan hasil selisih tutup kasir POS harian sebelum dikirim ke komputer kantor.</sub>
    </td>
    <td width="25%" align="center">
      <strong>10. Dokumen Terenkripsi</strong><br />
      <img src="docs/screenshots/mobile/10_business_dokumen.png" alt="Brankas dokumen nota foto terenkripsi" width="220" /><br />
      <sub>Foto dan simpan bukti nota secara terenkripsi langsung di ruang penyimpanan lokal perangkat.</sub>
    </td>
    <td width="25%" align="center">
      <strong>11. Sinkron ke Windows</strong><br />
      <img src="docs/screenshots/mobile/11_business_sinkron.png" alt="Menu ekspor dan impor paket terenkripsi .fplus" width="220" /><br />
      <sub>Ekspor antrean cabang atau impor laporan resmi dari Windows memakai kontainer terenkripsi <code>.fplus</code>.</sub>
    </td>
  </tr>
</table>

---

## Alur Data Offline (Windows ↔ Android)

```mermaid
flowchart LR
  D[FinancePlus Windows<br/>SQLite Lokal + OCR] -->|"Ekspor Referensi &amp; Snapshot (.fplus)"| M[FinancePlus Mobile<br/>Mode Pribadi / Perusahaan]
  M -->|"Catat Lapangan / POS / Foto Struk"| Q[Antrean Terenkripsi<br/>ChaCha20-Poly1305 + Keystore]
  Q -->|"Ekspor Antrean (.fplus)"| R[Tinjau &amp; Setujui di Desktop]
  R -->|"Simpan ACK &amp; Laporan Terbaru (.fplus)"| M
```

- **Privasi lokal:** Tidak ada server cloud atau pelacakan analitik. Kunci master Android disimpan di **Android Keystore**, sedangkan paket pertukaran `.fplus` dan cadangan `.fplusbak` dilindungi **Argon2id + ChaCha20-Poly1305** serta tanda tangan digital **Ed25519**.

---

## Web Expense Studio (`W14–W16`)

Folder [`web/`](web/package.json) menyediakan studio analisis pengeluaran desktop terisolasi (tanpa dependensi npm eksternal dan terpisah dari runtime Rust/Android):

- Grafik kombo **Pareto 80/20** interaktif dengan *drill-down* tabel multi-akun & kategori bersarang.
- Matriks **Roll-Over Amplop & Cadangan Terkunci**, **Runway Kas 90 Hari**, slider **FV 10/20/30 Tahun & Monte Carlo (`P10/P50/P90`)**, komparator **Avalanche vs Snowball**, dan tabel **Rebalancing Drift**.
- Import Wizard **CSV / QIF** anti-duplikat, cadangan terenkripsi WebCrypto **AES-256-GCM `.fpbackup`**, ekspor/impor JSON **`.fplus` v2/v3/v4**, dan laporan cetak eksekutif PDF (`@media print`).

```powershell
Set-Location web
node --test tests/golden-parity.test.ts   # Bukti paritas 0 selisih dengan Rust finance-core
node server.mjs                            # Buka http://127.0.0.1:4173
```

---

## Panduan Pengembang

<details>
<summary>Buka perintah build, struktur repositori, dan dokumentasi teknis lengkap</summary>

### Struktur Utama

- `src/` — Aplikasi desktop Windows (`iced`, SQLite lokal, OCR `ocrs` / `rten`, ekspor PDF & XLSX).
- `crates/finance-core/` — Mesin pembukuan berpasangan, validasi transaksi, pelaporan, parser OCR, kriptografi (`Argon2id`, `ChaCha20-Poly1305`, `Ed25519`), kontainer `.fplus`, dan backup `.fplusbak`.
- `crates/finance-ffi/` — Jembatan native Android melalui UniFFI (`libfinance_ffi.so` untuk `arm64-v8a` & `x86_64`).
- `android/` — Aplikasi Android Jetpack Compose Material 3 (`core/designsystem`, `core/bridge`, `core/platform`, `app`) — termasuk **Lab Kekayaan & Pareto 80/20**, **Voice Quick-Entry**, **Opportunity Cost Nudge**, dan **2 Widget Layar Utama** (`M17–M20`).
- `web/` — **Web Financial Expense Studio** (`W14–W16`, terpisah dari runtime Rust/Android, tanpa dependensi eksternal) berbagi paritas matematis tepat 0 selisih lewat `docs/golden-math-vectors.json`.

### Perintah Verifikasi Lokal (Windows PowerShell)

```powershell
# 1. Rust & Aplikasi Desktop
cargo fmt --check
cargo clippy --workspace --locked -- -D warnings
cargo test --workspace --locked
./scripts/security.ps1
cargo build --release --locked

# 2. Paket Installer .exe (NSIS) & ZIP Portabel (memerlukan NSIS & model OCR di output/models/)
./scripts/package.ps1 -MakeNsis output/tools/nsis/nsis-3.10/makensis.exe -Version 1.1.0

# 3. Binding Rust -> Kotlin NDK & Aplikasi Android (Release + Debug APK)
./scripts/build-android-rust.ps1
Set-Location android
./gradlew.bat :core:designsystem:testDebugUnitTest :core:platform:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:assembleDebug
```

### Dokumentasi Teknis Terkait

- [Arsitektur Sistem](ARCHITECTURE.md) &middot; [Aturan Bisnis & Akuntansi](BUSINESS_RULES.md) &middot; [Model Data SQLite](DATA_MODEL.md)
- [Model Ancaman & Kriptografi](SECURITY.md) &middot; [Panduan Desain UI](DESIGN.md) &middot; [Panduan Mobile](docs/MOBILE_USER_GUIDE.md)
- [Peta Jalan](ROADMAP.md) &middot; [Laporan Verifikasi](specs/VERIFICATION.md) &middot; [Catatan Rilis v1.1.0](specs/RELEASE-v1.1.0.md) &middot; [v1.0.0](specs/RELEASE-v1.0.0.md) &middot; [v0.6.0](specs/RELEASE-v0.6.0.md) &middot; [v0.5.0](specs/RELEASE-v0.5.0.md)
- [Audit 18 Referensi Clean-Room](docs/REFERENCE_ANALYSIS_LEDGER.md) &middot; [Protokol Pertukaran v1–v4](docs/EXCHANGE_PROTOCOL.md) &middot; [Golden Math Vectors](docs/golden-math-vectors.json) &middot; [Changelog](CHANGELOG.md)

</details>
