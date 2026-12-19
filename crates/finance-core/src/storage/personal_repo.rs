use super::MobileStore;
use super::schema::{insert_journal, record_audit};
use crate::domain::{
    AccountKind, AccountSubtype, CoreError, CoreResult, JournalDraft, JournalEntry, JournalStatus,
    PostingLine, QuickEntryKind, WorkspaceMode, validate_date,
};
use crate::personal_finance::{
    AllocationBucket, BucketInput, BucketPacingItem, BucketType, CategoryBucketMapping,
    DailySpendPoint, EmergencyFundStatus, MonthlyRecap, MonthlyTrendPoint, PaydayCycleRange,
    PersonalAnalytics, RecurringBillStatus, RecurringBillView, SalaryPlan, SalaryPreset,
    ShareSlice, SyncState, allocate_salary_hamilton, compute_bps, compute_emergency_fund_status,
    compute_living_cost_pacing, default_bucket_for_account_code, parse_anchor_date, preset_buckets,
    resolve_payday_cycle, shift_cycle_anchor,
};
use chrono::{Days, NaiveDate, Utc};
use rusqlite::{OptionalExtension, TransactionBehavior, params};
use std::collections::BTreeMap;
use uuid::Uuid;

impl MobileStore {
    pub fn ensure_personal_wealth_accounts(&mut self, workspace_id: &str) -> CoreResult<()> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Personal {
            return Ok(());
        }
        let defaults: &[(&str, &str, AccountKind, AccountSubtype)] = &[
            (
                "1150",
                "Dana Darurat",
                AccountKind::Asset,
                AccountSubtype::Bank,
            ),
            (
                "1160",
                "Investasi",
                AccountKind::Asset,
                AccountSubtype::General,
            ),
            (
                "6140",
                "Gaya Hidup & Hiburan",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6150",
                "Kesehatan & Asuransi",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6160",
                "Donasi & Pengembangan",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
        ];
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        for (code, name, kind, subtype) in defaults {
            tx.execute(
                "INSERT OR IGNORE INTO account(id,workspace_id,code,name,kind,subtype,active) VALUES (?1,?2,?3,?4,?5,?6,1)",
                params![Uuid::new_v4().to_string(), workspace_id, code, name, kind.as_str(), subtype.as_str()],
            )?;
        }
        tx.commit()?;
        Ok(())
    }

    #[allow(clippy::too_many_arguments)]
    pub fn save_salary_plan(
        &mut self,
        workspace_id: &str,
        net_income_minor: i64,
        side_income_minor: i64,
        preset: SalaryPreset,
        custom_buckets: &[BucketInput],
        payday_day: u32,
        ef_multiplier_months: u32,
        auto_cascade_ef: bool,
        updated_at_epoch_ms: i64,
    ) -> CoreResult<SalaryPlan> {
        if net_income_minor < 0 || side_income_minor < 0 {
            return Err(CoreError::Validation(
                "Pendapatan tidak boleh negatif".into(),
            ));
        }
        let total_income = net_income_minor
            .checked_add(side_income_minor)
            .ok_or_else(|| CoreError::Validation("Total pendapatan overflow".into()))?;
        let day_cfg = payday_day.clamp(1, 31);
        let ef_mult = ef_multiplier_months.clamp(3, 24);

        let inputs: Vec<BucketInput> = if preset == SalaryPreset::Custom {
            custom_buckets.to_vec()
        } else {
            preset_buckets(preset, auto_cascade_ef)
        };
        let mut allocated = allocate_salary_hamilton(total_income, &inputs)?;
        self.ensure_personal_wealth_accounts(workspace_id)?;

        let existing_id: Option<String> = self
            .db
            .query_row(
                "SELECT id FROM salary_plan WHERE workspace_id=?1",
                [workspace_id],
                |r| r.get(0),
            )
            .optional()?;
        let plan_id = existing_id.unwrap_or_else(|| Uuid::new_v4().to_string());
        let ts = if updated_at_epoch_ms > 0 {
            updated_at_epoch_ms
        } else {
            Utc::now().timestamp_millis()
        };

        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute(
            "INSERT INTO salary_plan(id,workspace_id,net_income_minor,side_income_minor,preset,payday_day,ef_multiplier_months,auto_cascade_ef,updated_at_epoch_ms,sync_state)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,'pending')
             ON CONFLICT(workspace_id) DO UPDATE SET
               net_income_minor=excluded.net_income_minor,
               side_income_minor=excluded.side_income_minor,
               preset=excluded.preset,
               payday_day=excluded.payday_day,
               ef_multiplier_months=excluded.ef_multiplier_months,
               auto_cascade_ef=excluded.auto_cascade_ef,
               updated_at_epoch_ms=excluded.updated_at_epoch_ms,
               sync_state='pending'",
            params![
                plan_id,
                workspace_id,
                net_income_minor,
                side_income_minor,
                preset.as_str(),
                i64::from(day_cfg),
                i64::from(ef_mult),
                i64::from(auto_cascade_ef),
                ts
            ],
        )?;
        tx.execute("DELETE FROM allocation_bucket WHERE plan_id=?1", [&plan_id])?;
        for (idx, bucket) in allocated.iter_mut().enumerate() {
            bucket.id = Uuid::new_v4().to_string();
            bucket.sort_order = i64::try_from(idx).unwrap_or(0);
            bucket.updated_at_epoch_ms = ts;
            bucket.sync_state = SyncState::Pending;
            tx.execute(
                "INSERT INTO allocation_bucket(id,plan_id,workspace_id,bucket_type,label,percent,allocated_minor,sort_order,updated_at_epoch_ms,sync_state)
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,'pending')",
                params![
                    bucket.id,
                    plan_id,
                    workspace_id,
                    bucket.bucket_type.as_str(),
                    bucket.label,
                    i64::from(bucket.percent),
                    bucket.allocated_minor,
                    bucket.sort_order,
                    ts
                ],
            )?;
        }
        record_audit(
            &tx,
            workspace_id,
            "salary_plan.save",
            &format!("{} | {}", preset.as_str(), total_income),
        )?;
        tx.commit()?;

