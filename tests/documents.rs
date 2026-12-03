use financeplus::{
    documents::{Ingested, Review},
    ledger::{Draft, Ledger, Line},
};
use rust_xlsxwriter::Workbook;

#[test]
fn imports_excel_requires_review_and_reuses_original() {
    let directory = tempfile::tempdir().unwrap();
    let path = directory.path().join("contoh.xlsx");
    let mut workbook = Workbook::new();
    let sheet = workbook.add_worksheet();
    for (row, (field, value)) in [
        ("Pemasok", "PT Contoh"),
        ("Nomor", "INV-001"),
        ("Tanggal", "2026-01-09"),
        ("Total", "125000"),
    ]
    .into_iter()
    .enumerate()
    {
        sheet
            .write_string(row as u32, 0, field)
            .unwrap()
            .write_string(row as u32, 1, value)
            .unwrap();
    }
    workbook.save(&path).unwrap();
    let mut ledger = Ledger::memory().unwrap();
    let first = ledger
        .store_document(&Ingested::read(&path, directory.path()).unwrap())
        .unwrap();
    assert!(!first.duplicate);
    assert!(
        ledger
            .store_document(&Ingested::read(&path, directory.path()).unwrap())
            .unwrap()
            .duplicate
    );
    let mut draft = Draft {
        date: "2026-01-09".into(),
        note: "Bukti INV-001".into(),
        lines: vec![Line::debit("6100", 125_000), Line::credit("1100", 125_000)],
        document_id: Some(first.id),
    };
    assert!(ledger.post(&draft, "purchase").is_err());
    let evidence = ledger.document(first.id).unwrap();
    assert_eq!(evidence.suggested.reference, "INV-001");
    ledger
        .review_document(
            first.id,
            &Review {
                vendor: evidence.suggested.vendor,
                reference: evidence.suggested.reference,
                date: evidence.suggested.date,
                amount: 125_000,
            },
        )
        .unwrap();
    draft.lines[0].debit = 135_000;
    draft.lines[1].credit = 135_000;
    assert!(ledger.post(&draft, "purchase").is_err());
    draft.lines[0].debit = 125_000;
    draft.lines[1].credit = 125_000;
    assert!(ledger.post(&draft, "purchase").is_ok());
    assert!(ledger.post(&draft, "again").is_err());
    ledger.verify_audit().unwrap();
    let backup = directory.path().join("backup.db");
    ledger.backup(&backup).unwrap();
    Ledger::verify_backup(&backup).unwrap();
}
