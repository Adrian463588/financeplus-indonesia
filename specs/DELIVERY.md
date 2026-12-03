# Eksekusi Sprint 00–11

## Konstitusi

Ikuti AGENTS.md, PRD dan aturan bisnis. UI Rust native mengirim perintah ke modul aplikasi, SQLite menyimpan fakta, dan layanan lokal mengolah berkas. Pisahkan data demo. Jangan masukkan data pengguna, log pribadi, kredensial atau output build ke Git. Catat hasil aktual di VERIFICATION.md. Satu pohon proyek, hasil rilis di output/<tag>.

## Rencana dan bukti penerimaan

| Sprint | Langkah | Bukti yang diperlukan |
|---|---|---|
| 00 | Uji Iced, SQLite dan jalur OCR pada Windows. Prototipe FigCraft sebelum kode UI. | Form nyata, rekaman round-trip, lisensi dan uji OCR. |
| 01 | Buat transaksi double-entry, audit atomik, penguncian dan reversal. | T01–03 dan uji laporan historis. |
| 02 | Impor XLSX, DOCX, PDF, JPG dan PNG. Simpan hash, bukti asli, hasil ekstraksi dan koreksi. | T04–05 serta pembacaan template dan bukti hasil. |
| 03 | Alokasi AR/AP dan rekonsiliasi bank. | T06–07 dengan saldo kontrol. |
| 04 | Agregat berbasis buku besar, filter dan ekspor. | T08–09 dan pembacaan ulang ekspor. |
| 05 | Uji operasi, backup dan guard aturan pajak. | T10/15/16, tinjauan independen sebelum aturan aktif. |
| 06 | Mutasi persediaan dan penyusutan. | T13 untuk subledger dan GL. |
| 07 | Rule pack, rekonsiliasi fiskal dan Coretax. | T10–11 setelah data resmi dan review. |
| 08 | Payroll serta anggaran dan varians. | T13/18 setelah skenario aturan disetujui. |
| 09 | Snapshot audit, sampel, temuan dan bukti. | T12 dengan populasi dan hash konsisten. |
| 10 | Asisten lokal baca saja, update aturan dan ketahanan. | T14/15, distribusi model terverifikasi. |
| 11 | Paket Windows, QA offline, tangkapan per menu, SBOM dan release. | Gate TEST_PLAN.md, checksum dan hasil install. |

Mulai dengan tes penerimaan, jalankan gagal, implementasi, lalu simpan hasil lulus. Evolusi spesifikasi memakai proposal OpenSpec pada perubahan kontrak yang perlu ditinjau. Satu sumber aturan per fitur, dengan tautan ke PRD sprint dan kasus uji.
