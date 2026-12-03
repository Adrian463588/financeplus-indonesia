use super::MobileStore;
use super::schema::{insert_journal, record_audit, seed_default_accounts};
use crate::crypto::{decrypt_with_key, encrypt_with_key, sha256_hex};
use crate::domain::{
    Account, AccountKind, AccountSubtype, BudgetItem, CoreError, CoreResult, EvidenceRecord,
    FieldConfidence, JournalDraft, JournalEntry, JournalStatus, PostingLine, QuickEntryRequest,
    RecurringReminder, SavingsGoal, Workspace, WorkspaceMode, build_quick_entry_lines,
    validate_date, validate_note,
};
use crate::ocr::parse_ocr_text;
use crate::reporting::{CategoryBreakdown, FinancialReport, ReportPeriod};
use chrono::Utc;
use rusqlite::{OptionalExtension, TransactionBehavior, params};
use uuid::Uuid;

impl MobileStore {
    pub fn create_workspace(
        &mut self,
        workspace_id: &str,
        name: &str,
        mode: WorkspaceMode,
        currency: &str,
        timezone: &str,
        entity_id: Option<&str>,
    ) -> CoreResult<Workspace> {
        let name = name.trim();
        if name.is_empty() || name.chars().count() > 100 || name.chars().any(char::is_control) {
            return Err(CoreError::Validation(
                "Nama workspace harus 1–100 karakter".into(),
            ));
        }
        let now = Utc::now().to_rfc3339();
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let exists: bool = tx.query_row(
            "SELECT EXISTS(SELECT 1 FROM workspace WHERE id=?1)",
            [workspace_id],
            |r| r.get(0),
        )?;
        if !exists {
            tx.execute(
                "INSERT INTO workspace(id,name,mode,currency,timezone,entity_id,created_at_utc) VALUES (?1,?2,?3,?4,?5,?6,?7)",
                params![workspace_id, name, mode.as_str(), currency, timezone, entity_id, now],
            )?;
            seed_default_accounts(&tx, workspace_id, mode)?;
            if mode == WorkspaceMode::Business {
                tx.execute(
                    "INSERT OR IGNORE INTO business_branch(workspace_id,branch_id,name) VALUES (?1,'PUSAT','Kantor Pusat')",
                    [workspace_id],
                )?;
            }
            record_audit(&tx, workspace_id, "workspace.create", name)?;
        }
        tx.commit()?;
        self.get_workspace(workspace_id)
    }

