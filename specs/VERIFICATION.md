# Cakupan pratinjau 0.1.0

| Sprint | Tersedia | Gate tersisa |
| --- | --- | --- |
| 00 | FigCraft, Iced/Tiny-Skia, SQLite, OCR Windows | Benchmark holdout, Narrator dan DPI fisik |
| 01 | COA bawaan, double-entry atomik, idempotensi, penguncian dan reversal | Maker/checker, saldo awal per subledger, uji konkurensi |
| 02 | XLSX/DOCX, OCR PDF/JPG/PNG, bukti asli, SHA-256, tinjauan | Benchmark holdout, rotasi, timeout, isolasi parser, duplikat fuzzy |
| 03 | Akun piutang, utang, kas dan bank di ledger | AR/AP, aging, retur, impor rekening koran dan rekonsiliasi |
| 04 | Ringkasan, laporan posisi keuangan/laba rugi/neraca saldo, ekspor | CALK, arus kas, perbandingan dan drill-down laporan |
| 05 | Cadangan dan pemulihan ke salinan | Enkripsi, review aturan PPN/PPh dan UAT MVP |
| 06 | COA persediaan, HPP dan aset serta jurnal sintetis | Subledger inventori dan aset, penyusutan dan retur |
| 07 | Batas compliance | Review pajak independen, rule pack dan validasi Coretax |
| 08 | COA beban dan utang gaji | Payroll tervalidasi, anggaran dan proyeksi |
| 09 | Jejak aktivitas berantai hash | Engagement, snapshot, sampling, workpaper dan checkpoint eksternal |
| 10 | OCR lokal memakai model terverifikasi | Asisten baca-saja dan update rule pack bertanda tangan |
| 11 | Paket dan dokumentasi pratinjau | Clean VM offline, review keamanan penuh dan rilis stabil |

## Verifikasi teknis

- T01–03 sebagian. Jurnal tidak seimbang ditolak, pengulangan idempotent, periode tutup menolak posting. Jurnal pembalik menjaga saldo periode lama.
- T04–05 sebagian. Sampel PDF, PNG dan JPEG dibaca model lokal. XLSX dan DOCX diekstraksi tanpa model. Impor identik memakai ID sama. Posting memerlukan verifikasi.
- T08–09 sebagian. Fixture memberi kas Rp88.000.000, aset/ekuitas Rp104.000.000 dan laba Rp4.000.000. Ekspor CSV dan XLSX dibaca ulang. PDF dicek dan dirender dengan PdfCraft.
- T15 sebagian. Backup SQLite dan pemulihan ke salinan memakai data sintetis pada host pengembangan. Enkripsi dan uji clean VM masih terbuka.
- T16 sebagian. Enam menu dirender pada 1024, 1280, dan 1440 piksel di host Windows. Tangkapan 1280 piksel digunakan pada README. Narrator dan DPI fisik belum diverifikasi.
- Build rilis Windows memakai CRT statis. REA tidak menemukan impor `VCRUNTIME140.dll` pada tabel impor PE hasil rilis. NSIS diuji pasang, buka mode contoh, lalu copot pada host pengembangan. Uji Windows VM bersih dengan jaringan dimatikan belum dijalankan.
- Lima kasus lulus pada `cargo test --release --locked -- --include-ignored --nocapture`. Tiga sampel OCR sintetis beserta penyimpanan selesai dalam 2,24 detik total pada host ini. Uji ini terbatas pada fixture, tanpa pengukuran p95.
- PdfCraft 0.23.1 membaca dan merender template serta laporan sintetis. Laporan terbaca berisi kas Rp88.000.000 dan laba Rp4.000.000. Dokumen dibuka tanpa modifikasi.
- RustSec melaporkan nol advisori kerentanan setelah pembaruan. Ada peringatan pemeliharaan `chrono` dan `ttf-parser`, serta `lru` pada lockfile. `lru` berada di luar pohon dependensi normal target Windows dengan Tiny-Skia.
- Versi pendidikan. Satu job Windows memeriksa format, Clippy, tes, RustSec dan secret scan. Build, SBOM dan penerbitan versi dipisahkan dari CI.
