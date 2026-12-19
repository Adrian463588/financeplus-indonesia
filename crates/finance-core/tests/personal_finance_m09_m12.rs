use chrono::NaiveDate;
use finance_core::domain::{
    AccountKind, AccountSubtype, QuickEntryKind, QuickEntryRequest, RecurringReminder,
    WorkspaceMode,
};
use finance_core::exchange::{
    export_personal_sync_v2_fplus, import_personal_sync_v2_fplus, inspect_and_verify_fplus,
};
use finance_core::personal_finance::{
    BucketInput, BucketType, BurnRateStatus, EmergencyRiskProfile, Money, RecurringBillStatus,
    SalaryPreset, allocate_salary_hamilton, compute_emergency_fund_status,
    compute_living_cost_pacing, export_monthly_recap_csv, export_monthly_recap_json,
    preset_buckets, resolve_payday_cycle, validate_bucket_percentages,
};
use finance_core::storage::MobileStore;
use tempfile::tempdir;

#[test]
fn m09_money_checked_arithmetic_and_hamilton_exact_rounding() {
    let a = Money::new(10_000, "IDR");
    let b = Money::new(25_000, "IDR");
    assert_eq!(a.checked_add(&b).unwrap().minor_units, 35_000);
    assert!(
        Money::new(10, "IDR")
            .checked_add(&Money::new(5, "USD"))
            .is_err()
    );

    let awkward_salaries = [0_i64, 1, 99, 7_333_333, 10_000_001, 123_456_789_012];
    let custom = vec![
        BucketInput::new(BucketType::Needs, "Kebutuhan", 33),
        BucketInput::new(BucketType::Wants, "Keinginan", 33),
        BucketInput::new(BucketType::Investment, "Investasi", 34),
    ];
    for salary in awkward_salaries {
        let alloc = allocate_salary_hamilton(salary, &custom).unwrap();
        let sum: i128 = alloc.iter().map(|b| i128::from(b.allocated_minor)).sum();
        assert_eq!(sum, i128::from(salary), "drift on salary {salary}");
        assert!(alloc.iter().all(|b| b.allocated_minor >= 0));
    }

    // Specific 7_333_333 * 33% = 2_419_999.89 -> remainder .89 gets +1 -> 2_420_000
    // 7_333_333 * 34% = 2_493_333.22 -> stays 2_493_333
    let exact = allocate_salary_hamilton(7_333_333, &custom).unwrap();
    assert_eq!(exact[0].allocated_minor, 2_420_000);
    assert_eq!(exact[1].allocated_minor, 2_420_000);
    assert_eq!(exact[2].allocated_minor, 2_493_333);
}

#[test]
fn m09_all_presets_sum_to_100_and_custom_validation() {
    for preset in [
        SalaryPreset::Pareto80_20,
        SalaryPreset::Classic50_30_20,
        SalaryPreset::WealthBuilder50_20_20_10,
        SalaryPreset::Starter70_20_10,
    ] {
        let buckets = preset_buckets(preset, false);
        assert!(validate_bucket_percentages(&buckets).is_ok());
        let alloc = allocate_salary_hamilton(15_777_777, &buckets).unwrap();
        let sum: i64 = alloc.iter().map(|b| b.allocated_minor).sum();
        assert_eq!(sum, 15_777_777);
    }

    // Auto-cascade redirects EmergencyFund % into Investment
    let cascaded = preset_buckets(SalaryPreset::WealthBuilder50_20_20_10, true);
    let ef_pct: u8 = cascaded
        .iter()
        .filter(|b| b.bucket_type == BucketType::EmergencyFund)
        .map(|b| b.percent)
        .sum();
    let inv_pct: u8 = cascaded
        .iter()
        .filter(|b| b.bucket_type == BucketType::Investment)
        .map(|b| b.percent)
        .sum();
    assert_eq!(ef_pct, 0);
    assert_eq!(inv_pct, 40);

    let invalid = vec![
        BucketInput::new(BucketType::Needs, "Needs", 60),
        BucketInput::new(BucketType::Wants, "Wants", 30),
    ];
    assert!(validate_bucket_percentages(&invalid).is_err());
}

