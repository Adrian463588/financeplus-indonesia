use crate::ledger::{Ledger, audit, date};
use anyhow::{Context, Result, bail, ensure};
use calamine::{Reader as _, Xlsx};
use image::{DynamicImage, ImageReader, Limits};
use ocrs::{ImageSource, OcrEngine, OcrEngineParams};
use quick_xml::{Reader, events::Event};
use rusqlite::{OptionalExtension, TransactionBehavior, params};
use sha2::{Digest, Sha256};
use std::{
    fs::File,
    io::{Cursor, Read, Write},
    path::Path,
};
use zip::ZipArchive;

const MAX_FILE: usize = 16 * 1024 * 1024;
const MAX_EXPANDED: u64 = 48 * 1024 * 1024;
const MAX_TEXT: usize = 128 * 1024;

#[derive(Clone, Debug)]
pub struct DocumentSummary {
    pub id: i64,
    pub name: String,
    pub kind: String,
    pub reviewed: bool,
    pub journal_id: Option<i64>,
}

#[derive(Clone, Debug, Default)]
pub struct Suggested {
    pub vendor: String,
    pub reference: String,
    pub date: String,
    pub total: String,
}

#[derive(Clone, Debug)]
pub struct Document {
    pub summary: DocumentSummary,
    pub sha256: String,
    pub text: String,
    pub preview: Option<Vec<u8>>,
    pub suggested: Suggested,
}
pub struct Review {
    pub vendor: String,
    pub reference: String,
    pub date: String,
    pub amount: i64,
}

pub struct Ingested {
    name: String,
    kind: &'static str,
    original: Vec<u8>,
    text: String,
    preview: Option<Vec<u8>>,
}

pub struct Stored {
    pub id: i64,
    pub duplicate: bool,
}

impl Ingested {
    pub fn read(path: &Path, models: &Path) -> Result<Self> {
        let name = path
            .file_name()
            .and_then(|n| n.to_str())
            .context("Nama file tidak valid")?;
        ensure!(
            name.chars().count() <= 255 && !name.chars().any(char::is_control),
            "Nama file tidak valid"
        );
        let file = File::open(path).context("Tidak bisa membuka file")?;
        ensure!(file.metadata()?.is_file(), "Pilih file biasa");
        let mut original = Vec::new();
        file.take((MAX_FILE + 1) as u64)
            .read_to_end(&mut original)?;
        ensure!(
            !original.is_empty() && original.len() <= MAX_FILE,
            "Ukuran file harus 1 byte–16 MB"
        );
        let deduced = path
            .extension()
            .and_then(|ext| ext.to_str())
            .unwrap_or("")
            .to_ascii_lowercase();
        let (kind, text, preview) = match deduced.as_str() {
            "xlsx" if original.starts_with(b"PK\x03\x04") => ("XLSX", excel(&original)?, None),
            "docx" if original.starts_with(b"PK\x03\x04") => ("DOCX", word(&original)?, None),
            "pdf" if original.starts_with(b"%PDF-") => {
                let engine = ocr_engine(models)?;
                let (text, preview) = pdf(&original, &engine)?;
                ("PDF · OCR", text, Some(preview))
            }
            "png" if original.starts_with(b"\x89PNG\r\n\x1a\n") => {
                let (text, preview) = scan(&original, models)?;
                ("PNG · OCR", text, Some(preview))
            }
            "jpg" | "jpeg" if original.starts_with(b"\xff\xd8\xff") => {
                let (text, preview) = scan(&original, models)?;
                ("JPEG · OCR", text, Some(preview))
            }
            _ => bail!("Isi file tidak cocok. Gunakan XLSX, DOCX, PDF, PNG, atau JPEG"),
        };
        ensure!(
            text.len() <= MAX_TEXT,
            "Teks hasil ekstraksi melebihi batas"
        );
        Ok(Self {
            name: name.into(),
            kind,
            original,
            text,
            preview,
        })
    }
}

fn zip_checked(bytes: &[u8]) -> Result<ZipArchive<Cursor<&[u8]>>> {
    let mut zip = ZipArchive::new(Cursor::new(bytes)).context("Kontainer Office rusak")?;
    ensure!(zip.len() <= 256, "Terlalu banyak bagian dalam file Office");
    zip.validate_header_consistency()?;
    let mut expanded = 0_u64;
    for i in 0..zip.len() {
        let item = zip.by_index_raw(i)?;
        ensure!(
            item.enclosed_name().is_some(),
            "Path bagian file Office tidak valid"
        );
        ensure!(
            !item.encrypted() && item.size() <= 16 * 1024 * 1024,
            "Bagian file Office terlalu besar atau terenkripsi"
        );
        expanded = expanded
            .checked_add(item.size())
            .context("Ukuran arsip tidak valid")?;
        ensure!(
            expanded <= MAX_EXPANDED,
            "File Office terlalu besar setelah diekstrak"
        );
    }
    Ok(zip)
}

