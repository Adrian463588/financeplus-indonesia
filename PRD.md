# Product Requirements Document — FinancePlus Indonesia
Version 0.1 | Owner: Product owner | Status: Proposed | 3 Desember 2026

## 1. Problem & outcome
Dokumen keuangan tersebar, input berulang, kesalahan klasifikasi dan rekonsiliasi sulit ditelusuri. Produk menyatukan evidence, transaksi, ledger, laporan, pajak dan kertas kerja audit. Target: laporan dapat ditelusuri sampai bukti asli, pembukuan tetap berjalan tanpa internet, aturan pajak sesuai periode dan dapat diuji ulang.

## 2. Personas dan jobs
- Pemilik UMKM: mengetahui kas, laba dan kewajiban; bukan istilah teknis.
- Finance maker: impor invoice, jurnal, bank, persediaan dan tutup buku.
- Controller/checker: review, approve, lock, koreksi dan rekonsiliasi.
- Tax preparer: profil WP, simulasi, rekonsiliasi fiskal, draft ekspor resmi.
- Auditor: engagement terpisah, sampling, evidence, temuan; tidak mengubah ledger klien.
- Admin lokal: backup, restore, role dan update paket aturan.

## 3. Scope dan prioritas
P0 = MVP usable; P1 = portfolio release; P2 = ekspansi setelah validasi. P0 hanya IDR, single workstation, entitas jasa/dagang sederhana, SAK EMKM jika eligible. P1 SAK EP untuk cakupan yang divalidasi, multi-company lokal terisolasi. P2 multi-currency, konsolidasi, syariah, manufaktur dan pajak daerah; bukan klaim dukungan saat MVP. Tidak mencakup pembayaran aktual, koneksi bank langsung, e-filing otomatis, opini audit resmi, SaaS atau multi-user network.

| ID | Modul/prioritas | Requirement | Acceptance utama |
|---|---|---|---|
| FR-01 | Setup P0 | Entitas, profil SAK/WP, COA, fiscal year, opening balances | opening debit=credit, profil dipilih berdasarkan eligibility |
| FR-02 | Dokumen/OCR P0 | PDF/JPG/PNG, batch, preview, extraction, confidence, review | dokumen asli hash; duplikat dicegah; tidak ada posting tanpa approval |
| FR-03 | Ledger P0 | jurnal umum, penyesuaian, reversal, buku besar, neraca saldo | debit=credit, posting atomic, locked period ditolak |
| FR-04 | AR/AP P0 | invoice, bill, pembayaran parsial, retur, aging | outstanding cocok dengan control account |
| FR-05 | Banking P0 | CSV/XLSX, kas kecil, rekonsiliasi dan transfer | statement ending balance direkonsiliasi; mismatch dijelaskan |
| FR-06 | Reporting P0 | posisi keuangan, laba rugi, CALK, trial balance, ledger | laporan satu snapshot, drill-down, PDF/XLSX/CSV |
| FR-07 | Dashboard P0 | bulan/kuartal/tahun, pendapatan, HPP, beban, net profit, kas, AR/AP | angka identik dengan laporan pada filter yang sama |
| FR-08 | Tax P0/P1 | PPN umum dan PPh final eligible (P0); PPh 21/23/4(2), badan, fiskal, PPh 22/24/25/26/29, PPnBM, meterai (P1 bertahap) | rule version, source, breakdown, validasi profil; unsupported diblokir |
| FR-09 | Audit P0/P1 | trail dan evidence P0; engagement, risk, materiality, sampling, vouching, findings P1 | immutable snapshot; sample reproducible; reviewer signoff |
| FR-10 | Inventory P1 | SKU, FIFO/average, retur, opname, HPP | subledger=GL; stok negatif diblokir untuk scope awal |
| FR-11 | Assets P1 | register, commercial/fiscal depreciation, disposal | schedule cocok GL, beda fiskal terlihat |
| FR-12 | Payroll P1 | gaji, TER, THR, BPJS, lembur dengan profil aturan tervalidasi | slip, jurnal, year-end true-up; aturan unsupported jelas |
| FR-13 | FP&A P1 | budget, variance, forecast, ratios, cash flow direct/indirect dan ekuitas sesuai profil | asumsi forecast terpisah actual, zero denominator N/A |
| FR-14 | AI P1 | local Q&A, draft classification, audit/tax explanation | angka tool Rust, sumber lokal, no write access |
| FR-15 | Compliance P1 | offline signed rule pack, calendar, Coretax XML draft | schema/field validation; receipt resmi manual |
| FR-16 | Ops P0 | role, backup/restore, migration, offline installer | restore verified; clean Windows VM offline |
| FR-17 | Advanced P2 | cost center, branch, konsolidasi, intercompany, multi-currency, regional taxes | spesifikasi dan professional signoff terpisah |

## 4. User journeys
Onboard → pilih entitas/standar → COA → opening → impor bukti → OCR → koreksi → klasifikasi → draft jurnal → approval → posted → rekonsiliasi → close → report/tax/audit. Manual journal tetap tersedia ketika OCR gagal. Pembetulan melalui reversal dan repost, bukan edit posted. Tax document workflow terpisah dari approval ledger: draft → validated → exported → submitted externally → receipt verified.

## 5. Business success / NFR (target usulan)
100% posted journals balanced; 100% report totals traceable; nol cross-company leaks; nol jaringan untuk core offline. Pada laptop 16GB RAM/RTX 2060: dashboard p95 <2s untuk 100k postings; filter grid p95 <300ms; startup <5s warm; core idle RAM <500MB (ukur, revisi via ADR); OCR target p95 <10s/page CPU untuk A4 300dpi, model benchmark dulu. UI tetap responsif; job cancellable. OCR field exact-match target ≥95% pada dokumen cetak holdout, tetapi semua angka wajib diverifikasi. Bahasa Indonesia, IDR, tanggal lokal, aksesibilitas keyboard.

## 6. Release governance
PO menerima UAT; engineer review; accounting/tax reviewer independen menyetujui aturan sebelum enabled; audit reviewer menyetujui template. Jika reviewer tidak tersedia, label educational/draft, fitur regulasi tidak production-ready. Tidak ada klaim compliant hanya dari test. Definisi selesai: test aktual, screenshot, traceability, security, dokumentasi, restore dan offline install. Release hanya untuk scope yang lulus.
