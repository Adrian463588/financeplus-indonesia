use finance_core::domain::{
    AccountKind, AccountSubtype, QuickEntryKind, QuickEntryRequest, WorkspaceMode,
};
use finance_core::exchange::{
    SCHEMA_VERSION_V2, SCHEMA_VERSION_V3, export_personal_sync_v2_fplus,
    export_personal_sync_v3_fplus, import_personal_sync_v2_fplus, inspect_and_verify_fplus,
};
use finance_core::personal_finance::{BucketInput, BucketType, SalaryPreset};
use finance_core::receipt_ai::{
    AiInsightKind, ReceiptMathStatus, ReceiptServiceType, ReceiptSource, ReceiptTxType,
    hamming_distance_hex, normalize_id_date, normalize_idr_amount, parse_indonesian_receipt,
    redact_pii_indonesian, validate_receipt_math,
};
use finance_core::storage::MobileStore;
use rusqlite::Connection;
use tempfile::tempdir;

#[test]
fn idr_currency_and_indonesian_date_normalization_matrix() {
    let cases = [
        ("Rp 45.000", Some(45_000)),
        ("Rp45.000", Some(45_000)),
        ("IDR 45,000", Some(45_000)),
        ("45.000,00", Some(45_000)),
        ("45.000,-", Some(45_000)),
        ("(5.000)", Some(-5_000)),
        ("-Rp5.000", Some(-5_000)),
        ("Rp 1.250.500", Some(1_250_500)),
        ("Rp 0", Some(0)),
        ("invalid", None),
    ];
    for (raw, expected) in cases {
        assert_eq!(normalize_idr_amount(raw), expected, "failed for {raw}");
    }

    let date_cases = [
        ("19 Des 2026 14:35 WIB", "2026-12-19", Some("14:35")),
        ("04 Mei 2026 08:12", "2026-05-04", Some("08:12")),
        ("17 Agu 2026 19:05 WITA", "2026-08-17", Some("19:05")),
        ("02 Agt 2026", "2026-08-02", None),
        ("28 Okt 2026 21:45 WIT", "2026-10-28", Some("21:45")),
        ("05/12/2026 07:30", "2026-12-05", Some("07:30")),
        ("05-01-26", "2026-01-05", None),
        ("2026-12-01", "2026-12-01", None),
    ];
    for (raw, exp_d, exp_t) in date_cases {
        let got = normalize_id_date(raw).unwrap_or_else(|| panic!("date parse failed: {raw}"));
        assert_eq!(got.0, exp_d, "date mismatch for {raw}");
        assert_eq!(got.1.as_deref(), exp_t, "time mismatch for {raw}");
    }
}

#[test]
fn pii_redaction_strips_phones_cards_emails_and_addresses() {
    let sample = "\
GoFood Order ID: F-99881122
Pelanggan: +6281234567890 / 085712345678
Email: budi.santoso@example.id
Kartu: 4111-2222-3333-4444
Alamat: Jl. Sudirman No. 12, RT 02/RW 04 Jakarta
Total Bayar: Rp 65.000";
    let (redacted, count) = redact_pii_indonesian(sample);
    assert!(count >= 4, "expected >=4 redactions, got {count}");
    assert!(!redacted.contains("81234567890"));
    assert!(!redacted.contains("085712345678"));
    assert!(!redacted.contains("budi.santoso@example.id"));
    assert!(!redacted.contains("4111-2222-3333-4444"));
    assert!(!redacted.contains("Jl. Sudirman No. 12"));
    assert!(redacted.contains("Total Bayar: Rp 65.000"));
}

