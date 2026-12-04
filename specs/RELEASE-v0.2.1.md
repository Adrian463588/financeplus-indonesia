# FinancePlus Mobile v0.2.1

Rilis pratinjau Android 8.0 ke atas untuk `arm64-v8a` dan `x86_64`. APK memakai ID `id.financeplus.mobile`, kode versi 3, dan sertifikat pratinjau yang sama dengan v0.2.0.

- **Pribadi** — Alur **Catat transaksi** dimulai dari Beranda. Catatan menampilkan arah transaksi dan status dalam bahasa Indonesia. Dompet mengelompokkan kas, piutang, dan kewajiban.
- **Laporan** — Bandingkan pemasukan dan pengeluaran, pilih satu dari lima periode, dan lihat arus periode saat berbeda dari saldo akhir. Ekspor PDF dan CSV tersedia dari bagian laporan.
- **Perusahaan** — Beranda menyediakan impor `.fplus` langsung, hitung kas POS, dan stok opname. Aktivitas, antrean lapangan, dan laporan desktop punya konteks terpisah.
- **Navigasi dan aksesibilitas** — Pengaturan menampilkan nama ruang kerja aktif dan tombol tambah sebelum daftar ruang kerja lain. Perbaikan jarak, susunan pada lebar kecil, dan kontras berlaku pada tema terang dan gelap.

## Unduh

- [APK Android v0.2.1](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.1/FinancePlus-Mobile-0.2.1-Android.apk)
- [SHA-256 Android](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.1/SHA256SUMS.txt)
- [Installer Windows v0.2.0](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/FinancePlus-Indonesia-0.2.0-Setup-x64.exe)
- [ZIP Windows v0.2.0](https://github.com/Adrian463588/financeplus-indonesia/releases/download/v0.2.0/FinancePlus-Indonesia-0.2.0-Windows-x64.zip)

[Tangkapan menu dan panduan cepat](https://github.com/Adrian463588/financeplus-indonesia/blob/v0.2.1/README.md) · [Panduan pengguna](https://github.com/Adrian463588/financeplus-indonesia/blob/v0.2.1/docs/MOBILE_USER_GUIDE.md)

## Verifikasi

- Pada Samsung Galaxy S20 Ultra Android 13, dua tes Compose lulus. Cakupannya mencakup transaksi pribadi ke ledger, alur perusahaan dan hitung kas POS, serta laporan pada 320 dp dengan skala teks 200%. Dua belas tangkapan menu diambil dari build QA terisolasi pada perangkat itu.
- Dua belas tes unit Android lulus. Android lint melaporkan 0 error dan 60 warning. Rust workspace lulus 11 tes dengan 1 tes diabaikan. RustSec menemukan 0 kerentanan dan 6 peringatan.
- Pengujian perangkat memakai aplikasi QA terisolasi. Tablet, foldable, dan TalkBack belum termasuk dalam verifikasi rilis ini.
