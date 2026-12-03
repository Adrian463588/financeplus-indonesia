use super::MobileStore;
use super::schema::{infer_subtype, record_audit};
use crate::domain::{
    BranchInfo, BusinessCapture, CaptureKind, CaptureState, CompanyReference, CoreError,
    CoreResult, PosCashCount, ReportingSnapshot, StockOpnameItem, WorkspaceMode, compute_pos_cash,
    validate_date, validate_note,
};
use chrono::Utc;
use rusqlite::{OptionalExtension, TransactionBehavior, params};
use uuid::Uuid;

impl MobileStore {
    pub fn save_business_capture(
        &mut self,
        workspace_id: &str,
        capture: &BusinessCapture,
    ) -> CoreResult<BusinessCapture> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Business {
            return Err(CoreError::WorkspaceMismatch(
                "Capture bisnis hanya diizinkan pada workspace Perusahaan".into(),
            ));
        }
        validate_date(&capture.local_date)?;
        let note = validate_note(&capture.note)?;
        if capture.amount_minor <= 0 {
            return Err(CoreError::Validation(
                "Nominal capture harus positif".into(),
            ));
        }
        let id = if capture.id.is_empty() {
            Uuid::new_v4().to_string()
        } else {
            capture.id.clone()
        };
        let event_id = if capture.event_id.is_empty() {
            Uuid::new_v4().to_string()
        } else {
            capture.event_id.clone()
        };
        self.db.execute(
            "INSERT INTO business_capture(id,workspace_id,event_id,revision,kind,branch_id,cost_center,counterparty,local_date,amount_minor,account_code,payment_account_code,note,state,evidence_id)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15)
             ON CONFLICT(workspace_id,event_id) DO UPDATE SET
               revision=excluded.revision, kind=excluded.kind, branch_id=excluded.branch_id, cost_center=excluded.cost_center,
               counterparty=excluded.counterparty, local_date=excluded.local_date, amount_minor=excluded.amount_minor,
               account_code=excluded.account_code, payment_account_code=excluded.payment_account_code, note=excluded.note,
               state=excluded.state, evidence_id=excluded.evidence_id
             WHERE business_capture.state IN ('draft','reviewed')",
            params![
                id,
                workspace_id,
                event_id,
                capture.revision.max(1),
                capture.kind.as_str(),
                capture.branch_id,
                capture.cost_center,
                capture.counterparty,
                capture.local_date,
                capture.amount_minor,
                capture.account_code,
                capture.payment_account_code,
                note,
                capture.state.as_str(),
                capture.evidence_id,
            ],
        )?;
        self.list_business_captures(workspace_id)?
            .into_iter()
            .find(|c| c.event_id == event_id)
            .ok_or_else(|| CoreError::Storage("Capture bisnis gagal disimpan".into()))
    }

    pub fn list_business_captures(&self, workspace_id: &str) -> CoreResult<Vec<BusinessCapture>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,event_id,revision,kind,branch_id,cost_center,counterparty,local_date,amount_minor,account_code,payment_account_code,note,state,rejection_reason,desktop_journal_id,evidence_id
             FROM business_capture WHERE workspace_id=?1 ORDER BY local_date DESC, rowid DESC",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(BusinessCapture {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                event_id: r.get(2)?,
                revision: r.get(3)?,
                kind: CaptureKind::parse(&r.get::<_, String>(4)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                branch_id: r.get(5)?,
                cost_center: r.get(6)?,
                counterparty: r.get(7)?,
                local_date: r.get(8)?,
                amount_minor: r.get(9)?,
                account_code: r.get(10)?,
                payment_account_code: r.get(11)?,
                note: r.get(12)?,
                state: CaptureState::parse(&r.get::<_, String>(13)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                rejection_reason: r.get(14)?,
                desktop_journal_id: r.get(15)?,
                evidence_id: r.get(16)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn record_pos_cash_count(
        &mut self,
        workspace_id: &str,
        branch_id: &str,
        local_date: &str,
        opening_float_minor: i64,
        cash_sales_minor: i64,
        cash_refunds_minor: i64,
        other_in_minor: i64,
        other_out_minor: i64,
        physical_count_minor: i64,
        note: &str,
    ) -> CoreResult<PosCashCount> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Business {
            return Err(CoreError::WorkspaceMismatch(
                "Kas harian POS hanya untuk workspace Perusahaan".into(),
            ));
        }
        validate_date(local_date)?;
        let note = validate_note(note)?;
        let (expected, variance) = compute_pos_cash(
            opening_float_minor,
            cash_sales_minor,
            cash_refunds_minor,
            other_in_minor,
            other_out_minor,
            physical_count_minor,
        )?;
        let id = Uuid::new_v4().to_string();
        let event_id = Uuid::new_v4().to_string();
        self.db.execute(
            "INSERT INTO pos_cash_count(id,workspace_id,event_id,branch_id,local_date,opening_float_minor,cash_sales_minor,cash_refunds_minor,other_in_minor,other_out_minor,expected_cash_minor,physical_count_minor,variance_minor,note,state)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,'reviewed')",
            params![
                id,
                workspace_id,
                event_id,
                branch_id,
                local_date,
                opening_float_minor,
                cash_sales_minor,
                cash_refunds_minor,
                other_in_minor,
                other_out_minor,
                expected,
                physical_count_minor,
                variance,
                note,
            ],
        )?;
        Ok(PosCashCount {
            id,
            workspace_id: workspace_id.into(),
            event_id,
            branch_id: branch_id.into(),
            local_date: local_date.into(),
            opening_float_minor,
            cash_sales_minor,
            cash_refunds_minor,
            other_in_minor,
            other_out_minor,
            expected_cash_minor: expected,
            physical_count_minor,
            variance_minor: variance,
            note,
            state: CaptureState::Reviewed,
        })
    }

    pub fn list_pos_cash_counts(&self, workspace_id: &str) -> CoreResult<Vec<PosCashCount>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,event_id,branch_id,local_date,opening_float_minor,cash_sales_minor,cash_refunds_minor,other_in_minor,other_out_minor,expected_cash_minor,physical_count_minor,variance_minor,note,state
             FROM pos_cash_count WHERE workspace_id=?1 ORDER BY local_date DESC, rowid DESC",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(PosCashCount {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                event_id: r.get(2)?,
                branch_id: r.get(3)?,
                local_date: r.get(4)?,
                opening_float_minor: r.get(5)?,
                cash_sales_minor: r.get(6)?,
                cash_refunds_minor: r.get(7)?,
                other_in_minor: r.get(8)?,
                other_out_minor: r.get(9)?,
                expected_cash_minor: r.get(10)?,
                physical_count_minor: r.get(11)?,
                variance_minor: r.get(12)?,
                note: r.get(13)?,
                state: CaptureState::parse(&r.get::<_, String>(14)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn record_stock_opname(
        &mut self,
        workspace_id: &str,
        branch_id: &str,
        warehouse: &str,
        local_date: &str,
        sku: &str,
        item_name: &str,
        counted_qty_milli: i64,
        note: &str,
    ) -> CoreResult<StockOpnameItem> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Business {
            return Err(CoreError::WorkspaceMismatch(
                "Stok opname hanya untuk workspace Perusahaan".into(),
            ));
        }
        validate_date(local_date)?;
        if counted_qty_milli < 0 || sku.trim().is_empty() || item_name.trim().is_empty() {
            return Err(CoreError::Validation(
                "SKU, nama barang, dan kuantitas wajib valid".into(),
            ));
        }
        let id = Uuid::new_v4().to_string();
        let event_id = Uuid::new_v4().to_string();
        self.db.execute(
            "INSERT INTO stock_opname(id,workspace_id,event_id,branch_id,warehouse,local_date,sku,item_name,counted_qty_milli,note,state)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,'reviewed')",
            params![id, workspace_id, event_id, branch_id, warehouse, local_date, sku.trim(), item_name.trim(), counted_qty_milli, note.trim()],
        )?;
        Ok(StockOpnameItem {
            id,
            workspace_id: workspace_id.into(),
            event_id,
            branch_id: branch_id.into(),
            warehouse: warehouse.into(),
            local_date: local_date.into(),
            sku: sku.trim().into(),
            item_name: item_name.trim().into(),
            counted_qty_milli,
            note: note.trim().into(),
            state: CaptureState::Reviewed,
        })
    }

    pub fn list_stock_opname(&self, workspace_id: &str) -> CoreResult<Vec<StockOpnameItem>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,event_id,branch_id,warehouse,local_date,sku,item_name,counted_qty_milli,note,state
             FROM stock_opname WHERE workspace_id=?1 ORDER BY local_date DESC, rowid DESC",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(StockOpnameItem {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                event_id: r.get(2)?,
                branch_id: r.get(3)?,
                warehouse: r.get(4)?,
                local_date: r.get(5)?,
                sku: r.get(6)?,
                item_name: r.get(7)?,
                counted_qty_milli: r.get(8)?,
                note: r.get(9)?,
                state: CaptureState::parse(&r.get::<_, String>(10)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn list_branches(&self, workspace_id: &str) -> CoreResult<Vec<BranchInfo>> {
        let mut stmt = self.db.prepare(
            "SELECT branch_id, name FROM business_branch WHERE workspace_id=?1 ORDER BY branch_id",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(BranchInfo {
                id: r.get(0)?,
                name: r.get(1)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn apply_company_reference(
        &mut self,
        workspace_id: &str,
        reference: &CompanyReference,
    ) -> CoreResult<()> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Business {
            return Err(CoreError::WorkspaceMismatch(
                "Referensi perusahaan hanya dapat diimpor ke workspace Perusahaan".into(),
            ));
        }
        if let Some(ref eid) = ws.entity_id
            && eid != &reference.entity_id
        {
            return Err(CoreError::WorkspaceMismatch(format!(
                "Entity ID mismatch: workspace={eid}, package={}",
                reference.entity_id
            )));
        }
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute(
            "UPDATE workspace SET entity_id=?2, name=?3 WHERE id=?1",
            params![workspace_id, reference.entity_id, reference.entity_name],
        )?;
        for branch in &reference.branches {
            tx.execute(
                "INSERT INTO business_branch(workspace_id,branch_id,name) VALUES (?1,?2,?3)
                 ON CONFLICT(workspace_id,branch_id) DO UPDATE SET name=excluded.name",
                params![workspace_id, branch.id, branch.name],
            )?;
        }
        for acc in &reference.accounts {
            let subtype = infer_subtype(&acc.code, acc.kind);
            tx.execute(
                "INSERT INTO account(id,workspace_id,code,name,kind,subtype,active) VALUES (?1,?2,?3,?4,?5,?6,1)
                 ON CONFLICT(workspace_id,code) DO UPDATE SET name=excluded.name, kind=excluded.kind",
                params![
                    Uuid::new_v4().to_string(),
                    workspace_id,
                    acc.code,
                    acc.name,
                    acc.kind.as_str(),
                    subtype.as_str()
                ],
            )?;
        }
        if let Some(ref closed) = reference.closed_through {
            tx.execute(
                "INSERT INTO settings(workspace_id,key,value) VALUES (?1,'closed_through',?2)
                 ON CONFLICT(workspace_id,key) DO UPDATE SET value=excluded.value",
                params![workspace_id, closed],
            )?;
        }
        record_audit(&tx, workspace_id, "reference.apply", &reference.entity_id)?;
        tx.commit()?;
        Ok(())
    }

    pub fn latest_snapshot(&self, workspace_id: &str) -> CoreResult<Option<ReportingSnapshot>> {
        self.db
            .query_row(
                "SELECT id,workspace_id,entity_id,entity_name,branch_id,fiscal_period,as_of_utc,ledger_revision,cash_minor,revenue_minor,expense_minor,profit_minor,ar_minor,ap_minor
                 FROM reporting_snapshot WHERE workspace_id=?1 ORDER BY ledger_revision DESC, rowid DESC LIMIT 1",
                [workspace_id],
                |r| {
                    Ok(ReportingSnapshot {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        entity_id: r.get(2)?,
                        entity_name: r.get(3)?,
                        branch_id: r.get(4)?,
                        fiscal_period: r.get(5)?,
                        as_of_utc: r.get(6)?,
                        ledger_revision: r.get(7)?,
                        cash_minor: r.get(8)?,
                        revenue_minor: r.get(9)?,
                        expense_minor: r.get(10)?,
                        profit_minor: r.get(11)?,
                        ar_minor: r.get(12)?,
                        ap_minor: r.get(13)?,
                    })
                },
            )
            .optional()
            .map_err(Into::into)
    }

    pub fn save_snapshot(
        &mut self,
        workspace_id: &str,
        snapshot: &ReportingSnapshot,
    ) -> CoreResult<bool> {
        if let Some(current) = self.latest_snapshot(workspace_id)?
            && snapshot.ledger_revision < current.ledger_revision
        {
            return Ok(false);
        }
        self.db.execute(
            "INSERT OR REPLACE INTO reporting_snapshot(id,workspace_id,entity_id,entity_name,branch_id,fiscal_period,as_of_utc,ledger_revision,cash_minor,revenue_minor,expense_minor,profit_minor,ar_minor,ap_minor)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14)",
            params![
                snapshot.id,
                workspace_id,
                snapshot.entity_id,
                snapshot.entity_name,
                snapshot.branch_id,
                snapshot.fiscal_period,
                snapshot.as_of_utc,
                snapshot.ledger_revision,
                snapshot.cash_minor,
                snapshot.revenue_minor,
                snapshot.expense_minor,
                snapshot.profit_minor,
                snapshot.ar_minor,
                snapshot.ap_minor,
            ],
        )?;
        Ok(true)
    }

    pub fn register_trusted_peer(
        &mut self,
        workspace_id: &str,
        device_id: &str,
        pubkey_hex: &str,
        label: &str,
    ) -> CoreResult<()> {
        self.db.execute(
            "INSERT INTO trusted_peer_key(workspace_id,device_id,pubkey_hex,label,added_at_utc) VALUES (?1,?2,?3,?4,?5)
             ON CONFLICT(workspace_id,device_id) DO UPDATE SET pubkey_hex=excluded.pubkey_hex, label=excluded.label",
            params![workspace_id, device_id, pubkey_hex, label, Utc::now().to_rfc3339()],
        )?;
        Ok(())
    }

    pub fn trusted_peer_pubkey(
        &self,
        workspace_id: &str,
        device_id: &str,
    ) -> CoreResult<Option<String>> {
        self.db
            .query_row(
                "SELECT pubkey_hex FROM trusted_peer_key WHERE workspace_id=?1 AND device_id=?2",
                params![workspace_id, device_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(Into::into)
    }
}