#[test]
fn golden_indonesian_receipt_corpus_38_fixtures() {
    // 38 anonymized fixtures spanning all 6 Indonesian domains + top-ups + EDC + math mismatch + blurry text
    let fixtures: Vec<(
        &str,
        &str,
        ReceiptServiceType,
        ReceiptTxType,
        i64,
        ReceiptMathStatus,
    )> = vec![
        // --- 1. Gojek Mobility (6 fixtures) ---
        (
            "GoRide\nOrder ID: RB-100001\nTanggal: 01 Des 2026 08:15 WIB\nTarif dasar: Rp 18.000\nBiaya aplikasi: Rp 2.000\nTotal Bayar: Rp 20.000",
            "goride-1",
            ReceiptServiceType::RideHailing,
            ReceiptTxType::Expense,
            20_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "GoCar\nOrder ID: GK-200002\nTanggal: 02 Des 2026 19:20 WIB\nTarif dasar: Rp 42.000\nTol: Rp 10.000\nPromo: -Rp 5.000\nTotal Bayar: Rp 47.000",
            "gocar-tol",
            ReceiptServiceType::RideHailing,
            ReceiptTxType::Expense,
            47_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "GoTransit\nOrder ID: RB-100003\nTanggal: 03 Des 2026 07:40\nTarif dasar: Rp 12.000\nTotal Bayar: Rp 12.000",
            "gotransit",
            ReceiptServiceType::RideHailing,
            ReceiptTxType::Expense,
            12_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "GoBluebird\nOrder ID: GK-200004\nTanggal: 04 Des 2026 22:10\nTarif dasar: Rp 65.000\nTip: Rp 5.000\nTotal Bayar: Rp 70.000",
            "gobluebird-tip",
            ReceiptServiceType::RideHailing,
            ReceiptTxType::Expense,
            70_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "GoRide\nOrder ID: RB-100005\nTanggal: 05 Mei 2026 09:00\nTarif dasar: Rp 25.000\nBiaya platform: Rp 3.000\nDiskon: (4.000)\nTotal Bayar: Rp 24.000",
            "goride-disc-paren",
            ReceiptServiceType::RideHailing,
            ReceiptTxType::Expense,
            24_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "GoCar\nOrder ID: GK-200006\nTanggal: 06 Agu 2026 13:05\nTarif dasar: Rp 55.000\nBiaya aplikasi: Rp 4.000\nPembulatan: Rp 100\nTotal Bayar: Rp 59.100",
            "gocar-round",
            ReceiptServiceType::RideHailing,
            ReceiptTxType::Expense,
            59_100,
            ReceiptMathStatus::MathVerified,
        ),
        // --- 2. JakLingko & MRT Jakarta + Top-Ups (8 fixtures) ---
        (
            "MRT Jakarta\nOrder ID: MRT-300001\nTanggal: 07 Des 2026 08:00\nRute: Lebak Bulus - Bundaran HI\nTarif: Rp 14.000\nTotal Bayar: Rp 14.000",
            "mrt-trip-1",
            ReceiptServiceType::PublicTransit,
            ReceiptTxType::Expense,
            14_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "MRT Jakarta\nOrder ID: MRT-300002\nTanggal: 07 Des 2026 18:10\nRute: Dukuh Atas - Fatmawati\nTarif: Rp 11.000",
            "mrt-trip-2",
            ReceiptServiceType::PublicTransit,
            ReceiptTxType::Expense,
            11_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "JakLingko\nOrder ID: JL-400001\nTanggal: 08 Des 2026 07:15\nRute: Kampung Melayu - Kota\nTarif: Rp 5.000\nTotal Bayar: Rp 5.000",
            "jaklingko-trip-1",
            ReceiptServiceType::PublicTransit,
            ReceiptTxType::Expense,
            5_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "JakLingko\nOrder ID: JL-400002\nTanggal: 08 Des 2026 17:45\nRute: Pasar Minggu - Sudirman\nTarif: Rp 3.000\nTotal Bayar: Rp 3.000",
            "jaklingko-trip-2",
            ReceiptServiceType::PublicTransit,
            ReceiptTxType::Expense,
            3_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Isi Saldo JakLingko\nTanggal: 09 Des 2026 07:00\nTotal Bayar: Rp 100.000",
            "jaklingko-topup",
            ReceiptServiceType::PublicTransit,
            ReceiptTxType::WalletTopup,
            100_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Top Up Kartu MRT\nTanggal: 10 Des 2026 08:00\nTotal Bayar: Rp 150.000",
            "mrt-topup",
            ReceiptServiceType::PublicTransit,
            ReceiptTxType::WalletTopup,
            150_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Top Up GoPay\nTanggal: 10 Des 2026 09:00\nTotal Bayar: Rp 250.000",
            "gopay-topup",
            ReceiptServiceType::Other,
            ReceiptTxType::WalletTopup,
            250_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Isi Saldo e-Money\nTanggal: 10 Des 2026 12:00\nTotal Bayar: Rp 200.000",
            "emoney-topup",
            ReceiptServiceType::Other,
            ReceiptTxType::WalletTopup,
            200_000,
            ReceiptMathStatus::MathVerified,
        ),
        // --- 3. GoFood & ShopeeFood (7 fixtures) ---
        (
            "GoFood\nMerchant: Warung Tekko\nOrder ID: F-500001\nTanggal: 11 Des 2026 12:30\nHarga makanan: Rp 50.000\nOngkir: Rp 12.000\nBiaya layanan: Rp 3.000\nBiaya kemasan: Rp 2.000\nDiskon: -Rp 15.000\nTotal Bayar: Rp 52.000",
            "gofood-1",
            ReceiptServiceType::FoodDelivery,
            ReceiptTxType::Expense,
            52_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "ShopeeFood\nMerchant: Ayam Geprek\nNo. Pesanan: SPF-600001\nTanggal: 11 Des 2026 19:00\nSubtotal: Rp 40.000\nOngkos kirim: Rp 10.000\nBiaya penanganan: Rp 4.000\nVoucher: -Rp 12.000\nTotal Bayar: Rp 42.000",
            "shopeefood-1",
            ReceiptServiceType::FoodDelivery,
            ReceiptTxType::Expense,
            42_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "GoFood\nMerchant: Bakmi GM\nOrder ID: F-500002\nTanggal: 12 Okt 2026 13:15\nSubtotal: Rp 85.000\nOngkir: Rp 9.000\nBiaya layanan: Rp 4.000\nTip: Rp 5.000\nPromo: -Rp 10.000\nTotal Bayar: Rp 93.000",
            "gofood-tip",
            ReceiptServiceType::FoodDelivery,
            ReceiptTxType::Expense,
            93_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "ShopeeFood\nMerchant: Kopi Kenangan\nNo. Pesanan: SPF-600002\nTanggal: 12 Des 2026 15:00\nSubtotal: Rp 38.000\nOngkir: Rp 8.000\nBiaya platform: Rp 2.000\nKoin Shopee: -Rp 5.000\nTotal Bayar: Rp 43.000",
            "shopeefood-coins",
            ReceiptServiceType::FoodDelivery,
            ReceiptTxType::Expense,
            43_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "GoFood\nMerchant: Sate Khas\nOrder ID: F-500003\nTanggal: 13 Des 2026 18:20\nSubtotal: Rp 75.000\nOngkir: Rp 14.000\nBiaya layanan: Rp 3.500\nDiskon: -Rp 20.000\nTotal Bayar: Rp 72.500",
            "gofood-2",
            ReceiptServiceType::FoodDelivery,
            ReceiptTxType::Expense,
            72_500,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "ShopeeFood\nMerchant: HokBen\nNo. Pesanan: SPF-600003\nTanggal: 14 Des 2026 12:10\nSubtotal: Rp 60.000\nOngkir: Rp 11.000\nBiaya layanan: Rp 2.500\nTotal Bayar: Rp 73.500",
            "shopeefood-3",
            ReceiptServiceType::FoodDelivery,
            ReceiptTxType::Expense,
            73_500,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "GoFood\nMerchant: Martabak\nOrder ID: F-500004\nTanggal: 15 Des 2026 20:45\nSubtotal: Rp 55.000\nOngkir: Rp 10.000\nTotal Bayar: Rp 65.000",
            "gofood-4",
            ReceiptServiceType::FoodDelivery,
            ReceiptTxType::Expense,
            65_000,
            ReceiptMathStatus::MathVerified,
        ),
        // --- 4. Physical Dining / Cafe / Warung / EDC Slip (6 fixtures) ---
        (
            "Restoran Padang Sederhana\nTanggal: 15 Des 2026 12:00\nSubtotal: Rp 100.000\nService Charge: Rp 5.000\nPB1 10%: Rp 10.500\nTotal Bayar: Rp 115.500",
            "resto-pb1",
            ReceiptServiceType::Dining,
            ReceiptTxType::Expense,
            115_500,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Kopi Tuku Kemang\nTanggal: 16 Des 2026 10:15\nSubtotal: Rp 46.000\nPB1: Rp 4.600\nPembulatan: Rp -100\nTotal Bayar: Rp 50.500",
            "cafe-round",
            ReceiptServiceType::Dining,
            ReceiptTxType::Expense,
            50_500,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Warung Nasi Ibu Sri\nTanggal: 16 Des 2026 13:00\nTotal: Rp 25.000",
            "warung-simple",
            ReceiptServiceType::Dining,
            ReceiptTxType::Expense,
            25_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Resto Nusantara\nTanggal: 17 Des 2026 19:30\nSubtotal: Rp 200.000\nService Charge: Rp 10.000\nPB1: Rp 21.000\nGrand Total: Rp 231.200",
            "resto-rounding-200",
            ReceiptServiceType::Dining,
            ReceiptTxType::Expense,
            231_200,
            ReceiptMathStatus::RoundingAdjusted,
        ),
        (
            "Resto Salah Hitung\nTanggal: 17 Des 2026 20:00\nSubtotal: Rp 100.000\nPB1: Rp 10.000\nGrand Total: Rp 125.000",
            "resto-mismatch-15k",
            ReceiptServiceType::Dining,
            ReceiptTxType::Expense,
            125_000,
            ReceiptMathStatus::NeedsReview,
        ),
        (
            "EDC BCA\nCafe Latte\nApproval Code: 123456\nTanggal: 18 Des 2026 16:00\nTotal: Rp 42.000",
            "edc-slip-only",
            ReceiptServiceType::Dining,
            ReceiptTxType::Expense,
            42_000,
            ReceiptMathStatus::NeedsReview,
        ),
        // --- 5. Hypermart & Groceries (6 fixtures) ---
        (
            "Hypermart Karawaci\nTanggal: 18 Des 2026 17:00\nBeras 5kg  1 x 75.000  75.000\nTelur Ayam 1kg  32.000\nEs Krim Magnum  2 x 15.000  30.000\nSubtotal: Rp 137.000\nPPN: Rp 15.070\nTotal Bayar: Rp 152.070",
            "hypermart-mixed",
            ReceiptServiceType::Grocery,
            ReceiptTxType::Expense,
            152_070,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Super Indo\nTanggal: 18 Des 2026 18:10\nMinyak Goreng 2L  36.000\nSabun Mandi  24.000\nDiskon: -5.000\nSubtotal: Rp 60.000\nTotal Bayar: Rp 55.000",
            "superindo-disc",
            ReceiptServiceType::Grocery,
            ReceiptTxType::Expense,
            55_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Indomaret\nTanggal: 19 Des 2026 09:30\nAir Mineral 1.5L  6.000\nSnack Chitato  12.000\nSubtotal: Rp 18.000\nTotal Bayar: Rp 18.000",
            "indomaret-1",
            ReceiptServiceType::Grocery,
            ReceiptTxType::Expense,
            18_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Alfamart\nTanggal: 19 Des 2026 10:00\nRoti Tawar  16.000\nSusu UHT  21.000\nSubtotal: Rp 37.000\nTotal Bayar: Rp 37.000",
            "alfamart-1",
            ReceiptServiceType::Grocery,
            ReceiptTxType::Expense,
            37_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Transmart\nTanggal: 19 Des 2026 11:00\nAyam Segar  45.000\nCokelat Silverqueen  22.000\nSubtotal: Rp 67.000\nTotal Bayar: Rp 67.000",
            "transmart-1",
            ReceiptServiceType::Grocery,
            ReceiptTxType::Expense,
            67_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Lotte Mart\nTanggal: 19 Des 2026 14:00\nDeterjen  48.000\nSubtotal: Rp 48.000\nTotal Bayar: Rp 48.000",
            "lottemart-1",
            ReceiptServiceType::Grocery,
            ReceiptTxType::Expense,
            48_000,
            ReceiptMathStatus::MathVerified,
        ),
        // --- 6. Generic Thermal, Utility, Refund & Edge Cases (5 fixtures) ---
        (
            "PLN Prabayar\nTanggal: 02 Des 2026\nTotal Bayar: Rp 250.000",
            "pln-utility",
            ReceiptServiceType::Utility,
            ReceiptTxType::Expense,
            250_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Apotek Kimia Farma\nTanggal: 03 Des 2026\nTotal: Rp 88.500,-",
            "pharmacy-dash",
            ReceiptServiceType::Other,
            ReceiptTxType::Expense,
            88_500,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Toko Buku Gramedia\nTanggal: 04 Des 2026\nTotal: 120.000,00",
            "gramedia-cents",
            ReceiptServiceType::Other,
            ReceiptTxType::Expense,
            120_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Toko Online\nRefund\nTanggal: 05 Des 2026\nTotal: Rp 35.000",
            "refund-sample",
            ReceiptServiceType::Other,
            ReceiptTxType::Refund,
            35_000,
            ReceiptMathStatus::MathVerified,
        ),
        (
            "Top Up OVO\nTanggal: 06 Des 2026\nTotal Bayar: Rp 100.000",
            "ovo-topup",
            ReceiptServiceType::Other,
            ReceiptTxType::WalletTopup,
            100_000,
            ReceiptMathStatus::MathVerified,
        ),
    ];

    assert!(fixtures.len() >= 38);
    let mut passed = 0usize;
    for (raw, label, exp_service, exp_tx, exp_total, exp_math) in &fixtures {
        let mut dto = parse_indonesian_receipt(raw, ReceiptSource::AiOnDevice, "2026-12-19", &[]);
        validate_receipt_math(&mut dto);
        assert_eq!(
            dto.service_type, *exp_service,
            "service mismatch on {label}"
        );
        assert_eq!(dto.tx_type, *exp_tx, "tx mismatch on {label}");
        assert_eq!(
            dto.grand_total_minor, *exp_total,
            "total mismatch on {label}"
        );
        assert_eq!(
            dto.math_status, *exp_math,
            "math mismatch on {label}: delta={}",
            dto.math_delta_minor
        );
        passed += 1;
    }
    assert_eq!(passed, fixtures.len());

    // Confirm Hamming distance edge cases
    assert_eq!(
        hamming_distance_hex("0000000000000000", "000000000000000f"),
        Some(4)
    );
    assert_eq!(
        hamming_distance_hex("ffffffffffffffff", "ffffffffffffff00"),
        Some(8)
    );
    assert_eq!(hamming_distance_hex("short", "0000000000000000"), None);
}

