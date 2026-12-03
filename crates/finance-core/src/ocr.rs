use crate::domain::{FieldConfidence, OcrSuggestion};
use chrono::NaiveDate;

pub fn parse_ocr_text(raw: &str) -> OcrSuggestion {
    let mut vendor = String::new();
    let mut vendor_conf = FieldConfidence::Unknown;
    let mut reference_no = String::new();
    let mut ref_conf = FieldConfidence::Unknown;
    let mut doc_date = String::new();
    let mut date_conf = FieldConfidence::Unknown;
    let mut total_minor: Option<i64> = None;
    let mut total_conf = FieldConfidence::Unknown;

    let lines: Vec<&str> = raw
        .lines()
        .map(str::trim)
        .filter(|l| !l.is_empty())
        .collect();

    // 1. Key-value structured lines first (invoices / desktop templates)
    for line in &lines {
        if let Some((k, v)) = line.split_once(':') {
            let key = k.trim().to_ascii_lowercase();
            let val = v.trim();
            if val.is_empty() {
                continue;
            }
            if matches!(
                key.as_str(),
                "pemasok" | "vendor" | "toko" | "merchant" | "supplier"
            ) && vendor.is_empty()
            {
                vendor = val.chars().take(120).collect();
                vendor_conf = FieldConfidence::High;
            } else if matches!(
                key.as_str(),
                "nomor" | "nomor faktur" | "no" | "no." | "invoice" | "ref" | "struk"
            ) && reference_no.is_empty()
            {
                reference_no = val.chars().take(64).collect();
                ref_conf = FieldConfidence::High;
            } else if matches!(key.as_str(), "tanggal" | "tgl" | "date") && doc_date.is_empty() {
                if let Some(norm) = parse_date_candidate(val) {
                    doc_date = norm;
                    date_conf = FieldConfidence::High;
                }
            } else if matches!(
                key.as_str(),
                "total" | "grand total" | "total bayar" | "jumlah" | "amount"
            ) && let Some(amt) = parse_idr_amount(val)
            {
                total_minor = Some(amt);
                total_conf = FieldConfidence::High;
            }
        }
    }

    // 2. Heuristic thermal receipt fallback (never guess with High confidence)
    if vendor.is_empty()
        && let Some(first) = lines.iter().find(|l| {
            let lower = l.to_ascii_lowercase();
            !lower.starts_with("npwp")
                && !lower.starts_with("telp")
                && !lower.starts_with("jl.")
                && l.chars().any(char::is_alphabetic)
                && l.len() >= 3
        })
    {
        vendor = first.chars().take(120).collect();
        vendor_conf = FieldConfidence::Low;
    }

    if doc_date.is_empty() {
        for line in &lines {
            for token in line.split_whitespace() {
                if let Some(norm) = parse_date_candidate(
                    token.trim_matches(|c: char| !c.is_alphanumeric() && c != '-' && c != '/'),
                ) {
                    doc_date = norm;
                    date_conf = FieldConfidence::Low;
                    break;
                }
            }
            if !doc_date.is_empty() {
                break;
            }
        }
    }

    if total_minor.is_none() {
        let mut best_keyword_amt: Option<i64> = None;
        let mut max_any_amt: Option<i64> = None;
        for line in &lines {
            let lower = line.to_ascii_lowercase();
            let is_total_line = lower.contains("total")
                || lower.contains("bayar")
                || lower.contains("tagihan")
                || lower.contains("amount");
            let is_ignored = lower.contains("kembali")
                || lower.contains("change")
                || lower.contains("tunai")
                || lower.contains("cash")
                || lower.contains("sub");
            for token in line.split_whitespace() {
                if let Some(amt) = parse_idr_amount(token) {
                    if is_total_line && !is_ignored {
                        best_keyword_amt = Some(best_keyword_amt.map_or(amt, |m| m.max(amt)));
                    } else if amt >= 500 && !lower.contains("npwp") && !lower.contains("telp") {
                        max_any_amt = Some(max_any_amt.map_or(amt, |m| m.max(amt)));
                    }
                }
            }
        }
        if let Some(amt) = best_keyword_amt {
            total_minor = Some(amt);
            total_conf = FieldConfidence::Low;
        } else if let Some(amt) = max_any_amt {
            total_minor = Some(amt);
            total_conf = FieldConfidence::Unknown;
        }
    }

    OcrSuggestion {
        vendor,
        vendor_confidence: vendor_conf,
        reference_no,
        reference_confidence: ref_conf,
        doc_date,
        date_confidence: date_conf,
        total_minor,
        total_confidence: total_conf,
    }
}

fn parse_date_candidate(token: &str) -> Option<String> {
    let cleaned = token.trim();
    for fmt in ["%Y-%m-%d", "%d/%m/%Y", "%d-%m-%Y", "%Y/%m/%d"] {
        if let Ok(d) = NaiveDate::parse_from_str(cleaned, fmt) {
            return Some(d.format("%Y-%m-%d").to_string());
        }
    }
    None
}

pub fn parse_idr_amount(raw: &str) -> Option<i64> {
    let mut s = raw.trim().to_ascii_lowercase();
    if let Some(stripped) = s.strip_prefix("rp") {
        s = stripped.trim().to_owned();
    }
    if let Some(stripped) = s.strip_prefix("idr") {
        s = stripped.trim().to_owned();
    }
    let s = s.trim_matches(|c: char| c == ':' || c == '-');
    if s.is_empty() {
        return None;
    }
    // Strip Indonesian ,00 decimal cents suffix if present
    let base = s
        .strip_suffix(",00")
        .or_else(|| s.strip_suffix(".00"))
        .unwrap_or(s);
    // Reject tokens containing letters or unexpected punctuation
    if !base
        .chars()
        .all(|c| c.is_ascii_digit() || c == '.' || c == ',')
    {
        return None;
    }
    let digits: String = base.chars().filter(|c| c.is_ascii_digit()).collect();
    if digits.is_empty() || digits.len() > 14 {
        return None;
    }
    let val = digits.parse::<i64>().ok()?;
    if val > 0 { Some(val) } else { None }
}
