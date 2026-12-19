use crate::crypto::{
    decrypt_passphrase_envelope, encrypt_passphrase_envelope, sha256_hex, sign_payload,
    verify_signature,
};
use crate::domain::{
    BusinessCapture, CaptureState, CompanyReference, CoreError, CoreResult, JournalEntry,
    PosCashCount, RecurringReminder, ReportingSnapshot, StockOpnameItem, WorkspaceMode,
};
use crate::personal_finance::{CategoryBucketMapping, MonthlyRecap, SalaryPlan, SyncState};
use crate::receipt_ai::{MerchantCorrectionRule, ReceiptLineItemRecord, ReceiptRecord};
use crate::storage::MobileStore;
use crate::wealth_enrichment::{
    DebtAccount, EnvelopeConfig, FxRateSnapshot, InvestmentHolding, NestedCategoryMeta,
};
use chrono::Utc;
use rusqlite::{OptionalExtension, TransactionBehavior, params};
use serde::{Deserialize, Serialize};
use std::collections::{BTreeMap, BTreeSet};
use std::io::{Cursor, Read, Write};
use uuid::Uuid;
use zip::write::SimpleFileOptions;
use zip::{ZipArchive, ZipWriter};

pub const FPLUS_MAGIC: &[u8; 6] = b"FPLUS1";
pub const SCHEMA_VERSION: u32 = 1;
pub const SCHEMA_VERSION_V2: u32 = 2;
pub const SCHEMA_VERSION_V3: u32 = 3;
pub const SCHEMA_VERSION_V4: u32 = 4;
pub const MAX_COMPRESSED_BYTES: usize = 100 * 1024 * 1024;
pub const MAX_EXPANDED_BYTES: u64 = 250 * 1024 * 1024;
pub const MAX_ZIP_ENTRIES: usize = 1000;
pub const MAX_EVIDENCE_BYTES: u64 = 20 * 1024 * 1024;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PackageKind {
    Reference,
    Capture,
    PersonalLedger,
    PersonalFinanceSync,
    Ack,
    Snapshot,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct PersonalFinanceSyncBundle {
    pub salary_plan: Option<SalaryPlan>,
    pub category_maps: Vec<CategoryBucketMapping>,
    pub recurring_bills: Vec<RecurringReminder>,
    pub recap_snapshot: Option<MonthlyRecap>,
    #[serde(default)]
    pub receipts: Vec<ReceiptRecord>,
    #[serde(default)]
    pub receipt_line_items: Vec<ReceiptLineItemRecord>,
    #[serde(default)]
    pub correction_rules: Vec<MerchantCorrectionRule>,
    #[serde(default)]
    pub envelope_configs: Vec<EnvelopeConfig>,
    #[serde(default)]
    pub debts: Vec<DebtAccount>,
    #[serde(default)]
    pub holdings: Vec<InvestmentHolding>,
    #[serde(default)]
    pub fx_rates: Vec<FxRateSnapshot>,
    #[serde(default)]
    pub nested_categories: Vec<NestedCategoryMeta>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct PersonalSyncSummary {
    pub package_id: String,
    pub salary_plan_updated: bool,
    pub category_maps_applied: usize,
    pub bills_applied: usize,
    #[serde(default)]
    pub receipts_applied: usize,
    #[serde(default)]
    pub rules_applied: usize,
    #[serde(default)]
    pub enrichment_records_applied: usize,
    pub duplicate_skipped: usize,
    pub conflicts: usize,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct PackageManifest {
    pub schema_version: u32,
    pub package_id: String,
    pub kind: PackageKind,
    pub workspace_id: String,
    pub entity_id: Option<String>,
    pub device_id: String,
    pub created_at_utc: String,
    pub source_core_version: String,
    pub file_hashes: BTreeMap<String, String>,
    pub file_sizes: BTreeMap<String, u64>,
    pub signer_pubkey_hex: String,
    pub signature_hex: String,
}

impl PackageManifest {
    pub fn canonical_signing_bytes(&self) -> CoreResult<Vec<u8>> {
        #[derive(Serialize)]
        struct Canonical<'a> {
            schema_version: u32,
            package_id: &'a str,
            kind: PackageKind,
            workspace_id: &'a str,
            entity_id: &'a Option<String>,
            device_id: &'a str,
            created_at_utc: &'a str,
            source_core_version: &'a str,
            file_hashes: &'a BTreeMap<String, String>,
            file_sizes: &'a BTreeMap<String, u64>,
            signer_pubkey_hex: &'a str,
        }
        let view = Canonical {
            schema_version: self.schema_version,
            package_id: &self.package_id,
            kind: self.kind,
            workspace_id: &self.workspace_id,
            entity_id: &self.entity_id,
            device_id: &self.device_id,
            created_at_utc: &self.created_at_utc,
            source_core_version: &self.source_core_version,
            file_hashes: &self.file_hashes,
            file_sizes: &self.file_sizes,
            signer_pubkey_hex: &self.signer_pubkey_hex,
        };
        serde_json::to_vec(&view).map_err(Into::into)
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "snake_case")]
pub enum EventPayload {
    PersonalJournal { journal: JournalEntry },
    BusinessCapture { capture: BusinessCapture },
    PosCashCount { pos: PosCashCount },
    StockOpname { item: StockOpnameItem },
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ExchangeEvent {
    pub event_id: String,
    pub origin_device_id: String,
    pub workspace_id: String,
    pub revision: i64,
    pub base_revision: Option<i64>,
    pub occurred_at_utc: String,
    pub local_date: String,
    pub timezone: String,
    pub amount_minor_str: String,
    pub payload_hash: String,
    pub evidence_hashes: Vec<String>,
    pub payload: EventPayload,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AckOutcome {
    Accepted,
    Staged,
    Posted,
    Rejected,
    Conflict,
    DuplicateNoOp,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct AckItem {
    pub event_id: String,
    pub revision: i64,
    pub payload_hash: String,
    pub outcome: AckOutcome,
    pub desktop_journal_id: Option<String>,
    pub reason_code: String,
    pub reviewed_at_utc: String,
}

#[derive(Clone, Debug)]
pub struct PackageDraft {
    pub kind: PackageKind,
    pub workspace_id: String,
    pub entity_id: Option<String>,
    pub device_id: String,
    pub signing_secret_hex: String,
    pub events: Vec<ExchangeEvent>,
    pub evidence_blobs: BTreeMap<String, Vec<u8>>,
    pub reference: Option<CompanyReference>,
    pub snapshot: Option<ReportingSnapshot>,
    pub acks: Option<Vec<AckItem>>,
    pub personal_finance: Option<PersonalFinanceSyncBundle>,
}

#[derive(Clone, Debug)]
pub struct UnpackedPackage {
    pub manifest: PackageManifest,
    pub events: Vec<ExchangeEvent>,
    pub evidence_blobs: BTreeMap<String, Vec<u8>>,
    pub reference: Option<CompanyReference>,
    pub snapshot: Option<ReportingSnapshot>,
    pub acks: Vec<AckItem>,
    pub personal_finance: Option<PersonalFinanceSyncBundle>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct MobileImportSummary {
    pub package_id: String,
    pub kind: PackageKind,
    pub acks_applied: usize,
    pub duplicate_skipped: usize,
    pub conflicts: usize,
    pub snapshot_updated: bool,
    pub reference_applied: bool,
}

pub fn build_signed_fplus_package(draft: &PackageDraft, passphrase: &str) -> CoreResult<Vec<u8>> {
    let mut files: BTreeMap<String, Vec<u8>> = BTreeMap::new();

    let mut events_jsonl = String::new();
    for ev in &draft.events {
        events_jsonl.push_str(&serde_json::to_string(ev)?);
        events_jsonl.push('\n');
    }
    files.insert("events.jsonl".into(), events_jsonl.into_bytes());

    for (sha, bytes) in &draft.evidence_blobs {
        if sha256_hex(bytes) != *sha {
            return Err(CoreError::Crypto(format!(
                "Hash bukti {sha} tidak cocok sebelum ekspor"
            )));
        }
        files.insert(format!("evidence/{sha}"), bytes.clone());
    }

    if let Some(ref reference) = draft.reference {
        files.insert(
            "reference.json".into(),
            serde_json::to_vec_pretty(reference)?,
        );
    }
    if let Some(ref snapshot) = draft.snapshot {
        files.insert("snapshot.json".into(), serde_json::to_vec_pretty(snapshot)?);
    }
    if let Some(ref acks) = draft.acks {
        files.insert("ack.json".into(), serde_json::to_vec_pretty(acks)?);
    }
    if let Some(ref pf) = draft.personal_finance {
        files.insert(
            "personal_finance.json".into(),
            serde_json::to_vec_pretty(pf)?,
        );
    }

    let mut file_hashes = BTreeMap::new();
    let mut file_sizes = BTreeMap::new();
    for (name, content) in &files {
        file_hashes.insert(name.clone(), sha256_hex(content));
        file_sizes.insert(name.clone(), u64::try_from(content.len()).unwrap_or(0));
    }

    let schema_version = if let Some(ref pf) = draft.personal_finance {
        if !pf.envelope_configs.is_empty()
            || !pf.debts.is_empty()
            || !pf.holdings.is_empty()
            || !pf.fx_rates.is_empty()
            || !pf.nested_categories.is_empty()
        {
            SCHEMA_VERSION_V4
        } else if !pf.receipts.is_empty()
            || !pf.receipt_line_items.is_empty()
            || !pf.correction_rules.is_empty()
        {
            SCHEMA_VERSION_V3
        } else {
            SCHEMA_VERSION_V2
        }
    } else if draft.kind == PackageKind::PersonalFinanceSync {
        SCHEMA_VERSION_V2
    } else {
        SCHEMA_VERSION
    };
    let mut manifest = PackageManifest {
        schema_version,
        package_id: Uuid::new_v4().to_string(),
        kind: draft.kind,
        workspace_id: draft.workspace_id.clone(),
        entity_id: draft.entity_id.clone(),
        device_id: draft.device_id.clone(),
        created_at_utc: Utc::now().to_rfc3339(),
        source_core_version: env!("CARGO_PKG_VERSION").into(),
        file_hashes,
        file_sizes,
        signer_pubkey_hex: String::new(),
        signature_hex: String::new(),
    };

    // First populate pubkey in canonical bytes before signing
    let (pubkey, _) = sign_payload(&draft.signing_secret_hex, b"probe")?;
    manifest.signer_pubkey_hex = pubkey;
    let signing_bytes = manifest.canonical_signing_bytes()?;
    let (_, sig_hex) = sign_payload(&draft.signing_secret_hex, &signing_bytes)?;
    manifest.signature_hex = sig_hex;

    let manifest_bytes = serde_json::to_vec_pretty(&manifest)?;

    let mut zip_buf = Vec::new();
    {
        let mut writer = ZipWriter::new(Cursor::new(&mut zip_buf));
        let opts =
            SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated);
        writer
            .start_file("manifest.json", opts)
            .map_err(|e| CoreError::Exchange(e.to_string()))?;
        writer.write_all(&manifest_bytes)?;
        for (name, bytes) in files {
            writer
                .start_file(name, opts)
                .map_err(|e| CoreError::Exchange(e.to_string()))?;
            writer.write_all(&bytes)?;
        }
        writer
            .finish()
            .map_err(|e| CoreError::Exchange(e.to_string()))?;
    }

    encrypt_passphrase_envelope(FPLUS_MAGIC, passphrase, &zip_buf)
}

pub fn inspect_and_verify_fplus(
    envelope: &[u8],
    passphrase: &str,
    expected_trusted_pubkey: Option<&str>,
) -> CoreResult<UnpackedPackage> {
    if envelope.len() > MAX_COMPRESSED_BYTES {
        return Err(CoreError::Exchange(
            "Ukuran kontainer .fplus melebihi 100 MB".into(),
        ));
    }
    let zip_bytes = decrypt_passphrase_envelope(FPLUS_MAGIC, passphrase, envelope)?;
    let mut zip = ZipArchive::new(Cursor::new(zip_bytes.as_slice()))
        .map_err(|e| CoreError::Exchange(format!("Arsip .fplus rusak: {e}")))?;

    if zip.len() > MAX_ZIP_ENTRIES {
        return Err(CoreError::Exchange(
            "Jumlah entri arsip melebihi batas 1000".into(),
        ));
    }
    zip.validate_header_consistency()
        .map_err(|e| CoreError::Exchange(format!("Header arsip tidak konsisten: {e}")))?;

    let mut total_expanded: u64 = 0;
    let mut seen_names = BTreeSet::new();
    let mut entry_bytes: BTreeMap<String, Vec<u8>> = BTreeMap::new();

    for i in 0..zip.len() {
        let mut item = zip
            .by_index(i)
            .map_err(|e| CoreError::Exchange(format!("Entri arsip gagal dibaca: {e}")))?;
        let Some(safe_name) = item
            .enclosed_name()
            .map(|p| p.to_string_lossy().replace('\\', "/"))
        else {
            return Err(CoreError::Exchange(
                "Terdeteksi path traversal pada arsip".into(),
            ));
        };
        if safe_name.contains("..") || safe_name.starts_with('/') || item.is_symlink() {
            return Err(CoreError::Exchange(
                "Entri arsip mengandung symlink atau path ilegal".into(),
            ));
        }
        if !seen_names.insert(safe_name.clone()) {
            return Err(CoreError::Exchange(format!(
                "Duplikat nama entri arsip: {safe_name}"
            )));
        }
        let declared_size = item.size();
        if declared_size > MAX_EVIDENCE_BYTES && safe_name.starts_with("evidence/") {
            return Err(CoreError::Exchange("Lampiran melebihi batas 20 MB".into()));
        }
        total_expanded = total_expanded
            .checked_add(declared_size)
            .ok_or_else(|| CoreError::Exchange("Ukuran arsip overflow".into()))?;
        if total_expanded > MAX_EXPANDED_BYTES {
            return Err(CoreError::Exchange(
                "Ukuran hasil ekstraksi melebihi batas 250 MB".into(),
            ));
        }
        let mut buf = Vec::new();
        let limit = MAX_EVIDENCE_BYTES + 1;
        item.by_ref().take(limit).read_to_end(&mut buf)?;
        if u64::try_from(buf.len()).unwrap_or(u64::MAX) > MAX_EVIDENCE_BYTES {
            return Err(CoreError::Exchange(
                "Ukuran aktual file melampaui batas".into(),
            ));
        }
        entry_bytes.insert(safe_name, buf);
    }

    let manifest_raw = entry_bytes
        .get("manifest.json")
        .ok_or_else(|| CoreError::Exchange("manifest.json tidak ditemukan".into()))?;
    let manifest: PackageManifest = serde_json::from_slice(manifest_raw)?;
    if manifest.schema_version != SCHEMA_VERSION
        && manifest.schema_version != SCHEMA_VERSION_V2
        && manifest.schema_version != SCHEMA_VERSION_V3
        && manifest.schema_version != SCHEMA_VERSION_V4
    {
        return Err(CoreError::Exchange(format!(
            "Versi skema .fplus tidak didukung: {}",
            manifest.schema_version
        )));
    }

    if let Some(expected_pk) = expected_trusted_pubkey
        && manifest.signer_pubkey_hex != expected_pk
    {
        return Err(CoreError::Crypto(
            "Kunci penanda tangan paket tidak cocok dengan perangkat tepercaya".into(),
        ));
    }

    let canonical = manifest.canonical_signing_bytes()?;
    verify_signature(
        &manifest.signer_pubkey_hex,
        &canonical,
        &manifest.signature_hex,
    )?;

    for (name, expected_hash) in &manifest.file_hashes {
        let actual = entry_bytes
            .get(name)
            .ok_or_else(|| CoreError::Exchange(format!("File wajib hilang: {name}")))?;
        if sha256_hex(actual) != *expected_hash {
            return Err(CoreError::Crypto(format!(
                "Checksum SHA-256 tidak cocok untuk {name}"
            )));
        }
    }

    let mut events = Vec::new();
    if let Some(ev_bytes) = entry_bytes.get("events.jsonl") {
        let text = std::str::from_utf8(ev_bytes)
            .map_err(|_| CoreError::Exchange("events.jsonl bukan UTF-8 valid".into()))?;
        for line in text.lines().map(str::trim).filter(|l| !l.is_empty()) {
            let ev: ExchangeEvent = serde_json::from_str(line)?;
            let payload_json = serde_json::to_vec(&ev.payload)?;
            if sha256_hex(&payload_json) != ev.payload_hash {
                return Err(CoreError::Crypto(format!(
                    "Payload hash tidak cocok pada event {}",
                    ev.event_id
                )));
            }
            events.push(ev);
        }
    }

    let mut evidence_blobs = BTreeMap::new();
    for (name, bytes) in &entry_bytes {
        if let Some(sha) = name.strip_prefix("evidence/") {
            if sha256_hex(bytes) != sha {
                return Err(CoreError::Crypto(format!("Hash bukti {sha} rusak")));
            }
            evidence_blobs.insert(sha.to_owned(), bytes.clone());
        }
    }

    let reference = entry_bytes
        .get("reference.json")
        .map(|b| serde_json::from_slice::<CompanyReference>(b))
        .transpose()?;
    let snapshot = entry_bytes
        .get("snapshot.json")
        .map(|b| serde_json::from_slice::<ReportingSnapshot>(b))
        .transpose()?;
    let acks = entry_bytes
        .get("ack.json")
        .map(|b| serde_json::from_slice::<Vec<AckItem>>(b))
        .transpose()?
        .unwrap_or_default();
    let personal_finance = entry_bytes
        .get("personal_finance.json")
        .map(|b| serde_json::from_slice::<PersonalFinanceSyncBundle>(b))
        .transpose()?;

    Ok(UnpackedPackage {
        manifest,
        events,
        evidence_blobs,
        reference,
        snapshot,
        acks,
        personal_finance,
    })
}

pub fn export_business_captures_fplus(
    store: &mut MobileStore,
    workspace_id: &str,
    passphrase: &str,
) -> CoreResult<Vec<u8>> {
    let ws = store.get_workspace(workspace_id)?;
    if ws.mode != WorkspaceMode::Business {
        return Err(CoreError::WorkspaceMismatch(
            "Ekspor capture bisnis hanya untuk workspace Perusahaan".into(),
        ));
    }
    let (device_id, secret_hex, _) = store.device_identity()?;
    let captures = store.list_business_captures(workspace_id)?;
    let pos_counts = store.list_pos_cash_counts(workspace_id)?;
    let stocks = store.list_stock_opname(workspace_id)?;

    let mut events = Vec::new();
    let mut evidence_blobs = BTreeMap::new();

    for c in captures.iter().filter(|c| {
        matches!(
            c.state,
            CaptureState::Draft
                | CaptureState::Reviewed
                | CaptureState::Queued
                | CaptureState::Exported
        )
    }) {
        let mut ev_hashes = Vec::new();
        if let Some(ref ev_id) = c.evidence_id {
            let (rec, plain) = store.read_evidence_decrypted(workspace_id, ev_id)?;
            ev_hashes.push(rec.sha256.clone());
            evidence_blobs.insert(rec.sha256, plain);
        }
        let mut normalized = c.clone();
        normalized.state = CaptureState::Exported;
        let payload = EventPayload::BusinessCapture {
            capture: normalized,
        };
        let payload_hash = sha256_hex(&serde_json::to_vec(&payload)?);
        events.push(ExchangeEvent {
            event_id: c.event_id.clone(),
            origin_device_id: device_id.clone(),
            workspace_id: workspace_id.into(),
            revision: c.revision,
            base_revision: None,
            occurred_at_utc: Utc::now().to_rfc3339(),
            local_date: c.local_date.clone(),
            timezone: ws.timezone.clone(),
            amount_minor_str: c.amount_minor.to_string(),
            payload_hash,
            evidence_hashes: ev_hashes,
            payload,
        });
    }

    for pos in pos_counts {
        let mut normalized = pos.clone();
        normalized.state = CaptureState::Exported;
        let payload = EventPayload::PosCashCount { pos: normalized };
        let payload_hash = sha256_hex(&serde_json::to_vec(&payload)?);
        events.push(ExchangeEvent {
            event_id: pos.event_id.clone(),
            origin_device_id: device_id.clone(),
            workspace_id: workspace_id.into(),
            revision: 1,
            base_revision: None,
            occurred_at_utc: Utc::now().to_rfc3339(),
            local_date: pos.local_date.clone(),
            timezone: ws.timezone.clone(),
            amount_minor_str: pos.physical_count_minor.to_string(),
            payload_hash,
            evidence_hashes: Vec::new(),
            payload,
        });
    }

    for item in stocks {
        let mut normalized = item.clone();
        normalized.state = CaptureState::Exported;
        let payload = EventPayload::StockOpname { item: normalized };
        let payload_hash = sha256_hex(&serde_json::to_vec(&payload)?);
        events.push(ExchangeEvent {
            event_id: item.event_id.clone(),
            origin_device_id: device_id.clone(),
            workspace_id: workspace_id.into(),
            revision: 1,
            base_revision: None,
            occurred_at_utc: Utc::now().to_rfc3339(),
            local_date: item.local_date.clone(),
            timezone: ws.timezone.clone(),
            amount_minor_str: item.counted_qty_milli.to_string(),
            payload_hash,
            evidence_hashes: Vec::new(),
            payload,
        });
    }

    let bytes = build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::Capture,
            workspace_id: workspace_id.into(),
            entity_id: ws.entity_id,
            device_id,
            signing_secret_hex: secret_hex,
            events,
            evidence_blobs,
            reference: None,
            snapshot: None,
            acks: None,
            personal_finance: None,
        },
        passphrase,
    )?;

    store.db.execute(
        "UPDATE business_capture SET state='exported' WHERE workspace_id=?1 AND state IN ('draft','reviewed','queued')",
        [workspace_id],
    )?;
    store.db.execute(
        "UPDATE pos_cash_count SET state='exported' WHERE workspace_id=?1 AND state IN ('draft','reviewed','queued')",
        [workspace_id],
    )?;
    store.db.execute(
        "UPDATE stock_opname SET state='exported' WHERE workspace_id=?1 AND state IN ('draft','reviewed','queued')",
        [workspace_id],
    )?;

    Ok(bytes)
}

pub fn export_personal_ledger_fplus(
    store: &MobileStore,
    workspace_id: &str,
    passphrase: &str,
) -> CoreResult<Vec<u8>> {
    let ws = store.get_workspace(workspace_id)?;
    if ws.mode != WorkspaceMode::Personal {
        return Err(CoreError::WorkspaceMismatch(
            "Ekspor buku besar pribadi hanya untuk workspace Pribadi".into(),
        ));
    }
    let (device_id, secret_hex, _) = store.device_identity()?;
    let journals = store.list_journals(workspace_id, None)?;
    let mut events = Vec::with_capacity(journals.len());
    let mut evidence_blobs = BTreeMap::new();

    for j in journals {
        let mut ev_hashes = Vec::new();
        if let Some(ref ev_id) = j.evidence_id {
            let (rec, plain) = store.read_evidence_decrypted(workspace_id, ev_id)?;
            ev_hashes.push(rec.sha256.clone());
            evidence_blobs.insert(rec.sha256, plain);
        }
        let amount_minor_str = j.total_minor.to_string();
        let payload = EventPayload::PersonalJournal { journal: j.clone() };
        let payload_hash = sha256_hex(&serde_json::to_vec(&payload)?);
        events.push(ExchangeEvent {
            event_id: j.source_event_id.clone(),
            origin_device_id: device_id.clone(),
            workspace_id: workspace_id.into(),
            revision: j.revision,
            base_revision: None,
            occurred_at_utc: j.occurred_at_utc.clone(),
            local_date: j.local_date.clone(),
            timezone: j.timezone.clone(),
            amount_minor_str,
            payload_hash,
            evidence_hashes: ev_hashes,
            payload,
        });
    }

    build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::PersonalLedger,
            workspace_id: workspace_id.into(),
            entity_id: None,
            device_id,
            signing_secret_hex: secret_hex,
            events,
            evidence_blobs,
            reference: None,
            snapshot: None,
            acks: None,
            personal_finance: None,
        },
        passphrase,
    )
}

pub fn export_personal_sync_v2_fplus(
    store: &MobileStore,
    workspace_id: &str,
    passphrase: &str,
    anchor_date: &str,
) -> CoreResult<Vec<u8>> {
    let ws = store.get_workspace(workspace_id)?;
    if ws.mode != WorkspaceMode::Personal {
        return Err(CoreError::WorkspaceMismatch(
            "Sinkronisasi pribadi .fplus v2 hanya untuk workspace Pribadi".into(),
        ));
    }
    let (device_id, secret_hex, _) = store.device_identity()?;
    let salary_plan = store.get_salary_plan(workspace_id)?;
    let category_maps = store.list_category_buckets(workspace_id)?;
    let recurring_bills = store.list_recurring_reminders(workspace_id)?;
    let recap_snapshot = Some(store.get_monthly_recap(workspace_id, anchor_date, 6)?);
    let bundle = PersonalFinanceSyncBundle {
        salary_plan,
        category_maps,
        recurring_bills,
        recap_snapshot,
        receipts: Vec::new(),
        receipt_line_items: Vec::new(),
        correction_rules: Vec::new(),
        envelope_configs: Vec::new(),
        debts: Vec::new(),
        holdings: Vec::new(),
        fx_rates: Vec::new(),
        nested_categories: Vec::new(),
    };
    build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::PersonalFinanceSync,
            workspace_id: workspace_id.into(),
            entity_id: None,
            device_id,
            signing_secret_hex: secret_hex,
            events: Vec::new(),
            evidence_blobs: BTreeMap::new(),
            reference: None,
            snapshot: None,
            acks: None,
            personal_finance: Some(bundle),
        },
        passphrase,
    )
}