fn excel(bytes: &[u8]) -> Result<String> {
    zip_checked(bytes)?;
    let mut workbook: Xlsx<_> =
        Xlsx::new(Cursor::new(bytes)).context("Workbook XLSX tidak valid")?;
    let sheet = workbook
        .worksheet_range_at(0)
        .context("Workbook tidak memiliki lembar data")??;
    ensure!(
        sheet.height() <= 1000 && sheet.width() <= 30,
        "Lembar pertama melebihi 1.000 baris atau 30 kolom"
    );
    let mut output = String::new();
    for row in sheet.rows() {
        let cells: Vec<_> = row
            .iter()
            .map(ToString::to_string)
            .filter(|s| !s.is_empty())
            .collect();
        if !cells.is_empty() {
            output.push_str(&cells.join(": "));
            output.push('\n');
        }
        ensure!(
            output.len() <= MAX_TEXT,
            "Lembar memiliki terlalu banyak teks"
        );
    }
    Ok(output)
}

fn word(bytes: &[u8]) -> Result<String> {
    let mut zip = zip_checked(bytes)?;
    let xml = zip
        .by_name("word/document.xml")
        .context("File bukan dokumen DOCX")?;
    let mut xml_bytes = Vec::new();
    xml.take(4 * 1024 * 1024 + 1).read_to_end(&mut xml_bytes)?;
    ensure!(xml_bytes.len() <= 4 * 1024 * 1024, "Isi DOCX terlalu besar");
    let mut reader = Reader::from_reader(xml_bytes.as_slice());
    let mut output = String::new();
    let mut inside = false;
    loop {
        match reader.read_event()? {
            Event::Start(e) if e.local_name().as_ref() == "t" => inside = true,
            Event::End(e) if e.local_name().as_ref() == "t" => inside = false,
            Event::End(e) if e.local_name().as_ref() == "p" => output.push('\n'),
            Event::Text(e) if inside => output.push_str(&e.xml10_content()),
            Event::GeneralRef(e) if inside => {
                if let Some(value) = e.resolve_char_ref()? {
                    output.push(value);
                } else {
                    let name = e.xml10_content();
                    output.push_str(
                        quick_xml::escape::resolve_predefined_entity(&name)
                            .context("Entitas DOCX tidak dikenal")?,
                    );
                }
            }
            Event::DocType(_) => bail!("Deklarasi DTD tidak didukung"),
            Event::Eof => break,
            _ => {}
        }
        ensure!(
            output.len() <= MAX_TEXT,
            "Dokumen memiliki terlalu banyak teks"
        );
    }
    Ok(output)
}

fn ocr_engine(models: &Path) -> Result<OcrEngine> {
    let load = |name: &str, expected: &str| -> Result<rten::Model> {
        let mut bytes = Vec::new();
        File::open(models.join(name))
            .context("Folder models OCR tidak lengkap. Ekstrak ulang bundle Windows")?
            .take(12 * 1024 * 1024)
            .read_to_end(&mut bytes)?;
        ensure!(
            hex::encode(Sha256::digest(&bytes)) == expected,
            "Checksum model OCR tidak cocok"
        );
        Ok(rten::Model::load(bytes)?)
    };
    Ok(OcrEngine::new(OcrEngineParams {
        detection_model: Some(load(
            "text-detection.onnx",
            "a917b23dbd9524b465df7e922641b3ff2981623df4ded5a0234004ef2fee7cfe",
        )?),
        recognition_model: Some(load(
            "text-recognition.onnx",
            "86c145c2edb96c8caed5b1ebb8f44d706408922211451c309c625157dd6061c5",
        )?),
        ..OcrEngineParams::default()
    })?)
}

fn decode(bytes: &[u8]) -> Result<DynamicImage> {
    let mut reader = ImageReader::new(Cursor::new(bytes)).with_guessed_format()?;
    let mut limits = Limits::default();
    limits.max_image_width = Some(4096);
    limits.max_image_height = Some(4096);
    limits.max_alloc = Some(96 * 1024 * 1024);
    reader.limits(limits);
    reader
        .decode()
        .context("Gambar rusak atau lebih besar dari 4096 piksel per sisi")
}

fn recognize(engine: &OcrEngine, bitmap: &DynamicImage) -> Result<String> {
    let rgb = bitmap.to_rgb8();
    let prepared =
        engine.prepare_input(ImageSource::from_bytes(rgb.as_raw(), rgb.dimensions())?)?;
    Ok(engine.get_text(&prepared)?)
}