    pub fn get_workspace(&self, workspace_id: &str) -> CoreResult<Workspace> {
        self.db
            .query_row(
                "SELECT id,name,mode,currency,timezone,entity_id,created_at_utc FROM workspace WHERE id=?1",
                [workspace_id],
                |r| {
                    Ok(Workspace {
                        id: r.get(0)?,
                        name: r.get(1)?,
                        mode: WorkspaceMode::parse(&r.get::<_, String>(2)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        currency: r.get(3)?,
                        timezone: r.get(4)?,
                        entity_id: r.get(5)?,
                        created_at_utc: r.get(6)?,
                    })
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound(format!("Workspace {workspace_id} tidak ditemukan")))
    }

    #[allow(clippy::too_many_arguments)]
    pub fn create_account(
        &mut self,
        workspace_id: &str,
        code: &str,
        name: &str,
        kind: AccountKind,
        subtype: AccountSubtype,
        opening_balance_minor: i64,
        opening_date: &str,
    ) -> CoreResult<Account> {
        let code = code.trim();
        let name = name.trim();
        if code.is_empty() || code.len() > 24 || name.is_empty() || name.chars().count() > 80 {
            return Err(CoreError::Validation(
                "Kode atau nama akun tidak valid".into(),
            ));
        }
        if opening_balance_minor < 0 {
            return Err(CoreError::Validation(
                "Saldo awal dompet tidak boleh negatif".into(),
            ));
        }
        validate_date(opening_date)?;
        let ws = self.get_workspace(workspace_id)?;
        let id = Uuid::new_v4().to_string();
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute(
            "INSERT INTO account(id,workspace_id,code,name,kind,subtype,active) VALUES (?1,?2,?3,?4,?5,?6,1)",
            params![id, workspace_id, code, name, kind.as_str(), subtype.as_str()],
        )?;
        if opening_balance_minor > 0 {
            let lines = match kind {
                AccountKind::Asset => vec![
                    PostingLine::debit(code, opening_balance_minor),
                    PostingLine::credit("3100", opening_balance_minor),
                ],
                AccountKind::Liability => vec![
                    PostingLine::debit("3100", opening_balance_minor),
                    PostingLine::credit(code, opening_balance_minor),
                ],
                _ => {
                    return Err(CoreError::Validation(
                        "Saldo awal hanya untuk akun aset atau liabilitas".into(),
                    ));
                }
            };
            let draft = JournalDraft {
                local_date: opening_date.into(),
                timezone: ws.timezone,
                note: format!("Saldo awal {name}"),
                lines,
                evidence_id: None,
                source_event_id: format!("opening/{workspace_id}/{code}"),
            };
            insert_journal(&tx, workspace_id, &draft, JournalStatus::Posted, None)?;
        }
        record_audit(
            &tx,
            workspace_id,
            "account.create",
            &format!("{code} {name}"),
        )?;
        tx.commit()?;
        self.list_accounts(workspace_id)?
            .into_iter()
            .find(|a| a.code == code)
            .ok_or_else(|| CoreError::Storage("Akun gagal dimuat setelah dibuat".into()))
    }

    pub fn list_accounts(&self, workspace_id: &str) -> CoreResult<Vec<Account>> {
        let mut stmt = self.db.prepare(
            "SELECT a.id, a.workspace_id, a.code, a.name, a.kind, a.subtype, a.active,
                    COALESCE(SUM(CASE WHEN j.status IN ('posted','reversed') THEN p.debit_minor - p.credit_minor ELSE 0 END), 0)
             FROM account a
             LEFT JOIN posting p ON p.workspace_id = a.workspace_id AND p.account_code = a.code
             LEFT JOIN journal j ON j.id = p.journal_id
             WHERE a.workspace_id = ?1 AND a.active = 1
             GROUP BY a.id
             ORDER BY a.code",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            let kind = AccountKind::parse(&r.get::<_, String>(4)?)
                .map_err(|_| rusqlite::Error::InvalidQuery)?;
            let raw_net: i64 = r.get(7)?;
            let balance_minor = match kind {
                AccountKind::Asset | AccountKind::Expense => raw_net,
                AccountKind::Liability | AccountKind::Equity | AccountKind::Revenue => -raw_net,
            };
            Ok(Account {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                code: r.get(2)?,
                name: r.get(3)?,
                kind,
                subtype: AccountSubtype::parse(&r.get::<_, String>(5)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                active: r.get::<_, i64>(6)? == 1,
                balance_minor,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn post_quick_entry(
        &mut self,
        workspace_id: &str,
        req: &QuickEntryRequest,
    ) -> CoreResult<JournalEntry> {
        let ws = self.get_workspace(workspace_id)?;
        let lines = build_quick_entry_lines(req)?;
        let draft = JournalDraft {
            local_date: req.local_date.clone(),
            timezone: ws.timezone,
            note: req.note.clone(),
            lines,
            evidence_id: req.evidence_id.clone(),
            source_event_id: req.source_event_id.clone(),
        };
        self.post_journal(workspace_id, &draft)
    }

    pub fn post_journal(
        &mut self,
        workspace_id: &str,
        draft: &JournalDraft,
    ) -> CoreResult<JournalEntry> {
        self.get_workspace(workspace_id)?;
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let id = insert_journal(&tx, workspace_id, draft, JournalStatus::Posted, None)?;
        tx.commit()?;
        self.get_journal(workspace_id, &id)
    }

    pub fn reverse_journal(
        &mut self,
        workspace_id: &str,
        journal_id: &str,
        reversal_date: &str,
        reason: &str,
    ) -> CoreResult<JournalEntry> {
        validate_date(reversal_date)?;
        let reason = validate_note(reason)?;
        let original = self.get_journal(workspace_id, journal_id)?;
        if original.reversal_of.is_some() {
            return Err(CoreError::Validation(
                "Jurnal pembalik tidak dapat dibalik ulang".into(),
            ));
        }
        if validate_date(reversal_date)? < validate_date(&original.local_date)? {
            return Err(CoreError::Validation(
                "Tanggal pembalik mendahului tanggal jurnal asal".into(),
            ));
        }
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let already_reversed: bool = tx.query_row(
            "SELECT EXISTS(SELECT 1 FROM journal WHERE workspace_id=?1 AND reversal_of=?2)",
            params![workspace_id, journal_id],
            |r| r.get(0),
        )?;
        if already_reversed {
            return Err(CoreError::Conflict("Jurnal sudah pernah dibalik".into()));
        }
        let rev_lines: Vec<PostingLine> = original
            .lines
            .iter()
            .map(|l| PostingLine {
                account_code: l.account_code.clone(),
                debit_minor: l.credit_minor,
                credit_minor: l.debit_minor,
            })
            .collect();
        let draft = JournalDraft {
            local_date: reversal_date.into(),
            timezone: original.timezone,
            note: format!("Balik: {reason}"),
            lines: rev_lines,
            evidence_id: None,
            source_event_id: format!("reversal/{journal_id}"),
        };
        let rev_id = insert_journal(
            &tx,
            workspace_id,
            &draft,
            JournalStatus::Posted,
            Some(journal_id),
        )?;
        tx.commit()?;
        self.get_journal(workspace_id, &rev_id)
    }

    pub fn get_journal(&self, workspace_id: &str, journal_id: &str) -> CoreResult<JournalEntry> {
        let mut entry = self
            .db
            .query_row(
                "SELECT id,workspace_id,local_date,timezone,occurred_at_utc,note,status,revision,source_event_id,evidence_id,reversal_of
                 FROM journal WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, journal_id],
                |r| {
                    Ok(JournalEntry {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        local_date: r.get(2)?,
                        timezone: r.get(3)?,
                        occurred_at_utc: r.get(4)?,
                        note: r.get(5)?,
                        status: JournalStatus::parse(&r.get::<_, String>(6)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        revision: r.get(7)?,
                        source_event_id: r.get(8)?,
                        evidence_id: r.get(9)?,
                        reversal_of: r.get(10)?,
                        lines: Vec::new(),
                        total_minor: 0,
                    })
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound("Jurnal tidak ditemukan".into()))?;
        let mut stmt = self.db.prepare(
            "SELECT account_code,debit_minor,credit_minor FROM posting WHERE journal_id=?1 ORDER BY line_no",
        )?;
        let lines = stmt
            .query_map([journal_id], |r| {
                Ok(PostingLine {
                    account_code: r.get(0)?,
                    debit_minor: r.get(1)?,
                    credit_minor: r.get(2)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        entry.total_minor = lines.iter().map(|l| l.debit_minor).sum();
        entry.lines = lines;
        Ok(entry)
    }

    pub fn list_journals(
        &self,
        workspace_id: &str,
        search_query: Option<&str>,
    ) -> CoreResult<Vec<JournalEntry>> {
        let query_like = search_query
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(|s| format!("%{}%", s.to_lowercase()));
        let mut stmt = if query_like.is_some() {
            self.db.prepare(
                "SELECT j.id,j.workspace_id,j.local_date,j.timezone,j.occurred_at_utc,j.note,j.status,j.revision,
                        j.source_event_id,j.evidence_id,j.reversal_of,p.account_code,p.debit_minor,p.credit_minor
                 FROM journal j
                 JOIN posting p ON p.journal_id = j.id
                 WHERE j.workspace_id = ?1 AND (lower(j.note) LIKE ?2 OR j.local_date LIKE ?2)
                 ORDER BY j.local_date DESC, j.occurred_at_utc DESC, p.line_no ASC",
            )?
        } else {
            self.db.prepare(
                "SELECT j.id,j.workspace_id,j.local_date,j.timezone,j.occurred_at_utc,j.note,j.status,j.revision,
                        j.source_event_id,j.evidence_id,j.reversal_of,p.account_code,p.debit_minor,p.credit_minor
                 FROM journal j
                 JOIN posting p ON p.journal_id = j.id
                 WHERE j.workspace_id = ?1
                 ORDER BY j.local_date DESC, j.occurred_at_utc DESC, p.line_no ASC",
            )?
        };
        let mut rows = if let Some(ref pat) = query_like {
            stmt.query(params![workspace_id, pat])?
        } else {
            stmt.query(params![workspace_id])?
        };
        let mut out: Vec<JournalEntry> = Vec::new();
        while let Some(r) = rows.next()? {
            let jid: String = r.get(0)?;
            if out.last().is_none_or(|e| e.id != jid) {
                out.push(JournalEntry {
                    id: jid,
                    workspace_id: r.get(1)?,
                    local_date: r.get(2)?,
                    timezone: r.get(3)?,
                    occurred_at_utc: r.get(4)?,
                    note: r.get(5)?,
                    status: JournalStatus::parse(&r.get::<_, String>(6)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    revision: r.get(7)?,
                    source_event_id: r.get(8)?,
                    evidence_id: r.get(9)?,
                    reversal_of: r.get(10)?,
                    lines: Vec::new(),
                    total_minor: 0,
                });
            }
            let line = PostingLine {
                account_code: r.get(11)?,
                debit_minor: r.get(12)?,
                credit_minor: r.get(13)?,
            };
            if let Some(last) = out.last_mut() {
                last.total_minor = last.total_minor.saturating_add(line.debit_minor);
                last.lines.push(line);
            }
        }
        Ok(out)
    }

    pub fn store_evidence_encrypted(
        &mut self,
        workspace_id: &str,
        mime: &str,
        raw_bytes: &[u8],
        ocr_raw_text: &str,
    ) -> CoreResult<EvidenceRecord> {
        self.get_workspace(workspace_id)?;
        if raw_bytes.is_empty() || raw_bytes.len() > 20 * 1024 * 1024 {
            return Err(CoreError::Validation(
                "Ukuran bukti harus antara 1 byte dan 20 MB".into(),
            ));
        }
        let sha = sha256_hex(raw_bytes);
        if let Some(existing) = self
            .db
            .query_row(
                "SELECT id FROM evidence WHERE workspace_id=?1 AND sha256=?2",
                params![workspace_id, sha],
                |r| r.get::<_, String>(0),
            )
            .optional()?
        {
            return self.get_evidence(workspace_id, &existing);
        }

        let suggestion = parse_ocr_text(ocr_raw_text);
        let overall_conf = if suggestion.total_confidence == FieldConfidence::High
            && suggestion.date_confidence == FieldConfidence::High
        {
            FieldConfidence::High
        } else if suggestion.total_minor.is_some() || !suggestion.vendor.is_empty() {
            FieldConfidence::Low
        } else {
            FieldConfidence::Unknown
        };

        let enc_rel = format!("evidence/{sha}.enc");
        let enc_abs = self.data_dir.join(&enc_rel);
        let aad = format!("{workspace_id}:{sha}");
        let ciphertext = encrypt_with_key(&self.master_key, raw_bytes, aad.as_bytes())?;
        std::fs::write(&enc_abs, ciphertext)?;

        let id = Uuid::new_v4().to_string();
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute(
            "INSERT INTO evidence(id,workspace_id,sha256,mime,size_bytes,encrypted_path,ocr_raw_text,vendor,reference_no,doc_date,total_minor,confidence,reviewed)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,0)",
            params![
                id,
                workspace_id,
                sha,
                mime,
                i64::try_from(raw_bytes.len()).map_err(|_| CoreError::Validation("Ukuran file terlalu besar".into()))?,
                enc_rel,
                ocr_raw_text,
                suggestion.vendor,
                suggestion.reference_no,
                suggestion.doc_date,
                suggestion.total_minor,
                overall_conf.as_str(),
            ],
        )?;
        record_audit(&tx, workspace_id, "evidence.store", &sha)?;
        tx.commit()?;
        self.get_evidence(workspace_id, &id)
    }

    pub fn review_evidence(
        &mut self,
        workspace_id: &str,
        evidence_id: &str,
        vendor: &str,
        reference_no: &str,
        doc_date: &str,
        total_minor: i64,
    ) -> CoreResult<EvidenceRecord> {
        let vendor = vendor.trim();
        let reference_no = reference_no.trim();
        if vendor.is_empty() || vendor.chars().count() > 120 || reference_no.chars().count() > 64 {
            return Err(CoreError::Validation(
                "Nama pemasok wajib diisi (maks 120 karakter)".into(),
            ));
        }
        validate_date(doc_date)?;
        if total_minor <= 0 {
            return Err(CoreError::Validation(
                "Total bukti harus lebih dari nol".into(),
            ));
        }
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let updated = tx.execute(
            "UPDATE evidence SET vendor=?3, reference_no=?4, doc_date=?5, total_minor=?6, reviewed=1
             WHERE workspace_id=?1 AND id=?2",
            params![workspace_id, evidence_id, vendor, reference_no, doc_date, total_minor],
        )?;
        if updated == 0 {
            return Err(CoreError::NotFound("Bukti tidak ditemukan".into()));
        }
        record_audit(&tx, workspace_id, "evidence.review", evidence_id)?;
        tx.commit()?;
        self.get_evidence(workspace_id, evidence_id)
    }

    pub fn read_evidence_decrypted(
        &self,
        workspace_id: &str,
        evidence_id: &str,
    ) -> CoreResult<(EvidenceRecord, Vec<u8>)> {
        let (rec, rel, sha): (EvidenceRecord, String, String) = self
            .db
            .query_row(
                "SELECT id,workspace_id,sha256,mime,size_bytes,ocr_raw_text,vendor,reference_no,doc_date,total_minor,confidence,reviewed,encrypted_path
                 FROM evidence WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, evidence_id],
                |r| {
                    let sha: String = r.get(2)?;
                    Ok((
                        EvidenceRecord {
                            id: r.get(0)?,
                            workspace_id: r.get(1)?,
                            sha256: sha.clone(),
                            mime: r.get(3)?,
                            size_bytes: r.get(4)?,
                            ocr_raw_text: r.get(5)?,
                            vendor: r.get(6)?,
                            reference_no: r.get(7)?,
                            doc_date: r.get(8)?,
                            total_minor: r.get(9)?,
                            confidence: FieldConfidence::parse(&r.get::<_, String>(10)?)
                                .map_err(|_| rusqlite::Error::InvalidQuery)?,
                            reviewed: r.get::<_, i64>(11)? == 1,
                        },
                        r.get(12)?,
                        sha,
                    ))
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound("Bukti tidak ditemukan".into()))?;
        let blob = std::fs::read(self.data_dir.join(rel))?;
        let aad = format!("{workspace_id}:{sha}");
        let plain = decrypt_with_key(&self.master_key, &blob, aad.as_bytes())?;
        if sha256_hex(&plain) != sha {
            return Err(CoreError::Crypto(
                "Hash bukti tidak cocok setelah dekripsi".into(),
            ));
        }
        Ok((rec, plain))
    }

    pub fn get_evidence(
        &self,
        workspace_id: &str,
        evidence_id: &str,
    ) -> CoreResult<EvidenceRecord> {
        self.db
            .query_row(
                "SELECT id,workspace_id,sha256,mime,size_bytes,ocr_raw_text,vendor,reference_no,doc_date,total_minor,confidence,reviewed
                 FROM evidence WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, evidence_id],
                |r| {
                    Ok(EvidenceRecord {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        sha256: r.get(2)?,
                        mime: r.get(3)?,
                        size_bytes: r.get(4)?,
                        ocr_raw_text: r.get(5)?,
                        vendor: r.get(6)?,
                        reference_no: r.get(7)?,
                        doc_date: r.get(8)?,
                        total_minor: r.get(9)?,
                        confidence: FieldConfidence::parse(&r.get::<_, String>(10)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        reviewed: r.get::<_, i64>(11)? == 1,
                    })
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound("Bukti tidak ditemukan".into()))
    }

    pub fn list_evidence(&self, workspace_id: &str) -> CoreResult<Vec<EvidenceRecord>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,sha256,mime,size_bytes,ocr_raw_text,vendor,reference_no,doc_date,total_minor,confidence,reviewed
             FROM evidence WHERE workspace_id=?1 ORDER BY rowid DESC",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(EvidenceRecord {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                sha256: r.get(2)?,
                mime: r.get(3)?,
                size_bytes: r.get(4)?,
                ocr_raw_text: r.get(5)?,
                vendor: r.get(6)?,
                reference_no: r.get(7)?,
                doc_date: r.get(8)?,
                total_minor: r.get(9)?,
                confidence: FieldConfidence::parse(&r.get::<_, String>(10)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                reviewed: r.get::<_, i64>(11)? == 1,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn upsert_budget(
        &mut self,
        workspace_id: &str,
        category_code: &str,
        month_ym: &str,
        limit_minor: i64,
    ) -> CoreResult<()> {
        if limit_minor <= 0 {
            return Err(CoreError::Validation(
                "Batas anggaran harus lebih dari nol".into(),
            ));
        }
        validate_date(&format!("{month_ym}-01"))?;
        let id = Uuid::new_v4().to_string();
        self.db.execute(
            "INSERT INTO budget(id,workspace_id,category_code,month_ym,limit_minor) VALUES (?1,?2,?3,?4,?5)
             ON CONFLICT(workspace_id,category_code,month_ym) DO UPDATE SET limit_minor=excluded.limit_minor",
            params![id, workspace_id, category_code, month_ym, limit_minor],
        )?;
        Ok(())
    }

    pub fn list_budgets(&self, workspace_id: &str, month_ym: &str) -> CoreResult<Vec<BudgetItem>> {
        let mut stmt = self.db.prepare(
            "SELECT b.id, b.workspace_id, b.category_code, COALESCE(a.name, b.category_code), b.month_ym, b.limit_minor,
                    COALESCE((
                        SELECT SUM(p.debit_minor - p.credit_minor)
                        FROM posting p
                        JOIN journal j ON j.id = p.journal_id
                        WHERE p.workspace_id = b.workspace_id
                          AND p.account_code = b.category_code
                          AND j.status IN ('posted','reversed')
                          AND substr(j.local_date, 1, 7) = b.month_ym
                    ), 0)
             FROM budget b
             LEFT JOIN account a ON a.workspace_id = b.workspace_id AND a.code = b.category_code
             WHERE b.workspace_id = ?1 AND b.month_ym = ?2
             ORDER BY b.category_code",
        )?;
        let rows = stmt.query_map(params![workspace_id, month_ym], |r| {
            Ok(BudgetItem {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                category_code: r.get(2)?,
                category_name: r.get(3)?,
                month_ym: r.get(4)?,
                limit_minor: r.get(5)?,
                spent_minor: r.get(6)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn upsert_savings_goal(
        &mut self,
        workspace_id: &str,
        id: Option<&str>,
        name: &str,
        target_minor: i64,
        current_minor: i64,
        target_date: Option<&str>,
    ) -> CoreResult<SavingsGoal> {
        let name = validate_note(name)?;
        if target_minor <= 0 || current_minor < 0 {
            return Err(CoreError::Validation(
                "Target tabungan harus positif".into(),
            ));
        }
        if let Some(d) = target_date {
            validate_date(d)?;
        }
        let goal_id = id
            .filter(|s| !s.is_empty())
            .map(str::to_owned)
            .unwrap_or_else(|| Uuid::new_v4().to_string());
        self.db.execute(
            "INSERT INTO savings_goal(id,workspace_id,name,target_minor,current_minor,target_date) VALUES (?1,?2,?3,?4,?5,?6)
             ON CONFLICT(id) DO UPDATE SET name=excluded.name,target_minor=excluded.target_minor,current_minor=excluded.current_minor,target_date=excluded.target_date",
            params![goal_id, workspace_id, name, target_minor, current_minor, target_date],
        )?;
        Ok(SavingsGoal {
            id: goal_id,
            workspace_id: workspace_id.into(),
            name,
            target_minor,
            current_minor,
            target_date: target_date.map(str::to_owned),
        })
    }

    pub fn list_savings_goals(&self, workspace_id: &str) -> CoreResult<Vec<SavingsGoal>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,name,target_minor,current_minor,target_date FROM savings_goal WHERE workspace_id=?1 ORDER BY name",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(SavingsGoal {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                name: r.get(2)?,
                target_minor: r.get(3)?,
                current_minor: r.get(4)?,
                target_date: r.get(5)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn create_recurring_reminder(
        &mut self,
        workspace_id: &str,
        reminder: &RecurringReminder,
    ) -> CoreResult<RecurringReminder> {
        validate_note(&reminder.title)?;
        validate_date(&reminder.next_due_date)?;
        if reminder.amount_minor <= 0 || reminder.cadence_days <= 0 {
            return Err(CoreError::Validation(
                "Nominal dan interval pengingat harus positif".into(),
            ));
        }
        let id = if reminder.id.is_empty() {
            Uuid::new_v4().to_string()
        } else {
            reminder.id.clone()
        };
        let kind_str = serde_json::to_string(&reminder.kind)?;
        self.db.execute(
            "INSERT INTO recurring_reminder(id,workspace_id,title,kind,amount_minor,wallet_code,category_code,next_due_date,cadence_days,active)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10)",
            params![
                id,
                workspace_id,
                reminder.title,
                kind_str,
                reminder.amount_minor,
                reminder.wallet_code,
                reminder.category_code,
                reminder.next_due_date,
                reminder.cadence_days,
                i64::from(reminder.active),
            ],
        )?;
        let mut saved = reminder.clone();
        saved.id = id;
        saved.workspace_id = workspace_id.into();
        Ok(saved)
    }

    pub fn list_recurring_reminders(
        &self,
        workspace_id: &str,
    ) -> CoreResult<Vec<RecurringReminder>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,title,kind,amount_minor,wallet_code,category_code,next_due_date,cadence_days,active
             FROM recurring_reminder WHERE workspace_id=?1 ORDER BY next_due_date",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            let kind_json: String = r.get(3)?;
            let kind =
                serde_json::from_str(&kind_json).map_err(|_| rusqlite::Error::InvalidQuery)?;
            Ok(RecurringReminder {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                title: r.get(2)?,
                kind,
                amount_minor: r.get(4)?,
                wallet_code: r.get(5)?,
                category_code: r.get(6)?,
                next_due_date: r.get(7)?,
                cadence_days: r.get(8)?,
                active: r.get::<_, i64>(9)? == 1,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn report(&self, workspace_id: &str, period: &ReportPeriod) -> CoreResult<FinancialReport> {
        let ws = self.get_workspace(workspace_id)?;
        let mut stmt = self.db.prepare(
            "SELECT a.code, a.name, a.kind, a.subtype,
                    COALESCE(SUM(CASE WHEN j.status IN ('posted','reversed') AND j.local_date >= ?2 AND j.local_date <= ?3 THEN p.debit_minor ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN j.status IN ('posted','reversed') AND j.local_date >= ?2 AND j.local_date <= ?3 THEN p.credit_minor ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN j.status IN ('posted','reversed') AND j.local_date <= ?3 THEN p.debit_minor - p.credit_minor ELSE 0 END), 0)
             FROM account a
             LEFT JOIN posting p ON p.workspace_id = a.workspace_id AND p.account_code = a.code
             LEFT JOIN journal j ON j.id = p.journal_id
             WHERE a.workspace_id = ?1 AND a.active = 1
             GROUP BY a.id
             ORDER BY a.code",
        )?;
        let mut rows_iter =
            stmt.query(params![workspace_id, period.start_date, period.end_date])?;
        let mut rows = Vec::new();
        let mut income_minor: i64 = 0;
        let mut expense_minor: i64 = 0;
        let mut ending_cash_minor: i64 = 0;
        let mut total_assets_minor: i64 = 0;
        let mut total_liabilities_minor: i64 = 0;

        while let Some(r) = rows_iter.next()? {
            let code: String = r.get(0)?;
            let name: String = r.get(1)?;
            let kind = AccountKind::parse(&r.get::<_, String>(2)?)?;
            let subtype = AccountSubtype::parse(&r.get::<_, String>(3)?)?;
            let p_debit: i64 = r.get(4)?;
            let p_credit: i64 = r.get(5)?;
            let raw_ending: i64 = r.get(6)?;

            let (net_flow_minor, ending_balance_minor) = match kind {
                AccountKind::Asset | AccountKind::Expense => (p_debit - p_credit, raw_ending),
                AccountKind::Liability | AccountKind::Equity | AccountKind::Revenue => {
                    (p_credit - p_debit, -raw_ending)
                }
            };

            match kind {
                AccountKind::Revenue => income_minor = income_minor.saturating_add(net_flow_minor),
                AccountKind::Expense => {
                    expense_minor = expense_minor.saturating_add(net_flow_minor)
                }
                AccountKind::Asset => {
                    total_assets_minor = total_assets_minor.saturating_add(ending_balance_minor);
                    if matches!(
                        subtype,
                        AccountSubtype::Cash | AccountSubtype::Bank | AccountSubtype::Ewallet
                    ) {
                        ending_cash_minor = ending_cash_minor.saturating_add(ending_balance_minor);
                    }
                }
                AccountKind::Liability => {
                    total_liabilities_minor =
                        total_liabilities_minor.saturating_add(ending_balance_minor);
                }
                AccountKind::Equity => {}
            }

            rows.push(CategoryBreakdown {
                account_code: code,
                account_name: name,
                kind,
                period_debit_minor: p_debit,
                period_credit_minor: p_credit,
                net_flow_minor,
                ending_balance_minor,
            });
        }

        let posted_journal_count: i64 = self.db.query_row(
            "SELECT COUNT(*) FROM journal WHERE workspace_id=?1 AND status IN ('posted','reversed') AND local_date BETWEEN ?2 AND ?3",
            params![workspace_id, period.start_date, period.end_date],
            |r| r.get(0),
        )?;
        let net_cashflow_minor = income_minor.saturating_sub(expense_minor);
        let net_worth_minor = total_assets_minor.saturating_sub(total_liabilities_minor);
        let savings_rate_bps = if income_minor > 0 {
            Some(
                i64::try_from(
                    i128::from(net_cashflow_minor).saturating_mul(10_000)
                        / i128::from(income_minor),
                )
                .unwrap_or(0),
            )
        } else {
            None
        };

        Ok(FinancialReport {
            workspace_id: ws.id,
            workspace_name: ws.name,
            currency: ws.currency,
            period: period.clone(),
            income_minor,
            expense_minor,
            net_cashflow_minor,
            ending_cash_minor,
            total_assets_minor,
            total_liabilities_minor,
            net_worth_minor,
            savings_rate_bps,
            posted_journal_count,
            rows,
        })
    }
}