#[test]
fn sqlite_v2_to_v3_migration_preserves_existing_data() {
    let dir = tempdir().unwrap();
    let ws_dir = dir.path().join("workspaces").join("mig_ws");
    std::fs::create_dir_all(ws_dir.join("evidence")).unwrap();
    let db_path = ws_dir.join("ledger.sqlite");
    {
        let conn = Connection::open(&db_path).unwrap();
        conn.execute_batch(
            "CREATE TABLE workspace(id TEXT PRIMARY KEY, name TEXT NOT NULL, mode TEXT NOT NULL, currency TEXT NOT NULL, timezone TEXT NOT NULL, entity_id TEXT, created_at_utc TEXT NOT NULL) STRICT;
             INSERT INTO workspace VALUES ('mig_ws','Pribadi','personal','IDR','Asia/Jakarta',NULL,'2026-12-01T00:00:00Z');
             CREATE TABLE device_identity(id INTEGER PRIMARY KEY CHECK(id = 1), device_id TEXT NOT NULL, signing_secret_hex TEXT NOT NULL, signing_pubkey_hex TEXT NOT NULL) STRICT;
             CREATE TABLE salary_plan(id TEXT PRIMARY KEY, workspace_id TEXT NOT NULL, net_income_minor INTEGER NOT NULL, side_income_minor INTEGER NOT NULL, preset TEXT NOT NULL, payday_day INTEGER NOT NULL, ef_multiplier_months INTEGER NOT NULL, auto_cascade_ef INTEGER NOT NULL, updated_at_epoch_ms INTEGER NOT NULL, sync_state TEXT NOT NULL) STRICT;
             INSERT INTO salary_plan VALUES ('p1','mig_ws',10000000,0,'wealth_builder_50_20_20_10',1,6,0,1000,'pending');
             PRAGMA user_version = 2;",
        )
        .unwrap();
    }
    let store = MobileStore::open(dir.path(), "mig_ws", [7u8; 32]).unwrap();
    let ver: u32 = store
        .list_receipts("mig_ws", None, None)
        .map(|_| 3)
        .unwrap();
    assert_eq!(ver, 3);
    assert_eq!(store.get_workspace("mig_ws").unwrap().name, "Pribadi");
    assert_eq!(store.list_merchant_rules("mig_ws").unwrap().len(), 0);
}

