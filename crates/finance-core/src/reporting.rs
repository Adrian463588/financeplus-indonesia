use crate::domain::{AccountKind, CoreError, CoreResult, JournalEntry, validate_date};
use chrono::{Datelike, Days, Months, NaiveDate};
use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PeriodKind {
    Daily,
    Weekly,
    Monthly,
    Quarterly,
    Yearly,
    Custom,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ReportPeriod {
    pub kind: PeriodKind,
    pub start_date: String,
    pub end_date: String,
    pub label: String,
}

impl ReportPeriod {
    pub fn month(year: i32, month: u32) -> CoreResult<Self> {
        let start = NaiveDate::from_ymd_opt(year, month, 1)
            .ok_or_else(|| CoreError::Validation("Bulan tidak valid".into()))?;
        let end = start
            .checked_add_months(Months::new(1))
            .and_then(|d| d.checked_sub_days(Days::new(1)))
            .ok_or_else(|| CoreError::Validation("Akhir bulan overflow".into()))?;
        Ok(Self {
            kind: PeriodKind::Monthly,
            start_date: start.to_string(),
            end_date: end.to_string(),
            label: format!("{year:04}-{month:02}"),
        })
    }

    pub fn quarter(year: i32, quarter: u32) -> CoreResult<Self> {
        if !(1..=4).contains(&quarter) {
            return Err(CoreError::Validation("Kuartal harus 1..4".into()));
        }
        let start_month = (quarter - 1) * 3 + 1;
        let start = NaiveDate::from_ymd_opt(year, start_month, 1)
            .ok_or_else(|| CoreError::Validation("Tahun kuartal tidak valid".into()))?;
        let end = start
            .checked_add_months(Months::new(3))
            .and_then(|d| d.checked_sub_days(Days::new(1)))
            .ok_or_else(|| CoreError::Validation("Akhir kuartal overflow".into()))?;
        Ok(Self {
            kind: PeriodKind::Quarterly,
            start_date: start.to_string(),
            end_date: end.to_string(),
            label: format!("Q{quarter} {year:04}"),
        })
    }

    pub fn year(year: i32) -> CoreResult<Self> {
        let start = NaiveDate::from_ymd_opt(year, 1, 1)
            .ok_or_else(|| CoreError::Validation("Tahun tidak valid".into()))?;
        let end = NaiveDate::from_ymd_opt(year, 12, 31)
            .ok_or_else(|| CoreError::Validation("Tahun tidak valid".into()))?;
        Ok(Self {
            kind: PeriodKind::Yearly,
            start_date: start.to_string(),
            end_date: end.to_string(),
            label: format!("{year:04}"),
        })
    }

    pub fn day(date_str: &str) -> CoreResult<Self> {
        let d = validate_date(date_str)?;
        Ok(Self {
            kind: PeriodKind::Daily,
            start_date: d.to_string(),
            end_date: d.to_string(),
            label: d.to_string(),
        })
    }

    pub fn week_containing(date_str: &str) -> CoreResult<Self> {
        let d = validate_date(date_str)?;
        let days_from_mon = u64::from(d.weekday().num_days_from_monday());
        let start = d
            .checked_sub_days(Days::new(days_from_mon))
            .ok_or_else(|| CoreError::Validation("Minggu tidak valid".into()))?;
        let end = start
            .checked_add_days(Days::new(6))
            .ok_or_else(|| CoreError::Validation("Minggu tidak valid".into()))?;
        Ok(Self {
            kind: PeriodKind::Weekly,
            start_date: start.to_string(),
            end_date: end.to_string(),
            label: format!("{} s.d. {}", start, end),
        })
    }

    pub fn custom(start_date: &str, end_date: &str) -> CoreResult<Self> {
        let s = validate_date(start_date)?;
        let e = validate_date(end_date)?;
        if s > e {
            return Err(CoreError::Validation(
                "Tanggal mulai tidak boleh melebihi tanggal akhir".into(),
            ));
        }
        Ok(Self {
            kind: PeriodKind::Custom,
            start_date: s.to_string(),
            end_date: e.to_string(),
            label: format!("{s} s.d. {e}"),
        })
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct CategoryBreakdown {
    pub account_code: String,
    pub account_name: String,
    pub kind: AccountKind,
    pub period_debit_minor: i64,
    pub period_credit_minor: i64,
    pub net_flow_minor: i64,
    pub ending_balance_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct FinancialReport {
    pub workspace_id: String,
    pub workspace_name: String,
    pub currency: String,
    pub period: ReportPeriod,
    pub income_minor: i64,
    pub expense_minor: i64,
    pub net_cashflow_minor: i64,
    pub ending_cash_minor: i64,
    pub total_assets_minor: i64,
    pub total_liabilities_minor: i64,
    pub net_worth_minor: i64,
    pub savings_rate_bps: Option<i64>,
    pub posted_journal_count: i64,
    pub rows: Vec<CategoryBreakdown>,
}

pub fn sanitize_csv_cell(value: &str) -> String {
    if value.starts_with(['=', '+', '-', '@', '\t', '\r', '\n']) {
        format!("'{value}")
    } else {
        value.to_owned()
    }
}

pub fn export_report_csv(report: &FinancialReport) -> CoreResult<String> {
    let mut wtr = csv::Writer::from_writer(Vec::new());
    wtr.write_record([
        &sanitize_csv_cell(&report.workspace_name),
        &report.period.label,
        &report.currency,
        "",
        "",
        "",
    ])
    .map_err(|e| CoreError::Exchange(e.to_string()))?;
    for (k, v) in [
        ("Pemasukan / Pendapatan periode", report.income_minor),
        ("Pengeluaran / Beban periode", report.expense_minor),
        ("Arus bersih periode", report.net_cashflow_minor),
        ("Saldo kas & setara kas akhir", report.ending_cash_minor),
        ("Total aset akhir", report.total_assets_minor),
        ("Total liabilitas akhir", report.total_liabilities_minor),
        ("Kekayaan bersih akhir", report.net_worth_minor),
    ] {
        wtr.write_record([k, &v.to_string(), "", "", "", ""])
            .map_err(|e| CoreError::Exchange(e.to_string()))?;
    }
    wtr.write_record([
        "Kode",
        "Akun",
        "Jenis",
        "Debit periode",
        "Kredit periode",
        "Saldo akhir bersih",
    ])
    .map_err(|e| CoreError::Exchange(e.to_string()))?;
    for row in &report.rows {
        wtr.write_record([
            &sanitize_csv_cell(&row.account_code),
            &sanitize_csv_cell(&row.account_name),
            row.kind.as_str(),
            &row.period_debit_minor.to_string(),
            &row.period_credit_minor.to_string(),
            &row.ending_balance_minor.to_string(),
        ])
        .map_err(|e| CoreError::Exchange(e.to_string()))?;
    }
    let bytes = wtr
        .into_inner()
        .map_err(|e| CoreError::Exchange(e.to_string()))?;
    String::from_utf8(bytes).map_err(|e| CoreError::Exchange(e.to_string()))
}

pub fn export_ledger_postings_csv(
    workspace_id: &str,
    currency: &str,
    journals: &[JournalEntry],
    evidence_hashes: &BTreeMap<String, String>,
) -> CoreResult<String> {
    let mut wtr = csv::Writer::from_writer(Vec::new());
    wtr.write_record([
        "schema_version",
        "workspace_id",
        "journal_id",
        "posting_id",
        "event_id",
        "revision",
        "local_date",
        "account_code",
        "currency",
        "debit_minor",
        "credit_minor",
        "description",
        "evidence_sha256",
    ])
    .map_err(|e| CoreError::Exchange(e.to_string()))?;
    for j in journals {
        let ev_hash = j
            .evidence_id
            .as_ref()
            .and_then(|id| evidence_hashes.get(id))
            .map(String::as_str)
            .unwrap_or("");
        for (idx, line) in j.lines.iter().enumerate() {
            let posting_id = format!("{}:{idx}", j.id);
            wtr.write_record([
                "1",
                &sanitize_csv_cell(workspace_id),
                &sanitize_csv_cell(&j.id),
                &posting_id,
                &sanitize_csv_cell(&j.source_event_id),
                &j.revision.to_string(),
                &j.local_date,
                &sanitize_csv_cell(&line.account_code),
                currency,
                &line.debit_minor.to_string(),
                &line.credit_minor.to_string(),
                &sanitize_csv_cell(&j.note),
                ev_hash,
            ])
            .map_err(|e| CoreError::Exchange(e.to_string()))?;
        }
    }
    let bytes = wtr
        .into_inner()
        .map_err(|e| CoreError::Exchange(e.to_string()))?;
    String::from_utf8(bytes).map_err(|e| CoreError::Exchange(e.to_string()))
}
