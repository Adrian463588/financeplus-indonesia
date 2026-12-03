use crate::crypto::{
    decrypt_passphrase_envelope, encrypt_passphrase_envelope, sha256_hex, sign_payload,
    verify_signature,
};
use crate::domain::{
    BusinessCapture, CaptureState, CompanyReference, CoreError, CoreResult, JournalEntry,
    PosCashCount, ReportingSnapshot, StockOpnameItem, WorkspaceMode,
};
use crate::storage::MobileStore;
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
    Ack,
    Snapshot,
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
}

#[derive(Clone, Debug)]
pub struct UnpackedPackage {
    pub manifest: PackageManifest,
    pub events: Vec<ExchangeEvent>,
    pub evidence_blobs: BTreeMap<String, Vec<u8>>,
    pub reference: Option<CompanyReference>,
    pub snapshot: Option<ReportingSnapshot>,
    pub acks: Vec<AckItem>,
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

    let mut file_hashes = BTreeMap::new();
    let mut file_sizes = BTreeMap::new();
    for (name, content) in &files {
        file_hashes.insert(name.clone(), sha256_hex(content));
        file_sizes.insert(name.clone(), u64::try_from(content.len()).unwrap_or(0));
    }

    let mut manifest = PackageManifest {
        schema_version: SCHEMA_VERSION,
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
    if manifest.schema_version != SCHEMA_VERSION {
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

    Ok(UnpackedPackage {
        manifest,
        events,
        evidence_blobs,
        reference,
        snapshot,
        acks,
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
        },
        passphrase,
    )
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
