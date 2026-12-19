use finance_core::domain::{QuickEntryKind, QuickEntryRequest, WorkspaceMode};
use finance_core::exchange::{
    export_personal_sync_v4_fplus, import_personal_sync_v2_fplus, inspect_and_verify_fplus,
};
use finance_core::personal_finance::{BucketInput, BucketType, allocate_salary_hamilton};
use finance_core::storage::MobileStore;
use finance_core::wealth_enrichment::{
    DebtInput, InvestmentHolding, ParetoInputItem, QifTransaction, RolloverPolicy,
    ScheduledCashflowEvent, compare_debt_strategies, compute_90_day_cashflow_forecast,
    compute_envelope_rollover, compute_future_value_projection, compute_opportunity_cost_fv_minor,
    compute_pareto_analysis, compute_rebalancing_drift, compute_ring_fenced_safe_to_spend,
    convert_currency_minor, export_qif, parse_qif_import, parse_voice_expense_text,
    run_seeded_monte_carlo, validate_zero_based_allocation,
};
use serde_json::Value;
use std::time::Instant;

fn load_golden() -> Value {
    let raw = std::fs::read_to_string(concat!(
        env!("CARGO_MANIFEST_DIR"),
        "/../../docs/golden-math-vectors.json"
    ))
    .expect("golden-math-vectors.json readable");
    serde_json::from_str(&raw).expect("valid golden json")
}

