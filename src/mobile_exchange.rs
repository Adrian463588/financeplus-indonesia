use crate::ledger::{Draft, Ledger, Line, Period};
use anyhow::{Context, Result, bail, ensure};
use chrono::{Datelike, Local, Utc};
use finance_core::{
    crypto::generate_signing_keypair,
    domain::{
        AccountKind, BranchInfo, CaptureKind, CompanyReference, ReferenceAccount, ReportingSnapshot,
    },
    exchange::{
        AckItem, AckOutcome, EventPayload, PackageDraft, PackageKind, build_signed_fplus_package,
        inspect_and_verify_fplus,
    },
};
use rusqlite::{OptionalExtension, params};
use std::collections::BTreeMap;

#[derive(Clone, Debug)]
pub struct DesktopExchangeIdentity {
    pub device_id: String,
    pub signing_secret_hex: String,
    pub signing_pubkey_hex: String,
}

#[derive(Clone, Debug)]
pub struct DesktopFplusPreview {
    pub package_id: String,
    pub workspace_id: String,
    pub entity_id: Option<String>,
    pub event_count: usize,
    pub summary_lines: Vec<String>,
    pub raw_bytes: Vec<u8>,
    pub passphrase: String,
}

pub fn preview_fplus_for_desktop(
    fplus_bytes: Vec<u8>,
    passphrase: &str,
) -> Result<DesktopFplusPreview> {
    let unpacked = inspect_and_verify_fplus(&fplus_bytes, passphrase, None)
        .map_err(|e| anyhow::anyhow!(e.to_string()))?;
    let summary_lines = unpacked
        .events
        .iter()
        .take(15)
        .map(|ev| match &ev.payload {
            EventPayload::BusinessCapture { capture } => format!(
                "{} | {} | {} | Rp{}",
                capture.local_date, capture.branch_id, capture.note, capture.amount_minor
            ),
            EventPayload::PersonalJournal { journal } => format!(
                "{} | {} | Rp{}",
                journal.local_date, journal.note, journal.total_minor
            ),
            EventPayload::PosCashCount { pos } => format!(
                "{} | POS {} | Selisih Rp{}",
                pos.local_date, pos.branch_id, pos.variance_minor
            ),
            EventPayload::StockOpname { item } => format!(
                "{} | {} {} ({} milli)",
                item.local_date, item.sku, item.item_name, item.counted_qty_milli
            ),
        })
        .collect();
    Ok(DesktopFplusPreview {
        package_id: unpacked.manifest.package_id,
        workspace_id: unpacked.manifest.workspace_id,
        entity_id: unpacked.manifest.entity_id,
        event_count: unpacked.events.len(),
        summary_lines,
        raw_bytes: fplus_bytes,
        passphrase: passphrase.into(),
    })
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct DesktopImportReport {
    pub package_id: String,
    pub posted_count: usize,
    pub duplicate_count: usize,
    pub rejected_count: usize,
    pub conflict_count: usize,
    pub ack_package_bytes: Vec<u8>,
}

fn ensure_exchange_tables(ledger: &Ledger) -> Result<()> {
    ledger.db.execute_batch(
        "CREATE TABLE IF NOT EXISTS mobile_import_receipt (
            workspace_id TEXT NOT NULL,
            event_id TEXT NOT NULL,
            revision INTEGER NOT NULL,
            payload_hash TEXT NOT NULL,
            outcome TEXT NOT NULL,
            desktop_journal_id INTEGER,
            reason TEXT NOT NULL,
            processed_at TEXT NOT NULL,
            PRIMARY KEY (workspace_id, event_id, revision)
        ) STRICT;
        CREATE TABLE IF NOT EXISTS mobile_device_identity (
            id INTEGER PRIMARY KEY CHECK(id = 1),
            device_id TEXT NOT NULL,
            signing_secret_hex TEXT NOT NULL,
            signing_pubkey_hex TEXT NOT NULL
        ) STRICT;",
    )?;
    Ok(())
}

pub fn desktop_identity(ledger: &Ledger) -> Result<DesktopExchangeIdentity> {
    ensure_exchange_tables(ledger)?;
    if let Some(existing) = ledger
        .db
        .query_row(
            "SELECT device_id, signing_secret_hex, signing_pubkey_hex FROM mobile_device_identity WHERE id=1",
            [],
            |r| {
                Ok(DesktopExchangeIdentity {
                    device_id: r.get(0)?,
                    signing_secret_hex: r.get(1)?,
                    signing_pubkey_hex: r.get(2)?,
                })
            },
        )
        .optional()?
    {
        return Ok(existing);
    }
    let (sec, pubk) = generate_signing_keypair();
    let device_id = format!("desktop-{}", &pubk[..12]);
    ledger.db.execute(
        "INSERT INTO mobile_device_identity(id,device_id,signing_secret_hex,signing_pubkey_hex) VALUES (1,?1,?2,?3)",
        params![device_id, sec, pubk],
    )?;
    Ok(DesktopExchangeIdentity {
        device_id,
        signing_secret_hex: sec,
        signing_pubkey_hex: pubk,
    })
}

