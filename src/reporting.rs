use crate::ledger::{Period, Report};
use anyhow::{Context, Result, bail};
use pdf_writer::{Content, Finish, Name, Pdf, Rect, Ref, Str};
use rust_xlsxwriter::{Format, Workbook};
use std::{fs::OpenOptions, io::Write, path::Path};

pub fn rupiah(value: i128) -> String {
    let digits = value.unsigned_abs().to_string();
    let mut output = if value < 0 {
        "-Rp".to_owned()
    } else {
        "Rp".to_owned()
    };
    for (index, digit) in digits.chars().enumerate() {
        if index > 0 && (digits.len() - index).is_multiple_of(3) {
            output.push('.');
        }
        output.push(digit);
    }
    output
}

pub fn export(path: &Path, company: &str, period: &Period, report: &Report) -> Result<()> {
    let range = format!("{} s.d. {}", period.start, period.end);
    let summary = [
        ("Kas & bank", report.cash),
        ("Aset", report.assets),
        ("Liabilitas", report.liabilities),
        ("Ekuitas", report.equity),
        ("Pendapatan", report.revenue),
        ("HPP", report.cost),
        ("Beban operasional", report.expense),
        ("Laba periode", report.profit()),
    ];
    let extension = path
        .extension()
        .and_then(|ext| ext.to_str())
        .unwrap_or("")
        .to_ascii_lowercase();
    let bytes = match extension.as_str() {
        "csv" => {
            let mut csv = csv::Writer::from_writer(Vec::new());
            let company = if company.starts_with(['=', '+', '-', '@', '\t', '\r', '\n']) {
                format!("'{company}")
            } else {
                company.to_owned()
            };
            csv.write_record([company.as_str(), range.as_str(), "", "", ""])?;
            for (label, value) in summary {
                csv.write_record([label, &value.to_string(), "", "", ""])?;
            }
            csv.write_record([
                "Kode",
                "Akun",
                "Debit periode",
                "Kredit periode",
                "Saldo debit bersih",
            ])?;
            for row in &report.rows {
                csv.write_record([
                    &row.account.code,
                    &row.account.name,
                    &row.debit.to_string(),
                    &row.credit.to_string(),
                    &row.ending.to_string(),
                ])?;
            }
            csv.into_inner().context("Gagal menyelesaikan CSV")?
        }
        "xlsx" => {
            let mut workbook = Workbook::new();
            let title = Format::new().set_bold().set_background_color("#DDFCE6");
            let sheet = workbook.add_worksheet().set_name("Laporan")?;
            sheet.set_column_width(0, 24)?.set_column_width(1, 28)?;
            for col in 2..=4 {
                sheet.set_column_width(col, 24)?;
            }
            sheet
                .write_string(0, 0, company)?
                .write_string(1, 0, &range)?;
            for (index, (label, value)) in summary.into_iter().enumerate() {
                let row = u32::try_from(index)? + 3;
                sheet
                    .write_string(row, 0, label)?
                    .write_string(row, 1, value.to_string())?;
            }
            for (index, label) in [
                "Kode",
                "Akun",
                "Debit periode",
                "Kredit periode",
                "Saldo debit bersih",
            ]
            .into_iter()
            .enumerate()
            {
                sheet.write_string_with_format(12, u16::try_from(index)?, label, &title)?;
            }
            for (index, balance) in report.rows.iter().enumerate() {
                let row = u32::try_from(index)? + 13;
                sheet
                    .write_string(row, 0, &balance.account.code)?
                    .write_string(row, 1, &balance.account.name)?
                    .write_string(row, 2, balance.debit.to_string())?
                    .write_string(row, 3, balance.credit.to_string())?
                    .write_string(row, 4, balance.ending.to_string())?;
            }
            workbook.save_to_buffer()?
        }
        "pdf" => {
            let mut lines = Vec::new();
            for (label, value) in summary {
                lines.push(format!("{label:<22} {}", rupiah(value)));
            }
            lines.push(String::new());
            lines.push(format!(
                "{:<5} {:<23} {:>15} {:>15} {:>15}",
                "Kode", "Akun", "Debit periode", "Kredit periode", "Saldo bersih"
            ));
            for row in &report.rows {
                lines.push(format!(
                    "{:<5} {:<23} {:>15} {:>15} {:>15}",
                    row.account.code, row.account.name, row.debit, row.credit, row.ending
                ));
            }
            let mut heading = vec![
                "Laporan pembukuan | FinancePlus Indonesia".to_owned(),
                company.into(),
                range,
            ];
            heading.append(&mut lines);
            print_pdf(&heading)?
        }
        _ => bail!("Gunakan ekstensi .pdf, .xlsx atau .csv"),
    };
    let mut file = OpenOptions::new()
        .write(true)
        .create_new(true)
        .open(path)
        .context("Pilih nama file baru yang dapat ditulis")?;
    file.write_all(&bytes)?;
    Ok(())
}

pub fn print_pdf(lines: &[String]) -> Result<Vec<u8>> {
    let mut pdf = Pdf::new();
    let root = Ref::new(1);
    let pages = Ref::new(2);
    let font = Ref::new(3);
    let mut page_ids = Vec::new();
    let font_name = Name(b"Ledger");
    pdf.catalog(root).pages(pages);
    pdf.type1_font(font)
        .base_font(Name(b"Courier"))
        .encoding_predefined(Name(b"WinAnsiEncoding"));
    for (index, chunk) in lines.chunks(39).enumerate() {
        let page_id = Ref::new(4 + i32::try_from(index)? * 2);
        let stream_id = Ref::new(page_id.get() + 1);
        page_ids.push(page_id);
        let mut page = pdf.page(page_id);
        page.parent(pages)
            .media_box(Rect::new(0.0, 0.0, 595.0, 842.0))
            .contents(stream_id);
        page.resources().fonts().pair(font_name, font);
        page.finish();
        let mut stream = Content::new();
        stream
            .begin_text()
            .set_font(font_name, 10.0)
            .next_line(40.0, 790.0);
        for line in chunk {
            let bytes: Vec<u8> = line
                .chars()
                .map(|character| {
                    if (32..=126).contains(&(character as u32))
                        || (160..=255).contains(&(character as u32))
                    {
                        character as u8
                    } else {
                        b'?'
                    }
                })
                .collect();
            stream.show(Str(&bytes)).next_line(0.0, -18.0);
        }
        stream.end_text();
        pdf.stream(stream_id, &stream.finish());
    }
    pdf.pages(pages)
        .kids(page_ids.iter().copied())
        .count(i32::try_from(page_ids.len())?);
    Ok(pdf.finish())
}