fn preview(bitmap: &DynamicImage) -> Result<Vec<u8>> {
    let mut image = Cursor::new(Vec::new());
    bitmap
        .thumbnail(720, 900)
        .write_to(&mut image, image::ImageFormat::Png)?;
    Ok(image.into_inner())
}

fn scan(bytes: &[u8], models: &Path) -> Result<(String, Vec<u8>)> {
    let bitmap = decode(bytes)?;
    let text = recognize(&ocr_engine(models)?, &bitmap)?;
    Ok((text, preview(&bitmap)?))
}

#[cfg(windows)]
fn pdf(bytes: &[u8], engine: &OcrEngine) -> Result<(String, Vec<u8>)> {
    use windows::{
        Data::Pdf::{PdfDocument, PdfPageRenderOptions},
        Storage::Streams::{DataReader, DataWriter, InMemoryRandomAccessStream},
        core::GUID,
    };
    let input = InMemoryRandomAccessStream::new()?;
    let writer = DataWriter::CreateDataWriter(&input.GetOutputStreamAt(0)?)?;
    writer.WriteBytes(bytes)?;
    writer.StoreAsync()?.join()?;
    ensure!(writer.FlushAsync()?.join()?, "Gagal menyiapkan pembaca PDF");
    writer.DetachStream()?;
    input.Seek(0)?;
    let pdf = PdfDocument::LoadFromStreamAsync(&input)?
        .join()
        .context("PDF rusak atau dilindungi sandi")?;
    let pages = pdf.PageCount()?;
    ensure!((1..=8).contains(&pages), "PDF harus berisi 1–8 halaman");
    let mut text = String::new();
    let mut first = Vec::new();
    for index in 0..pages {
        let page = pdf.GetPage(index)?;
        let size = page.Size()?;
        ensure!(
            size.Width.is_finite()
                && size.Height.is_finite()
                && size.Width > 0.0
                && size.Height > 0.0,
            "Dimensi halaman PDF tidak valid"
        );
        let ratio = 2000.0 / size.Width.max(size.Height);
        let options = PdfPageRenderOptions::new()?;
        options.SetDestinationWidth((size.Width * ratio).round().max(1.0) as u32)?;
        options.SetDestinationHeight((size.Height * ratio).round().max(1.0) as u32)?;
        const PNG_ENCODER: GUID = GUID::from_u128(0x27949969_876a_41d7_9447_568f6a35a4dc);
        options.SetBitmapEncoderId(PNG_ENCODER)?;
        let output = InMemoryRandomAccessStream::new()?;
        page.RenderWithOptionsToStreamAsync(&output, &options)?
            .join()?;
        let n = u32::try_from(output.Size()?)?;
        ensure!(n as usize <= MAX_FILE, "Hasil render PDF terlalu besar");
        let reader = DataReader::CreateDataReader(&output.GetInputStreamAt(0)?)?;
        ensure!(
            reader.LoadAsync(n)?.join()? == n,
            "Render PDF tidak lengkap"
        );
        let mut image = vec![0; n as usize];
        reader.ReadBytes(&mut image)?;
        let bitmap = decode(&image)?;
        text.push_str(&recognize(engine, &bitmap)?);
        text.push('\n');
        if index == 0 {
            first = preview(&bitmap)?;
        }
        ensure!(text.len() <= MAX_TEXT, "PDF memiliki terlalu banyak teks");
    }
    Ok((text, first))
}

#[cfg(not(windows))]
fn pdf(_: &[u8], _: &OcrEngine) -> Result<(String, Vec<u8>)> {
    bail!("Pemindaian PDF memerlukan Windows")
}

fn suggestion(text: &str) -> Suggested {
    let mut result = Suggested::default();
    for line in text.lines() {
        let Some((name, value)) = line.split_once(':') else {
            continue;
        };
        let value = value.trim();
        let field = match name.trim().to_ascii_lowercase().as_str() {
            "pemasok" | "vendor" => &mut result.vendor,
            "nomor" | "nomor faktur" => &mut result.reference,
            "tanggal" => &mut result.date,
            "total" => &mut result.total,
            _ => continue,
        };
        if field.is_empty() {
            *field = value.into();
        }
    }
    result
}

impl Ledger {
    pub fn store_document(&mut self, data: &Ingested) -> Result<Stored> {
        let hash = hex::encode(Sha256::digest(&data.original));
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        if let Some(id) = tx
            .query_row("SELECT id FROM document WHERE sha256=?1", [&hash], |r| {
                r.get(0)
            })
            .optional()?
        {
            return Ok(Stored {
                id,
                duplicate: true,
            });
        }
        tx.execute("INSERT INTO document(name,sha256,kind,original,extracted,preview) VALUES (?1,?2,?3,?4,?5,?6)",
            params![data.name, hash, data.kind, data.original, data.text, data.preview])?;
        let id = tx.last_insert_rowid();
        audit(&tx, "bukti.impor", &format!("{id} | {hash}"))?;
        tx.commit()?;
        Ok(Stored {
            id,
            duplicate: false,
        })
    }