pub fn export_reference_fplus(
    ledger: &Ledger,
    workspace_id: &str,
    entity_id: &str,
    passphrase: &str,
) -> Result<Vec<u8>> {
    let identity = desktop_identity(ledger)?;
    let company_name = ledger
        .setting("company")?
        .unwrap_or_else(|| "FinancePlus Indonesia".into());
    let closed_through = ledger.setting("closed_through")?;
    let accounts = ledger
        .accounts()?
        .into_iter()
        .map(|a| ReferenceAccount {
            code: a.code,
            name: a.name,
            kind: match a.kind.as_str() {
                "asset" => AccountKind::Asset,
                "liability" => AccountKind::Liability,
                "equity" => AccountKind::Equity,
                "revenue" => AccountKind::Revenue,
                _ => AccountKind::Expense,
            },
        })
        .collect();

    let reference = CompanyReference {
        entity_id: entity_id.into(),
        entity_name: company_name,
        currency: "IDR".into(),
        branches: vec![
            BranchInfo {
                id: "PUSAT".into(),
                name: "Kantor Pusat".into(),
            },
            BranchInfo {
                id: "CABANG-1".into(),
                name: "Cabang Operasional".into(),
            },
        ],
        accounts,
        closed_through,
        mapping_version: 1,
    };

    let snapshot = build_desktop_snapshot(ledger, workspace_id, entity_id)?;

    build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::Reference,
            workspace_id: workspace_id.into(),
            entity_id: Some(entity_id.into()),
            device_id: identity.device_id,
            signing_secret_hex: identity.signing_secret_hex,
            events: Vec::new(),
            evidence_blobs: BTreeMap::new(),
            reference: Some(reference),
            snapshot: Some(snapshot),
            acks: None,
            personal_finance: None,
        },
        passphrase,
    )
    .map_err(|e| anyhow::anyhow!(e.to_string()))
}

