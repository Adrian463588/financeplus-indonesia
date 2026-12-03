CREATE TABLE IF NOT EXISTS settings (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
) STRICT;
CREATE TABLE IF NOT EXISTS account (
    code TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    kind TEXT NOT NULL CHECK(kind IN ('asset','liability','equity','revenue','expense')),
    active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0, 1))
) STRICT;
INSERT OR IGNORE INTO account(code,name,kind) VALUES
    ('1100','Bank','asset'), ('1110','Kas','asset'), ('1200','Piutang usaha','asset'),
    ('1300','Persediaan','asset'), ('1500','Aset tetap','asset'),
    ('1590','Akumulasi penyusutan','asset'), ('2100','Utang usaha','liability'),
    ('2200','Utang gaji','liability'), ('3100','Modal','equity'),
    ('4100','Pendapatan','revenue'), ('5100','Harga pokok penjualan','expense'),
    ('6100','Beban operasional','expense'), ('6200','Beban penyusutan','expense'),
    ('6300','Beban gaji','expense');
CREATE TABLE IF NOT EXISTS document (
    id INTEGER PRIMARY KEY,
    name TEXT NOT NULL,
    sha256 TEXT NOT NULL UNIQUE,
    kind TEXT NOT NULL,
    original BLOB NOT NULL,
    extracted TEXT NOT NULL,
    preview BLOB,
    vendor TEXT NOT NULL DEFAULT '',
    reference TEXT NOT NULL DEFAULT '',
    business_date TEXT NOT NULL DEFAULT '',
    total INTEGER,
    reviewed INTEGER NOT NULL DEFAULT 0 CHECK(reviewed IN (0, 1))
) STRICT;
CREATE UNIQUE INDEX IF NOT EXISTS document_reference
    ON document(lower(vendor), lower(reference)) WHERE reviewed = 1;
CREATE TABLE IF NOT EXISTS journal (
    id INTEGER PRIMARY KEY,
    business_date TEXT NOT NULL,
    note TEXT NOT NULL,
    document_id INTEGER UNIQUE REFERENCES document(id),
    request_key TEXT NOT NULL UNIQUE,
    reversal_of INTEGER UNIQUE REFERENCES journal(id)
) STRICT;
CREATE TABLE IF NOT EXISTS posting (
    journal_id INTEGER NOT NULL REFERENCES journal(id),
    line_no INTEGER NOT NULL,
    account_code TEXT NOT NULL REFERENCES account(code),
    debit INTEGER NOT NULL,
    credit INTEGER NOT NULL,
    CHECK((debit > 0 AND credit = 0) OR (credit > 0 AND debit = 0)),
    PRIMARY KEY (journal_id, line_no)
) STRICT;
CREATE INDEX IF NOT EXISTS journal_date ON journal(business_date, id);
CREATE INDEX IF NOT EXISTS posting_account ON posting(account_code);
CREATE TABLE IF NOT EXISTS audit_event (
    seq INTEGER PRIMARY KEY,
    action TEXT NOT NULL,
    payload TEXT NOT NULL,
    occurred_at TEXT NOT NULL,
    previous_hash TEXT NOT NULL,
    hash TEXT NOT NULL UNIQUE
) STRICT;
CREATE TRIGGER IF NOT EXISTS journal_immutable_update BEFORE UPDATE ON journal
BEGIN SELECT RAISE(ABORT, 'Jurnal terposting bersifat permanen'); END;
CREATE TRIGGER IF NOT EXISTS journal_immutable_delete BEFORE DELETE ON journal
BEGIN SELECT RAISE(ABORT, 'Jurnal terposting bersifat permanen'); END;
CREATE TRIGGER IF NOT EXISTS posting_immutable_update BEFORE UPDATE ON posting
BEGIN SELECT RAISE(ABORT, 'Baris jurnal bersifat permanen'); END;
CREATE TRIGGER IF NOT EXISTS posting_immutable_delete BEFORE DELETE ON posting
BEGIN SELECT RAISE(ABORT, 'Baris jurnal bersifat permanen'); END;
PRAGMA user_version = 1;
