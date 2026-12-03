use calamine::{Reader, Xlsx, open_workbook};
use financeplus::{
    demo,
    documents::Ingested,
    ledger::{Ledger, Period},
    reporting,
};
use std::path::{Path, PathBuf};

#[test]
fn demo_golden_report_matches_all_exports_and_backup_round_trip() {
    let folder = tempfile::tempdir().unwrap();
    let mut ledger = Ledger::memory().unwrap();
    demo::seed(&mut ledger).unwrap();
    let period = Period::months(2026, 1, 12).unwrap();
    let report = ledger.report(&period).unwrap();
    assert_eq!(
        (
            report.cash,
            report.assets,
            report.liabilities,
            report.equity,
            report.profit()
        ),
        (88_000_000, 104_000_000, 0, 104_000_000, 4_000_000)
    );
    assert_eq!(report.assets, report.liabilities + report.equity);
    assert_eq!(
        ledger
            .report(&Period::months(2026, 7, 3).unwrap())
            .unwrap()
            .cash,
        88_000_000
    );
    assert_eq!(
        ledger
            .report(&Period::months(2026, 7, 3).unwrap())
            .unwrap()
            .revenue,
        0
    );

    for format in ["csv", "xlsx", "pdf"] {
        let path = folder.path().join(format!("laporan.{format}"));
        reporting::export(&path, "PT Contoh", &period, &report).unwrap();
        assert!(reporting::export(&path, "PT Contoh", &period, &report).is_err());
        match format {
            "csv" => {
                let text = std::fs::read_to_string(path).unwrap();
                assert!(text.contains("Kas & bank,88000000"));
                assert!(text.contains("Laba periode,4000000"));
            }
            "xlsx" => {
                let mut workbook: Xlsx<_> = open_workbook(path).unwrap();
                let sheet = workbook.worksheet_range("Laporan").unwrap();
                assert_eq!(sheet[(3, 1)].to_string(), "88000000");
                assert_eq!(sheet[(10, 1)].to_string(), "4000000");
            }
            "pdf" => {
                let bytes = std::fs::read(&path).unwrap();
                assert!(bytes.starts_with(b"%PDF-"));
                assert!(
                    bytes
                        .windows(b"Rp4.000.000".len())
                        .any(|part| part == b"Rp4.000.000")
                );
                if let Some(destination) = std::env::var_os("FINANCEPLUS_TEST_REPORT") {
                    std::fs::copy(path, destination).unwrap();
                }
            }
            _ => unreachable!(),
        }
    }
    let backup = folder.path().join("backup.db");
    let restored = folder.path().join("restored.db");
    ledger.backup(&backup).unwrap();
    let restored = Ledger::restore_copy(&backup, &restored).unwrap();
    assert_eq!(restored.journals().unwrap(), ledger.journals().unwrap());
    restored.verify_audit().unwrap();
}

#[test]
fn word_template_reads_labels_without_model() {
    let path = Path::new(env!("CARGO_MANIFEST_DIR")).join("templates/contoh-bukti.docx");
    let mut ledger = Ledger::memory().unwrap();
    let stored = ledger
        .store_document(&Ingested::read(&path, Path::new("missing-models")).unwrap())
        .unwrap();
    let found = ledger.document(stored.id).unwrap();
    assert_eq!(found.suggested.vendor, "PT Contoh Alat Tulis");
    assert_eq!(found.suggested.reference, "INV-2026-014");
    assert_eq!(found.suggested.total, "125000");
    assert!(found.summary.journal_id.is_none());
}

#[cfg(windows)]
#[test]
#[ignore = "Requires the pinned local ONNX models in FINANCEPLUS_TEST_MODELS"]
fn local_onnx_reads_pdf_and_raster_images() {
    let folder = tempfile::tempdir().unwrap();
    let models = PathBuf::from(std::env::var_os("FINANCEPLUS_TEST_MODELS").unwrap());
    let pdf = folder.path().join("synthetic.pdf");
    demo::write_sample_pdf(&pdf).unwrap();
    let mut ledger = Ledger::memory().unwrap();
    let start = std::time::Instant::now();
    let stored = ledger
        .store_document(&Ingested::read(&pdf, &models).unwrap())
        .unwrap();
    let found = ledger.document(stored.id).unwrap();
    assert!(found.text.contains("125000"), "{}", found.text);
    assert!(found.text.contains("INV-2026-014"), "{}", found.text);
    assert_eq!(found.suggested.date, "2026-09-15");
    let png = folder.path().join("synthetic.png");
    let png_data = found.preview.unwrap();
    std::fs::write(&png, &png_data).unwrap();
    let jpeg = folder.path().join("synthetic.jpg");
    image::load_from_memory(&png_data)
        .unwrap()
        .to_rgb8()
        .save(&jpeg)
        .unwrap();
    for file in [png, jpeg] {
        let raster = ledger
            .store_document(&Ingested::read(&file, &models).unwrap())
            .unwrap();
        let found = ledger.document(raster.id).unwrap();
        assert!(found.text.contains("125000"), "{}", found.text);
    }
    println!(
        "PDF, PNG and JPEG OCR plus persistence: {:?}",
        start.elapsed()
    );
}