pub fn import_fplus_and_approve(
    ledger: &mut Ledger,
    expected_workspace_id: &str,
    expected_entity_id: Option<&str>,
    fplus_bytes: &[u8],
    passphrase: &str,
    approve_posting: bool,
) -> Result<DesktopImportReport> {
    ensure_exchange_tables(ledger)?;
    let identity = desktop_identity(ledger)?;
    let unpacked = inspect_and_verify_fplus(fplus_bytes, passphrase, None)
        .map_err(|e| anyhow::anyhow!(e.to_string()))?;

    ensure!(
        unpacked.manifest.workspace_id == expected_workspace_id,
        "Workspace paket ({}) tidak cocok dengan target ({expected_workspace_id})",
        unpacked.manifest.workspace_id
    );
    if let Some(exp_eid) = expected_entity_id {
        ensure!(
            unpacked.manifest.entity_id.as_deref() == Some(exp_eid),
            "Entity ID paket tidak cocok dengan entitas desktop"
        );
    }

    let mut acks = Vec::new();
    let mut posted_count = 0;
    let mut duplicate_count = 0;
    let mut rejected_count = 0;
    let mut conflict_count = 0;

    for ev in &unpacked.events {
        if let Some((prev_hash, prev_outcome, prev_jid, prev_reason)) = ledger
            .db
            .query_row(
                "SELECT payload_hash, outcome, desktop_journal_id, reason FROM mobile_import_receipt WHERE workspace_id=?1 AND event_id=?2 AND revision=?3",
                params![expected_workspace_id, ev.event_id, ev.revision],
                |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, String>(1)?,
                        r.get::<_, Option<i64>>(2)?,
                        r.get::<_, String>(3)?,
                    ))
                },
            )
            .optional()?
        {
            if prev_hash == ev.payload_hash {
                duplicate_count += 1;
                acks.push(AckItem {
                    event_id: ev.event_id.clone(),
                    revision: ev.revision,
                    payload_hash: ev.payload_hash.clone(),
                    outcome: match prev_outcome.as_str() {
                        "posted" => AckOutcome::Posted,
                        "staged" => AckOutcome::Staged,
                        "rejected" => AckOutcome::Rejected,
                        _ => AckOutcome::DuplicateNoOp,
                    },
                    desktop_journal_id: prev_jid.map(|id| id.to_string()),
                    reason_code: prev_reason,
                    reviewed_at_utc: Utc::now().to_rfc3339(),
                });
                continue;
            } else {
                conflict_count += 1;
                acks.push(AckItem {
                    event_id: ev.event_id.clone(),
                    revision: ev.revision,
                    payload_hash: ev.payload_hash.clone(),
                    outcome: AckOutcome::Conflict,
                    desktop_journal_id: None,
                    reason_code: "HASH_CONFLICT_SAME_REVISION".into(),
                    reviewed_at_utc: Utc::now().to_rfc3339(),
                });
                continue;
            }
        }

        // Check if older revision was already posted -> forbid direct edit
        let already_posted: bool = ledger.db.query_row(
            "SELECT EXISTS(SELECT 1 FROM mobile_import_receipt WHERE workspace_id=?1 AND event_id=?2 AND outcome='posted')",
            params![expected_workspace_id, ev.event_id],
            |r| r.get(0),
        )?;
        if already_posted {
            rejected_count += 1;
            let reason = "POSTED_IMMUTABLE_REQUIRES_REVERSAL";
            record_receipt(
                ledger,
                expected_workspace_id,
                &ev.event_id,
                ev.revision,
                &ev.payload_hash,
                "rejected",
                None,
                reason,
            )?;
            acks.push(AckItem {
                event_id: ev.event_id.clone(),
                revision: ev.revision,
                payload_hash: ev.payload_hash.clone(),
                outcome: AckOutcome::Rejected,
                desktop_journal_id: None,
                reason_code: reason.into(),
                reviewed_at_utc: Utc::now().to_rfc3339(),
            });
            continue;
        }

        if !approve_posting {
            record_receipt(
                ledger,
                expected_workspace_id,
                &ev.event_id,
                ev.revision,
                &ev.payload_hash,
                "staged",
                None,
                "STAGED_FOR_CHECKER",
            )?;
            acks.push(AckItem {
                event_id: ev.event_id.clone(),
                revision: ev.revision,
                payload_hash: ev.payload_hash.clone(),
                outcome: AckOutcome::Staged,
                desktop_journal_id: None,
                reason_code: "STAGED_FOR_CHECKER".into(),
                reviewed_at_utc: Utc::now().to_rfc3339(),
            });
            continue;
        }

        let post_result = match &ev.payload {
            EventPayload::BusinessCapture { capture } => {
                let lines = match capture.kind {
                    CaptureKind::Expense | CaptureKind::Reimbursement => vec![
                        Line::debit(&capture.account_code, capture.amount_minor),
                        Line::credit(&capture.payment_account_code, capture.amount_minor),
                    ],
                    CaptureKind::Revenue | CaptureKind::InvoiceDraft => vec![
                        Line::debit(&capture.payment_account_code, capture.amount_minor),
                        Line::credit(&capture.account_code, capture.amount_minor),
                    ],
                };
                let draft = Draft {
                    date: capture.local_date.clone(),
                    note: format!("[{}] {}", capture.branch_id, capture.note),
                    lines,
                    document_id: None,
                };
                ledger.post(
                    &draft,
                    &format!("fplus/{}/{}", expected_workspace_id, ev.event_id),
                )
            }
            EventPayload::PersonalJournal { journal } => {
                let lines = journal
                    .lines
                    .iter()
                    .map(|l| Line {
                        code: l.account_code.clone(),
                        debit: l.debit_minor,
                        credit: l.credit_minor,
                    })
                    .collect();
                let draft = Draft {
                    date: journal.local_date.clone(),
                    note: journal.note.clone(),
                    lines,
                    document_id: None,
                };
                ledger.post(
                    &draft,
                    &format!("fplus/{}/{}", expected_workspace_id, ev.event_id),
                )
            }
            EventPayload::PosCashCount { .. } | EventPayload::StockOpname { .. } => {
                // Evidence/audit records acknowledged without synthetic GL posting
                record_receipt(
                    ledger,
                    expected_workspace_id,
                    &ev.event_id,
                    ev.revision,
                    &ev.payload_hash,
                    "accepted",
                    None,
                    "EVIDENCE_ACCEPTED",
                )?;
                acks.push(AckItem {
                    event_id: ev.event_id.clone(),
                    revision: ev.revision,
                    payload_hash: ev.payload_hash.clone(),
                    outcome: AckOutcome::Accepted,
                    desktop_journal_id: None,
                    reason_code: "EVIDENCE_ACCEPTED".into(),
                    reviewed_at_utc: Utc::now().to_rfc3339(),
                });
                continue;
            }
        };

        match post_result {
            Ok(jid) => {
                posted_count += 1;
                record_receipt(
                    ledger,
                    expected_workspace_id,
                    &ev.event_id,
                    ev.revision,
                    &ev.payload_hash,
                    "posted",
                    Some(jid),
                    "POSTED",
                )?;
                acks.push(AckItem {
                    event_id: ev.event_id.clone(),
                    revision: ev.revision,
                    payload_hash: ev.payload_hash.clone(),
                    outcome: AckOutcome::Posted,
                    desktop_journal_id: Some(jid.to_string()),
                    reason_code: "POSTED".into(),
                    reviewed_at_utc: Utc::now().to_rfc3339(),
                });
            }
            Err(err) => {
                rejected_count += 1;
                let reason = err.to_string();
                record_receipt(
                    ledger,
                    expected_workspace_id,
                    &ev.event_id,
                    ev.revision,
                    &ev.payload_hash,
                    "rejected",
                    None,
                    &reason,
                )?;
                acks.push(AckItem {
                    event_id: ev.event_id.clone(),
                    revision: ev.revision,
                    payload_hash: ev.payload_hash.clone(),
                    outcome: AckOutcome::Rejected,
                    desktop_journal_id: None,
                    reason_code: reason,
                    reviewed_at_utc: Utc::now().to_rfc3339(),
                });
            }
        }
    }

    let eid = expected_entity_id
        .or(unpacked.manifest.entity_id.as_deref())
        .unwrap_or("ENT-LOCAL");
    let snapshot = build_desktop_snapshot(ledger, expected_workspace_id, eid)?;

    let ack_package_bytes = build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::Ack,
            workspace_id: expected_workspace_id.into(),
            entity_id: Some(eid.into()),
            device_id: identity.device_id,
            signing_secret_hex: identity.signing_secret_hex,
            events: Vec::new(),
            evidence_blobs: BTreeMap::new(),
            reference: None,
            snapshot: Some(snapshot),
            acks: Some(acks),
            personal_finance: None,
        },
        passphrase,
    )
    .map_err(|e| anyhow::anyhow!(e.to_string()))?;

    Ok(DesktopImportReport {
        package_id: unpacked.manifest.package_id,
        posted_count,
        duplicate_count,
        rejected_count,
        conflict_count,
        ack_package_bytes,
    })
}

