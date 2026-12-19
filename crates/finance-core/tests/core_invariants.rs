use finance_core::{
    domain::{
        AccountKind, AccountSubtype, BusinessCapture, CaptureKind, CaptureState, FieldConfidence,
        JournalDraft, PostingLine, QuickEntryKind, QuickEntryRequest, SplitAllocation,
        WorkspaceMode,
    },
    exchange::{PackageDraft, PackageKind, build_signed_fplus_package, inspect_and_verify_fplus},
    ocr::parse_ocr_text,
    reporting::{ReportPeriod, export_report_csv, sanitize_csv_cell},
    storage::MobileStore,
};
use std::collections::BTreeMap;
use std::io::Write;
use zip::ZipWriter;
use zip::write::SimpleFileOptions;

fn test_key(byte: u8) -> [u8; 32] {
    [byte; 32]
}

#[test]
fn t01_t02_personal_ledger_transfers_splits_card_and_reversal() {
    let dir = tempfile::tempdir().unwrap();
    let mut store = MobileStore::open(dir.path(), "personal-main", test_key(1)).unwrap();
    store
        .create_workspace(
            "personal-main",
            "Keuangan Pribadi",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();

    // Opening balances: Cash 500k, Bank 1.000k
    store
        .create_account(
            "personal-main",
            "1110",
            "Dompet Tunai",
            AccountKind::Asset,
            AccountSubtype::Cash,
            500_000,
            "2026-01-01",
        )
        .ok(); // already seeded, let's post opening entries or create custom wallet
    store
        .create_account(
            "personal-main",
            "1130",
            "Bank BCA",
            AccountKind::Asset,
            AccountSubtype::Bank,
            1_000_000,
            "2026-01-01",
        )
        .unwrap();
    store
        .create_account(
            "personal-main",
            "1131",
            "Kas Dompet",
            AccountKind::Asset,
            AccountSubtype::Cash,
            500_000,
            "2026-01-01",
        )
        .unwrap();

    // Transfer 200k from Bank BCA to Kas Dompet -> net worth unchanged (1.500k), income=0, expense=0
    store
        .post_quick_entry(
            "personal-main",
            &QuickEntryRequest {
                kind: QuickEntryKind::Transfer,
                local_date: "2026-01-05".into(),
                note: "Tarik tunai ATM".into(),
                wallet_code: "1130".into(),
                target_wallet_code: Some("1131".into()),
                category_code: None,
                splits: vec![],
                total_minor: 200_000,
                evidence_id: None,
                source_event_id: "ev-transfer-1".into(),
            },
        )
        .unwrap();

    let rep1 = store
        .report("personal-main", &ReportPeriod::month(2026, 1).unwrap())
        .unwrap();
    assert_eq!(rep1.ending_cash_minor, 1_500_000);
    assert_eq!(rep1.income_minor, 0);
    assert_eq!(rep1.expense_minor, 0);
    assert!(rep1.savings_rate_bps.is_none()); // Zero denominator returns None

    // Split expense: 125k (Makan 75k + Transport 50k) from Kas Dompet
    let bad_split = QuickEntryRequest {
        kind: QuickEntryKind::Expense,
        local_date: "2026-01-06".into(),
        note: "Split salah".into(),
        wallet_code: "1131".into(),
        target_wallet_code: None,
        category_code: None,
        splits: vec![
            SplitAllocation {
                category_code: "6100".into(),
                amount_minor: 75_000,
            },
            SplitAllocation {
                category_code: "6110".into(),
                amount_minor: 40_000,
            },
        ],
        total_minor: 125_000,
        evidence_id: None,
        source_event_id: "ev-bad-split".into(),
    };
    assert!(store.post_quick_entry("personal-main", &bad_split).is_err());

    let ok_split = QuickEntryRequest {
        splits: vec![
            SplitAllocation {
                category_code: "6100".into(),
                amount_minor: 75_000,
            },
            SplitAllocation {
                category_code: "6110".into(),
                amount_minor: 50_000,
            },
        ],
        source_event_id: "ev-ok-split".into(),
        ..bad_split
    };
    let split_j = store.post_quick_entry("personal-main", &ok_split).unwrap();

    // Credit card purchase 150k (Dr 6100 Cr 2110) + repayment 150k (Dr 2110 Cr 1130)
    store
        .post_quick_entry(
            "personal-main",
            &QuickEntryRequest {
                kind: QuickEntryKind::Expense,
                local_date: "2026-01-07".into(),
                note: "Makan pakai kartu kredit".into(),
                wallet_code: "2110".into(),
                target_wallet_code: None,
                category_code: Some("6100".into()),
                splits: vec![],
                total_minor: 150_000,
                evidence_id: None,
                source_event_id: "ev-cc-spend".into(),
            },
        )
        .unwrap();
    store
        .post_quick_entry(
            "personal-main",
            &QuickEntryRequest {
                kind: QuickEntryKind::DebtRepayment,
                local_date: "2026-01-10".into(),
                note: "Bayar tagihan kartu kredit".into(),
                wallet_code: "1130".into(),
                target_wallet_code: Some("2110".into()),
                category_code: None,
                splits: vec![],
                total_minor: 150_000,
                evidence_id: None,
                source_event_id: "ev-cc-repay".into(),
            },
        )
        .unwrap();

    let rep2 = store
        .report("personal-main", &ReportPeriod::month(2026, 1).unwrap())
        .unwrap();
    // Expense counted ONCE (125k + 150k = 275k), repayment did not double count!
    assert_eq!(rep2.expense_minor, 275_000);
    assert_eq!(rep2.total_liabilities_minor, 0);
    assert_eq!(rep2.ending_cash_minor, 1_500_000 - 275_000);

    // Reverse split_j and confirm immutable history
    store
        .reverse_journal("personal-main", &split_j.id, "2026-01-12", "Salah catat")
        .unwrap();
    let rep3 = store
        .report("personal-main", &ReportPeriod::month(2026, 1).unwrap())
        .unwrap();
    assert_eq!(rep3.expense_minor, 150_000);
}

#[test]
fn t03_leap_day_and_quarter_boundaries_reconcile() {
    let dir = tempfile::tempdir().unwrap();
    let mut store = MobileStore::open(dir.path(), "leap-ws", test_key(2)).unwrap();
    store
        .create_workspace(
            "leap-ws",
            "Uji Tanggal",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();
    store
        .post_journal(
            "leap-ws",
            &JournalDraft {
                local_date: "2024-02-29".into(),
                timezone: "Asia/Jakarta".into(),
                note: "Gaji kabisat".into(),
                lines: vec![
                    PostingLine::debit("1100", 5_000_000),
                    PostingLine::credit("4100", 5_000_000),
                ],
                evidence_id: None,
                source_event_id: "leap-1".into(),
            },
        )
        .unwrap();
    let q1 = store
        .report("leap-ws", &ReportPeriod::quarter(2024, 1).unwrap())
        .unwrap();
    let feb = store
        .report("leap-ws", &ReportPeriod::month(2024, 2).unwrap())
        .unwrap();
    let mar = store
        .report("leap-ws", &ReportPeriod::month(2024, 3).unwrap())
        .unwrap();
    assert_eq!(feb.income_minor, 5_000_000);
    assert_eq!(mar.income_minor, 0);
    assert_eq!(mar.ending_cash_minor, 5_000_000);
    assert_eq!(q1.income_minor, 5_000_000);
}

#[test]
fn t04_ocr_parser_extracts_indonesian_receipt_and_marks_confidence() {
    let structured = "Pemasok: PT Contoh Alat Tulis\nNomor: INV-2026-014\nTanggal: 2026-09-15\nTotal: Rp 125.000";
    let parsed = parse_ocr_text(structured);
    assert_eq!(parsed.vendor, "PT Contoh Alat Tulis");
    assert_eq!(parsed.reference_no, "INV-2026-014");
    assert_eq!(parsed.doc_date, "2026-09-15");
    assert_eq!(parsed.total_minor, Some(125_000));
    assert_eq!(parsed.total_confidence, FieldConfidence::High);

    let thermal = "WARUNG KOPI NUSANTARA\n15/09/2026\nKopi Susu 22.000\nTOTAL BAYAR Rp 44.000\nTUNAI 50.000\nKEMBALI 6.000";
    let parsed_t = parse_ocr_text(thermal);
    assert_eq!(parsed_t.vendor, "WARUNG KOPI NUSANTARA");
    assert_eq!(parsed_t.doc_date, "2026-09-15");
    assert_eq!(parsed_t.total_minor, Some(44_000));
    assert_eq!(parsed_t.total_confidence, FieldConfidence::Low);

    let empty = parse_ocr_text("");
    assert_eq!(empty.total_minor, None);
    assert_eq!(empty.total_confidence, FieldConfidence::Unknown);
}

#[test]
fn t06_workspace_isolation_and_pos_cash_variance() {
    let dir = tempfile::tempdir().unwrap();
    let mut biz = MobileStore::open(dir.path(), "biz-a", test_key(3)).unwrap();
    biz.create_workspace(
        "biz-a",
        "PT Nusantara",
        WorkspaceMode::Business,
        "IDR",
        "Asia/Jakarta",
        Some("ENT-1"),
    )
    .unwrap();

    let pos = biz
        .record_pos_cash_count(
            "biz-a",
            "PUSAT",
            "2026-12-03",
            500_000,
            1_200_000,
            50_000,
            0,
            100_000,
            1_540_000,
            "Tutup kasir shift malam",
        )
        .unwrap();
    assert_eq!(pos.expected_cash_minor, 1_550_000);
    assert_eq!(pos.variance_minor, -10_000);

    // Personal store cannot accept business capture
    let mut pers = MobileStore::open(dir.path(), "pers-a", test_key(4)).unwrap();
    pers.create_workspace(
        "pers-a",
        "Pribadi",
        WorkspaceMode::Personal,
        "IDR",
        "Asia/Jakarta",
        None,
    )
    .unwrap();
    let cap = BusinessCapture {
        id: "".into(),
        workspace_id: "pers-a".into(),
        event_id: "".into(),
        revision: 1,
        kind: CaptureKind::Expense,
        branch_id: "PUSAT".into(),
        cost_center: "".into(),
        counterparty: "Toko".into(),
        local_date: "2026-12-03".into(),
        amount_minor: 50_000,
        account_code: "6100".into(),
        payment_account_code: "1110".into(),
        note: "Belanja".into(),
        state: CaptureState::Draft,
        rejection_reason: None,
        desktop_journal_id: None,
        evidence_id: None,
    };
    assert!(pers.save_business_capture("pers-a", &cap).is_err());
}

#[test]
fn t09_t10_t11_encryption_backup_csv_safety_and_malformed_fplus() {
    let dir = tempfile::tempdir().unwrap();
    let mut store = MobileStore::open(dir.path(), "sec-ws", test_key(9)).unwrap();
    store
        .create_workspace(
            "sec-ws",
            "=cmd|' /C calc'!A0",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();
    let ev = store
        .store_evidence_encrypted(
            "sec-ws",
            "image/jpeg",
            b"fake-jpeg-bytes-1234",
            "Total: 85000",
        )
        .unwrap();
    let (_, decrypted) = store.read_evidence_decrypted("sec-ws", &ev.id).unwrap();
    assert_eq!(decrypted, b"fake-jpeg-bytes-1234");

    // CSV formula neutralization
    assert_eq!(sanitize_csv_cell("=SUM(A1:A2)"), "'=SUM(A1:A2)");
    let rep = store
        .report("sec-ws", &ReportPeriod::month(2026, 12).unwrap())
        .unwrap();
    let csv = export_report_csv(&rep).unwrap();
    assert!(csv.contains("'=cmd|"));

    // Encrypted backup + restore + wrong passphrase rejection
    let bak = dir.path().join("mobile.fplusbak");
    store
        .export_encrypted_backup("sec-ws", "rahasia-kuat-123", &bak)
        .unwrap();
    let raw_bak = std::fs::read(&bak).unwrap();
    assert!(
        !raw_bak
            .windows(b"fake-jpeg-bytes-1234".len())
            .any(|w| w == b"fake-jpeg-bytes-1234")
    );

    let restore_dir = tempfile::tempdir().unwrap();
    assert!(
        MobileStore::restore_encrypted_backup(
            restore_dir.path(),
            "salah-sandi",
            &bak,
            test_key(10)
        )
        .is_err()
    );
    let (restored, ws_id) = MobileStore::restore_encrypted_backup(
        restore_dir.path(),
        "rahasia-kuat-123",
        &bak,
        test_key(10),
    )
    .unwrap();
    assert_eq!(ws_id, "sec-ws");
    let (_, dec2) = restored.read_evidence_decrypted("sec-ws", &ev.id).unwrap();
    assert_eq!(dec2, b"fake-jpeg-bytes-1234");

    // Malformed .fplus path traversal / tampered package rejection
    let (dev_id, sec_hex, _) = store.device_identity().unwrap();
    let mut pkg = build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::PersonalLedger,
            workspace_id: "sec-ws".into(),
            entity_id: None,
            device_id: dev_id,
            signing_secret_hex: sec_hex,
            events: vec![],
            evidence_blobs: BTreeMap::new(),
            reference: None,
            snapshot: None,
            acks: None,
            personal_finance: None,
        },
        "transfer-123",
    )
    .unwrap();
    assert!(inspect_and_verify_fplus(&pkg, "transfer-123", None).is_ok());
    let last = pkg.len() - 1;
    pkg[last] ^= 0xFF; // Tamper AEAD ciphertext
    assert!(inspect_and_verify_fplus(&pkg, "transfer-123", None).is_err());

    // Zip traversal payload wrapped in valid AEAD passphrase envelope
    let mut bad_zip = Vec::new();
    {
        let mut zw = ZipWriter::new(std::io::Cursor::new(&mut bad_zip));
        zw.start_file("../../evil.txt", SimpleFileOptions::default())
            .unwrap();
        zw.write_all(b"evil").unwrap();
        zw.finish().unwrap();
    }
    let bad_env =
        finance_core::crypto::encrypt_passphrase_envelope(b"FPLUS1", "pass", &bad_zip).unwrap();
    assert!(inspect_and_verify_fplus(&bad_env, "pass", None).is_err());
}

#[test]
fn t07_device_signing_secret_wrapped_at_rest_and_migrated() {
    let dir = tempfile::tempdir().unwrap();
    let store = MobileStore::open(dir.path(), "wrap-ws", test_key(7)).unwrap();
    let (dev_id, sec_hex, pub_hex) = store.device_identity().unwrap();
    assert_eq!(sec_hex.len(), 64);

    // Direct SQLite inspection must NOT expose raw plaintext hex secret
    let db_path = store.data_dir().join("ledger.sqlite");
    let raw_conn = rusqlite::Connection::open(&db_path).unwrap();
    let stored_secret: String = raw_conn
        .query_row(
            "SELECT signing_secret_hex FROM device_identity WHERE id=1",
            [],
            |r| r.get(0),
        )
        .unwrap();
    assert!(
        stored_secret.starts_with("enc:"),
        "signing_secret_hex must be encrypted at rest, got: {stored_secret}"
    );
    assert_ne!(stored_secret, sec_hex);

    // Signed .fplus package built from decrypted device_identity verifies cleanly
    let pkg = build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::PersonalLedger,
            workspace_id: "wrap-ws".into(),
            entity_id: None,
            device_id: dev_id.clone(),
            signing_secret_hex: sec_hex,
            events: vec![],
            evidence_blobs: BTreeMap::new(),
            reference: None,
            snapshot: None,
            acks: None,
            personal_finance: None,
        },
        "wrap-pass-123",
    )
    .unwrap();
    assert!(inspect_and_verify_fplus(&pkg, "wrap-pass-123", Some(&pub_hex)).is_ok());

    // Wrong master_key cannot unwrap device signing key
    drop(store);
    let wrong_store = MobileStore::open(dir.path(), "wrap-ws", test_key(99)).unwrap();
    assert!(wrong_store.device_identity().is_err());
    drop(wrong_store);

    // Legacy plaintext migration on MobileStore::open
    let (legacy_sec, legacy_pub) = finance_core::crypto::generate_signing_keypair();
    raw_conn
        .execute(
            "UPDATE device_identity SET signing_secret_hex=?1, signing_pubkey_hex=?2 WHERE id=1",
            rusqlite::params![legacy_sec, legacy_pub],
        )
        .unwrap();
    drop(raw_conn);

    let mut migrated_store = MobileStore::open(dir.path(), "wrap-ws", test_key(7)).unwrap();
    let (m_dev, m_sec, m_pub) = migrated_store.device_identity().unwrap();
    assert_eq!(m_dev, dev_id);
    assert_eq!(m_sec, legacy_sec);
    assert_eq!(m_pub, legacy_pub);

    let verify_conn = rusqlite::Connection::open(&db_path).unwrap();
    let migrated_raw: String = verify_conn
        .query_row(
            "SELECT signing_secret_hex FROM device_identity WHERE id=1",
            [],
            |r| r.get(0),
        )
        .unwrap();
    assert!(migrated_raw.starts_with("enc:"));

    // Cross-device backup & restore re-wraps device signing secret under new master key
    migrated_store
        .create_workspace(
            "wrap-ws",
            "Ruang Uji",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();
    let bak_path = dir.path().join("cross_device.fplusbak");
    migrated_store
        .export_encrypted_backup("wrap-ws", "strong-bak-pass", &bak_path)
        .unwrap();
    let restore_dir = tempfile::tempdir().unwrap();
    let (restored, ws_id) = MobileStore::restore_encrypted_backup(
        restore_dir.path(),
        "strong-bak-pass",
        &bak_path,
        test_key(10),
    )
    .unwrap();
    assert_eq!(ws_id, "wrap-ws");
    let (r_dev, r_sec, r_pub) = restored.device_identity().unwrap();
    assert_eq!(r_dev, dev_id);
    assert_eq!(r_sec, legacy_sec);
    assert_eq!(r_pub, legacy_pub);
}