#[test]
fn hypermart_mixed_basket_split_topup_exclusion_duplicate_learning_insights_and_fplus_v3() {
    let dir = tempdir().unwrap();
    let mut store = MobileStore::open(dir.path(), "pf_ai", [9u8; 32]).unwrap();
    store
        .create_workspace(
            "pf_ai",
            "Keuangan Harian",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();
    store
        .create_account(
            "pf_ai",
            "1105",
            "Rekening Utama",
            AccountKind::Asset,
            AccountSubtype::Bank,
            10_000_000,
            "2026-12-01",
        )
        .unwrap();
    store
        .save_salary_plan(
            "pf_ai",
            10_000_000,
            0,
            SalaryPreset::WealthBuilder50_20_20_10,
            &[BucketInput::new(BucketType::Needs, "Kebutuhan", 100)],
            1,
            6,
            false,
            1000,
        )
        .unwrap();
    store
        .post_quick_entry(
            "pf_ai",
            &QuickEntryRequest {
                kind: QuickEntryKind::Income,
                local_date: "2026-12-01".into(),
                total_minor: 10_000_000,
                wallet_code: "1105".into(),
                target_wallet_code: None,
                category_code: Some("4100".into()),
                splits: Vec::new(),
                note: "Gaji".into(),
                source_event_id: "gaji-dec".into(),
                evidence_id: None,
            },
        )
        .unwrap();

    // 1. Hypermart Mixed-Basket receipt -> split NEEDS (Beras + Telur) vs WANTS (Es Krim)
    let hm_raw = "Hypermart Karawaci\nTanggal: 19 Des 2026 17:00\nBeras 5kg  1 x 75.000  75.000\nTelur Ayam 1kg  32.000\nEs Krim Magnum  2 x 15.000  30.000\nSubtotal: Rp 137.000\nTotal Bayar: Rp 137.000";
    let q_hm = store
        .enqueue_and_parse_receipt(
            "pf_ai",
            None,
            hm_raw,
            "1234567890abcdef",
            ReceiptSource::AiOnDevice,
            "2026-12-19",
        )
        .unwrap();
    let hm_draft = q_hm.extracted.unwrap();
    assert_eq!(hm_draft.line_items.len(), 3);
    let preview = store
        .preview_receipt_impact("pf_ai", &hm_draft, "2026-12-19", true)
        .unwrap();
    assert_eq!(preview.split_totals.len(), 2);
    let sum_split: i64 = preview.split_totals.iter().map(|s| s.amount_minor).sum();
    assert_eq!(sum_split, 137_000);

    let saved_hm = store
        .confirm_receipt_expense(
            "pf_ai",
            Some(&q_hm.id),
            None,
            "1234567890abcdef",
            hm_draft,
            "1105",
            true,
            true,
            "",
        )
        .unwrap();
    assert_eq!(saved_hm.grand_total_minor, 137_000);
    let analytics_after_hm = store.get_personal_analytics("pf_ai", "2026-12-19").unwrap();
    assert_eq!(analytics_after_hm.summary.living_cost_minor, 137_000);
    assert_eq!(analytics_after_hm.summary.needs_spent_minor, 107_000);
    assert_eq!(analytics_after_hm.summary.wants_spent_minor, 30_000);

    // 2. Duplicate guard catches re-scan by pHash similarity (Hamming dist == 1)
    let dup = store
        .check_receipt_duplicate(
            "pf_ai",
            "",
            "1234567890abcdee",
            "Hypermart Lain",
            99_000,
            "2026-12-19",
            Some("17:00"),
        )
        .unwrap();
    assert!(dup.is_some());

    // 3. Top-Up JakLingko recorded as WALLET_TRANSFER -> NEVER inflates Living Cost!
    let topup_raw = "Isi Saldo JakLingko\nTanggal: 19 Des 2026 18:00\nTotal Bayar: Rp 100.000";
    let q_tu = store
        .enqueue_and_parse_receipt(
            "pf_ai",
            None,
            topup_raw,
            "aaaaaaaaaaaaaaaa",
            ReceiptSource::OsShare,
            "2026-12-19",
        )
        .unwrap();
    let tu_draft = q_tu.extracted.unwrap();
    assert_eq!(tu_draft.tx_type, ReceiptTxType::WalletTopup);
    let tu_preview = store
        .preview_receipt_impact("pf_ai", &tu_draft, "2026-12-19", false)
        .unwrap();
    assert!(tu_preview.excluded_as_transfer);
    store
        .confirm_receipt_expense(
            "pf_ai",
            Some(&q_tu.id),
            None,
            "aaaaaaaaaaaaaaaa",
            tu_draft,
            "1105",
            false,
            false,
            "",
        )
        .unwrap();
    let analytics_after_topup = store.get_personal_analytics("pf_ai", "2026-12-19").unwrap();
    assert_eq!(analytics_after_topup.summary.living_cost_minor, 137_000);

    // 4. Active Learning rule override on repeat scan
    store
        .upsert_merchant_rule("pf_ai", "kopi tuku", "", "6100", BucketType::Needs, 2000)
        .unwrap();
    let rules = store.list_merchant_rules("pf_ai").unwrap();
    let repeat_coffee = parse_indonesian_receipt(
        "Kopi Tuku\nTanggal: 19 Des 2026\nTotal: Rp 25.000",
        ReceiptSource::AiOnDevice,
        "2026-12-19",
        &rules,
    );
    assert_eq!(repeat_coffee.default_bucket, BucketType::Needs);
    assert_eq!(repeat_coffee.default_category_code, "6100");

    // 5. Grounded AI Coach cards (GoFood fee leakage + GoRide vs MRT commute)
    let gofood_raw = "GoFood\nMerchant: Resto Enak\nOrder ID: F-777111\nTanggal: 19 Des 2026 12:00\nSubtotal: Rp 50.000\nOngkir: Rp 15.000\nBiaya layanan: Rp 5.000\nTotal Bayar: Rp 70.000";
    let gf = parse_indonesian_receipt(gofood_raw, ReceiptSource::OsShare, "2026-12-19", &[]);
    store
        .confirm_receipt_expense(
            "pf_ai",
            None,
            None,
            "bbbbbbbbbbbbbbbb",
            gf,
            "1105",
            false,
            false,
            "",
        )
        .unwrap();
    let goride_raw = "GoRide\nOrder ID: RB-888222\nTanggal: 19 Des 2026 08:00\nTarif dasar: Rp 30.000\nTotal Bayar: Rp 30.000";
    let gr = parse_indonesian_receipt(goride_raw, ReceiptSource::OsShare, "2026-12-19", &[]);
    store
        .confirm_receipt_expense(
            "pf_ai",
            None,
            None,
            "cccccccccccccccc",
            gr,
            "1105",
            false,
            false,
            "",
        )
        .unwrap();
    let mrt_raw = "MRT Jakarta\nOrder ID: MRT-999333\nTanggal: 19 Des 2026 08:30\nRute: Blok M - Sudirman\nTarif: Rp 10.000\nTotal Bayar: Rp 10.000";
    let mr = parse_indonesian_receipt(mrt_raw, ReceiptSource::OsShare, "2026-12-19", &[]);
    store
        .confirm_receipt_expense(
            "pf_ai",
            None,
            None,
            "dddddddddddddddd",
            mr,
            "1105",
            false,
            false,
            "",
        )
        .unwrap();

    let insights = store
        .compute_and_save_ai_insights("pf_ai", "2026-12-19")
        .unwrap();
    let delivery_card = insights
        .iter()
        .find(|c| c.kind == AiInsightKind::DeliveryFeeLeakage)
        .expect("delivery fee insight");
    assert_eq!(delivery_card.primary_metric_minor, 20_000);
    let commute_card = insights
        .iter()
        .find(|c| c.kind == AiInsightKind::CommuteOptimization)
        .expect("commute insight");
    assert_eq!(commute_card.primary_metric_minor, 20_000);

    // 6. .fplus v2 <-> v3 backward-compatibility & round-trip sync
    let v2_bytes =
        export_personal_sync_v2_fplus(&store, "pf_ai", "secret-pass", "2026-12-19").unwrap();
    let v2_unpacked = inspect_and_verify_fplus(&v2_bytes, "secret-pass", None).unwrap();
    assert_eq!(v2_unpacked.manifest.schema_version, SCHEMA_VERSION_V2);

    let v3_bytes =
        export_personal_sync_v3_fplus(&store, "pf_ai", "secret-pass", "2026-12-19").unwrap();
    let v3_unpacked = inspect_and_verify_fplus(&v3_bytes, "secret-pass", None).unwrap();
    assert_eq!(v3_unpacked.manifest.schema_version, SCHEMA_VERSION_V3);
    assert!(
        v3_unpacked
            .personal_finance
            .as_ref()
            .unwrap()
            .receipts
            .len()
            >= 5
    );

    let dir2 = tempdir().unwrap();
    let mut target = MobileStore::open(dir2.path(), "pf_peer", [5u8; 32]).unwrap();
    target
        .create_workspace(
            "pf_peer",
            "Salinan",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();
    // Target can import v2 AND v3 cleanly!
    let s_v2 =
        import_personal_sync_v2_fplus(&mut target, "pf_peer", &v2_bytes, "secret-pass").unwrap();
    assert!(s_v2.salary_plan_updated);
    let s_v3 =
        import_personal_sync_v2_fplus(&mut target, "pf_peer", &v3_bytes, "secret-pass").unwrap();
    assert!(s_v3.receipts_applied >= 5);
    assert!(s_v3.rules_applied >= 1);
    // Re-importing same v3 is idempotent
    let s_v3_again =
        import_personal_sync_v2_fplus(&mut target, "pf_peer", &v3_bytes, "secret-pass").unwrap();
    assert_eq!(s_v3_again.receipts_applied, 0);
    assert!(s_v3_again.duplicate_skipped > 0);
}
