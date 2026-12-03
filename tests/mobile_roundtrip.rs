use finance_core::{
    domain::{BusinessCapture, CaptureKind, CaptureState, WorkspaceMode},
    exchange::{export_business_captures_fplus, import_fplus_into_mobile},
    storage::MobileStore,
};
use financeplus::{
    demo,
    ledger::Ledger,
    mobile_exchange::{
        export_reference_fplus, import_fplus_and_approve, preview_fplus_for_desktop,
    },
};

#[test]
fn t07_t08_full_android_desktop_fplus_roundtrip_and_idempotent_replay() {
    let dir = tempfile::tempdir().unwrap();
    let mut desktop = Ledger::memory().unwrap();
    demo::seed(&mut desktop).unwrap();

    // 1. Desktop exports signed company reference + initial snapshot
    let ref_pkg =
        export_reference_fplus(&desktop, "biz-demo", "ENT-CONTOH", "pair-pass-2026").unwrap();

    // 2. Mobile receives reference package
    let mut mobile = MobileStore::open(dir.path(), "biz-demo", [7_u8; 32]).unwrap();
    mobile
        .create_workspace(
            "biz-demo",
            "Sementara",
            WorkspaceMode::Business,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();
    let ref_summary =
        import_fplus_into_mobile(&mut mobile, "biz-demo", &ref_pkg, "pair-pass-2026").unwrap();
    assert!(ref_summary.reference_applied);
    assert!(ref_summary.snapshot_updated);
    let snap_before = mobile.latest_snapshot("biz-demo").unwrap().unwrap();
    assert_eq!(snap_before.cash_minor, 88_000_000);

    // 3. Mobile records a field expense capture with encrypted receipt evidence
    let ev = mobile
        .store_evidence_encrypted(
            "biz-demo",
            "image/png",
            b"png-receipt-data",
            "Pemasok: Toko ATK\nTotal: 150000",
        )
        .unwrap();
    let cap = mobile
        .save_business_capture(
            "biz-demo",
            &BusinessCapture {
                id: "".into(),
                workspace_id: "biz-demo".into(),
                event_id: "ev-field-001".into(),
                revision: 1,
                kind: CaptureKind::Expense,
                branch_id: "PUSAT".into(),
                cost_center: "OPS".into(),
                counterparty: "Toko ATK".into(),
                local_date: "2026-09-20".into(),
                amount_minor: 150_000,
                account_code: "6100".into(),
                payment_account_code: "1110".into(),
                note: "Beli kertas kantor".into(),
                state: CaptureState::Reviewed,
                rejection_reason: None,
                desktop_journal_id: None,
                evidence_id: Some(ev.id),
            },
        )
        .unwrap();
    assert_eq!(cap.state, CaptureState::Reviewed);

    // 4. Mobile exports .fplus capture package
    let capture_pkg =
        export_business_captures_fplus(&mut mobile, "biz-demo", "pair-pass-2026").unwrap();

    // Verify desktop preview helper decodes & summarizes package safely before approval
    let preview = preview_fplus_for_desktop(capture_pkg.clone(), "pair-pass-2026").unwrap();
    assert_eq!(preview.workspace_id, "biz-demo");
    assert_eq!(preview.event_count, 1);
    assert!(preview.summary_lines[0].contains("Beli kertas kantor"));

    // 5. Desktop imports, approves, and posts to desktop ledger
    let initial_desktop_journals = desktop.journals().unwrap().len();
    let import_rep = import_fplus_and_approve(
        &mut desktop,
        "biz-demo",
        Some("ENT-CONTOH"),
        &capture_pkg,
        "pair-pass-2026",
        true,
    )
    .unwrap();
    assert_eq!(import_rep.posted_count, 1);
    assert_eq!(import_rep.duplicate_count, 0);
    assert_eq!(
        desktop.journals().unwrap().len(),
        initial_desktop_journals + 1
    );

    // 6. Reimport exact same package on desktop -> ZERO duplicate journals
    let replay_rep = import_fplus_and_approve(
        &mut desktop,
        "biz-demo",
        Some("ENT-CONTOH"),
        &capture_pkg,
        "pair-pass-2026",
        true,
    )
    .unwrap();
    assert_eq!(replay_rep.posted_count, 0);
    assert_eq!(replay_rep.duplicate_count, 1);
    assert_eq!(
        desktop.journals().unwrap().len(),
        initial_desktop_journals + 1
    );

    // 7. Re-export under NEW package_id from mobile -> still ZERO duplicate journals on desktop
    let capture_pkg_2 =
        export_business_captures_fplus(&mut mobile, "biz-demo", "pair-pass-2026").unwrap();
    let replay_new_pkg = import_fplus_and_approve(
        &mut desktop,
        "biz-demo",
        Some("ENT-CONTOH"),
        &capture_pkg_2,
        "pair-pass-2026",
        true,
    )
    .unwrap();
    assert_eq!(replay_new_pkg.posted_count, 0);
    assert_eq!(replay_new_pkg.duplicate_count, 1);

    // 8. Wrong workspace rejected cleanly
    assert!(
        import_fplus_and_approve(
            &mut desktop,
            "wrong-ws",
            Some("ENT-CONTOH"),
            &capture_pkg,
            "pair-pass-2026",
            true
        )
        .is_err()
    );

    // 9. Mobile imports desktop ACK + updated snapshot
    let ack_summary = import_fplus_into_mobile(
        &mut mobile,
        "biz-demo",
        &import_rep.ack_package_bytes,
        "pair-pass-2026",
    )
    .unwrap();
    assert_eq!(ack_summary.acks_applied, 1);
    assert!(ack_summary.snapshot_updated);
    let updated_caps = mobile.list_business_captures("biz-demo").unwrap();
    assert_eq!(updated_caps[0].state, CaptureState::Posted);
    assert!(updated_caps[0].desktop_journal_id.is_some());
    let snap_after = mobile.latest_snapshot("biz-demo").unwrap().unwrap();
    assert_eq!(snap_after.cash_minor, 88_000_000 - 150_000);
}
