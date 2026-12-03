use anyhow::{Context, Result};
use financeplus::demo::write_sample_pdf;
use rust_xlsxwriter::{Format, Workbook};
use std::{fs::File, io::Write, path::PathBuf};
use zip::{ZipWriter, write::SimpleFileOptions};

fn main() -> Result<()> {
    let target = PathBuf::from(
        std::env::args_os()
            .nth(1)
            .context("Tentukan direktori template")?,
    );
    std::fs::create_dir_all(&target)?;
    let fields = [
        ("Pemasok", "PT Contoh Alat Tulis"),
        ("Nomor", "INV-2026-014"),
        ("Tanggal", "2026-09-15"),
        ("Total", "125000"),
    ];
    let mut workbook = Workbook::new();
    let style = Format::new().set_bold().set_background_color("#DDFCE6");
    let sheet = workbook.add_worksheet().set_name("Bukti transaksi")?;
    sheet.set_column_width(0, 21)?.set_column_width(1, 32)?;
    for (index, (label, value)) in fields.iter().enumerate() {
        let row = u32::try_from(index)?;
        sheet
            .write_string_with_format(row, 0, *label, &style)?
            .write_string(row, 1, *value)?;
    }
    sheet.write_string(6, 0, "Contoh sintetis. Ganti nilai pada kolom B.")?;
    workbook.save(target.join("contoh-bukti.xlsx"))?;

    let content_types = r#"<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"#;
    let relationships = r#"<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"#;
    let mut paragraphs = String::from(
        "<w:p><w:r><w:rPr><w:b/></w:rPr><w:t>Contoh bukti transaksi</w:t></w:r></w:p>",
    );
    for (label, value) in fields {
        paragraphs.push_str(&format!(
            "<w:p><w:r><w:t>{label}: {value}</w:t></w:r></w:p>"
        ));
    }
    let word = format!(
        r#"<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>{paragraphs}</w:body></w:document>"#
    );
    let mut archive = ZipWriter::new(File::create(target.join("contoh-bukti.docx"))?);
    for (name, data) in [
        ("[Content_Types].xml", content_types),
        ("_rels/.rels", relationships),
        ("word/document.xml", &word),
    ] {
        archive.start_file(name, SimpleFileOptions::default())?;
        archive.write_all(data.as_bytes())?;
    }
    archive.finish()?;
    write_sample_pdf(&target.join("contoh-bukti.pdf"))?;
    Ok(())
}
