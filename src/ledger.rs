use anyhow::{Context, Result, bail, ensure};
use chrono::{Datelike, Days, Local, NaiveDate, Utc};
use rusqlite::{
    Connection, OpenFlags, OptionalExtension, Transaction, TransactionBehavior, params,
};
use sha2::{Digest, Sha256};
use std::{path::Path, time::Duration};

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Line {
    pub code: String,
    pub debit: i64,
    pub credit: i64,
}

impl Line {
    pub fn debit(code: &str, amount: i64) -> Self {
        Self {
            code: code.into(),
            debit: amount,
            credit: 0,
        }
    }
    pub fn credit(code: &str, amount: i64) -> Self {
        Self {
            code: code.into(),
            debit: 0,
            credit: amount,
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Draft {
    pub date: String,
    pub note: String,
    pub lines: Vec<Line>,
    pub document_id: Option<i64>,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Journal {
    pub id: i64,
    pub draft: Draft,
    pub reversal_of: Option<i64>,
}

#[derive(Clone, Debug)]
pub struct Account {
    pub code: String,
    pub name: String,
    pub kind: String,
}

#[derive(Clone, Debug)]
pub struct Period {
    pub start: NaiveDate,
    pub end: NaiveDate,
}

impl Period {
    pub fn month(year: i32, month: u32) -> Result<Self> {
        Self::months(year, month, 1)
    }
    pub fn months(year: i32, month: u32, count: u32) -> Result<Self> {
        let start = NaiveDate::from_ymd_opt(year, month, 1).context("Periode tidak valid")?;
        let end = start
            .checked_add_months(chrono::Months::new(count))
            .and_then(|next| next.checked_sub_days(Days::new(1)))
            .context("Periode di luar jangkauan")?;
        ensure!(
            start <= end && year >= 1900 && end.year() <= 9999,
            "Periode tidak valid"
        );
        Ok(Self { start, end })
    }
}

#[derive(Clone, Debug, Default)]
pub struct Report {
    pub rows: Vec<Balance>,
    pub cash: i128,
    pub revenue: i128,
    pub cost: i128,
    pub expense: i128,
    pub assets: i128,
    pub liabilities: i128,
    pub equity: i128,
    pub journals: i64,
}

impl Report {
    pub fn profit(&self) -> i128 {
        self.revenue - self.cost - self.expense
    }
}

#[derive(Clone, Debug)]
pub struct Balance {
    pub account: Account,
    pub debit: i128,
    pub credit: i128,
    pub ending: i128,
}

#[derive(Clone, Debug)]
pub struct AuditEvent {
    pub seq: i64,
    pub action: String,
    pub payload: String,
    pub occurred_at: String,
    pub previous_hash: String,
    pub hash: String,
}

pub struct Ledger {
    pub(crate) db: Connection,
}

impl Ledger {
    pub fn open(path: &Path) -> Result<Self> {
        Self::init(Connection::open(path)?)
    }

    pub fn memory() -> Result<Self> {
        Self::init(Connection::open_in_memory()?)
    }

    fn init(mut db: Connection) -> Result<Self> {
        db.busy_timeout(Duration::from_secs(5))?;
        db.execute_batch(
            "PRAGMA foreign_keys=ON; PRAGMA trusted_schema=OFF; PRAGMA journal_mode=WAL;",
        )?;
        let tx = db.transaction_with_behavior(TransactionBehavior::Immediate)?;
        let version: u32 = tx.query_row("PRAGMA user_version", [], |row| row.get(0))?;
        if version == 0 {
            tx.execute_batch(include_str!("../migrations/001.sql"))?;
        } else {
            ensure!(version == 1, "Versi database tidak didukung");
        }
        tx.commit()?;
        Ok(Self { db })
    }

    pub fn setting(&self, key: &str) -> Result<Option<String>> {
        setting(&self.db, key)
    }

    pub fn name_company(&mut self, name: &str) -> Result<()> {
        let name = name.trim();
        ensure!(
            !name.is_empty() && name.chars().count() <= 100 && !name.chars().any(char::is_control),
            "Isi nama entitas, maksimum 100 karakter"
        );
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        set_setting(&tx, "company", name)?;
        audit(&tx, "entitas.nama", name)?;
        tx.commit()?;
        Ok(())
    }

    pub fn accounts(&self) -> Result<Vec<Account>> {
        let mut stmt = self
            .db
            .prepare("SELECT code,name,kind FROM account WHERE active=1 ORDER BY code")?;
        let rows = stmt.query_map([], |row| {
            Ok(Account {
                code: row.get(0)?,
                name: row.get(1)?,
                kind: row.get(2)?,
            })
        })?;
        Ok(rows.collect::<rusqlite::Result<_>>()?)
    }

    pub fn journals(&self) -> Result<Vec<Journal>> {
        let mut stmt = self.db.prepare(
            "SELECT j.id,j.business_date,j.note,j.document_id,j.reversal_of,p.account_code,p.debit,p.credit
             FROM journal j JOIN posting p ON p.journal_id=j.id
             ORDER BY j.business_date DESC,j.id DESC,p.line_no")?;
        let mut rows = stmt.query([])?;
        let mut journals: Vec<Journal> = Vec::new();
        while let Some(row) = rows.next()? {
            let id = row.get(0)?;
            if journals.last().is_none_or(|journal| journal.id != id) {
                journals.push(Journal {
                    id,
                    draft: Draft {
                        date: row.get(1)?,
                        note: row.get(2)?,
                        document_id: row.get(3)?,
                        lines: Vec::new(),
                    },
                    reversal_of: row.get(4)?,
                });
            }
            if let Some(journal) = journals.last_mut() {
                journal.draft.lines.push(Line {
                    code: row.get(5)?,
                    debit: row.get(6)?,
                    credit: row.get(7)?,
                });
            }
        }
        Ok(journals)
    }

    pub fn post(&mut self, draft: &Draft, key: &str) -> Result<i64> {
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let id = post(&tx, draft, key, None)?;
        tx.commit()?;
        Ok(id)
    }

    pub fn reverse(&mut self, id: i64, day: &str, reason: &str) -> Result<i64> {
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let (original, source): (String, Option<i64>) = tx
            .query_row(
                "SELECT business_date,reversal_of FROM journal WHERE id=?1",
                [id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()?
            .context("Jurnal tidak ditemukan")?;
        ensure!(source.is_none(), "Jurnal pembalik tidak dapat dibalik");
        ensure!(
            date(day)? >= date(&original)?,
            "Tanggal pembalik mendahului jurnal sumber"
        );
        ensure!(!reason.trim().is_empty(), "Isi alasan pembalik");
        ensure!(
            !tx.query_row(
                "SELECT EXISTS(SELECT 1 FROM journal WHERE reversal_of=?1)",
                [id],
                |r| r.get::<_, bool>(0)
            )?,
            "Jurnal sudah dibalik"
        );
        let lines = {
            let mut statement = tx.prepare(
                "SELECT account_code,credit,debit FROM posting WHERE journal_id=?1 ORDER BY line_no")?;
            let rows = statement.query_map([id], |r| {
                Ok(Line {
                    code: r.get(0)?,
                    debit: r.get(1)?,
                    credit: r.get(2)?,
                })
            })?;
            rows.collect::<rusqlite::Result<Vec<_>>>()?
        };
        let draft = Draft {
            date: day.into(),
            note: format!("Balik #{id} · {}", reason.trim()),
            lines,
            document_id: None,
        };
        let reversal = post(&tx, &draft, &format!("reversal/{id}"), Some(id))?;
        tx.commit()?;
        Ok(reversal)
    }

    pub fn close_through(&mut self, day: &str) -> Result<()> {
        ensure!(
            date(day)? < Local::now().date_naive(),
            "Pilih tanggal tutup periode yang sudah berlalu"
        );
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        if let Some(locked) = setting(&tx, "closed_through")? {
            ensure!(day > locked.as_str(), "Tanggal sudah terkunci");
        }
        set_setting(&tx, "closed_through", day)?;
        audit(&tx, "periode.tutup", day)?;
        tx.commit()?;
        Ok(())
    }

    pub fn report(&self, period: &Period) -> Result<Report> {
        let tx = self.db.unchecked_transaction()?;
        let (start, end) = (period.start.to_string(), period.end.to_string());
        let mut report = Report::default();
        {
            let mut stmt = tx.prepare(
                "SELECT a.code,a.name,a.kind,j.business_date,p.debit,p.credit
                 FROM account a LEFT JOIN (
                    SELECT p.account_code,p.journal_id,p.debit,p.credit FROM posting p
                    JOIN journal j ON j.id=p.journal_id WHERE j.business_date<=?1
                 ) p ON p.account_code=a.code
                 LEFT JOIN journal j ON j.id=p.journal_id ORDER BY a.code",
            )?;
            let mut rows = stmt.query([&end])?;
            while let Some(row) = rows.next()? {
                let code: String = row.get(0)?;
                if report.rows.last().is_none_or(|b| b.account.code != code) {
                    report.rows.push(Balance {
                        account: Account {
                            code,
                            name: row.get(1)?,
                            kind: row.get(2)?,
                        },
                        debit: 0,
                        credit: 0,
                        ending: 0,
                    });
                }
                let Some(day) = row.get::<_, Option<String>>(3)? else {
                    continue;
                };
                let debit = i128::from(row.get::<_, i64>(4)?);
                let credit = i128::from(row.get::<_, i64>(5)?);
                if let Some(balance) = report.rows.last_mut() {
                    balance.ending += debit - credit;
                    if day >= start {
                        balance.debit += debit;
                        balance.credit += credit;
                    }
                }
            }
        }
        for row in &report.rows {
            let activity = row.debit - row.credit;
            match row.account.kind.as_str() {
                "asset" => {
                    report.assets += row.ending;
                    if matches!(row.account.code.as_str(), "1100" | "1110") {
                        report.cash += row.ending;
                    }
                }
                "liability" => report.liabilities -= row.ending,
                "equity" => report.equity -= row.ending,
                "revenue" => {
                    report.revenue -= activity;
                    report.equity -= row.ending;
                }
                "expense" => {
                    if row.account.code == "5100" {
                        report.cost += activity;
                    } else {
                        report.expense += activity;
                    }
                    report.equity -= row.ending;
                }
                _ => bail!("Jenis akun tidak valid"),
            }
        }
        report.journals = tx.query_row(
            "SELECT COUNT(*) FROM journal WHERE business_date BETWEEN ?1 AND ?2",
            params![start, end],
            |r| r.get(0),
        )?;
        tx.commit()?;
        Ok(report)
    }

    pub fn audit_events(&self) -> Result<Vec<AuditEvent>> {
        let mut stmt = self.db.prepare(
            "SELECT seq,action,payload,occurred_at,previous_hash,hash FROM audit_event ORDER BY seq")?;
        let rows = stmt.query_map([], |r| {
            Ok(AuditEvent {
                seq: r.get(0)?,
                action: r.get(1)?,
                payload: r.get(2)?,
                occurred_at: r.get(3)?,
                previous_hash: r.get(4)?,
                hash: r.get(5)?,
            })
        })?;
        Ok(rows.collect::<rusqlite::Result<_>>()?)
    }

    pub fn verify_audit(&self) -> Result<()> {
        let mut previous = String::new();
        for (index, event) in self.audit_events()?.into_iter().enumerate() {
            let expected = event_hash(
                event.seq,
                &event.action,
                &event.payload,
                &event.occurred_at,
                &previous,
            );
            ensure!(
                event.seq == i64::try_from(index)? + 1
                    && event.previous_hash == previous
                    && event.hash == expected,
                "Jejak audit berubah pada entri {}",
                event.seq
            );
            previous = event.hash;
        }
        Ok(())
    }

    pub fn backup(&self, path: &Path) -> Result<()> {
        self.verify_audit()?;
        ensure!(!path.exists(), "Pilih nama file cadangan baru");
        let parent = path
            .parent()
            .filter(|path| !path.as_os_str().is_empty())
            .unwrap_or_else(|| Path::new("."));
        let temp = tempfile::NamedTempFile::new_in(parent)?;
        self.db
            .backup("main", temp.path(), None::<fn(rusqlite::backup::Progress)>)?;
        Self::verify_backup(temp.path())?;
        temp.as_file().sync_all()?;
        temp.persist_noclobber(path)?;
        Ok(())
    }

    pub fn verify_backup(path: &Path) -> Result<()> {
        Self::checked_backup(path).map(|_| ())
    }

    pub fn restore_copy(source: &Path, target: &Path) -> Result<Self> {
        Self::checked_backup(source)?.backup(target)?;
        Self::open(target)
    }

    fn checked_backup(path: &Path) -> Result<Self> {
        let db = Connection::open_with_flags(path, OpenFlags::SQLITE_OPEN_READ_ONLY)?;
        db.execute_batch("PRAGMA trusted_schema=OFF; PRAGMA query_only=ON;")?;
        let version: u32 = db.query_row("PRAGMA user_version", [], |r| r.get(0))?;
        let integrity: String = db.query_row("PRAGMA integrity_check(1)", [], |r| r.get(0))?;
        ensure!(
            version == 1 && integrity == "ok",
            "File cadangan rusak atau versi berbeda"
        );
        let has_fk_error: bool = db.query_row(
            "SELECT EXISTS(SELECT 1 FROM pragma_foreign_key_check)",
            [],
            |r| r.get(0),
        )?;
        ensure!(!has_fk_error, "Relasi pada cadangan tidak lengkap");
        let ledger = Self { db };
        ledger.verify_audit()?;
        ledger.verify_documents()?;
        Ok(ledger)
    }
}

pub(crate) fn post(
    tx: &Transaction<'_>,
    draft: &Draft,
    key: &str,
    reversal: Option<i64>,
) -> Result<i64> {
    date(&draft.date)?;
    ensure!(
        !draft.note.trim().is_empty()
            && draft.note.chars().count() <= 240
            && !draft.note.chars().any(char::is_control),
        "Isi keterangan, maksimum 240 karakter"
    );
    ensure!(
        (2..=100).contains(&draft.lines.len()),
        "Jurnal perlu 2–100 baris"
    );
    ensure!(
        !key.is_empty() && key.len() <= 160,
        "Kunci posting tidak valid"
    );
    let mut debit = 0_i64;
    let mut credit = 0_i64;
    for line in &draft.lines {
        ensure!(
            (line.debit > 0 && line.credit == 0) || (line.credit > 0 && line.debit == 0),
            "Tiap baris harus memuat satu nilai debit atau kredit positif"
        );
        debit = debit
            .checked_add(line.debit)
            .context("Total debit melewati batas")?;
        credit = credit
            .checked_add(line.credit)
            .context("Total kredit melewati batas")?;
    }
    ensure!(debit == credit, "Debit dan kredit berbeda");
    let prior = tx
        .query_row(
            "SELECT id, business_date, note, document_id FROM journal WHERE request_key=?1",
            [key],
            |r| {
                Ok((
                    r.get::<_, i64>(0)?,
                    r.get::<_, String>(1)?,
                    r.get::<_, String>(2)?,
                    r.get::<_, Option<i64>>(3)?,
                ))
            },
        )
        .optional()?;
    if let Some((id, day, note, document)) = prior {
        let mut stmt = tx.prepare(
            "SELECT account_code,debit,credit FROM posting WHERE journal_id=?1 ORDER BY line_no",
        )?;
        let rows = stmt
            .query_map([id], |r| {
                Ok(Line {
                    code: r.get(0)?,
                    debit: r.get(1)?,
                    credit: r.get(2)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        ensure!(
            (day, note, document, rows)
                == (
                    draft.date.clone(),
                    draft.note.clone(),
                    draft.document_id,
                    draft.lines.clone()
                ),
            "Kunci posting telah dipakai untuk isi jurnal berbeda"
        );
        return Ok(id);
    }
    if let Some(locked) = setting(tx, "closed_through")? {
        ensure!(
            draft.date.as_str() > locked.as_str(),
            "Periode sudah terkunci"
        );
    }
    if let Some(document) = draft.document_id {
        let reviewed = tx
            .query_row(
                "SELECT total,business_date FROM document WHERE id=?1 AND reviewed=1",
                [document],
                |r| Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?)),
            )
            .optional()?;
        ensure!(
            reviewed == Some((debit, draft.date.clone())),
            "Verifikasi bukti dengan tanggal dan total jurnal yang sama"
        );
        ensure!(
            !tx.query_row(
                "SELECT EXISTS(SELECT 1 FROM journal WHERE document_id=?1)",
                [document],
                |r| r.get::<_, bool>(0)
            )?,
            "Bukti sudah memiliki jurnal"
        );
    }
    for line in &draft.lines {
        let active = tx
            .query_row(
                "SELECT active FROM account WHERE code=?1",
                [&line.code],
                |r| r.get::<_, bool>(0),
            )
            .optional()?
            .unwrap_or(false);
        ensure!(
            active,
            "Akun {} tidak aktif atau tidak ditemukan",
            line.code
        );
    }
    tx.execute("INSERT INTO journal(business_date,note,document_id,request_key,reversal_of) VALUES (?1,?2,?3,?4,?5)",
        params![draft.date, draft.note, draft.document_id, key, reversal])?;
    let id = tx.last_insert_rowid();
    for (i, line) in draft.lines.iter().enumerate() {
        tx.execute("INSERT INTO posting(journal_id,line_no,account_code,debit,credit) VALUES (?1,?2,?3,?4,?5)",
            params![id, i64::try_from(i)?, line.code, line.debit, line.credit])?;
    }
    audit(
        tx,
        if reversal.is_some() {
            "jurnal.balik"
        } else {
            "jurnal.posting"
        },
        &format!("{id} | {} | {debit}", draft.date),
    )?;
    Ok(id)
}

pub(crate) fn setting(db: &Connection, key: &str) -> Result<Option<String>> {
    Ok(db
        .query_row("SELECT value FROM settings WHERE key=?1", [key], |r| {
            r.get(0)
        })
        .optional()?)
}

fn set_setting(db: &Connection, key: &str, value: &str) -> Result<()> {
    db.execute("INSERT INTO settings(key,value) VALUES (?1,?2) ON CONFLICT(key) DO UPDATE SET value=excluded.value", [key, value])?;
    Ok(())
}

pub(crate) fn date(input: &str) -> Result<NaiveDate> {
    let date =
        NaiveDate::parse_from_str(input, "%Y-%m-%d").context("Gunakan tanggal YYYY-MM-DD")?;
    ensure!(
        date.to_string() == input && (1900..=9999).contains(&date.year()),
        "Gunakan tanggal YYYY-MM-DD"
    );
    Ok(date)
}

pub(crate) fn audit(tx: &Transaction<'_>, action: &str, payload: &str) -> Result<()> {
    let (last, previous) = tx
        .query_row(
            "SELECT seq,hash FROM audit_event ORDER BY seq DESC LIMIT 1",
            [],
            |r| Ok((r.get::<_, i64>(0)?, r.get::<_, String>(1)?)),
        )
        .optional()?
        .unwrap_or_default();
    let seq = last.checked_add(1).context("Jejak audit penuh")?;
    let at = Utc::now().to_rfc3339();
    let hash = event_hash(seq, action, payload, &at, &previous);
    tx.execute(
        "INSERT INTO audit_event VALUES (?1,?2,?3,?4,?5,?6)",
        params![seq, action, payload, at, previous, hash],
    )?;
    Ok(())
}

fn event_hash(seq: i64, action: &str, payload: &str, at: &str, previous: &str) -> String {
    let mut digest = Sha256::new();
    digest.update(seq.to_be_bytes());
    for value in [action, payload, at, previous] {
        digest.update((value.len() as u64).to_be_bytes());
        digest.update(value.as_bytes());
    }
    hex::encode(digest.finalize())
}