pub fn export_personal_sync_v3_fplus(
    store: &MobileStore,
    workspace_id: &str,
    passphrase: &str,
    anchor_date: &str,
) -> CoreResult<Vec<u8>> {
    let ws = store.get_workspace(workspace_id)?;
    if ws.mode != WorkspaceMode::Personal {
        return Err(CoreError::WorkspaceMismatch(
            "Sinkronisasi pribadi .fplus v3 hanya untuk workspace Pribadi".into(),
        ));
    }
    let (device_id, secret_hex, _) = store.device_identity()?;
    let salary_plan = store.get_salary_plan(workspace_id)?;
    let category_maps = store.list_category_buckets(workspace_id)?;
    let recurring_bills = store.list_recurring_reminders(workspace_id)?;
    let recap_snapshot = Some(store.get_monthly_recap(workspace_id, anchor_date, 6)?);
    let receipts = store.list_receipts(workspace_id, None, None)?;
    let mut receipt_line_items = Vec::new();
    for r in &receipts {
        receipt_line_items.extend(store.list_receipt_line_items(workspace_id, &r.id)?);
    }
    let correction_rules = store.list_merchant_rules(workspace_id)?;
    let bundle = PersonalFinanceSyncBundle {
        salary_plan,
        category_maps,
        recurring_bills,
        recap_snapshot,
        receipts,
        receipt_line_items,
        correction_rules,
        envelope_configs: Vec::new(),
        debts: Vec::new(),
        holdings: Vec::new(),
        fx_rates: Vec::new(),
        nested_categories: Vec::new(),
    };
    build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::PersonalFinanceSync,
            workspace_id: workspace_id.into(),
            entity_id: None,
            device_id,
            signing_secret_hex: secret_hex,
            events: Vec::new(),
            evidence_blobs: BTreeMap::new(),
            reference: None,
            snapshot: None,
            acks: None,
            personal_finance: Some(bundle),
        },
        passphrase,
    )
}

