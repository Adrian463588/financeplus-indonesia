use crate::{
    ledger::{Draft, Ledger, Line},
    reporting::print_pdf,
};
use anyhow::Result;
use std::path::Path;

pub fn seed(ledger: &mut Ledger) -> Result<()> {
    ledger.name_company("PT Contoh Indonesia")?;
    let entries = [
        (
            "2026-01-02",
            "Setoran modal awal",
            vec![
                Line::debit("1100", 100_000_000),
                Line::credit("3100", 100_000_000),
            ],
        ),
        (
            "2026-02-13",
            "Pembelian persediaan tunai",
            vec![
                Line::debit("1300", 20_000_000),
                Line::credit("1100", 20_000_000),
            ],
        ),
        (
            "2026-06-08",
            "Penjualan barang secara kredit",
            vec![
                Line::debit("1200", 15_000_000),
                Line::credit("4100", 15_000_000),
                Line::debit("5100", 9_000_000),
                Line::credit("1300", 9_000_000),
            ],
        ),
        (
            "2026-07-17",
            "Penerimaan piutang",
            vec![
                Line::debit("1100", 10_000_000),
                Line::credit("1200", 10_000_000),
            ],
        ),
        (
            "2026-08-05",
            "Beban operasional",
            vec![
                Line::debit("6100", 2_000_000),
                Line::credit("1100", 2_000_000),
            ],
        ),
    ];
    for (index, (date, note, lines)) in entries.into_iter().enumerate() {
        ledger.post(
            &Draft {
                date: date.into(),
                note: note.into(),
                lines,
                document_id: None,
            },
            &format!("demo/{index}"),
        )?;
    }
    Ok(())
}

pub fn write_sample_pdf(path: &Path) -> Result<()> {
    let lines = [
        "CONTOH BUKTI TRANSAKSI",
        "",
        "Pemasok: PT Contoh Alat Tulis",
        "Nomor: INV-2026-014",
        "Tanggal: 2026-09-15",
        "Total: 125000",
        "",
        "Data sintetis untuk latihan verifikasi dokumen.",
    ]
    .map(str::to_owned);
    std::fs::write(path, print_pdf(&lines)?)?;
    Ok(())
}