    pub fn documents(&self) -> Result<Vec<DocumentSummary>> {
        let mut stmt = self.db.prepare(
            "SELECT d.id,d.name,d.kind,d.reviewed,j.id FROM document d
             LEFT JOIN journal j ON j.document_id=d.id ORDER BY d.id DESC",
        )?;
        Ok(stmt
            .query_map([], |r| {
                Ok(DocumentSummary {
                    id: r.get(0)?,
                    name: r.get(1)?,
                    kind: r.get(2)?,
                    reviewed: r.get(3)?,
                    journal_id: r.get(4)?,
                })
            })?
            .collect::<rusqlite::Result<_>>()?)
    }

    pub fn document(&self, id: i64) -> Result<Document> {
        let (summary, hash, text, preview, saved) = self.db.query_row(
            "SELECT d.name,d.kind,d.reviewed,j.id,d.sha256,d.extracted,d.preview,d.vendor,d.reference,d.business_date,d.total
             FROM document d LEFT JOIN journal j ON j.document_id=d.id WHERE d.id=?1", [id], |r| {
            Ok((DocumentSummary { id, name: r.get(0)?, kind: r.get(1)?, reviewed: r.get(2)?, journal_id: r.get(3)? },
                r.get::<_, String>(4)?, r.get::<_, String>(5)?, r.get(6)?,
                Suggested { vendor: r.get(7)?, reference: r.get(8)?, date: r.get(9)?,
                    total: r.get::<_, Option<i64>>(10)?.map(|v| v.to_string()).unwrap_or_default() }))
        }).optional()?.context("Bukti tidak ditemukan")?;
        let suggested = if summary.reviewed {
            saved
        } else {
            suggestion(&text)
        };
        Ok(Document {
            summary,
            sha256: hash,
            text,
            preview,
            suggested,
        })
    }

    pub fn review_document(&mut self, id: i64, review: &Review) -> Result<()> {
        let (vendor, reference) = (review.vendor.trim(), review.reference.trim());
        ensure!(
            [vendor, reference].iter().all(|s| !s.is_empty()
                && s.chars().count() <= 120
                && !s.chars().any(char::is_control)),
            "Isi pemasok dan nomor bukti, maksimum 120 karakter"
        );
        date(&review.date)?;
        ensure!(review.amount > 0, "Total harus lebih besar dari nol");
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        ensure!(!tx.query_row("SELECT EXISTS(SELECT 1 FROM document WHERE id<>?1 AND reviewed=1 AND lower(vendor)=lower(?2) AND lower(reference)=lower(?3))",
            params![id, vendor, reference], |r| r.get::<_, bool>(0))?, "Pemasok dan nomor bukti ini sudah digunakan");
        let updated = tx.execute("UPDATE document SET reviewed=1,vendor=?2,reference=?3,business_date=?4,total=?5 WHERE id=?1
            AND NOT EXISTS(SELECT 1 FROM journal WHERE document_id=?1)", params![id, vendor, reference, review.date, review.amount])?;
        ensure!(updated == 1, "Bukti sudah diposting atau tidak ditemukan");
        audit(
            &tx,
            "bukti.verifikasi",
            &format!(
                "{id} | {vendor} | {reference} | {} | {}",
                review.date, review.amount
            ),
        )?;
        tx.commit()?;
        Ok(())
    }

    pub fn export_original(&self, id: i64, path: &Path) -> Result<()> {
        let bytes: Vec<u8> =
            self.db
                .query_row("SELECT original FROM document WHERE id=?1", [id], |r| {
                    r.get(0)
                })?;
        Ok(std::fs::OpenOptions::new()
            .write(true)
            .create_new(true)
            .open(path)?
            .write_all(&bytes)?)
    }

    pub(crate) fn verify_documents(&self) -> Result<()> {
        let mut stmt = self
            .db
            .prepare("SELECT id,sha256,original FROM document ORDER BY id")?;
        let mut rows = stmt.query([])?;
        while let Some(r) = rows.next()? {
            let expected: String = r.get(1)?;
            ensure!(
                hex::encode(Sha256::digest(r.get_ref(2)?.as_blob()?)) == expected,
                "Hash bukti #{} berbeda",
                r.get::<_, i64>(0)?
            );
        }
        Ok(())
    }
}