pub fn export_personal_sync_v4_fplus(
    store: &MobileStore,
    workspace_id: &str,
    passphrase: &str,
    anchor_date: &str,
) -> CoreResult<Vec<u8>> {
    let ws = store.get_workspace(workspace_id)?;
    if ws.mode != WorkspaceMode::Personal {
        return Err(CoreError::WorkspaceMismatch(
            "Sinkronisasi pribadi .fplus v4 hanya untuk workspace Pribadi".into(),
        ));
    }
    let (device_id, secret_hex, _) = store.device_identity()?;
    let salary_plan = store.get_salary_plan(workspace_id)?;
    let category_maps = store.list_category_buckets(workspace_id)?;
    let recurring_bills = store.list_recurring_reminders(workspace_id)?;
    let recap_snapshot = Some(store.get_monthly_recap(workspace_id, anchor_date, 6)?);
    let receipts = store.list_receipts(workspace_id, None, None)?;
    let mut receipt_line_items = Vec::new();
    for r in &receipts {
        receipt_line_items.extend(store.list_receipt_line_items(workspace_id, &r.id)?);
    }
    let correction_rules = store.list_merchant_rules(workspace_id)?;
    let envelope_configs = store.list_envelope_configs(workspace_id)?;
    let debts = store.list_debts(workspace_id)?;
    let holdings = store.list_holdings(workspace_id)?;
    let fx_rates = store.list_fx_rates(workspace_id)?;
    let nested_categories = store.list_nested_categories(workspace_id)?;
    let bundle = PersonalFinanceSyncBundle {
        salary_plan,
        category_maps,
        recurring_bills,
        recap_snapshot,
        receipts,
        receipt_line_items,
        correction_rules,
        envelope_configs,
        debts,
        holdings,
        fx_rates,
        nested_categories,
    };
    build_signed_fplus_package(
        &PackageDraft {
            kind: PackageKind::PersonalFinanceSync,
            workspace_id: workspace_id.into(),
            entity_id: None,
            device_id,
            signing_secret_hex: secret_hex,
            events: Vec::new(),
            evidence_blobs: BTreeMap::new(),
            reference: None,
            snapshot: None,
            acks: None,
            personal_finance: Some(bundle),
        },
        passphrase,
    )
}