fn build_desktop_snapshot(
    ledger: &Ledger,
    workspace_id: &str,
    entity_id: &str,
) -> Result<ReportingSnapshot> {
    let year = Local::now().date_naive().year();
    let report = ledger.report(&Period::months(year, 1, 12)?)?;
    let company_name = ledger
        .setting("company")?
        .unwrap_or_else(|| "FinancePlus Indonesia".into());
    let revision: i64 =
        ledger
            .db
            .query_row("SELECT COALESCE(MAX(id), 0) FROM journal", [], |r| r.get(0))?;
    let ar_minor = report
        .rows
        .iter()
        .find(|r| r.account.code == "1200")
        .map(|r| i64::try_from(r.ending).unwrap_or(0))
        .unwrap_or(0);
    let ap_minor = report
        .rows
        .iter()
        .find(|r| r.account.code == "2100")
        .map(|r| i64::try_from(-r.ending).unwrap_or(0))
        .unwrap_or(0);
    let cash_minor = i64::try_from(report.cash).context("Cash overflow")?;
    let revenue_minor = i64::try_from(report.revenue).context("Revenue overflow")?;
    let expense_minor = i64::try_from(report.cost + report.expense).context("Expense overflow")?;
    let profit_minor = i64::try_from(report.profit()).context("Profit overflow")?;

    Ok(ReportingSnapshot {
        id: format!("snap-{revision}"),
        workspace_id: workspace_id.into(),
        entity_id: entity_id.into(),
        entity_name: company_name,
        branch_id: "PUSAT".into(),
        fiscal_period: format!("{year:04}"),
        as_of_utc: Utc::now().to_rfc3339(),
        ledger_revision: revision,
        cash_minor,
        revenue_minor,
        expense_minor,
        profit_minor,
        ar_minor,
        ap_minor,
    })
}

#[allow(clippy::too_many_arguments)]
fn record_receipt(
    ledger: &Ledger,
    workspace_id: &str,
    event_id: &str,
    revision: i64,
    payload_hash: &str,
    outcome: &str,
    desktop_journal_id: Option<i64>,
    reason: &str,
) -> Result<()> {
    let tx = ledger.db.unchecked_transaction()?;
    tx.execute(
        "INSERT INTO mobile_import_receipt(workspace_id,event_id,revision,payload_hash,outcome,desktop_journal_id,reason,processed_at)
         VALUES (?1,?2,?3,?4,?5,?6,?7,?8)",
        params![
            workspace_id,
            event_id,
            revision,
            payload_hash,
            outcome,
            desktop_journal_id,
            reason,
            Utc::now().to_rfc3339()
        ],
    )?;
    if let Err(err) = tx.commit() {
        bail!("Gagal mencatat tanda terima impor: {err}");
    }
    Ok(())
}