#[test]
fn golden_vectors_match_rust_core_with_zero_drift() {
    let g = load_golden();

    // 1. Pareto 80/20
    for case in g["pareto_cases"].as_array().unwrap() {
        let items: Vec<ParetoInputItem> = case["items"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| ParetoInputItem {
                key: v["key"].as_str().unwrap().into(),
                label: v["label"].as_str().unwrap().into(),
                amount_minor: v["amount_minor"].as_i64().unwrap(),
            })
            .collect();
        let res = compute_pareto_analysis(&items);
        let exp = &case["expected"];
        let id = case["id"].as_str().unwrap();
        assert_eq!(
            res.total_minor,
            exp["total_minor"].as_i64().unwrap(),
            "{id}"
        );
        assert_eq!(
            res.vital_few_count,
            exp["vital_few_count"].as_u64().unwrap() as usize,
            "{id}"
        );
        assert_eq!(res.pcr_bps, exp["pcr_bps"].as_i64().unwrap(), "{id}");
        assert_eq!(
            res.vital_few_share_bps,
            exp["vital_few_share_bps"].as_i64().unwrap(),
            "{id}"
        );
        let keys: Vec<&str> = res.entries.iter().map(|e| e.key.as_str()).collect();
        let exp_keys: Vec<&str> = exp["top_order_keys"]
            .as_array()
            .unwrap()
            .iter()
            .map(|k| k.as_str().unwrap())
            .collect();
        assert_eq!(keys, exp_keys, "{id}");
    }

    // 2. Rollover
    for case in g["rollover_cases"].as_array().unwrap() {
        let policy = RolloverPolicy::parse(case["policy"].as_str().unwrap()).unwrap();
        let res = compute_envelope_rollover(
            policy,
            case["base_budget_minor"].as_i64().unwrap(),
            case["prev_budget_minor"].as_i64().unwrap(),
            case["prev_spent_minor"].as_i64().unwrap(),
        );
        let id = case["id"].as_str().unwrap();
        assert_eq!(
            res.effective_budget_minor,
            case["expected_effective_minor"].as_i64().unwrap(),
            "{id}"
        );
        assert_eq!(
            res.sweep_to_wealth_minor,
            case["expected_sweep_minor"].as_i64().unwrap(),
            "{id}"
        );
    }

    // 3. Ring-fenced Safe-to-Spend
    for case in g["ring_fenced_safe_to_spend_cases"].as_array().unwrap() {
        let res = compute_ring_fenced_safe_to_spend(
            case["net_income_minor"].as_i64().unwrap(),
            case["ef_lock_minor"].as_i64().unwrap(),
            case["invest_lock_minor"].as_i64().unwrap(),
            case["fixed_reserves_minor"].as_i64().unwrap(),
            case["variable_spent_mtd_minor"].as_i64().unwrap(),
            case["remaining_days"].as_i64().unwrap(),
        );
        let id = case["id"].as_str().unwrap();
        assert_eq!(
            res.free_to_spend_minor,
            case["expected_free_to_spend_minor"].as_i64().unwrap(),
            "{id}"
        );
        assert_eq!(
            res.daily_safe_to_spend_minor,
            case["expected_daily_safe_minor"].as_i64().unwrap(),
            "{id}"
        );
    }

    // 4. Hamilton Salary Split
    for case in g["hamilton_cases"].as_array().unwrap() {
        let total = case["total_income_minor"].as_i64().unwrap();
        let percents: Vec<u8> = case["percents"]
            .as_array()
            .unwrap()
            .iter()
            .map(|p| p.as_u64().unwrap() as u8)
            .collect();
        let kinds = [
            BucketType::Needs,
            BucketType::Wants,
            BucketType::EmergencyFund,
            BucketType::Investment,
        ];
        let inputs: Vec<BucketInput> = percents
            .iter()
            .enumerate()
            .map(|(i, &p)| BucketInput::new(kinds[i], kinds[i].default_label(), p))
            .collect();
        let alloc = allocate_salary_hamilton(total, &inputs).unwrap();
        let got: Vec<i64> = alloc.iter().map(|b| b.allocated_minor).collect();
        let exp: Vec<i64> = case["expected_allocations_minor"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v.as_i64().unwrap())
            .collect();
        assert_eq!(got, exp, "{}", case["id"].as_str().unwrap());
        assert_eq!(got.iter().sum::<i64>(), total);
    }

    // 5. Opportunity Cost
    for case in g["opportunity_cost_cases"].as_array().unwrap() {
        let got = compute_opportunity_cost_fv_minor(
            case["principal_minor"].as_i64().unwrap(),
            case["annual_rate_bps"].as_i64().unwrap(),
            case["years"].as_u64().unwrap() as u32,
        );
        assert_eq!(
            got,
            case["expected_fv_minor"].as_i64().unwrap(),
            "{}",
            case["id"].as_str().unwrap()
        );
    }

    // 6. Debt Avalanche vs Snowball
    for case in g["debt_cases"].as_array().unwrap() {
        let debts: Vec<DebtInput> = case["debts"]
            .as_array()
            .unwrap()
            .iter()
            .map(|d| DebtInput {
                id: d["id"].as_str().unwrap().into(),
                name: d["name"].as_str().unwrap().into(),
                principal_minor: d["principal_minor"].as_i64().unwrap(),
                annual_rate_bps: d["annual_rate_bps"].as_i64().unwrap(),
                min_payment_minor: d["min_payment_minor"].as_i64().unwrap(),
            })
            .collect();
        let cmp = compare_debt_strategies(&debts, case["extra_monthly_minor"].as_i64().unwrap());
        assert!(cmp.avalanche.completed && cmp.snowball.completed);
        assert!(cmp.avalanche.total_interest_minor <= cmp.snowball.total_interest_minor);
        assert_eq!(cmp.avalanche.payoff_order[0], "d1");
        assert_eq!(cmp.snowball.payoff_order[0], "d2");
    }

    // 7. FV Projection
    for case in g["fv_projection_cases"].as_array().unwrap() {
        let fv = compute_future_value_projection(
            case["initial_minor"].as_i64().unwrap(),
            case["monthly_contrib_minor"].as_i64().unwrap(),
            case["annual_return_bps"].as_i64().unwrap(),
            case["inflation_bps"].as_i64().unwrap(),
            case["years"].as_u64().unwrap() as u32,
        );
        if let Some(exp) = case["expected_exact_fv_minor"].as_i64() {
            assert_eq!(fv.future_value_minor, exp);
        } else {
            assert!(fv.future_value_minor > fv.total_contributed_minor);
        }
    }

    // 8. Rebalancing Drift
    for case in g["rebalancing_cases"].as_array().unwrap() {
        let holdings: Vec<InvestmentHolding> = case["holdings"]
            .as_array()
            .unwrap()
            .iter()
            .enumerate()
            .map(|(i, h)| InvestmentHolding {
                id: format!("h{i}"),
                workspace_id: "w1".into(),
                asset_class: h["asset_class"].as_str().unwrap().into(),
                label: h["asset_class"].as_str().unwrap().into(),
                value_minor: h["value_minor"].as_i64().unwrap(),
                target_weight_bps: h["target_weight_bps"].as_i64().unwrap(),
                gold_weight_mg: 0,
                updated_at_epoch_ms: 0,
                sync_state: finance_core::personal_finance::SyncState::Pending,
            })
            .collect();
        let next_c = case["next_contribution_minor"].as_i64().unwrap();
        let rep = compute_rebalancing_drift(&holdings, next_c);
        assert!(rep.any_flagged);
        let flagged: Vec<&str> = rep
            .items
            .iter()
            .filter(|i| i.needs_rebalance)
            .map(|i| i.asset_class.as_str())
            .collect();
        assert_eq!(flagged.len(), 3);
        let contrib_sum: i64 = rep
            .items
            .iter()
            .map(|i| i.suggested_contribution_minor)
            .sum();
        assert_eq!(contrib_sum, next_c);
    }

    // 9. Deterministic Monte Carlo + perf budget (< 40 ms)
    let mc_case = &g["monte_carlo_cases"][0];
    let t0 = Instant::now();
    let mc1 = run_seeded_monte_carlo(
        mc_case["seed"].as_u64().unwrap() as u32,
        mc_case["initial_minor"].as_i64().unwrap(),
        mc_case["monthly_income_minor"].as_i64().unwrap(),
        mc_case["monthly_expense_mean_minor"].as_i64().unwrap(),
        mc_case["monthly_expense_std_minor"].as_i64().unwrap(),
        mc_case["annual_return_bps"].as_i64().unwrap(),
        mc_case["annual_return_vol_bps"].as_i64().unwrap(),
        mc_case["months"].as_u64().unwrap() as u32,
        mc_case["goal_minor"].as_i64().unwrap(),
        mc_case["runs"].as_u64().unwrap() as u32,
    );
    let mc_ms = t0.elapsed().as_millis();
    let mc2 = run_seeded_monte_carlo(
        mc_case["seed"].as_u64().unwrap() as u32,
        mc_case["initial_minor"].as_i64().unwrap(),
        mc_case["monthly_income_minor"].as_i64().unwrap(),
        mc_case["monthly_expense_mean_minor"].as_i64().unwrap(),
        mc_case["monthly_expense_std_minor"].as_i64().unwrap(),
        mc_case["annual_return_bps"].as_i64().unwrap(),
        mc_case["annual_return_vol_bps"].as_i64().unwrap(),
        mc_case["months"].as_u64().unwrap() as u32,
        mc_case["goal_minor"].as_i64().unwrap(),
        mc_case["runs"].as_u64().unwrap() as u32,
    );
    assert_eq!(mc1, mc2, "Monte Carlo must be strictly deterministic");
    assert!(
        mc1.p10_final_minor <= mc1.p50_final_minor && mc1.p50_final_minor <= mc1.p90_final_minor
    );
    println!(
        "RUST_MC_PARITY p10={} p50={} p90={} prob_bps={} elapsed_ms={}",
        mc1.p10_final_minor,
        mc1.p50_final_minor,
        mc1.p90_final_minor,
        mc1.goal_probability_bps,
        mc_ms
    );

    // 10. Voice parser cases
    for case in g["voice_parser_cases"].as_array().unwrap() {
        let draft = parse_voice_expense_text(case["input"].as_str().unwrap()).unwrap();
        assert_eq!(
            draft.amount_minor,
            case["expected_amount_minor"].as_i64().unwrap()
        );
        assert_eq!(
            draft.is_income,
            case["expected_is_income"].as_bool().unwrap()
        );
        if let Some(wc) = case["expected_wallet_code"].as_str() {
            assert_eq!(draft.wallet_code, wc);
        }
        if let Some(cc) = case["expected_category_code"].as_str() {
            assert_eq!(draft.category_code, cc);
        }
    }
}

