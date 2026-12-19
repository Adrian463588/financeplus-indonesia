use super::MobileStore;
use super::schema::record_audit;
use crate::domain::{CoreError, CoreResult, validate_date};
use crate::personal_finance::SyncState;
use crate::wealth_enrichment::{
    CashflowForecast90d, DebtAccount, DebtInput, DebtStrategyComparison, EnvelopeConfig,
    FxRateSnapshot, InvestmentHolding, NestedCategoryMeta, ParetoAnalysis, ParetoInputItem,
    QifTransaction, RebalanceReport, RolloverPolicy, ScheduledCashflowEvent,
    compare_debt_strategies, compute_90_day_cashflow_forecast, compute_pareto_analysis,
    compute_rebalancing_drift, export_qif, parse_qif_import,
};
use chrono::{Days, NaiveDate, Utc};
use rusqlite::{TransactionBehavior, params};
use uuid::Uuid;

impl MobileStore {
    pub fn list_envelope_configs(&self, workspace_id: &str) -> CoreResult<Vec<EnvelopeConfig>> {
        let mut stmt = self.db.prepare(
            "SELECT workspace_id,category_code,rollover_policy,reserve_locked,fixed_reserve_minor,updated_at_epoch_ms,sync_state
             FROM envelope_config WHERE workspace_id=?1 ORDER BY category_code",
        )?;
        let rows = stmt
            .query_map([workspace_id], |r| {
                Ok(EnvelopeConfig {
                    workspace_id: r.get(0)?,
                    category_code: r.get(1)?,
                    rollover_policy: RolloverPolicy::parse(&r.get::<_, String>(2)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    reserve_locked: r.get::<_, i64>(3)? == 1,
                    fixed_reserve_minor: r.get(4)?,
                    updated_at_epoch_ms: r.get(5)?,
                    sync_state: SyncState::parse(&r.get::<_, String>(6)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        Ok(rows)
    }

    pub fn upsert_envelope_config(
        &mut self,
        workspace_id: &str,
        category_code: &str,
        rollover_policy: RolloverPolicy,
        reserve_locked: bool,
        fixed_reserve_minor: i64,
    ) -> CoreResult<EnvelopeConfig> {
        let code = category_code.trim();
        if code.is_empty() || fixed_reserve_minor < 0 {
            return Err(CoreError::Validation(
                "Kode kategori atau cadangan tetap tidak valid".into(),
            ));
        }
        let ts = Utc::now().timestamp_millis();
        self.db.execute(
            "INSERT INTO envelope_config(workspace_id,category_code,rollover_policy,reserve_locked,fixed_reserve_minor,updated_at_epoch_ms,sync_state)
             VALUES (?1,?2,?3,?4,?5,?6,'pending')
             ON CONFLICT(workspace_id,category_code) DO UPDATE SET
               rollover_policy=excluded.rollover_policy,
               reserve_locked=excluded.reserve_locked,
               fixed_reserve_minor=excluded.fixed_reserve_minor,
               updated_at_epoch_ms=excluded.updated_at_epoch_ms,
               sync_state='pending'",
            params![
                workspace_id,
                code,
                rollover_policy.as_str(),
                i64::from(reserve_locked),
                fixed_reserve_minor,
                ts
            ],
        )?;
        Ok(EnvelopeConfig {
            workspace_id: workspace_id.into(),
            category_code: code.into(),
            rollover_policy,
            reserve_locked,
            fixed_reserve_minor,
            updated_at_epoch_ms: ts,
            sync_state: SyncState::Pending,
        })
    }

    pub fn list_fx_rates(&self, workspace_id: &str) -> CoreResult<Vec<FxRateSnapshot>> {
        let mut stmt = self.db.prepare(
            "SELECT workspace_id,currency_code,rate_to_idr_micro,as_of_date,updated_at_epoch_ms,sync_state
             FROM fx_rate_snapshot WHERE workspace_id=?1 ORDER BY currency_code",
        )?;
        let rows = stmt
            .query_map([workspace_id], |r| {
                Ok(FxRateSnapshot {
                    workspace_id: r.get(0)?,
                    currency_code: r.get(1)?,
                    rate_to_idr_micro: r.get(2)?,
                    as_of_date: r.get(3)?,
                    updated_at_epoch_ms: r.get(4)?,
                    sync_state: SyncState::parse(&r.get::<_, String>(5)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        Ok(rows)
    }

    pub fn upsert_fx_rate(
        &mut self,
        workspace_id: &str,
        currency_code: &str,
        rate_to_idr_micro: i64,
        as_of_date: &str,
    ) -> CoreResult<FxRateSnapshot> {
        let cur = currency_code.trim().to_ascii_uppercase();
        if cur.len() != 3 || rate_to_idr_micro <= 0 {
            return Err(CoreError::Validation(
                "Kode mata uang (3 huruf) atau kurs FX tidak valid".into(),
            ));
        }
        validate_date(as_of_date)?;
        let ts = Utc::now().timestamp_millis();
        self.db.execute(
            "INSERT INTO fx_rate_snapshot(workspace_id,currency_code,rate_to_idr_micro,as_of_date,updated_at_epoch_ms,sync_state)
             VALUES (?1,?2,?3,?4,?5,'pending')
             ON CONFLICT(workspace_id,currency_code) DO UPDATE SET
               rate_to_idr_micro=excluded.rate_to_idr_micro,
               as_of_date=excluded.as_of_date,
               updated_at_epoch_ms=excluded.updated_at_epoch_ms,
               sync_state='pending'",
            params![workspace_id, cur, rate_to_idr_micro, as_of_date, ts],
        )?;
        Ok(FxRateSnapshot {
            workspace_id: workspace_id.into(),
            currency_code: cur,
            rate_to_idr_micro,
            as_of_date: as_of_date.into(),
            updated_at_epoch_ms: ts,
            sync_state: SyncState::Pending,
        })
    }

    pub fn list_nested_categories(
        &self,
        workspace_id: &str,
    ) -> CoreResult<Vec<NestedCategoryMeta>> {
        let mut stmt = self.db.prepare(
            "SELECT workspace_id,account_code,parent_code,sync_state
             FROM nested_category_meta WHERE workspace_id=?1 ORDER BY parent_code,account_code",
        )?;
        let rows = stmt
            .query_map([workspace_id], |r| {
                Ok(NestedCategoryMeta {
                    workspace_id: r.get(0)?,
                    account_code: r.get(1)?,
                    parent_code: r.get(2)?,
                    sync_state: SyncState::parse(&r.get::<_, String>(3)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        Ok(rows)
    }

    pub fn set_nested_category_parent(
        &mut self,
        workspace_id: &str,
        account_code: &str,
        parent_code: &str,
    ) -> CoreResult<()> {
        let acc = account_code.trim();
        let parent = parent_code.trim();
        if acc.is_empty() || parent.is_empty() || acc == parent {
            return Err(CoreError::Validation(
                "Relasi sub-kategori tidak valid".into(),
            ));
        }
        self.db.execute(
            "INSERT INTO nested_category_meta(workspace_id,account_code,parent_code,sync_state)
             VALUES (?1,?2,?3,'pending')
             ON CONFLICT(workspace_id,account_code) DO UPDATE SET
               parent_code=excluded.parent_code,
               sync_state='pending'",
            params![workspace_id, acc, parent],
        )?;
        Ok(())
    }

    pub fn list_debts(&self, workspace_id: &str) -> CoreResult<Vec<DebtAccount>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,name,is_receivable,principal_minor,annual_rate_bps,min_payment_minor,due_day,active,updated_at_epoch_ms,sync_state
             FROM debt_account WHERE workspace_id=?1 AND active=1 ORDER BY is_receivable, annual_rate_bps DESC, name",
        )?;
        let rows = stmt
            .query_map([workspace_id], |r| {
                Ok(DebtAccount {
                    id: r.get(0)?,
                    workspace_id: r.get(1)?,
                    name: r.get(2)?,
                    is_receivable: r.get::<_, i64>(3)? == 1,
                    principal_minor: r.get(4)?,
                    annual_rate_bps: r.get(5)?,
                    min_payment_minor: r.get(6)?,
                    due_day: u32::try_from(r.get::<_, i64>(7)?).unwrap_or(1),
                    active: r.get::<_, i64>(8)? == 1,
                    updated_at_epoch_ms: r.get(9)?,
                    sync_state: SyncState::parse(&r.get::<_, String>(10)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        Ok(rows)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn upsert_debt(
        &mut self,
        workspace_id: &str,
        id: Option<&str>,
        name: &str,
        is_receivable: bool,
        principal_minor: i64,
        annual_rate_bps: i64,
        min_payment_minor: i64,
        due_day: u32,
    ) -> CoreResult<DebtAccount> {
        let clean = name.trim();
        if clean.is_empty() || principal_minor < 0 || annual_rate_bps < 0 || min_payment_minor < 0 {
            return Err(CoreError::Validation(
                "Data utang/piutang tidak valid".into(),
            ));
        }
        let debt_id = id
            .filter(|s| !s.trim().is_empty())
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| Uuid::new_v4().to_string());
        let ts = Utc::now().timestamp_millis();
        let day = due_day.clamp(1, 31);
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute(
            "INSERT INTO debt_account(id,workspace_id,name,is_receivable,principal_minor,annual_rate_bps,min_payment_minor,due_day,active,updated_at_epoch_ms,sync_state)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,1,?9,'pending')
             ON CONFLICT(id) DO UPDATE SET
               name=excluded.name,
               is_receivable=excluded.is_receivable,
               principal_minor=excluded.principal_minor,
               annual_rate_bps=excluded.annual_rate_bps,
               min_payment_minor=excluded.min_payment_minor,
               due_day=excluded.due_day,
               active=1,
               updated_at_epoch_ms=excluded.updated_at_epoch_ms,
               sync_state='pending'",
            params![
                debt_id,
                workspace_id,
                clean,
                i64::from(is_receivable),
                principal_minor,
                annual_rate_bps,
                min_payment_minor,
                i64::from(day),
                ts
            ],
        )?;
        record_audit(&tx, workspace_id, "debt.upsert", clean)?;
        tx.commit()?;
        Ok(DebtAccount {
            id: debt_id,
            workspace_id: workspace_id.into(),
            name: clean.into(),
            is_receivable,
            principal_minor,
            annual_rate_bps,
            min_payment_minor,
            due_day: day,
            active: true,
            updated_at_epoch_ms: ts,
            sync_state: SyncState::Pending,
        })
    }

    pub fn delete_debt(&mut self, workspace_id: &str, id: &str) -> CoreResult<()> {
        self.db.execute(
            "UPDATE debt_account SET active=0, sync_state='pending' WHERE workspace_id=?1 AND id=?2",
            params![workspace_id, id],
        )?;
        Ok(())
    }

    pub fn compare_workspace_debts(
        &self,
        workspace_id: &str,
        extra_monthly_minor: i64,
    ) -> CoreResult<DebtStrategyComparison> {
        let debts: Vec<DebtInput> = self
            .list_debts(workspace_id)?
            .into_iter()
            .filter(|d| !d.is_receivable && d.principal_minor > 0)
            .map(|d| DebtInput {
                id: d.id,
                name: d.name,
                principal_minor: d.principal_minor,
                annual_rate_bps: d.annual_rate_bps,
                min_payment_minor: d.min_payment_minor,
            })
            .collect();
        Ok(compare_debt_strategies(&debts, extra_monthly_minor))
    }

    pub fn list_holdings(&self, workspace_id: &str) -> CoreResult<Vec<InvestmentHolding>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,asset_class,label,value_minor,target_weight_bps,gold_weight_mg,updated_at_epoch_ms,sync_state
             FROM investment_holding WHERE workspace_id=?1 ORDER BY value_minor DESC, label",
        )?;
        let rows = stmt
            .query_map([workspace_id], |r| {
                Ok(InvestmentHolding {
                    id: r.get(0)?,
                    workspace_id: r.get(1)?,
                    asset_class: r.get(2)?,
                    label: r.get(3)?,
                    value_minor: r.get(4)?,
                    target_weight_bps: r.get(5)?,
                    gold_weight_mg: r.get(6)?,
                    updated_at_epoch_ms: r.get(7)?,
                    sync_state: SyncState::parse(&r.get::<_, String>(8)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        Ok(rows)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn upsert_holding(
        &mut self,
        workspace_id: &str,
        id: Option<&str>,
        asset_class: &str,
        label: &str,
        value_minor: i64,
        target_weight_bps: i64,
        gold_weight_mg: i64,
    ) -> CoreResult<InvestmentHolding> {
        let cls = asset_class.trim();
        let lbl = label.trim();
        if cls.is_empty()
            || lbl.is_empty()
            || value_minor < 0
            || !(0..=10_000).contains(&target_weight_bps)
            || gold_weight_mg < 0
        {
            return Err(CoreError::Validation(
                "Data aset investasi tidak valid".into(),
            ));
        }
        let hid = id
            .filter(|s| !s.trim().is_empty())
            .map(ToOwned::to_owned)
            .unwrap_or_else(|| Uuid::new_v4().to_string());
        let ts = Utc::now().timestamp_millis();
        self.db.execute(
            "INSERT INTO investment_holding(id,workspace_id,asset_class,label,value_minor,target_weight_bps,gold_weight_mg,updated_at_epoch_ms,sync_state)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,'pending')
             ON CONFLICT(id) DO UPDATE SET
               asset_class=excluded.asset_class,
               label=excluded.label,
               value_minor=excluded.value_minor,
               target_weight_bps=excluded.target_weight_bps,
               gold_weight_mg=excluded.gold_weight_mg,
               updated_at_epoch_ms=excluded.updated_at_epoch_ms,
               sync_state='pending'",
            params![
                hid,
                workspace_id,
                cls,
                lbl,
                value_minor,
                target_weight_bps,
                gold_weight_mg,
                ts
            ],
        )?;
        Ok(InvestmentHolding {
            id: hid,
            workspace_id: workspace_id.into(),
            asset_class: cls.into(),
            label: lbl.into(),
            value_minor,
            target_weight_bps,
            gold_weight_mg,
            updated_at_epoch_ms: ts,
            sync_state: SyncState::Pending,
        })
    }

    pub fn delete_holding(&mut self, workspace_id: &str, id: &str) -> CoreResult<()> {
        self.db.execute(
            "DELETE FROM investment_holding WHERE workspace_id=?1 AND id=?2",
            params![workspace_id, id],
        )?;
        Ok(())
    }

    pub fn compute_workspace_rebalancing(
        &self,
        workspace_id: &str,
        next_contribution_minor: i64,
    ) -> CoreResult<RebalanceReport> {
        let holdings = self.list_holdings(workspace_id)?;
        Ok(compute_rebalancing_drift(
            &holdings,
            next_contribution_minor,
        ))
    }

    /// Computes Pareto 80/20 over posted consumption expense accounts strictly excluding wealth transfers (1150/1160).
    pub fn get_pareto_analysis(
        &self,
        workspace_id: &str,
        start_date: &str,
        end_date: &str,
    ) -> CoreResult<ParetoAnalysis> {
        validate_date(start_date)?;
        validate_date(end_date)?;
        let mut stmt = self.db.prepare(
            "SELECT p.account_code, a.name, COALESCE(SUM(p.debit_minor - p.credit_minor), 0) AS net_spent
             FROM posting p
             JOIN journal j ON j.id = p.journal_id
             JOIN account a ON a.workspace_id = p.workspace_id AND a.code = p.account_code
             WHERE p.workspace_id = ?1
               AND j.status = 'posted'
               AND j.local_date BETWEEN ?2 AND ?3
               AND a.kind = 'expense'
             GROUP BY p.account_code, a.name
             HAVING net_spent > 0",
        )?;
        let items = stmt
            .query_map(params![workspace_id, start_date, end_date], |r| {
                Ok(ParetoInputItem {
                    key: r.get(0)?,
                    label: r.get(1)?,
                    amount_minor: r.get(2)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        Ok(compute_pareto_analysis(&items))
    }

    /// Computes 90-day liquid cashflow forecast using live liquid cash/bank/ewallet balance + recurring reminders + 30d variable average.
    pub fn get_workspace_cashflow_forecast_90d(
        &self,
        workspace_id: &str,
        start_date: &str,
        min_buffer_minor: i64,
    ) -> CoreResult<CashflowForecast90d> {
        let base = NaiveDate::parse_from_str(start_date.trim(), "%Y-%m-%d").map_err(|_| {
            CoreError::Validation(format!("Tanggal awal tidak valid: {start_date}"))
        })?;
        let liquid_bal: i64 = self.db.query_row(
            "SELECT COALESCE(SUM(p.debit_minor - p.credit_minor), 0)
             FROM posting p
             JOIN journal j ON j.id = p.journal_id
             JOIN account a ON a.workspace_id = p.workspace_id AND a.code = p.account_code
             WHERE p.workspace_id = ?1
               AND j.status = 'posted'
               AND j.local_date <= ?2
               AND a.kind = 'asset'
               AND a.code NOT IN ('1150','1160','1200')",
            params![workspace_id, start_date],
            |r| r.get(0),
        )?;

        let d30_ago = base
            .checked_sub_days(Days::new(29))
            .unwrap_or(base)
            .format("%Y-%m-%d")
            .to_string();
        let spent_30d: i64 = self.db.query_row(
            "SELECT COALESCE(SUM(p.debit_minor - p.credit_minor), 0)
             FROM posting p
             JOIN journal j ON j.id = p.journal_id
             JOIN account a ON a.workspace_id = p.workspace_id AND a.code = p.account_code
             WHERE p.workspace_id = ?1
               AND j.status = 'posted'
               AND j.local_date BETWEEN ?2 AND ?3
               AND a.kind = 'expense'",
            params![workspace_id, d30_ago, start_date],
            |r| r.get(0),
        )?;
        let avg_daily = spent_30d.max(0) / 30;

        let reminders = self.list_recurring_reminders(workspace_id)?;
        let end_date = base.checked_add_days(Days::new(90)).unwrap_or(base);
        let mut events = Vec::new();
        for rem in reminders {
            if !rem.active || rem.cadence_days <= 0 {
                continue;
            }
            let Ok(mut cur) = NaiveDate::parse_from_str(&rem.next_due_date, "%Y-%m-%d") else {
                continue;
            };
            let signed = if rem.kind == crate::domain::QuickEntryKind::Income {
                rem.amount_minor
            } else {
                -rem.amount_minor
            };
            let mut guard = 0_u32;
            while cur <= end_date && guard < 120 {
                guard += 1;
                if cur > base {
                    events.push(ScheduledCashflowEvent {
                        title: rem.title.clone(),
                        date: cur.format("%Y-%m-%d").to_string(),
                        signed_amount_minor: signed,
                    });
                }
                let Some(next) =
                    cur.checked_add_days(Days::new(u64::try_from(rem.cadence_days).unwrap_or(30)))
                else {
                    break;
                };
                cur = next;
            }
        }
        compute_90_day_cashflow_forecast(
            start_date,
            liquid_bal,
            avg_daily,
            min_buffer_minor.max(0),
            &events,
        )
    }

    pub fn export_workspace_qif(&self, workspace_id: &str) -> CoreResult<String> {
        let journals = self.list_journals(workspace_id, None)?;
        let mut items = Vec::with_capacity(journals.len());
        for j in journals {
            if j.status != crate::domain::JournalStatus::Posted {
                continue;
            }
            let amount: i64 = j
                .lines
                .iter()
                .filter(|l| l.account_code.starts_with('6') || l.account_code.starts_with('5'))
                .map(|l| l.debit_minor - l.credit_minor)
                .sum();
            let signed = if amount > 0 {
                -amount
            } else {
                j.lines
                    .iter()
                    .filter(|l| l.account_code.starts_with('4'))
                    .map(|l| l.credit_minor - l.debit_minor)
                    .sum()
            };
            let cat = j
                .lines
                .iter()
                .find(|l| !l.account_code.starts_with('1'))
                .map(|l| l.account_code.clone())
                .unwrap_or_default();
            items.push(QifTransaction {
                date: j.local_date,
                amount_minor: signed,
                memo: j.note,
                payee: String::new(),
                category: cat,
            });
        }
        Ok(export_qif(&items))
    }

    pub fn import_workspace_qif(
        &mut self,
        workspace_id: &str,
        qif_content: &str,
    ) -> CoreResult<usize> {
        let parsed = parse_qif_import(qif_content)?;
        let mut imported = 0_usize;
        for (idx, tx) in parsed.into_iter().enumerate() {
            let is_income = tx.amount_minor > 0;
            let abs_minor = tx.amount_minor.abs();
            if abs_minor <= 0 {
                continue;
            }
            let note = if !tx.memo.is_empty() {
                tx.memo
            } else if !tx.payee.is_empty() {
                tx.payee
            } else {
                "Impor QIF".into()
            };
            let key = format!(
                "qif:{}:{}:{}:{idx}",
                tx.date,
                tx.amount_minor,
                crate::crypto::sha256_hex(note.as_bytes())
                    .chars()
                    .take(12)
                    .collect::<String>()
            );
            let req = crate::domain::QuickEntryRequest {
                kind: if is_income {
                    crate::domain::QuickEntryKind::Income
                } else {
                    crate::domain::QuickEntryKind::Expense
                },
                local_date: tx.date,
                note,
                wallet_code: "1100".into(),
                target_wallet_code: None,
                category_code: Some(if is_income { "4100" } else { "6100" }.into()),
                splits: Vec::new(),
                total_minor: abs_minor,
                evidence_id: None,
                source_event_id: key,
            };
            if self.post_quick_entry(workspace_id, &req).is_ok() {
                imported += 1;
            }
        }
        Ok(imported)
    }
}
