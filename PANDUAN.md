# Panduan FinancePlus Indonesia

## Memulai

1. Di Windows 10/11 x64, ekstrak seluruh ZIP dan buka `financeplus.exe`, atau jalankan installer NSIS.
2. Untuk latihan, buka pintasan **Mode Contoh** atau jalankan `financeplus.exe --demo`. Data sintetis berada di memori sesi.
3. Di **Pengaturan**, isi nama entitas. Database default berada di `%LOCALAPPDATA%\FinancePlus Indonesia\financeplus.db`.

## Dari bukti ke laporan

1. Di **Dokumen**, pilih **Impor bukti**. Gunakan [template](templates/README.md) XLSX, DOCX, atau PDF. PDF, PNG, dan JPEG memakai model OCR. Pertahankan folder `models` di samping EXE.
2. Cocokkan hasil ekstraksi dengan sumber. Isi pemasok, referensi, tanggal, dan total rupiah. Klik **Simpan verifikasi**. Dokumen yang sama dikenali melalui SHA-256.
3. Pilih **Buat jurnal dari bukti** lalu tentukan akun. Untuk entri tanpa bukti, pilih **Jurnal baru**. Tinjau total debit dan kredit sebelum **Posting jurnal**. Koreksi melalui jurnal pembalik.
4. Di **Ringkasan** atau **Laporan**, pilih tahun dan rentang. Laporan memuat aktivitas selama periode dan saldo akhir. Ekspor ke file baru. Nominal XLSX berupa teks desimal untuk mempertahankan presisi.
5. Di **Audit**, pilih **Periksa rantai hash** untuk memeriksa konsistensi log lokal.
6. Di **Pengaturan**, **Buat cadangan** memverifikasi salinan. **Pulihkan ke salinan** membuat salinan kerja baru dan membukanya untuk sesi ini.

## Cakupan pratinjau

Gunakan data sintetis. Database dan cadangan SQLite belum terenkripsi oleh aplikasi. Bundel dan installer belum ditandatangani dengan Authenticode. Profil pajak, payroll, Coretax, dan modul lain yang masih tercantum di roadmap belum diaktifkan.
