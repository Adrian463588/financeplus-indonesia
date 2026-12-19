<p align="center">
  <img src="docs/banner.png" alt="FinancePlus Indonesia — Aplikasi Pembukuan Offline Windows dan Android" width="100%" />
</p>

<h1 align="center">FinancePlus Indonesia</h1>

<p align="center">
  <strong>Pembukuan berpasangan (<em>double-entry</em>) offline untuk Windows dan Android.</strong><br />
  Catat pemasukan, pengeluaran, anggaran, piutang/utang, dan laporan keuangan langsung di perangkat Anda—tanpa akun cloud, tanpa langganan.
</p>

<p align="center">
  <a href="#unduh-dan-pasang">Unduh (.exe &amp; .apk)</a> ·
  <a href="#mulai-dalam-3-langkah">Cara Mulai</a> ·
  <a href="#tampilan-desktop-windows">Menu Desktop</a> ·
  <a href="#tampilan-mobile-android">Menu Android</a> ·
  <a href="#panduan-pengembang">Untuk Pengembang</a>
</p>

---

## Unduh dan Pasang

Rilis terbaru **`v0.5.0`** menambahkan pemindai struk **AI offline-first** untuk struk Indonesia (**Gojek, JakLingko, MRT Jakarta, GoFood, ShopeeFood, Dining PB1, Hypermart**), split keranjang campuran, Coach Keuangan berbasis angka pasti, dan sinkronisasi **`.fplus` v3**. Pilih paket sesuai perangkat Anda dari halaman [Rilis v0.5.0](https://github.com/Adrian463588/financeplus-indonesia/releases/tag/v0.5.0) atau unduh langsung di bawah ini:

| Perangkat | Berkas Unduhan | Ukuran | Cara Menggunakan |
|---|---|---|---|
| **Windows 10/11 (64-bit)**<br />*Installer `.exe`* | [FinancePlus-Indonesia-0.5.0-Setup-x64.exe](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.5.0/FinancePlus-Indonesia-0.5.0-Setup-x64.exe) | `15.4 MiB` | **Disarankan.** Klik dua kali berkas `.exe`, lalu buka pintasan **Mode Contoh** dari Start Menu untuk langsung mencoba data latihan. |
| **Windows 10/11 (64-bit)**<br />*Portabel `.zip`* | [FinancePlus-Indonesia-0.5.0-Windows-x64.zip](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.5.0/FinancePlus-Indonesia-0.5.0-Windows-x64.zip) | `17.3 MiB` | Ekstrak seluruh isi folder `.zip`, lalu jalankan `financeplus.exe` langsung tanpa proses instalasi. |
| **Android 8.0+**<br />*(`arm64-v8a` / `x86_64`)* | [FinancePlus-Mobile-0.5.0-Android.apk](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.5.0/FinancePlus-Mobile-0.5.0-Android.apk) | `46.8 MiB` | Unduh di ponsel Android, izinkan instalasi aplikasi dari sumber terpercaya, lalu pasang dan buka **FinancePlus Mobile**. |
| **Verifikasi SHA-256** | [SHA256SUMS.txt](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.5.0/SHA256SUMS.txt) | — | Opsional untuk memastikan keaslian berkas setelah unduhan selesai (`certutil -hashfile <berkas> SHA256`). |

> [!NOTE]
> Berkas `.exe` dan `.apk` memakai penandatanganan lokal untuk pratinjau rilis terbuka, bukan sertifikat komersial berbayar. Saat Windows SmartScreen atau Android Play Protect meminta konfirmasi pertama kali, pilih jalankan/pasang bila checksum cocok dengan `SHA256SUMS.txt` atau bangun langsung dari kode sumber di repo ini.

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
   - Jika memakai Windows dan Android bersamaan, gunakan kontainer terenkripsi **`.fplus` v3** di menu **Pengaturan / Laporan / Sinkron** untuk memindahkan catatan cabang, alokasi gaji, maupun metadata struk via kabel, flashdisk, atau Bluetooth.

<details>
<summary>Checklist kode checksum SHA-256 rilis v0.5.0</summary>

```text
5fd916e83e57fd9842bdd36fece1e37040e6999c6879b06189c46236769baa46  FinancePlus-Indonesia-0.5.0-Setup-x64.exe
aa2204f91067ea8081bb8cabbd822771354c4826e9412c85edc9036cc1844a5a  FinancePlus-Indonesia-0.5.0-Windows-x64.zip
25bf5ea1fe689148ebbc5800acd0fa8eaf5704d17447bfe7a999d009f9c222cd  FinancePlus-Mobile-0.5.0-Android.apk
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
      <sub>Pilih mode Pribadi atau Perusahaan, isi saldo awal, atau pulihkan file cadangan <code>.fplusbak</code>.</sub>
    </td>
    <td width="25%" align="center">
      <strong>2. Beranda Pribadi</strong><br />
      <img src="docs/screenshots/mobile/02_personal_beranda.png" alt="Beranda pribadi saldo, aman dibelanjakan, dan dana darurat" width="220" /><br />
      <sub>Pantau saldo, <em>Aman Dibelanjakan Hari Ini</em>, indeks <em>burn rate</em>, dan progres Dana Darurat.</sub>
    </td>
    <td width="25%" align="center">
      <strong>3. Catat &amp; Scan Struk</strong><br />
      <img src="docs/screenshots/mobile/03_personal_quick_entry.png" alt="Formulir catat transaksi cepat dan scan struk" width="220" /><br />
      <sub>Catat keluar/masuk/transfer, bagi kategori (split), atau baca nominal otomatis lewat Scan Struk / Galeri OCR.</sub>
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
      <img src="docs/screenshots/mobile/05_personal_anggaran.png" alt="Anggaran bulanan, rencana split gaji, dan status tagihan rutin" width="220" /><br />
      <sub>Ringkasan split gaji, edit cepat anggaran kategori, serta status tagihan rutin (<em>Catat Bayar</em>).</sub>
    </td>
    <td width="25%" align="center">
      <strong>6. Laporan &amp; Donut</strong><br />
      <img src="docs/screenshots/mobile/06_personal_laporan.png" alt="Laporan keuangan dan donut chart kategori atau alokasi" width="220" /><br />
      <sub>Lihat arus bersih, rincian akun, dan <em>Donut Chart</em> interaktif (<strong>Kategori</strong> vs <strong>Alokasi</strong>).</sub>
    </td>
    <td width="25%" align="center">
      <strong>7. Dompet &amp; Rekening</strong><br />
      <img src="docs/screenshots/mobile/07_personal_dompet.png" alt="Daftar dompet tunai, rekening bank, e-wallet, dan utang" width="220" /><br />
      <sub>Kelompokkan tunai, rekening bank, e-wallet, Dana Darurat, Investasi, dan utang.</sub>
    </td>
    <td width="25%" align="center">
      <strong>12. Pengaturan &amp; Backup</strong><br />
      <img src="docs/screenshots/mobile/12_pengaturan.png" alt="Pengaturan tampilan, biometrik, kelola ruang kerja, dan cadangan" width="220" /><br />
      <sub>Atur palet warna, tema, kunci biometrik, kelola ruang kerja tersimpan, serta cadangan terenkripsi <code>.fplusbak</code>.</sub>
    </td>
  </tr>
  <tr>
    <td width="25%" align="center">
      <strong>13. Rencana Alokasi Gaji</strong><br />
      <img src="docs/screenshots/mobile/13_salary_setup.png" alt="Wizard rencana alokasi gaji dengan simulasi Hamilton" width="220" /><br />
      <sub>Pilih preset (80/20, 50/30/20, 50/20/20/10, 70/20/10, Kustom), tanggal gajian, dan simulasi Hamilton.</sub>
    </td>
    <td width="25%" align="center">
      <strong>14. Grafik Harian &amp; Gantt</strong><br />
      <img src="docs/screenshots/mobile/14_personal_charts_timeline.png" alt="Grafik pengeluaran harian dan timeline Gantt tagihan" width="220" /><br />
      <sub>Pantau batas pengeluaran harian (garis putus) serta <em>Timeline Pacing &amp; Tagihan</em> dengan penanda hari ini.</sub>
    </td>
    <td width="25%" align="center">
      <strong>15. Rekapan &amp; Tren 6 Bulan</strong><br />
      <img src="docs/screenshots/mobile/15_personal_recap_trend.png" alt="Rekapan bulanan, tren 6 bulan, dan ekspor sync" width="220" /><br />
      <sub>Tren 6 bulan (<em>Masuk</em>, <em>Biaya Hidup</em>, <em>Tabungan/Inv</em>), Coach Keuangan, ekspor CSV/JSON, dan sinkronisasi <code>.fplus</code> v3.</sub>
    </td>
    <td width="25%" align="center">
      <strong>16. AI Struk &amp; Privasi</strong><br />
      <img src="docs/screenshots/mobile/16_ai_settings_privacy.png" alt="Pengaturan AI offline-only, penyamaran PII, dan retensi struk" width="220" /><br />
      <sub>Mode <em>Offline Saja (Default)</em>, penyamaran PII, retensi foto 30/90/365 hari, kunci BYOK Keystore, dan aturan cerdas.</sub>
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

## Panduan Pengembang

<details>
<summary>Buka perintah build, struktur repositori, dan dokumentasi teknis lengkap</summary>

### Struktur Utama

- `src/` — Aplikasi desktop Windows (`iced`, SQLite lokal, OCR `ocrs` / `rten`, ekspor PDF & XLSX).
- `crates/finance-core/` — Mesin pembukuan berpasangan, validasi transaksi, pelaporan, parser OCR, kriptografi (`Argon2id`, `ChaCha20-Poly1305`, `Ed25519`), kontainer `.fplus`, dan backup `.fplusbak`.
- `crates/finance-ffi/` — Jembatan native Android melalui UniFFI (`libfinance_ffi.so` untuk `arm64-v8a` & `x86_64`).
- `android/` — Aplikasi Android Jetpack Compose Material 3 (`core/designsystem`, `core/bridge`, `core/platform`, `app`) — termasuk **Lab Kekayaan & Pareto 80/20**, **Voice Quick-Entry**, **Opportunity Cost Nudge**, dan **2 Widget Layar Utama** (`M17–M20` pada branch `feat/ref-enrichment-m17-m20-w14-w16`).
- `web/` — **Web Financial Expense Studio** (`W14–W16`, terpisah dari runtime Rust/Android, tanpa dependensi eksternal) berbagi paritas matematis tepat 0 selisih lewat `docs/golden-math-vectors.json`.

### Perintah Verifikasi Lokal (Windows PowerShell)

```powershell
# 1. Rust & Aplikasi Desktop
cargo fmt --check
cargo clippy --workspace --locked -- -D warnings
cargo test --workspace --locked
./scripts/security.ps1
cargo build --release --locked

# 2. Paket Installer .exe & ZIP Portabel (memerlukan NSIS & model OCR di output/models/)
./scripts/package.ps1 -MakeNsis output/tools/nsis/nsis-3.10/makensis.exe -Version 0.5.0

# 3. Binding Rust -> Kotlin NDK & Aplikasi Android
./scripts/build-android-rust.ps1
Set-Location android
./gradlew.bat :core:designsystem:testDebugUnitTest :core:platform:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

### Dokumentasi Teknis Terkait

- [Arsitektur Sistem](ARCHITECTURE.md) &middot; [Aturan Bisnis & Akuntansi](BUSINESS_RULES.md) &middot; [Model Data SQLite](DATA_MODEL.md)
- [Model Ancaman & Kriptografi](SECURITY.md) &middot; [Panduan Desain UI](DESIGN.md) &middot; [Panduan Mobile](docs/MOBILE_USER_GUIDE.md)
- [Peta Jalan](ROADMAP.md) &middot; [Laporan Verifikasi](specs/VERIFICATION.md) &middot; [Catatan Rilis v0.5.0](specs/RELEASE-v0.5.0.md)
- [Audit 18 Referensi Clean-Room](docs/REFERENCE_ANALYSIS_LEDGER.md) &middot; [Protokol Pertukaran v1–v4](docs/EXCHANGE_PROTOCOL.md) &middot; [Golden Math Vectors](docs/golden-math-vectors.json) &middot; [Changelog](CHANGELOG.md)

</details>