pub fn import_personal_sync_v2_fplus(
    store: &mut MobileStore,
    workspace_id: &str,
    envelope: &[u8],
    passphrase: &str,
) -> CoreResult<PersonalSyncSummary> {
    let ws = store.get_workspace(workspace_id)?;
    if ws.mode != WorkspaceMode::Personal {
        return Err(CoreError::WorkspaceMismatch(
            "Impor sinkronisasi pribadi .fplus v2 hanya untuk workspace Pribadi".into(),
        ));
    }
    let unpacked = inspect_and_verify_fplus(envelope, passphrase, None)?;
    let Some(bundle) = unpacked.personal_finance else {
        return Err(CoreError::Exchange(
            "Paket .fplus tidak memuat personal_finance.json".into(),
        ));
    };

    let mut salary_plan_updated = false;
    let mut category_maps_applied = 0usize;
    let mut bills_applied = 0usize;
    let mut receipts_applied = 0usize;
    let mut rules_applied = 0usize;
    let mut duplicate_skipped = 0usize;
    let mut conflicts = 0usize;

    if let Some(plan) = bundle.salary_plan {
        let payload_hash = sha256_hex(&serde_json::to_vec(&plan)?);
        let prev: Option<(i64, String)> = store
            .db
            .query_row(
                "SELECT updated_at_epoch_ms, payload_hash FROM personal_sync_record WHERE workspace_id=?1 AND entity_kind='salary_plan' AND record_id='active'",
                [workspace_id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()?;
        match prev {
            Some((prev_ts, prev_hash))
                if prev_hash == payload_hash && prev_ts >= plan.updated_at_epoch_ms =>
            {
                duplicate_skipped += 1;
            }
            Some((prev_ts, prev_hash))
                if prev_ts == plan.updated_at_epoch_ms && prev_hash != payload_hash =>
            {
                conflicts += 1;
                store.db.execute(
                    "UPDATE personal_sync_record SET sync_state='conflict' WHERE workspace_id=?1 AND entity_kind='salary_plan' AND record_id='active'",
                    [workspace_id],
                )?;
            }
            Some((prev_ts, _)) if prev_ts > plan.updated_at_epoch_ms => {
                duplicate_skipped += 1;
            }
            _ => {
                let inputs: Vec<crate::personal_finance::BucketInput> = plan
                    .buckets
                    .iter()
                    .map(|b| {
                        crate::personal_finance::BucketInput::new(
                            b.bucket_type,
                            b.label.clone(),
                            b.percent,
                        )
                    })
                    .collect();
                store.save_salary_plan(
                    workspace_id,
                    plan.net_income_minor,
                    plan.side_income_minor,
                    plan.preset,
                    &inputs,
                    plan.payday_day,
                    plan.ef_multiplier_months,
                    plan.auto_cascade_ef,
                    plan.updated_at_epoch_ms,
                )?;
                store.db.execute(
                    "UPDATE salary_plan SET sync_state=?2 WHERE workspace_id=?1",
                    params![workspace_id, SyncState::Synced.as_str()],
                )?;
                store.db.execute(
                    "INSERT INTO personal_sync_record(workspace_id,entity_kind,record_id,revision,updated_at_epoch_ms,payload_hash,sync_state)
                     VALUES (?1,'salary_plan','active',1,?2,?3,'synced')
                     ON CONFLICT(workspace_id,entity_kind,record_id) DO UPDATE SET
                       revision=revision+1, updated_at_epoch_ms=excluded.updated_at_epoch_ms, payload_hash=excluded.payload_hash, sync_state='synced'",
                    params![workspace_id, plan.updated_at_epoch_ms, payload_hash],
                )?;
                salary_plan_updated = true;
            }
        }
    }

    for m in bundle.category_maps {
        if m.updated_at_epoch_ms == 0 {
            continue;
        }
        let payload_hash = sha256_hex(&serde_json::to_vec(&m)?);
        let prev: Option<(i64, String)> = store
            .db
            .query_row(
                "SELECT updated_at_epoch_ms, payload_hash FROM personal_sync_record WHERE workspace_id=?1 AND entity_kind='category_map' AND record_id=?2",
                params![workspace_id, m.account_code],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()?;
        match prev {
            Some((ts, h)) if h == payload_hash && ts >= m.updated_at_epoch_ms => {
                duplicate_skipped += 1;
            }
            Some((ts, h)) if ts == m.updated_at_epoch_ms && h != payload_hash => {
                conflicts += 1;
            }
            Some((ts, _)) if ts > m.updated_at_epoch_ms => {
                duplicate_skipped += 1;
            }
            _ => {
                store.set_category_bucket(
                    workspace_id,
                    &m.account_code,
                    m.bucket_type,
                    m.updated_at_epoch_ms,
                )?;
                store.db.execute(
                    "INSERT INTO personal_sync_record(workspace_id,entity_kind,record_id,revision,updated_at_epoch_ms,payload_hash,sync_state)
                     VALUES (?1,'category_map',?2,1,?3,?4,'synced')
                     ON CONFLICT(workspace_id,entity_kind,record_id) DO UPDATE SET
                       revision=revision+1, updated_at_epoch_ms=excluded.updated_at_epoch_ms, payload_hash=excluded.payload_hash, sync_state='synced'",
                    params![workspace_id, m.account_code, m.updated_at_epoch_ms, payload_hash],
                )?;
                category_maps_applied += 1;
            }
        }
    }

    for bill in bundle.recurring_bills {
        let payload_hash = sha256_hex(&serde_json::to_vec(&bill)?);
        let prev_hash: Option<String> = store
            .db
            .query_row(
                "SELECT payload_hash FROM personal_sync_record WHERE workspace_id=?1 AND entity_kind='recurring_bill' AND record_id=?2",
                params![workspace_id, bill.id],
                |r| r.get(0),
            )
            .optional()?;
        if prev_hash.as_deref() == Some(payload_hash.as_str()) {
            duplicate_skipped += 1;
            continue;
        }
        let kind_json = serde_json::to_string(&bill.kind)?;
        store.db.execute(
            "INSERT INTO recurring_reminder(id,workspace_id,title,kind,amount_minor,wallet_code,category_code,next_due_date,cadence_days,active)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10)
             ON CONFLICT(id) DO UPDATE SET
               title=excluded.title, kind=excluded.kind, amount_minor=excluded.amount_minor,
               wallet_code=excluded.wallet_code, category_code=excluded.category_code,
               next_due_date=excluded.next_due_date, cadence_days=excluded.cadence_days, active=excluded.active",
            params![
                bill.id,
                workspace_id,
                bill.title,
                kind_json,
                bill.amount_minor,
                bill.wallet_code,
                bill.category_code,
                bill.next_due_date,
                bill.cadence_days,
                i64::from(bill.active)
            ],
        )?;
        let now_ms = Utc::now().timestamp_millis();
        store.db.execute(
            "INSERT INTO personal_sync_record(workspace_id,entity_kind,record_id,revision,updated_at_epoch_ms,payload_hash,sync_state)
             VALUES (?1,'recurring_bill',?2,1,?3,?4,'synced')
             ON CONFLICT(workspace_id,entity_kind,record_id) DO UPDATE SET
               revision=revision+1, updated_at_epoch_ms=excluded.updated_at_epoch_ms, payload_hash=excluded.payload_hash, sync_state='synced'",
            params![workspace_id, bill.id, now_ms, payload_hash],
        )?;
        bills_applied += 1;
    }

    // Apply v3 receipt metadata + line items + active learning rules (never breaks v2 bundles!)
    for r in bundle.receipts {
        let payload_hash = sha256_hex(&serde_json::to_vec(&r)?);
        let prev: Option<(i64, String)> = store
            .db
            .query_row(
                "SELECT updated_at_epoch_ms, payload_hash FROM personal_sync_record WHERE workspace_id=?1 AND entity_kind='receipt' AND record_id=?2",
                params![workspace_id, r.id],
                |row| Ok((row.get(0)?, row.get(1)?)),
            )
            .optional()?;
        match prev {
            Some((ts, h)) if h == payload_hash && ts >= r.updated_at_epoch_ms => {
                duplicate_skipped += 1;
                continue;
            }
            Some((ts, h)) if ts == r.updated_at_epoch_ms && h != payload_hash => {
                conflicts += 1;
                continue;
            }
            Some((ts, _)) if ts > r.updated_at_epoch_ms => {
                duplicate_skipped += 1;
                continue;
            }
            _ => {}
        }
        store.db.execute(
            "INSERT INTO receipts(
                id,workspace_id,evidence_id,order_id,phash_hex,merchant,merchant_norm,service_type,tx_type,source,
                occurred_date,occurred_time,occurred_epoch_ms,payment_method,route_summary,
                subtotal_minor,tax_minor,service_fee_minor,delivery_fee_minor,platform_fee_minor,tip_minor,discount_minor,rounding_minor,
                grand_total_minor,math_status,math_delta_minor,confidence_bps,raw_text_redacted,journal_id,created_at_epoch_ms,updated_at_epoch_ms,sync_state
             ) VALUES (
                ?1,?2,NULL,?3,?4,?5,?6,?7,?8,?9,
                ?10,?11,?12,?13,?14,
                ?15,?16,?17,?18,?19,?20,?21,?22,
                ?23,?24,?25,?26,?27,NULL,?28,?29,'synced'
             )
             ON CONFLICT(id) DO UPDATE SET
                merchant=excluded.merchant, merchant_norm=excluded.merchant_norm, service_type=excluded.service_type,
                tx_type=excluded.tx_type, grand_total_minor=excluded.grand_total_minor, math_status=excluded.math_status,
                math_delta_minor=excluded.math_delta_minor, updated_at_epoch_ms=excluded.updated_at_epoch_ms, sync_state='synced'",
            params![
                r.id, workspace_id, r.order_id, r.phash_hex, r.merchant, r.merchant_norm,
                r.service_type.as_str(), r.tx_type.as_str(), r.source.as_str(),
                r.occurred_date, r.occurred_time, r.occurred_epoch_ms, r.payment_method, r.route_summary,
                r.fees.subtotal_minor, r.fees.tax_minor, r.fees.service_fee_minor, r.fees.delivery_fee_minor,
                r.fees.platform_fee_minor, r.fees.tip_minor, r.fees.discount_minor, r.fees.rounding_minor,
                r.grand_total_minor, r.math_status.as_str(), r.math_delta_minor, i64::from(r.confidence_bps),
                r.raw_text_redacted, r.created_at_epoch_ms, r.updated_at_epoch_ms
            ],
        )?;
        store.db.execute(
            "INSERT INTO personal_sync_record(workspace_id,entity_kind,record_id,revision,updated_at_epoch_ms,payload_hash,sync_state)
             VALUES (?1,'receipt',?2,1,?3,?4,'synced')
             ON CONFLICT(workspace_id,entity_kind,record_id) DO UPDATE SET
               revision=revision+1, updated_at_epoch_ms=excluded.updated_at_epoch_ms, payload_hash=excluded.payload_hash, sync_state='synced'",
            params![workspace_id, r.id, r.updated_at_epoch_ms, payload_hash],
        )?;
        receipts_applied += 1;
    }

    for item in bundle.receipt_line_items {
        let receipt_exists: bool = store
            .db
            .query_row(
                "SELECT EXISTS(SELECT 1 FROM receipts WHERE workspace_id=?1 AND id=?2)",
                params![workspace_id, item.receipt_id],
                |r| r.get(0),
            )
            .unwrap_or(false);
        if !receipt_exists {
            continue;
        }
        store.db.execute(
            "INSERT OR IGNORE INTO receipt_line_items(id,receipt_id,workspace_id,line_no,name,qty_milli,unit_price_minor,discount_minor,line_total_minor,bucket_type,account_code,child_journal_id)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,NULL)",
            params![
                item.id, item.receipt_id, workspace_id, item.line_no, item.name, item.qty_milli,
                item.unit_price_minor, item.discount_minor, item.line_total_minor,
                item.bucket_type.as_str(), item.account_code
            ],
        )?;
    }

    for rule in bundle.correction_rules {
        let payload_hash = sha256_hex(&serde_json::to_vec(&rule)?);
        let prev: Option<(i64, String)> = store
            .db
            .query_row(
                "SELECT updated_at_epoch_ms, payload_hash FROM personal_sync_record WHERE workspace_id=?1 AND entity_kind='correction_rule' AND record_id=?2",
                params![workspace_id, rule.id],
                |row| Ok((row.get(0)?, row.get(1)?)),
            )
            .optional()?;
        match prev {
            Some((ts, h)) if h == payload_hash && ts >= rule.updated_at_epoch_ms => {
                duplicate_skipped += 1;
                continue;
            }
            Some((ts, h)) if ts == rule.updated_at_epoch_ms && h != payload_hash => {
                conflicts += 1;
                continue;
            }
            Some((ts, _)) if ts > rule.updated_at_epoch_ms => {
                duplicate_skipped += 1;
                continue;
            }
            _ => {}
        }
        store.upsert_merchant_rule(
            workspace_id,
            &rule.merchant_pattern,
            &rule.item_keyword,
            &rule.target_category_code,
            rule.target_bucket,
            rule.updated_at_epoch_ms,
        )?;
        store.db.execute(
            "INSERT INTO personal_sync_record(workspace_id,entity_kind,record_id,revision,updated_at_epoch_ms,payload_hash,sync_state)
             VALUES (?1,'correction_rule',?2,1,?3,?4,'synced')
             ON CONFLICT(workspace_id,entity_kind,record_id) DO UPDATE SET
               revision=revision+1, updated_at_epoch_ms=excluded.updated_at_epoch_ms, payload_hash=excluded.payload_hash, sync_state='synced'",
            params![workspace_id, rule.id, rule.updated_at_epoch_ms, payload_hash],
        )?;
        rules_applied += 1;
    }

    let mut enrichment_records_applied = 0_usize;
    for env_cfg in bundle.envelope_configs {
        if store
            .upsert_envelope_config(
                workspace_id,
                &env_cfg.category_code,
                env_cfg.rollover_policy,
                env_cfg.reserve_locked,
                env_cfg.fixed_reserve_minor,
            )
            .is_ok()
        {
            enrichment_records_applied += 1;
        }
    }
    for debt in bundle.debts {
        if store
            .upsert_debt(
                workspace_id,
                Some(&debt.id),
                &debt.name,
                debt.is_receivable,
                debt.principal_minor,
                debt.annual_rate_bps,
                debt.min_payment_minor,
                debt.due_day,
            )
            .is_ok()
        {
            enrichment_records_applied += 1;
        }
    }
    for h in bundle.holdings {
        if store
            .upsert_holding(
                workspace_id,
                Some(&h.id),
                &h.asset_class,
                &h.label,
                h.value_minor,
                h.target_weight_bps,
                h.gold_weight_mg,
            )
            .is_ok()
        {
            enrichment_records_applied += 1;
        }
    }
    for fx in bundle.fx_rates {
        if store
            .upsert_fx_rate(
                workspace_id,
                &fx.currency_code,
                fx.rate_to_idr_micro,
                &fx.as_of_date,
            )
            .is_ok()
        {
            enrichment_records_applied += 1;
        }
    }
    for nc in bundle.nested_categories {
        if store
            .set_nested_category_parent(workspace_id, &nc.account_code, &nc.parent_code)
            .is_ok()
        {
            enrichment_records_applied += 1;
        }
    }

    Ok(PersonalSyncSummary {
        package_id: unpacked.manifest.package_id,
        salary_plan_updated,
        category_maps_applied,
        bills_applied,
        receipts_applied,
        rules_applied,
        enrichment_records_applied,
        duplicate_skipped,
        conflicts,
    })
}

pub fn import_fplus_into_mobile(
    store: &mut MobileStore,
    workspace_id: &str,
    envelope: &[u8],
    passphrase: &str,
) -> CoreResult<MobileImportSummary> {
    let ws = store.get_workspace(workspace_id)?;
    let initial_check = inspect_and_verify_fplus(envelope, passphrase, None)?;
    if initial_check.manifest.workspace_id != workspace_id
        && initial_check.manifest.kind != PackageKind::Reference
    {
        return Err(CoreError::WorkspaceMismatch(format!(
            "Paket ditujukan untuk workspace {}, bukan {workspace_id}",
            initial_check.manifest.workspace_id
        )));
    }
    if let Some(trusted_pk) =
        store.trusted_peer_pubkey(workspace_id, &initial_check.manifest.device_id)?
        && trusted_pk != initial_check.manifest.signer_pubkey_hex
    {
        return Err(CoreError::Crypto(
            "Public key pengirim tidak cocok dengan kunci desktop terpercaya".into(),
        ));
    }

    if let Some(ref eid) = ws.entity_id
        && let Some(ref pkg_eid) = initial_check.manifest.entity_id
        && eid != pkg_eid
    {
        return Err(CoreError::WorkspaceMismatch(format!(
            "Entity ID paket ({pkg_eid}) tidak cocok dengan workspace ({eid})"
        )));
    }

    // Trust-on-first-import for paired desktop device if none registered yet
    store.register_trusted_peer(
        workspace_id,
        &initial_check.manifest.device_id,
        &initial_check.manifest.signer_pubkey_hex,
        "Desktop FinancePlus",
    )?;

    let mut reference_applied = false;
    if let Some(ref reference) = initial_check.reference {
        store.apply_company_reference(workspace_id, reference)?;
        reference_applied = true;
    }

    let mut snapshot_updated = false;
    if let Some(ref snap) = initial_check.snapshot {
        snapshot_updated = store.save_snapshot(workspace_id, snap)?;
    }

    let mut acks_applied = 0;
    let mut duplicate_skipped = 0;
    let mut conflicts = 0;

    let tx = store
        .db
        .transaction_with_behavior(TransactionBehavior::Immediate)?;
    for ack in &initial_check.acks {
        let existing: Option<(String, String)> = tx
            .query_row(
                "SELECT payload_hash, outcome FROM import_receipt WHERE workspace_id=?1 AND event_id=?2 AND revision=?3",
                params![workspace_id, ack.event_id, ack.revision],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()?;
        if let Some((prev_hash, _)) = existing {
            if prev_hash == ack.payload_hash {
                duplicate_skipped += 1;
                continue;
            } else {
                conflicts += 1;
                tx.execute(
                    "UPDATE business_capture SET state='conflict', rejection_reason=?3 WHERE workspace_id=?1 AND event_id=?2",
                    params![workspace_id, ack.event_id, "Konflik hash ACK pada revisi sama"],
                )?;
                continue;
            }
        }

        let new_state = match ack.outcome {
            AckOutcome::Posted => CaptureState::Posted,
            AckOutcome::Staged | AckOutcome::Accepted => CaptureState::Staged,
            AckOutcome::Rejected => CaptureState::Rejected,
            AckOutcome::Conflict => {
                conflicts += 1;
                CaptureState::Conflict
            }
            AckOutcome::DuplicateNoOp => {
                duplicate_skipped += 1;
                CaptureState::Posted
            }
        };

        tx.execute(
            "UPDATE business_capture SET state=?3, rejection_reason=?4, desktop_journal_id=?5
             WHERE workspace_id=?1 AND event_id=?2",
            params![
                workspace_id,
                ack.event_id,
                new_state.as_str(),
                if ack.reason_code.is_empty() {
                    None
                } else {
                    Some(ack.reason_code.as_str())
                },
                ack.desktop_journal_id
            ],
        )?;
        tx.execute(
            "UPDATE pos_cash_count SET state=?3 WHERE workspace_id=?1 AND event_id=?2",
            params![workspace_id, ack.event_id, new_state.as_str()],
        )?;
        tx.execute(
            "UPDATE stock_opname SET state=?3 WHERE workspace_id=?1 AND event_id=?2",
            params![workspace_id, ack.event_id, new_state.as_str()],
        )?;

        tx.execute(
            "INSERT INTO import_receipt(workspace_id,event_id,revision,package_id,payload_hash,outcome,desktop_journal_id,reason,processed_at_utc)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9)",
            params![
                workspace_id,
                ack.event_id,
                ack.revision,
                initial_check.manifest.package_id,
                ack.payload_hash,
                serde_json::to_string(&ack.outcome)?,
                ack.desktop_journal_id,
                ack.reason_code,
                Utc::now().to_rfc3339()
            ],
        )?;
        acks_applied += 1;
    }
    tx.commit()?;

    Ok(MobileImportSummary {
        package_id: initial_check.manifest.package_id,
        kind: initial_check.manifest.kind,
        acks_applied,
        duplicate_skipped,
        conflicts,
        snapshot_updated,
        reference_applied,
    })
}
