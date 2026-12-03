# Template bukti transaksi

Pilih salah satu format untuk setiap bukti. Semua contoh menggunakan data sintetis.

- [Excel](contoh-bukti.xlsx). Isi label di kolom A dan nilai di kolom B pada lembar pertama.
- [Word](contoh-bukti.docx). Pertahankan tiap label dan tanda titik dua dalam satu paragraf.
- [PDF](contoh-bukti.pdf). Gunakan label konsisten, teks hitam dan halaman tegak. Aplikasi merender hingga delapan halaman dan membacanya dengan OCR lokal. PNG dan JPEG menggunakan alur yang sama.

| Label | Nilai contoh | Aturan |
| --- | --- | --- |
| Pemasok | PT Contoh Alat Tulis | Nama pada bukti |
| Nomor | INV-2026-014 | Nomor unik per pemasok |
| Tanggal | 2026-09-15 | YYYY-MM-DD, gunakan teks di Excel |
| Total | 125000 | Rupiah bulat positif, tanpa Rp atau tanda pemisah |

Setelah impor, cocokkan nilai dengan berkas asli. Simpan verifikasi, pilih akun jurnal dan cek debit/kredit sebelum posting. Bukti dengan checksum sama membuka salinan yang sudah tersimpan. Berkas lama .xls dan .doc perlu disimpan ulang sebagai .xlsx atau .docx.