#[test]
fn m09_emergency_fund_target_and_waterfall() {
    let profile = EmergencyRiskProfile::Single;
    assert_eq!(profile.months(), 6);

    // Month 1 fallback to planned Needs budget (5_000_000) * 6 = 30_000_000
    let st = compute_emergency_fund_status(None, 5_000_000, 6, 10_000_000, 2_000_000);
    assert_eq!(st.target_minor, 30_000_000);
    assert_eq!(st.remaining_minor, 20_000_000);
    assert_eq!(st.estimated_months_to_full, Some(10));
    assert!(!st.is_funded);
    assert!(!st.recommend_cascade_to_investment);

    // Rolling 3-month average overrides planned budget, and 100% funded triggers cascade prompt
    let funded =
        compute_emergency_fund_status(Some(4_000_000), 5_000_000, 9, 36_500_000, 2_000_000);
    assert_eq!(funded.target_minor, 36_000_000);
    assert_eq!(funded.remaining_minor, 0);
    assert_eq!(funded.estimated_months_to_full, Some(0));
    assert!(funded.is_funded);
    assert!(funded.recommend_cascade_to_investment);
}

#[test]
fn m10_payday_cycles_leap_year_and_day_31_clamping() {
    // Calendar month Feb 2024 (leap)
    let feb_leap = resolve_payday_cycle(NaiveDate::from_ymd_opt(2024, 2, 10).unwrap(), 1);
    assert_eq!(feb_leap.start_date, "2024-02-01");
    assert_eq!(feb_leap.end_date, "2024-02-29");
    assert_eq!(feb_leap.total_days, 29);

    // Custom payday 25 across Feb non-leap 2025 (Jan 25 .. Feb 24 = 31 days)
    let p25 = resolve_payday_cycle(NaiveDate::from_ymd_opt(2025, 2, 10).unwrap(), 25);
    assert_eq!(p25.start_date, "2025-01-25");
    assert_eq!(p25.end_date, "2025-02-24");
    assert_eq!(p25.total_days, 31);
    assert_eq!(p25.elapsed_days, 17);
    assert_eq!(p25.remaining_days, 15);

    // Day-31 payday clamping in Feb 2025 non-leap vs Feb 2024 leap
    let c2025 = resolve_payday_cycle(NaiveDate::from_ymd_opt(2025, 2, 28).unwrap(), 31);
    assert_eq!(c2025.start_date, "2025-02-28");
    assert_eq!(c2025.end_date, "2025-03-30");

    let c2024 = resolve_payday_cycle(NaiveDate::from_ymd_opt(2024, 2, 29).unwrap(), 31);
    assert_eq!(c2024.start_date, "2024-02-29");
    assert_eq!(c2024.end_date, "2024-03-30");

    // April has 30 days
    let capr = resolve_payday_cycle(NaiveDate::from_ymd_opt(2026, 4, 15).unwrap(), 31);
    assert_eq!(capr.start_date, "2026-03-31");
    assert_eq!(capr.end_date, "2026-04-29");
}

#[test]
fn m10_burn_rate_safe_to_spend_and_zero_guards() {
    // Budget 6_000_000 over 30 days -> baseline 200_000/day
    // Day 10 elapsed, 21 days remaining (including today), spent 1_500_000 -> BRI = (1.5/6) / (10/30) = 0.75 (OnTrack)
    let healthy = compute_living_cost_pacing(10_000_000, 6_000_000, 1_500_000, 0, 10, 30);
    assert_eq!(healthy.daily_baseline_allowance_minor, 200_000);
    assert_eq!(healthy.daily_safe_to_spend_minor, 214_285);
    assert_eq!(healthy.burn_rate_bps, Some(7_500));
    assert_eq!(healthy.burn_rate_status, BurnRateStatus::OnTrack);
    assert_eq!(healthy.net_savings_rate_bps, Some(8_500));

    // Exact on pace (BRI = 1.00)
    let pace = compute_living_cost_pacing(10_000_000, 6_000_000, 2_000_000, 0, 10, 30);
    assert_eq!(pace.burn_rate_bps, Some(10_000));
    assert_eq!(pace.burn_rate_status, BurnRateStatus::OnPace);

    // Overspending (> 100% consumed) clamps daily safe-to-spend to 0
    let over = compute_living_cost_pacing(10_000_000, 6_000_000, 6_500_000, 0, 10, 30);
    assert_eq!(over.daily_safe_to_spend_minor, 0);
    assert_eq!(over.burn_rate_status, BurnRateStatus::Overspending);

    // Zero income & zero living budget must not panic / divide by zero
    let zero = compute_living_cost_pacing(0, 0, 100_000, 0, 1, 30);
    assert_eq!(zero.burn_rate_bps, None);
    assert_eq!(zero.net_savings_rate_bps, None);
    assert_eq!(zero.daily_baseline_allowance_minor, 0);
}