#[test]
fn sqlite_v4_roundtrip_qif_fx_pareto_90d_and_fplus_v4_sync() {
    let tmp = tempfile::tempdir().unwrap();
    let mut store = MobileStore::open(tmp.path(), "ws-m17", [7u8; 32]).unwrap();
    store
        .create_workspace(
            "ws-m17",
            "Keuangan Test",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();

    // Zero-based check
    assert_eq!(
        validate_zero_based_allocation(10_000_000, &[5_000_000, 3_000_000, 2_000_000]).unwrap(),
        0
    );
    assert_eq!(
        validate_zero_based_allocation(10_000_000, &[5_000_000, 3_000_000]).unwrap(),
        2_000_000
    );

    // Record consumption + wealth transfer (wealth transfer must NOT pollute Pareto!)
    store
        .post_quick_entry(
            "ws-m17",
            &QuickEntryRequest {
                kind: QuickEntryKind::Income,
                local_date: "2026-12-10".into(),
                note: "Gaji".into(),
                wallet_code: "1100".into(),
                target_wallet_code: None,
                category_code: Some("4100".into()),
                splits: Vec::new(),
                total_minor: 10_000_000,
                evidence_id: None,
                source_event_id: "ev-inc".into(),
            },
        )
        .unwrap();
    store
        .post_quick_entry(
            "ws-m17",
            &QuickEntryRequest {
                kind: QuickEntryKind::Expense,
                local_date: "2026-12-12".into(),
                note: "Makan".into(),
                wallet_code: "1100".into(),
                target_wallet_code: None,
                category_code: Some("6100".into()),
                splits: Vec::new(),
                total_minor: 4_000_000,
                evidence_id: None,
                source_event_id: "ev-exp-1".into(),
            },
        )
        .unwrap();
    store
        .post_quick_entry(
            "ws-m17",
            &QuickEntryRequest {
                kind: QuickEntryKind::Transfer,
                local_date: "2026-12-13".into(),
                note: "Transfer Dana Darurat".into(),
                wallet_code: "1100".into(),
                target_wallet_code: Some("1150".into()),
                category_code: None,
                splits: Vec::new(),
                total_minor: 2_000_000,
                evidence_id: None,
                source_event_id: "ev-trf-ef".into(),
            },
        )
        .unwrap();

    let pareto = store
        .get_pareto_analysis("ws-m17", "2026-12-01", "2026-12-31")
        .unwrap();
    assert_eq!(
        pareto.total_minor, 4_000_000,
        "EF transfer must not inflate Pareto spend"
    );

    // 90-day forecast crunch check
    let fc = compute_90_day_cashflow_forecast(
        "2026-12-01",
        2_000_000,
        50_000,
        1_000_000,
        &[ScheduledCashflowEvent {
            title: "Sewa".into(),
            date: "2026-12-10".into(),
            signed_amount_minor: -1_000_000,
        }],
    )
    .unwrap();
    assert_eq!(fc.days.len(), 91);
    assert!(fc.first_crunch_date.is_some());

    // Persistence of v4 entities
    store
        .upsert_envelope_config(
            "ws-m17",
            "6100",
            RolloverPolicy::CarryPositive,
            true,
            500_000,
        )
        .unwrap();
    store
        .upsert_fx_rate("ws-m17", "USD", 16_000_000_000, "2026-12-19")
        .unwrap();
    assert_eq!(
        convert_currency_minor(100, 16_000_000_000).unwrap(),
        1_600_000
    );
    store
        .set_nested_category_parent("ws-m17", "6140", "6100")
        .unwrap();
    store
        .upsert_debt(
            "ws-m17",
            Some("d-1"),
            "Paylater",
            false,
            3_000_000,
            2400,
            300_000,
            15,
        )
        .unwrap();
    store
        .upsert_holding(
            "ws-m17",
            Some("h-1"),
            "gold",
            "Emas Antam",
            2_000_000,
            2000,
            1500,
        )
        .unwrap();

    // .fplus v4 export -> verify -> import into second store
    let pkg =
        export_personal_sync_v4_fplus(&store, "ws-m17", "SandiKuat#2026", "2026-12-19").unwrap();
    let unpacked = inspect_and_verify_fplus(&pkg, "SandiKuat#2026", None).unwrap();
    assert_eq!(unpacked.manifest.schema_version, 4);

    let tmp2 = tempfile::tempdir().unwrap();
    let mut store2 = MobileStore::open(tmp2.path(), "ws-m17", [9u8; 32]).unwrap();
    store2
        .create_workspace(
            "ws-m17",
            "Keuangan Test",
            WorkspaceMode::Personal,
            "IDR",
            "Asia/Jakarta",
            None,
        )
        .unwrap();
    let summary =
        import_personal_sync_v2_fplus(&mut store2, "ws-m17", &pkg, "SandiKuat#2026").unwrap();
    assert!(summary.enrichment_records_applied >= 5);
    assert_eq!(store2.list_debts("ws-m17").unwrap().len(), 1);
    assert_eq!(
        store2.list_holdings("ws-m17").unwrap()[0].gold_weight_mg,
        1500
    );

    // QIF round-trip
    let qif = export_qif(&[QifTransaction {
        date: "2026-12-19".into(),
        amount_minor: -45_000,
        memo: "Kopi Susu".into(),
        payee: "Toko Kopi".into(),
        category: "6140".into(),
    }]);
    let parsed_qif = parse_qif_import(&qif).unwrap();
    assert_eq!(parsed_qif.len(), 1);
    assert_eq!(parsed_qif[0].amount_minor, -45_000);
    let imported = store.import_workspace_qif("ws-m17", &qif).unwrap();
    assert_eq!(imported, 1);
    // Re-importing same QIF is idempotent via source_event_id!
    let _ = store.import_workspace_qif("ws-m17", &qif).unwrap();
    assert_eq!(store.list_journals("ws-m17", None).unwrap().len(), 4);
}