        self.get_salary_plan(workspace_id)?
            .ok_or_else(|| CoreError::Storage("Gagal memuat ulang rencana gaji".into()))
    }

    pub fn get_salary_plan(&self, workspace_id: &str) -> CoreResult<Option<SalaryPlan>> {
        let row = self
            .db
            .query_row(
                "SELECT id,workspace_id,net_income_minor,side_income_minor,preset,payday_day,ef_multiplier_months,auto_cascade_ef,updated_at_epoch_ms,sync_state
                 FROM salary_plan WHERE workspace_id=?1",
                [workspace_id],
                |r| {
                    let net: i64 = r.get(2)?;
                    let side: i64 = r.get(3)?;
                    Ok(SalaryPlan {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        net_income_minor: net,
                        side_income_minor: side,
                        total_income_minor: net.saturating_add(side),
                        preset: SalaryPreset::parse(&r.get::<_, String>(4)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        payday_day: u32::try_from(r.get::<_, i64>(5)?).unwrap_or(1),
                        ef_multiplier_months: u32::try_from(r.get::<_, i64>(6)?).unwrap_or(6),
                        auto_cascade_ef: r.get::<_, i64>(7)? == 1,
                        buckets: Vec::new(),
                        updated_at_epoch_ms: r.get(8)?,
                        sync_state: SyncState::parse(&r.get::<_, String>(9)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    })
                },
            )
            .optional()?;
        let Some(mut plan) = row else {
            return Ok(None);
        };
        let mut stmt = self.db.prepare(
            "SELECT id,bucket_type,label,percent,allocated_minor,sort_order,updated_at_epoch_ms,sync_state
             FROM allocation_bucket WHERE plan_id=?1 ORDER BY sort_order",
        )?;
        let buckets = stmt
            .query_map([&plan.id], |r| {
                Ok(AllocationBucket {
                    id: r.get(0)?,
                    bucket_type: BucketType::parse(&r.get::<_, String>(1)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    label: r.get(2)?,
                    percent: u8::try_from(r.get::<_, i64>(3)?).unwrap_or(0),
                    allocated_minor: r.get(4)?,
                    sort_order: r.get(5)?,
                    updated_at_epoch_ms: r.get(6)?,
                    sync_state: SyncState::parse(&r.get::<_, String>(7)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        plan.buckets = buckets;
        Ok(Some(plan))
    }

    pub fn set_category_bucket(
        &mut self,
        workspace_id: &str,
        account_code: &str,
        bucket_type: BucketType,
        updated_at_epoch_ms: i64,
    ) -> CoreResult<()> {
        let ts = if updated_at_epoch_ms > 0 {
            updated_at_epoch_ms
        } else {
            Utc::now().timestamp_millis()
        };
        self.db.execute(
            "INSERT INTO category_bucket_map(workspace_id,account_code,bucket_type,updated_at_epoch_ms,sync_state)
             VALUES (?1,?2,?3,?4,'pending')
             ON CONFLICT(workspace_id,account_code) DO UPDATE SET
               bucket_type=excluded.bucket_type,
               updated_at_epoch_ms=excluded.updated_at_epoch_ms,
               sync_state='pending'",
            params![workspace_id, account_code, bucket_type.as_str(), ts],
        )?;
        Ok(())
    }

    pub fn list_category_buckets(
        &self,
        workspace_id: &str,
    ) -> CoreResult<Vec<CategoryBucketMapping>> {
        let mut stmt = self.db.prepare(
            "SELECT a.code, a.name, m.bucket_type, m.updated_at_epoch_ms, m.sync_state
             FROM account a
             LEFT JOIN category_bucket_map m ON m.workspace_id = a.workspace_id AND m.account_code = a.code
             WHERE a.workspace_id = ?1 AND a.kind = 'expense' AND a.active = 1
             ORDER BY a.code",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            let code: String = r.get(0)?;
            let name: String = r.get(1)?;
            let bt_opt: Option<String> = r.get(2)?;
            let bucket_type = match bt_opt {
                Some(ref s) => BucketType::parse(s).map_err(|_| rusqlite::Error::InvalidQuery)?,
                None => default_bucket_for_account_code(&code),
            };
            let ts: Option<i64> = r.get(3)?;
            let sync_opt: Option<String> = r.get(4)?;
            let sync_state = match sync_opt {
                Some(ref s) => SyncState::parse(s).map_err(|_| rusqlite::Error::InvalidQuery)?,
                None => SyncState::Pending,
            };
            Ok(CategoryBucketMapping {
                workspace_id: workspace_id.into(),
                account_code: code,
                account_name: name,
                bucket_type,
                updated_at_epoch_ms: ts.unwrap_or(0),
                sync_state,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn set_journal_bucket_override(
        &mut self,
        workspace_id: &str,
        journal_id: &str,
        bucket_type: BucketType,
    ) -> CoreResult<()> {
        let local_date: String = self
            .db
            .query_row(
                "SELECT local_date FROM journal WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, journal_id],
                |r| r.get(0),
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound("Jurnal tidak ditemukan".into()))?;
        let payday = self
            .get_salary_plan(workspace_id)?
            .map(|p| p.payday_day)
            .unwrap_or(1);
        let cycle = resolve_payday_cycle(validate_date(&local_date)?, payday);
        let ts = Utc::now().timestamp_millis();
        self.db.execute(
            "INSERT INTO journal_bucket_meta(journal_id,workspace_id,bucket_type,cycle_year_month,updated_at_epoch_ms,sync_state)
             VALUES (?1,?2,?3,?4,?5,'pending')
             ON CONFLICT(journal_id) DO UPDATE SET
               bucket_type=excluded.bucket_type,
               cycle_year_month=excluded.cycle_year_month,
               updated_at_epoch_ms=excluded.updated_at_epoch_ms,
               sync_state='pending'",
            params![journal_id, workspace_id, bucket_type.as_str(), cycle.cycle_label, ts],
        )?;
        Ok(())
    }

    /// Executes one-tap payday wealth transfers (Bank -> 1130 Dana Darurat, Bank -> 1140 Investasi).
    /// Idempotent per cycle via deterministic `source_event_id`.
    pub fn execute_payday_split(
        &mut self,
        workspace_id: &str,
        local_date: &str,
        source_wallet_code: &str,
    ) -> CoreResult<Vec<JournalEntry>> {
        let anchor = validate_date(local_date)?;
        let ws = self.get_workspace(workspace_id)?;
        let Some(plan) = self.get_salary_plan(workspace_id)? else {
            return Err(CoreError::Validation(
                "Konfigurasikan rencana alokasi gaji terlebih dahulu".into(),
            ));
        };
        self.ensure_personal_wealth_accounts(workspace_id)?;
        let cycle = resolve_payday_cycle(anchor, plan.payday_day);

        let ef_alloc: i64 = plan
            .buckets
            .iter()
            .filter(|b| b.bucket_type == BucketType::EmergencyFund)
            .map(|b| b.allocated_minor)
            .sum();
        let inv_alloc: i64 = plan
            .buckets
            .iter()
            .filter(|b| b.bucket_type == BucketType::Investment)
            .map(|b| b.allocated_minor)
            .sum();

        let targets = [
            (
                ef_alloc,
                "1150",
                "emergency_fund",
                "Alokasi gajian ke Dana Darurat",
            ),
            (
                inv_alloc,
                "1160",
                "investment",
                "Alokasi gajian ke Investasi",
            ),
        ];

        let mut created = Vec::new();
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        for (amt, dest_code, key_suffix, label) in targets {
            if amt <= 0 {
                continue;
            }
            let event_id = format!("payday/{}/{key_suffix}", cycle.cycle_label);
            let exists: bool = tx.query_row(
                "SELECT EXISTS(SELECT 1 FROM journal WHERE workspace_id=?1 AND source_event_id=?2)",
                params![workspace_id, event_id],
                |r| r.get(0),
            )?;
            if exists {
                continue;
            }
            let draft = JournalDraft {
                local_date: local_date.into(),
                timezone: ws.timezone.clone(),
                note: label.into(),
                lines: vec![
                    PostingLine::debit(dest_code, amt),
                    PostingLine::credit(source_wallet_code, amt),
                ],
                evidence_id: None,
                source_event_id: event_id,
            };
            let j_id = insert_journal(&tx, workspace_id, &draft, JournalStatus::Posted, None)?;
            created.push(j_id);
        }
        tx.commit()?;

        let mut out = Vec::with_capacity(created.len());
        for id in created {
            out.push(self.get_journal(workspace_id, &id)?);
        }
        Ok(out)
    }

    pub fn list_recurring_bills_for_cycle(
        &self,
        workspace_id: &str,
        anchor_date: &str,
    ) -> CoreResult<Vec<RecurringBillView>> {
        let anchor = parse_anchor_date(anchor_date)?;
        let payday = self
            .get_salary_plan(workspace_id)?
            .map(|p| p.payday_day)
            .unwrap_or(1);
        let cycle = resolve_payday_cycle(anchor, payday);
        let start = validate_date(&cycle.start_date)?;
        let reminders = self.list_recurring_reminders(workspace_id)?;
        let mut paid_ids = std::collections::BTreeSet::new();
        let mut stmt = self.db.prepare(
            "SELECT reminder_id FROM recurring_bill_payment WHERE workspace_id=?1 AND cycle_label=?2",
        )?;
        let rows = stmt.query_map(params![workspace_id, cycle.cycle_label], |r| {
            r.get::<_, String>(0)
        })?;
        for r in rows {
            paid_ids.insert(r?);
        }

        let mut views = Vec::with_capacity(reminders.len());
        for rem in reminders.into_iter().filter(|r| r.active) {
            let due = validate_date(&rem.next_due_date).unwrap_or(anchor);
            let due_day =
                (due.signed_duration_since(start).num_days() + 1).clamp(1, cycle.total_days);
            let win_start = (due_day - 2).max(1);
            let win_end = due_day.max(win_start);
            let status = if paid_ids.contains(&rem.id) {
                RecurringBillStatus::Paid
            } else if due < anchor {
                RecurringBillStatus::Overdue
            } else {
                RecurringBillStatus::Upcoming
            };
            views.push(RecurringBillView {
                reminder_id: rem.id,
                title: rem.title,
                amount_minor: rem.amount_minor,
                wallet_code: rem.wallet_code,
                category_code: rem.category_code,
                due_date: rem.next_due_date,
                window_start_day: win_start,
                window_end_day: win_end,
                status,
            });
        }
        Ok(views)
    }

    pub fn pay_recurring_bill(
        &mut self,
        workspace_id: &str,
        reminder_id: &str,
        paid_date: &str,
    ) -> CoreResult<JournalEntry> {
        let anchor = validate_date(paid_date)?;
        let ws = self.get_workspace(workspace_id)?;
        let rem = self
            .list_recurring_reminders(workspace_id)?
            .into_iter()
            .find(|r| r.id == reminder_id)
            .ok_or_else(|| CoreError::NotFound("Pengingat tagihan tidak ditemukan".into()))?;
        let payday = self
            .get_salary_plan(workspace_id)?
            .map(|p| p.payday_day)
            .unwrap_or(1);
        let cycle = resolve_payday_cycle(anchor, payday);

        let lines = match rem.kind {
            QuickEntryKind::Income => vec![
                PostingLine::debit(&rem.wallet_code, rem.amount_minor),
                PostingLine::credit(&rem.category_code, rem.amount_minor),
            ],
            _ => vec![
                PostingLine::debit(&rem.category_code, rem.amount_minor),
                PostingLine::credit(&rem.wallet_code, rem.amount_minor),
            ],
        };
        let draft = JournalDraft {
            local_date: paid_date.into(),
            timezone: ws.timezone,
            note: format!("Tagihan: {}", rem.title),
            lines,
            evidence_id: None,
            source_event_id: format!("bill/{}/{}", cycle.cycle_label, rem.id),
        };
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let j_id = insert_journal(&tx, workspace_id, &draft, JournalStatus::Posted, None)?;
        let ts = Utc::now().timestamp_millis();
        tx.execute(
            "INSERT OR IGNORE INTO recurring_bill_payment(workspace_id,reminder_id,cycle_label,journal_id,paid_at_epoch_ms)
             VALUES (?1,?2,?3,?4,?5)",
            params![workspace_id, rem.id, cycle.cycle_label, j_id, ts],
        )?;
        tx.commit()?;
        self.get_journal(workspace_id, &j_id)
    }

    fn cycle_aggregates(
        &self,
        workspace_id: &str,
        cycle: &PaydayCycleRange,
    ) -> CoreResult<CycleRawTotals> {
        let mut totals = CycleRawTotals::default();
        let mut cat_map: BTreeMap<String, BucketType> = BTreeMap::new();
        for m in self.list_category_buckets(workspace_id)? {
            cat_map.insert(m.account_code, m.bucket_type);
        }

        let mut stmt = self.db.prepare(
            "SELECT j.id, j.local_date, a.code, a.name, a.kind, p.debit_minor, p.credit_minor, jbm.bucket_type
             FROM posting p
             JOIN journal j ON j.id = p.journal_id
             JOIN account a ON a.workspace_id = p.workspace_id AND a.code = p.account_code
             LEFT JOIN journal_bucket_meta jbm ON jbm.journal_id = j.id
             WHERE p.workspace_id = ?1
               AND j.status IN ('posted','reversed')
               AND j.local_date >= ?2 AND j.local_date <= ?3",
        )?;

        let mut daily_tx_seen: BTreeMap<String, std::collections::BTreeSet<String>> =
            BTreeMap::new();
        let rows = stmt.query_map(
            params![workspace_id, cycle.start_date, cycle.end_date],
            |r| {
                Ok((
                    r.get::<_, String>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, String>(2)?,
                    r.get::<_, String>(3)?,
                    r.get::<_, String>(4)?,
                    r.get::<_, i64>(5)?,
                    r.get::<_, i64>(6)?,
                    r.get::<_, Option<String>>(7)?,
                ))
            },
        )?;

        for row in rows {
            let (j_id, date, code, name, kind_str, debit, credit, override_bt) = row?;
            let kind = AccountKind::parse(&kind_str)?;
            match kind {
                AccountKind::Revenue => {
                    totals.income_minor = totals.income_minor.saturating_add(credit - debit);
                }
                AccountKind::Asset if code == "1150" => {
                    totals.ef_contributed_minor =
                        totals.ef_contributed_minor.saturating_add(debit - credit);
                }
                AccountKind::Asset if code == "1160" => {
                    totals.inv_contributed_minor =
                        totals.inv_contributed_minor.saturating_add(debit - credit);
                }
                AccountKind::Expense => {
                    let net_exp = debit - credit;
                    let bucket = match override_bt.as_deref() {
                        Some(s) => BucketType::parse(s).unwrap_or(BucketType::Needs),
                        None => cat_map
                            .get(&code)
                            .copied()
                            .unwrap_or_else(|| default_bucket_for_account_code(&code)),
                    };
                    match bucket {
                        BucketType::Needs => {
                            totals.needs_spent_minor =
                                totals.needs_spent_minor.saturating_add(net_exp);
                        }
                        BucketType::Wants => {
                            totals.wants_spent_minor =
                                totals.wants_spent_minor.saturating_add(net_exp);
                        }
                        BucketType::Giving => {
                            totals.giving_spent_minor =
                                totals.giving_spent_minor.saturating_add(net_exp);
                        }
                        BucketType::EmergencyFund => {
                            totals.ef_contributed_minor =
                                totals.ef_contributed_minor.saturating_add(net_exp);
                        }
                        BucketType::Investment => {
                            totals.inv_contributed_minor =
                                totals.inv_contributed_minor.saturating_add(net_exp);
                        }
                    }
                    if bucket.is_consumption() {
                        *totals.daily_spend.entry(date.clone()).or_insert(0) += net_exp;
                        daily_tx_seen.entry(date).or_default().insert(j_id);
                        let entry = totals.by_category.entry(code).or_insert_with(|| (name, 0));
                        entry.1 = entry.1.saturating_add(net_exp);
                    }
                }
                _ => {}
            }
        }
        for (date, set) in daily_tx_seen {
            totals.daily_tx_count.insert(date, set.len() as i64);
        }
        Ok(totals)
    }

    pub fn get_personal_analytics(
        &self,
        workspace_id: &str,
        anchor_date: &str,
    ) -> CoreResult<PersonalAnalytics> {
        let anchor = parse_anchor_date(anchor_date)?;
        let plan = self.get_salary_plan(workspace_id)?;
        let payday = plan.as_ref().map(|p| p.payday_day).unwrap_or(1);
        let cycle = resolve_payday_cycle(anchor, payday);
        let totals = self.cycle_aggregates(workspace_id, &cycle)?;

        let mut needs_budget: i64 = 0;
        let mut wants_budget: i64 = 0;
        let mut giving_budget: i64 = 0;
        let mut ef_budget: i64 = 0;
        let mut inv_budget: i64 = 0;
        let mut planned_income: i64 = 0;

        if let Some(ref p) = plan {
            planned_income = p.total_income_minor;
            for b in &p.buckets {
                match b.bucket_type {
                    BucketType::Needs => {
                        needs_budget = needs_budget.saturating_add(b.allocated_minor)
                    }
                    BucketType::Wants => {
                        wants_budget = wants_budget.saturating_add(b.allocated_minor)
                    }
                    BucketType::Giving => {
                        giving_budget = giving_budget.saturating_add(b.allocated_minor)
                    }
                    BucketType::EmergencyFund => {
                        ef_budget = ef_budget.saturating_add(b.allocated_minor)
                    }
                    BucketType::Investment => {
                        inv_budget = inv_budget.saturating_add(b.allocated_minor)
                    }
                }
            }
        }
        let living_budget = needs_budget
            .saturating_add(wants_budget)
            .saturating_add(giving_budget);
        let living_cost = totals
            .needs_spent_minor
            .saturating_add(totals.wants_spent_minor)
            .saturating_add(totals.giving_spent_minor);
        let wealth_transfers = totals
            .ef_contributed_minor
            .saturating_add(totals.inv_contributed_minor);
        let effective_income = if totals.income_minor > 0 {
            totals.income_minor
        } else {
            planned_income
        };

        let mut summary = compute_living_cost_pacing(
            effective_income,
            living_budget,
            living_cost,
            wealth_transfers,
            cycle.elapsed_days,
            cycle.total_days,
        );
        summary.needs_budget_minor = needs_budget;
        summary.wants_budget_minor = wants_budget.saturating_add(giving_budget);
        summary.emergency_budget_minor = ef_budget;
        summary.investment_budget_minor = inv_budget;
        summary.needs_spent_minor = totals.needs_spent_minor;
        summary.wants_spent_minor = totals.wants_spent_minor;
        summary.giving_spent_minor = totals.giving_spent_minor;
        summary.emergency_contributed_minor = totals.ef_contributed_minor;
        summary.investment_contributed_minor = totals.inv_contributed_minor;

        // Current cumulative Emergency Fund balance on account 1150
        let current_ef: i64 = self.db.query_row(
            "SELECT COALESCE(SUM(p.debit_minor - p.credit_minor), 0)
             FROM posting p JOIN journal j ON j.id = p.journal_id
             WHERE p.workspace_id=?1 AND p.account_code='1150' AND j.status IN ('posted','reversed') AND j.local_date <= ?2",
            params![workspace_id, cycle.end_date],
            |r| r.get(0),
        )?;

        // Rolling 3-month average of Needs consumption across up to 3 prior cycles
        let mut prior_needs_sum: i128 = 0;
        let mut prior_needs_count: i128 = 0;
        for m_back in 1..=3_i32 {
            let prev_anchor = shift_cycle_anchor(anchor, -m_back);
            let prev_cycle = resolve_payday_cycle(prev_anchor, payday);
            let prev_totals = self.cycle_aggregates(workspace_id, &prev_cycle)?;
            if prev_totals.needs_spent_minor > 0 {
                prior_needs_sum += i128::from(prev_totals.needs_spent_minor);
                prior_needs_count += 1;
            }
        }
        let rolling_avg = if prior_needs_count > 0 {
            i64::try_from(prior_needs_sum / prior_needs_count).ok()
        } else {
            None
        };
        let ef_mult = plan.as_ref().map(|p| p.ef_multiplier_months).unwrap_or(6);
        let emergency_fund: EmergencyFundStatus = compute_emergency_fund_status(
            rolling_avg,
            needs_budget,
            ef_mult,
            current_ef,
            ef_budget,
        );

        let payday_split_executed: bool = self.db.query_row(
            "SELECT EXISTS(SELECT 1 FROM journal WHERE workspace_id=?1 AND source_event_id LIKE ?2)",
            params![workspace_id, format!("payday/{}/%", cycle.cycle_label)],
            |r| r.get(0),
        )?;

        // Daily series across active cycle Day 1..N
        let start_d = validate_date(&cycle.start_date)?;
        let mut daily_series = Vec::with_capacity(usize::try_from(cycle.total_days).unwrap_or(31));
        for offset in 0..cycle.total_days {
            let d = start_d
                .checked_add_days(Days::new(u64::try_from(offset).unwrap_or(0)))
                .unwrap_or(start_d);
            let ds = d.to_string();
            daily_series.push(DailySpendPoint {
                living_spent_minor: totals.daily_spend.get(&ds).copied().unwrap_or(0).max(0),
                allowance_minor: summary.daily_baseline_allowance_minor,
                tx_count: totals.daily_tx_count.get(&ds).copied().unwrap_or(0),
                date: ds,
                day_index: offset + 1,
            });
        }

        // Category slices (consumption only)
        let mut category_slices: Vec<ShareSlice> = totals
            .by_category
            .into_iter()
            .filter(|(_, (_, amt))| *amt > 0)
            .map(|(code, (name, amt))| ShareSlice {
                key: code,
                label: name,
                amount_minor: amt,
                share_of_spend_bps: compute_bps(amt, living_cost).unwrap_or(0),
                share_of_income_bps: compute_bps(amt, effective_income),
            })
            .collect();
        category_slices.sort_by_key(|a| std::cmp::Reverse(a.amount_minor));

        // Bucket slices (consumption + wealth allocations cleanly labeled)
        let total_outflow = living_cost
            .saturating_add(totals.ef_contributed_minor.max(0))
            .saturating_add(totals.inv_contributed_minor.max(0));
        let bucket_slices: Vec<ShareSlice> = [
            (BucketType::Needs, totals.needs_spent_minor.max(0)),
            (BucketType::Wants, totals.wants_spent_minor.max(0)),
            (BucketType::Giving, totals.giving_spent_minor.max(0)),
            (
                BucketType::EmergencyFund,
                totals.ef_contributed_minor.max(0),
            ),
            (BucketType::Investment, totals.inv_contributed_minor.max(0)),
        ]
        .into_iter()
        .filter(|(_, amt)| *amt > 0)
        .map(|(bt, amt)| ShareSlice {
            key: bt.as_str().into(),
            label: bt.default_label().into(),
            amount_minor: amt,
            share_of_spend_bps: compute_bps(amt, total_outflow).unwrap_or(0),
            share_of_income_bps: compute_bps(amt, effective_income),
        })
        .collect();

        // Gantt pacing items
        let bucket_pacing = [
            (BucketType::Needs, needs_budget, totals.needs_spent_minor),
            (BucketType::Wants, wants_budget, totals.wants_spent_minor),
            (BucketType::Giving, giving_budget, totals.giving_spent_minor),
            (
                BucketType::EmergencyFund,
                ef_budget,
                totals.ef_contributed_minor,
            ),
            (
                BucketType::Investment,
                inv_budget,
                totals.inv_contributed_minor,
            ),
        ]
        .into_iter()
        .filter(|(_, budget, spent)| *budget > 0 || *spent > 0)
        .map(|(bt, budget, spent)| {
            let spent_pos = spent.max(0);
            let is_over = bt.is_consumption() && budget > 0 && spent_pos > budget;
            let overage = if is_over { spent_pos - budget } else { 0 };
            BucketPacingItem {
                bucket_type: bt,
                label: bt.default_label().into(),
                budget_minor: budget,
                spent_minor: spent_pos,
                utilization_bps: compute_bps(spent_pos, budget),
                overage_minor: overage,
                is_over_budget: is_over,
            }
        })
        .collect();

        let recurring_bills = self.list_recurring_bills_for_cycle(workspace_id, anchor_date)?;

        Ok(PersonalAnalytics {
            workspace_id: workspace_id.into(),
            cycle,
            plan,
            summary,
            emergency_fund,
            payday_split_executed,
            daily_series,
            category_slices,
            bucket_slices,
            bucket_pacing,
            recurring_bills,
        })
    }

    pub fn get_monthly_recap(
        &self,
        workspace_id: &str,
        anchor_date: &str,
        trend_months: usize,
    ) -> CoreResult<MonthlyRecap> {
        let ws = self.get_workspace(workspace_id)?;
        let anchor: NaiveDate = parse_anchor_date(anchor_date)?;
        let analytics = self.get_personal_analytics(workspace_id, anchor_date)?;
        let payday = analytics.cycle.payday_day;

        let mut highest_date: Option<String> = None;
        let mut highest_amt: i64 = 0;
        for pt in &analytics.daily_series {
            if pt.living_spent_minor > highest_amt {
                highest_amt = pt.living_spent_minor;
                highest_date = Some(pt.date.clone());
            }
        }
        let elapsed = analytics.cycle.elapsed_days.max(1);
        let daily_avg = analytics.summary.living_cost_minor / elapsed;

        let count = trend_months.clamp(1, 12);
        let mut trends = Vec::with_capacity(count);
        for offset in (0..count).rev() {
            let m_anchor = shift_cycle_anchor(anchor, -i32::try_from(offset).unwrap_or(0));
            let m_cycle = resolve_payday_cycle(m_anchor, payday);
            let m_totals = self.cycle_aggregates(workspace_id, &m_cycle)?;
            let m_living = m_totals
                .needs_spent_minor
                .saturating_add(m_totals.wants_spent_minor)
                .saturating_add(m_totals.giving_spent_minor);
            let m_saved = m_totals
                .ef_contributed_minor
                .saturating_add(m_totals.inv_contributed_minor);
            trends.push(MonthlyTrendPoint {
                cycle_label: m_cycle.cycle_label,
                income_minor: m_totals.income_minor,
                living_cost_minor: m_living,
                saved_invested_minor: m_saved,
            });
        }

        Ok(MonthlyRecap {
            workspace_id: ws.id,
            workspace_name: ws.name,
            currency: ws.currency,
            cycle: analytics.cycle,
            net_income_minor: analytics.summary.net_income_minor,
            baseline_needs_minor: analytics.summary.needs_spent_minor,
            wants_and_giving_minor: analytics
                .summary
                .wants_spent_minor
                .saturating_add(analytics.summary.giving_spent_minor),
            total_living_cost_minor: analytics.summary.living_cost_minor,
            daily_average_spend_minor: daily_avg,
            highest_spend_date: highest_date,
            highest_spend_minor: highest_amt,
            emergency_allocated_minor: analytics.summary.emergency_budget_minor,
            emergency_actual_minor: analytics.summary.emergency_contributed_minor,
            investment_allocated_minor: analytics.summary.investment_budget_minor,
            investment_actual_minor: analytics.summary.investment_contributed_minor,
            net_surplus_minor: analytics.summary.net_surplus_minor,
            net_savings_rate_bps: analytics.summary.net_savings_rate_bps,
            trends,
        })
    }
}

#[derive(Default)]
struct CycleRawTotals {
    income_minor: i64,
    needs_spent_minor: i64,
    wants_spent_minor: i64,
    giving_spent_minor: i64,
    ef_contributed_minor: i64,
    inv_contributed_minor: i64,
    daily_spend: BTreeMap<String, i64>,
    daily_tx_count: BTreeMap<String, i64>,
    by_category: BTreeMap<String, (String, i64)>,
}