#[test]
fn m09_m12_sqlite_persistence_cost_of_living_separation_recap_and_fplus_v2() {
    let dir = tempdir().unwrap();
    let key = [42_u8; 32];
    let mut store = MobileStore::open(dir.path(), "pf-test", key).unwrap();
    store
        .create_workspace(
            "pf-test",
            "Keuangan Pribadi",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();

    // Seed opening bank balance
    store
        .create_account(
            "pf-test",
            "1135",
            "BCA Utama",
            AccountKind::Asset,
            AccountSubtype::Bank,
            10_000_000,
            "2026-12-01",
        )
        .unwrap();

    // Configure Salary Plan (50/20/20/10 Wealth-Builder, payday day 1, 6 months EF)
    let plan = store
        .save_salary_plan(
            "pf-test",
            10_000_000,
            0,
            SalaryPreset::WealthBuilder50_20_20_10,
            &[],
            1,
            6,
            false,
            1_765_000_000_000,
        )
        .unwrap();
    assert_eq!(plan.buckets.len(), 4);
    assert_eq!(
        plan.buckets.iter().map(|b| b.allocated_minor).sum::<i64>(),
        10_000_000
    );

    // Log salary income
    store
        .post_quick_entry(
            "pf-test",
            &QuickEntryRequest {
                kind: QuickEntryKind::Income,
                local_date: "2026-12-01".into(),
                note: "Gaji Desember".into(),
                wallet_code: "1100".into(),
                target_wallet_code: None,
                category_code: Some("4100".into()),
                splits: vec![],
                total_minor: 10_000_000,
                evidence_id: None,
                source_event_id: "ev-gaji-dec".into(),
            },
        )
        .unwrap();

    // Execute Payday Split twice (idempotent -> zero duplicate transfers!)
    let split1 = store
        .execute_payday_split("pf-test", "2026-12-01", "1100")
        .unwrap();
    let split2 = store
        .execute_payday_split("pf-test", "2026-12-01", "1100")
        .unwrap();
    assert_eq!(split1.len(), 2); // 1130 EF + 1140 Investment
    assert_eq!(split2.len(), 0); // already executed!

    // Log Needs (500_000) and Wants (150_000)
    store
        .post_quick_entry(
            "pf-test",
            &QuickEntryRequest {
                kind: QuickEntryKind::Expense,
                local_date: "2026-12-03".into(),
                note: "Belanja beras".into(),
                wallet_code: "1100".into(),
                target_wallet_code: None,
                category_code: Some("6100".into()),
                splits: vec![],
                total_minor: 500_000,
                evidence_id: None,
                source_event_id: "ev-needs-1".into(),
            },
        )
        .unwrap();
    store
        .post_quick_entry(
            "pf-test",
            &QuickEntryRequest {
                kind: QuickEntryKind::Expense,
                local_date: "2026-12-04".into(),
                note: "Nonton bioskop".into(),
                wallet_code: "1100".into(),
                target_wallet_code: None,
                category_code: Some("6140".into()),
                splits: vec![],
                total_minor: 150_000,
                evidence_id: None,
                source_event_id: "ev-wants-1".into(),
            },
        )
        .unwrap();

    // Create recurring bill and pay it
    let bill = store
        .create_recurring_reminder(
            "pf-test",
            &RecurringReminder {
                id: String::new(),
                workspace_id: "pf-test".into(),
                title: "Internet".into(),
                kind: QuickEntryKind::Expense,
                amount_minor: 350_000,
                wallet_code: "1100".into(),
                category_code: "6120".into(),
                next_due_date: "2026-12-10".into(),
                cadence_days: 30,
                active: true,
            },
        )
        .unwrap();

    // Verify analytics: Cost of Living = 500_000 + 150_000 = 650_000 (EF 2_000_000 + INV 2_000_000 EXCLUDED!)
    let analytics = store
        .get_personal_analytics("pf-test", "2026-12-05")
        .unwrap();
    assert_eq!(analytics.summary.needs_spent_minor, 500_000);
    assert_eq!(analytics.summary.wants_spent_minor, 150_000);
    assert_eq!(analytics.summary.living_cost_minor, 650_000);
    assert_eq!(analytics.summary.emergency_contributed_minor, 2_000_000);
    assert_eq!(analytics.summary.investment_contributed_minor, 2_000_000);
    assert!(analytics.payday_split_executed);
    assert_eq!(analytics.recurring_bills.len(), 1);
    assert_eq!(
        analytics.recurring_bills[0].status,
        RecurringBillStatus::Upcoming
    );

    store
        .pay_recurring_bill("pf-test", &bill.id, "2026-12-05")
        .unwrap();
    let analytics_after_bill = store
        .get_personal_analytics("pf-test", "2026-12-05")
        .unwrap();
    assert_eq!(
        analytics_after_bill.recurring_bills[0].status,
        RecurringBillStatus::Paid
    );
    assert_eq!(analytics_after_bill.summary.living_cost_minor, 1_000_000);

    // Verify monthly recap CSV + JSON export (formula-safe)
    let recap = store.get_monthly_recap("pf-test", "2026-12-05", 6).unwrap();
    assert_eq!(recap.trends.len(), 6);
    assert_eq!(recap.total_living_cost_minor, 1_000_000);
    let csv = export_monthly_recap_csv(&recap).unwrap();
    assert!(csv.contains("1000000"));
    let json = export_monthly_recap_json(&recap).unwrap();
    assert!(json.contains("\"total_living_cost_minor\": 1000000"));

    // Verify .fplus v2 export -> inspect -> import into second isolated workspace (LWW + duplicate no-op)
    let pkg =
        export_personal_sync_v2_fplus(&store, "pf-test", "sandi-kuat-123", "2026-12-05").unwrap();
    let unpacked = inspect_and_verify_fplus(&pkg, "sandi-kuat-123", None).unwrap();
    assert_eq!(unpacked.manifest.schema_version, 2);
    assert!(unpacked.personal_finance.is_some());

    let dir2 = tempdir().unwrap();
    let mut store2 = MobileStore::open(dir2.path(), "pf-peer", [7_u8; 32]).unwrap();
    store2
        .create_workspace(
            "pf-peer",
            "Peer Copy",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();
    let res1 =
        import_personal_sync_v2_fplus(&mut store2, "pf-peer", &pkg, "sandi-kuat-123").unwrap();
    assert!(res1.salary_plan_updated);
    let res2 =
        import_personal_sync_v2_fplus(&mut store2, "pf-peer", &pkg, "sandi-kuat-123").unwrap();
    assert!(res2.duplicate_skipped > 0);
    assert_eq!(res2.conflicts, 0);
}

#[test]
fn m09_v1_to_v2_sqlite_migration_preserves_existing_data() {
    let dir = tempdir().unwrap();
    let ws_dir = dir.path().join("workspaces").join("legacy-v1");
    std::fs::create_dir_all(ws_dir.join("evidence")).unwrap();
    let db_path = ws_dir.join("ledger.sqlite");
    let conn = rusqlite::Connection::open(&db_path).unwrap();
    // Create minimal v1 schema & seed an existing workspace + journal row
    conn.execute_batch(
        "CREATE TABLE workspace (id TEXT PRIMARY KEY, name TEXT NOT NULL, mode TEXT NOT NULL, currency TEXT NOT NULL, timezone TEXT NOT NULL, entity_id TEXT, created_at_utc TEXT NOT NULL) STRICT;
         CREATE TABLE settings (workspace_id TEXT NOT NULL, key TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY (workspace_id, key)) STRICT;
         CREATE TABLE account (id TEXT PRIMARY KEY, workspace_id TEXT NOT NULL, code TEXT NOT NULL, name TEXT NOT NULL, kind TEXT NOT NULL, subtype TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, UNIQUE(workspace_id, code)) STRICT;
         CREATE TABLE evidence (id TEXT PRIMARY KEY, workspace_id TEXT NOT NULL, sha256 TEXT NOT NULL, mime TEXT NOT NULL, size_bytes INTEGER NOT NULL, encrypted_path TEXT NOT NULL, ocr_raw_text TEXT NOT NULL, vendor TEXT NOT NULL DEFAULT '', reference_no TEXT NOT NULL DEFAULT '', doc_date TEXT NOT NULL DEFAULT '', total_minor INTEGER, confidence TEXT NOT NULL, reviewed INTEGER NOT NULL DEFAULT 0) STRICT;
         CREATE TABLE journal (id TEXT PRIMARY KEY, workspace_id TEXT NOT NULL, local_date TEXT NOT NULL, timezone TEXT NOT NULL, occurred_at_utc TEXT NOT NULL, note TEXT NOT NULL, status TEXT NOT NULL, revision INTEGER NOT NULL DEFAULT 1, source_event_id TEXT NOT NULL, evidence_id TEXT, reversal_of TEXT) STRICT;
         CREATE TABLE posting (journal_id TEXT NOT NULL, line_no INTEGER NOT NULL, workspace_id TEXT NOT NULL, account_code TEXT NOT NULL, debit_minor INTEGER NOT NULL, credit_minor INTEGER NOT NULL, PRIMARY KEY (journal_id, line_no)) STRICT;
         CREATE TABLE recurring_reminder (id TEXT PRIMARY KEY, workspace_id TEXT NOT NULL, title TEXT NOT NULL, kind TEXT NOT NULL, amount_minor INTEGER NOT NULL, wallet_code TEXT NOT NULL, category_code TEXT NOT NULL, next_due_date TEXT NOT NULL, cadence_days INTEGER NOT NULL, active INTEGER NOT NULL DEFAULT 1) STRICT;
         CREATE TABLE device_identity (id INTEGER PRIMARY KEY CHECK(id = 1), device_id TEXT NOT NULL, signing_secret_hex TEXT NOT NULL, signing_pubkey_hex TEXT NOT NULL) STRICT;
         CREATE TABLE audit_event (seq INTEGER PRIMARY KEY, workspace_id TEXT NOT NULL, action TEXT NOT NULL, payload TEXT NOT NULL, occurred_at TEXT NOT NULL, previous_hash TEXT NOT NULL, hash TEXT NOT NULL UNIQUE) STRICT;
         INSERT INTO workspace VALUES ('legacy-v1','Lama','personal','IDR','Asia/Jakarta',NULL,'2026-01-01T00:00:00Z');
         INSERT INTO account VALUES ('a1','legacy-v1','1130','Dompet Lama','asset','bank',1);
         INSERT INTO account VALUES ('a2','legacy-v1','3100','Modal','equity','general',1);
         INSERT INTO journal VALUES ('j1','legacy-v1','2026-01-05','Asia/Jakarta','2026-01-05T00:00:00Z','Saldo lama','posted',1,'legacy-ev',NULL,NULL);
         INSERT INTO posting VALUES ('j1',0,'legacy-v1','1130',5000000,0);
         INSERT INTO posting VALUES ('j1',1,'legacy-v1','3100',0,5000000);
         PRAGMA user_version = 1;",
    ).unwrap();
    drop(conn);

    let mut store = MobileStore::open(dir.path(), "legacy-v1", [9_u8; 32]).unwrap();
    assert_eq!(store.get_workspace("legacy-v1").unwrap().name, "Lama");
    let accounts = store.list_accounts("legacy-v1").unwrap();
    assert!(
        accounts
            .iter()
            .any(|a| a.code == "1130" && a.name == "Dompet Lama" && a.balance_minor == 5_000_000)
    );
    // Saving a salary plan adds 1150/1160 wealth accounts without colliding with user's 1130 wallet!
    let plan = store
        .save_salary_plan(
            "legacy-v1",
            8_000_000,
            0,
            SalaryPreset::WealthBuilder50_20_20_10,
            &[],
            1,
            6,
            false,
            1_765_000_000_000,
        )
        .unwrap();
    assert_eq!(plan.buckets.len(), 4);
    let after = store.list_accounts("legacy-v1").unwrap();
    assert!(
        after
            .iter()
            .any(|a| a.code == "1130" && a.balance_minor == 5_000_000)
    );
    assert!(
        after
            .iter()
            .any(|a| a.code == "1150" && a.name == "Dana Darurat")
    );
    assert!(
        after
            .iter()
            .any(|a| a.code == "1160" && a.name == "Investasi")
    );
}
