mod screens;
mod style;

use anyhow::{Context, Result, ensure};
use chrono::{Datelike, Local};
use financeplus::{
    documents::{Document, DocumentSummary, Ingested, Review, Suggested},
    ledger::{Account, AuditEvent, Draft, Journal, Ledger, Line, Period, Report},
    mobile_exchange::{
        DesktopFplusPreview, export_reference_fplus, import_fplus_and_approve,
        preview_fplus_for_desktop,
    },
    reporting,
};
use iced::{Size, Subscription, Task, Theme, keyboard, window};
use std::{path::PathBuf, sync::Arc, time::Duration};

pub fn title(_: &App) -> String {
    "FinancePlus Indonesia".into()
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Page {
    Summary,
    Documents,
    Accounting,
    Reports,
    Audit,
    Settings,
}

impl Page {
    const ALL: [Self; 6] = [
        Self::Summary,
        Self::Documents,
        Self::Accounting,
        Self::Reports,
        Self::Audit,
        Self::Settings,
    ];
    fn label(self) -> &'static str {
        match self {
            Self::Summary => "Ringkasan",
            Self::Documents => "Dokumen",
            Self::Accounting => "Akuntansi",
            Self::Reports => "Laporan",
            Self::Audit => "Audit",
            Self::Settings => "Pengaturan",
        }
    }
    fn file(self) -> &'static str {
        match self {
            Self::Summary => "ringkasan",
            Self::Documents => "dokumen",
            Self::Accounting => "akuntansi",
            Self::Reports => "laporan",
            Self::Audit => "audit",
            Self::Settings => "pengaturan",
        }
    }
}

#[derive(Clone)]
pub enum Message {
    Go(Page),
    Resized(Size),
    NextFocus(bool),
    Year(String),
    Filter(Filter),
    Month(Month),
    OpenImport,
    ImportResult(Result<Option<Arc<Ingested>>, String>),
    OpenDocument(i64),
    Vendor(String),
    Reference(String),
    DocumentDate(String),
    DocumentTotal(String),
    ReviewDocument,
    StartDocumentJournal,
    ExportOriginal,
    NewJournal,
    CancelJournal,
    JournalDate(String),
    JournalNote(String),
    JournalAccount(usize, String),
    JournalDebit(usize, String),
    JournalCredit(usize, String),
    AddLine,
    RemoveLine(usize),
    ConfirmPost,
    SubmitPost,
    OpenJournal(i64),
    ReverseDate(String),
    ReverseReason(String),
    RequestReverse,
    SubmitReverse,
    Export(Format),
    ChooseBackup,
    ChooseRestore,
    PathChosen(FileAction, Option<PathBuf>),
    VerifyAudit,
    Company(String),
    SaveCompany,
    Closing(String),
    ConfirmClose,
    SubmitClose,
    SetDark(bool),
    MobileWorkspaceId(String),
    MobileEntityId(String),
    MobilePassphrase(String),
    ExportMobileReference,
    ImportMobileFplus,
    ApproveMobileFplus,
    CancelMobileFplus,
    CaptureNext(Page),
    Captured(Page, Option<window::Screenshot>),
}

#[derive(Clone, Copy, Debug)]
pub enum FileAction {
    Export,
    Backup,
    Restore,
    Original(i64),
    MobileReference,
    MobileImport,
    MobileAckExport,
}

#[derive(Clone, Copy, Debug)]
pub enum Format {
    Pdf,
    Xlsx,
    Csv,
}

impl Format {
    fn name(self) -> &'static str {
        match self {
            Self::Pdf => "pdf",
            Self::Xlsx => "xlsx",
            Self::Csv => "csv",
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Filter {
    Year,
    Quarter,
    Month,
}

impl Filter {
    const ALL: [Self; 3] = [Self::Year, Self::Quarter, Self::Month];
}

impl std::fmt::Display for Filter {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str(match self {
            Self::Year => "Tahunan",
            Self::Quarter => "Kuartalan",
            Self::Month => "Bulanan",
        })
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Month(u32);

impl std::fmt::Display for Month {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str(
            [
                "Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
            ]
            .get(self.0.saturating_sub(1) as usize)
            .copied()
            .unwrap_or("—"),
        )
    }
}

#[derive(Clone, Default)]
struct EntryLine {
    account: Option<String>,
    debit: String,
    credit: String,
}

struct Editor {
    date: String,
    note: String,
    document: Option<i64>,
    lines: Vec<EntryLine>,
    confirm: bool,
}

impl Default for Editor {
    fn default() -> Self {
        Self {
            date: today(),
            note: String::new(),
            document: None,
            lines: vec![EntryLine::default(); 2],
            confirm: false,
        }
    }
}

pub struct App {
    ledger: Option<Ledger>,
    page: Page,
    width: f32,
    demo: bool,
    dark: bool,
    company: String,
    company_edit: String,
    status: Option<(bool, String)>,
    busy: bool,
    date_edit: String,
    confirm_close: bool,
    locked: Option<String>,
    year: String,
    filter: Filter,
    month: Month,
    period: Option<Period>,
    report: Option<Report>,
    accounts: Vec<Account>,
    journals: Vec<Journal>,
    events: Vec<AuditEvent>,
    documents: Vec<DocumentSummary>,
    document: Option<Document>,
    review: Suggested,
    editor: Option<Editor>,
    journal: Option<i64>,
    reversing: bool,
    reverse_date: String,
    reverse_reason: String,
    confirm_reverse: bool,
    mobile_workspace_id: String,
    mobile_entity_id: String,
    mobile_passphrase: String,
    mobile_preview: Option<DesktopFplusPreview>,
    capture: Option<PathBuf>,
}

impl App {
    pub fn fatal(message: String) -> Self {
        Self::initial(None, false, Some((true, message)), None)
    }

    pub fn start(
        demo: bool,
        capture: Option<PathBuf>,
        width: Option<f32>,
    ) -> (Self, Task<Message>) {
        let (ledger, status) = match crate::open(demo) {
            Ok(ledger) => (Some(ledger), None),
            Err(error) => (None, Some((true, error.to_string()))),
        };
        let mut app = Self::initial(ledger, demo, status, capture);
        if app.capture.is_none() || app.ledger.is_none() {
            return (app, Task::none());
        }
        let result = app
            .documents
            .first()
            .map(|doc| doc.id)
            .map(|id| app.select_document(id));
        if let Some(Err(error)) = result {
            app.error(error);
        }
        let resize = width.map_or(Task::none(), |width| {
            window::oldest().then(move |id| {
                id.map_or(Task::none(), |id| {
                    window::resize(id, Size::new(width, 800.0))
                })
            })
        });
        (app, Task::batch([resize, delayed(Page::Summary)]))
    }

    fn initial(
        ledger: Option<Ledger>,
        demo: bool,
        status: Option<(bool, String)>,
        capture: Option<PathBuf>,
    ) -> Self {
        let now = Local::now().date_naive();
        let mut app = Self {
            ledger,
            page: Page::Summary,
            width: 1280.0,
            demo,
            dark: false,
            company: "Pembukuan lokal".into(),
            company_edit: String::new(),
            status,
            busy: false,
            date_edit: String::new(),
            confirm_close: false,
            locked: None,
            year: (if demo { 2026 } else { now.year() }).to_string(),
            filter: Filter::Year,
            month: Month(now.month()),
            period: None,
            report: None,
            accounts: vec![],
            journals: vec![],
            events: vec![],
            documents: vec![],
            document: None,
            review: Suggested::default(),
            editor: None,
            journal: None,
            reversing: false,
            reverse_date: today(),
            reverse_reason: String::new(),
            confirm_reverse: false,
            mobile_workspace_id: "biz-demo".into(),
            mobile_entity_id: "ENT-CONTOH".into(),
            mobile_passphrase: String::new(),
            mobile_preview: None,
            capture,
        };
        if app.ledger.is_some() {
            let result = app.refresh();
            if let Err(error) = result {
                app.error(error);
            }
            app.company_edit = app.company.clone();
        }
        app
    }

    pub fn theme(&self) -> Theme {
        style::theme(self.dark)
    }

    pub fn subscription(&self) -> Subscription<Message> {
        Subscription::batch([
            window::resize_events().map(|(_, size)| Message::Resized(size)),
            iced::event::listen_with(|event, status, _| {
                let iced::Event::Keyboard(keyboard::Event::KeyPressed { key, modifiers, .. }) =
                    event
                else {
                    return None;
                };
                use keyboard::key::Named::*;
                match key {
                    keyboard::Key::Named(F1) => Some(Message::Go(Page::Summary)),
                    keyboard::Key::Named(F2) => Some(Message::Go(Page::Documents)),
                    keyboard::Key::Named(F3) => Some(Message::Go(Page::Accounting)),
                    keyboard::Key::Named(F4) => Some(Message::Go(Page::Reports)),
                    keyboard::Key::Named(F5) => Some(Message::Go(Page::Audit)),
                    keyboard::Key::Named(F6) => Some(Message::Go(Page::Settings)),
                    keyboard::Key::Named(Tab) if status == iced::event::Status::Ignored => {
                        Some(Message::NextFocus(modifiers.shift()))
                    }
                    _ => None,
                }
            }),
        ])
    }

    fn backend(&mut self) -> Result<&mut Ledger> {
        self.ledger.as_mut().context("Database tidak tersedia")
    }

    fn read(&self) -> Result<&Ledger> {
        self.ledger.as_ref().context("Database tidak tersedia")
    }

    fn refresh(&mut self) -> Result<()> {
        let ledger = self.ledger.as_ref().context("Database tidak tersedia")?;
        self.company = ledger
            .setting("company")?
            .unwrap_or_else(|| "Pembukuan lokal".into());
        self.locked = ledger.setting("closed_through")?;
        self.accounts = ledger.accounts()?;
        self.journals = ledger.journals()?;
        self.documents = ledger.documents()?;
        self.events = ledger.audit_events()?;
        self.refresh_period()
    }

    fn refresh_period(&mut self) -> Result<()> {
        self.period = None;
        self.report = None;
        let year = self.year.parse().context("Isi tahun buku dengan 4 digit")?;
        let (month, count) = match self.filter {
            Filter::Year => (1, 12),
            Filter::Quarter => (((self.month.0 - 1) / 3) * 3 + 1, 3),
            Filter::Month => (self.month.0, 1),
        };
        let period = Period::months(year, month, count)?;
        self.report = Some(self.read()?.report(&period)?);
        self.period = Some(period);
        Ok(())
    }

    fn select_document(&mut self, id: i64) -> Result<()> {
        let document = self.read()?.document(id)?;
        self.review = document.suggested.clone();
        self.document = Some(document);
        Ok(())
    }

    pub fn update(&mut self, message: Message) -> Task<Message> {
        match self.apply(message) {
            Ok(task) => task,
            Err(error) => {
                self.error(error);
                Task::none()
            }
        }
    }

    fn error(&mut self, error: anyhow::Error) {
        self.status = Some((true, error.to_string()));
    }

    fn success(&mut self, text: impl Into<String>) {
        self.status = Some((false, text.into()));
    }

    fn apply(&mut self, message: Message) -> Result<Task<Message>> {
        match message {
            Message::Go(page) => {
                self.page = page;
                self.status = None;
            }
            Message::Resized(size) => self.width = size.width,
            Message::NextFocus(back) => {
                return Ok(if back {
                    iced::widget::operation::focus_previous()
                } else {
                    iced::widget::operation::focus_next()
                });
            }
            Message::Year(value) => {
                self.year = value;
                self.status = None;
                if self.year.len() == 4 {
                    self.refresh_period()?;
                } else {
                    self.period = None;
                    self.report = None;
                }
            }
            Message::Filter(filter) => {
                self.filter = filter;
                self.refresh_period()?;
            }
            Message::Month(month) => {
                self.month = month;
                self.refresh_period()?;
            }
            Message::OpenImport => {
                if self.busy {
                    return Ok(Task::none());
                }
                let models = crate::models()?;
                self.busy = true;
                self.status = None;
                return Ok(Task::perform(
                    async move {
                        let chosen = rfd::AsyncFileDialog::new()
                            .add_filter(
                                "Bukti transaksi",
                                &["xlsx", "docx", "pdf", "jpg", "jpeg", "png"],
                            )
                            .pick_file()
                            .await;
                        chosen
                            .map(|file| {
                                Ingested::read(file.path(), &models)
                                    .map(Arc::new)
                                    .map_err(|e| format!("{e:#}"))
                            })
                            .transpose()
                    },
                    Message::ImportResult,
                ));
            }
            Message::ImportResult(result) => {
                self.busy = false;
                if let Some(data) = result.map_err(anyhow::Error::msg)? {
                    let stored = self.backend()?.store_document(&data)?;
                    self.refresh()?;
                    self.select_document(stored.id)?;
                    self.page = Page::Documents;
                    self.success(if stored.duplicate {
                        "Bukti sudah ada. Salinan sebelumnya dibuka."
                    } else {
                        "Bukti tersimpan. Periksa hasil sebelum posting."
                    });
                }
            }
            Message::OpenDocument(id) => {
                self.select_document(id)?;
                self.page = Page::Documents;
                self.status = None;
            }
            Message::Vendor(value) => self.review.vendor = value,
            Message::Reference(value) => self.review.reference = value,
            Message::DocumentDate(value) => self.review.date = value,
            Message::DocumentTotal(value) => self.review.total = value,
            Message::ReviewDocument => {
                let id = self.document.as_ref().context("Pilih bukti")?.summary.id;
                let review = Review {
                    vendor: self.review.vendor.clone(),
                    reference: self.review.reference.clone(),
                    date: self.review.date.clone(),
                    amount: amount(&self.review.total)?,
                };
                self.backend()?.review_document(id, &review)?;
                self.select_document(id)?;
                self.refresh()?;
                self.success("Hasil verifikasi disimpan.");
            }
            Message::StartDocumentJournal => {
                let document = self.document.as_ref().context("Pilih bukti")?;
                ensure!(
                    document.summary.reviewed && document.summary.journal_id.is_none(),
                    "Verifikasi bukti terlebih dahulu"
                );
                let total = document.suggested.total.clone();
                self.editor = Some(Editor {
                    date: document.suggested.date.clone(),
                    note: format!(
                        "Bukti #{} · {}",
                        document.summary.id, document.suggested.reference
                    ),
                    document: Some(document.summary.id),
                    confirm: false,
                    lines: vec![
                        EntryLine {
                            debit: total.clone(),
                            ..Default::default()
                        },
                        EntryLine {
                            credit: total,
                            ..Default::default()
                        },
                    ],
                });
                self.page = Page::Accounting;
                self.status = None;
            }
            Message::NewJournal => {
                self.editor = Some(Editor::default());
                self.status = None;
            }
            Message::CancelJournal => {
                self.editor = None;
                self.status = None;
            }
            Message::OpenJournal(id) => {
                self.editor = None;
                self.journal = Some(id);
                self.reversing = false;
                self.confirm_reverse = false;
                self.reverse_reason.clear();
                self.reverse_date = today();
                self.page = Page::Accounting;
                self.status = None;
            }
            Message::JournalDate(value) => {
                let editor = self.edit()?;
                editor.date = value;
                editor.confirm = false;
            }
            Message::JournalNote(value) => {
                let editor = self.edit()?;
                editor.note = value;
                editor.confirm = false;
            }
            Message::JournalAccount(i, value) => self.line(i)?.account = Some(value),
            Message::JournalDebit(i, value) => self.line(i)?.debit = value,
            Message::JournalCredit(i, value) => self.line(i)?.credit = value,
            Message::AddLine => {
                let editor = self.edit()?;
                if editor.lines.len() < 100 {
                    editor.lines.push(EntryLine::default());
                    editor.confirm = false;
                }
            }
            Message::RemoveLine(i) => {
                let editor = self.edit()?;
                if editor.lines.len() > 2 && i < editor.lines.len() {
                    editor.lines.remove(i);
                    editor.confirm = false;
                }
            }
            Message::ConfirmPost => {
                let editor = self.edit()?;
                let draft = draft(editor)?;
                let (debit, credit) = totals(&draft.lines)?;
                ensure!(
                    debit == credit && debit > 0,
                    "Isi jurnal berimbang sebelum konfirmasi"
                );
                editor.confirm = true;
            }
            Message::SubmitPost => {
                let editor = self.editor.as_ref().context("Buka formulir jurnal")?;
                ensure!(editor.confirm, "Tinjau jurnal sebelum posting");
                let draft = draft(editor)?;
                let key = draft.document_id.map_or_else(
                    || {
                        format!(
                            "manual/{}",
                            chrono::Utc::now().timestamp_nanos_opt().unwrap_or_default()
                        )
                    },
                    |id| format!("document/{id}"),
                );
                let id = self.backend()?.post(&draft, &key)?;
                self.editor = None;
                self.journal = Some(id);
                self.refresh()?;
                if let Some(id) = draft.document_id {
                    self.select_document(id)?;
                }
                self.success(format!("Jurnal #{id} diposting."));
            }
            Message::ReverseDate(value) => {
                self.reverse_date = value;
                self.confirm_reverse = false;
            }
            Message::ReverseReason(value) => {
                self.reverse_reason = value;
                self.confirm_reverse = false;
            }
            Message::RequestReverse => {
                if self.reversing {
                    ensure!(
                        !self.reverse_reason.trim().is_empty(),
                        "Isi alasan pembalik"
                    );
                    self.confirm_reverse = true;
                } else {
                    self.reversing = true;
                }
            }
            Message::SubmitReverse => {
                let id = self.journal.context("Pilih jurnal")?;
                ensure!(
                    self.confirm_reverse,
                    "Tinjau tanggal dan alasan pembalik dahulu"
                );
                let (date, reason) = (self.reverse_date.clone(), self.reverse_reason.clone());
                let child = self.backend()?.reverse(id, &date, &reason)?;
                self.journal = Some(child);
                self.reversing = false;
                self.confirm_reverse = false;
                self.refresh()?;
                self.success(format!("Jurnal pembalik #{child} diposting."));
            }
            Message::Export(format) => {
                return Ok(save(
                    FileAction::Export,
                    format.name(),
                    &format!("laporan.{}", format.name()),
                ));
            }
            Message::ChooseBackup => {
                return Ok(save(FileAction::Backup, "db", "financeplus-cadangan.db"));
            }
            Message::ChooseRestore => {
                return Ok(Task::perform(
                    async {
                        rfd::AsyncFileDialog::new()
                            .add_filter("Cadangan FinancePlus", &["db"])
                            .pick_file()
                            .await
                            .map(|file| file.path().to_owned())
                    },
                    |path| Message::PathChosen(FileAction::Restore, path),
                ));
            }
            Message::ExportOriginal => {
                let document = self.document.as_ref().context("Pilih bukti")?;
                return Ok(save(
                    FileAction::Original(document.summary.id),
                    "",
                    &document.summary.name,
                ));
            }
            Message::PathChosen(_, None) => {}
            Message::PathChosen(action, Some(path)) => match action {
                FileAction::Original(id) => {
                    self.read()?.export_original(id, &path)?;
                    self.success("Bukti asli diekspor.");
                }
                FileAction::Export => {
                    reporting::export(
                        &path,
                        &self.company,
                        self.period.as_ref().context("Pilih periode")?,
                        self.report.as_ref().context("Laporan belum tersedia")?,
                    )?;
                    self.success("Laporan diekspor.");
                }
                FileAction::Backup => {
                    self.read()?.backup(&path)?;
                    self.success("Cadangan dibuat dan diperiksa.");
                }
                FileAction::Restore => {
                    let target = path.with_file_name(format!(
                        "financeplus-pulih-{}.db",
                        chrono::Utc::now().format("%Y%m%d-%H%M%S")
                    ));
                    self.ledger = Some(Ledger::restore_copy(&path, &target)?);
                    self.editor = None;
                    self.document = None;
                    self.journal = None;
                    self.refresh()?;
                    self.company_edit.clone_from(&self.company);
                    self.success(format!(
                        "Salinan pulih aktif untuk sesi ini. Lokasi {}.",
                        target.display()
                    ));
                }
                FileAction::MobileReference => {
                    let bytes = export_reference_fplus(
                        self.read()?,
                        self.mobile_workspace_id.trim(),
                        self.mobile_entity_id.trim(),
                        &self.mobile_passphrase,
                    )?;
                    std::fs::write(&path, bytes)?;
                    self.success("Paket referensi & snapshot .fplus diekspor.");
                }
                FileAction::MobileImport => {
                    let bytes = std::fs::read(&path)?;
                    let preview = preview_fplus_for_desktop(bytes, &self.mobile_passphrase)?;
                    self.mobile_workspace_id = preview.workspace_id.clone();
                    if let Some(ref eid) = preview.entity_id {
                        self.mobile_entity_id = eid.clone();
                    }
                    self.mobile_preview = Some(preview);
                    self.success("Paket .fplus terverifikasi. Tinjau sebelum menyetujui posting.");
                }
                FileAction::MobileAckExport => {
                    let preview = self
                        .mobile_preview
                        .take()
                        .context("Tidak ada paket .fplus yang ditinjau")?;
                    let report = import_fplus_and_approve(
                        self.backend()?,
                        &preview.workspace_id,
                        preview.entity_id.as_deref(),
                        &preview.raw_bytes,
                        &preview.passphrase,
                        true,
                    )?;
                    std::fs::write(&path, report.ack_package_bytes)?;
                    self.refresh()?;
                    self.success(format!(
                        "Impor selesai ({} diposting, {} duplikat, {} ditolak) dan ACK .fplus disimpan.",
                        report.posted_count, report.duplicate_count, report.rejected_count
                    ));
                }
            },
            Message::MobileWorkspaceId(v) => self.mobile_workspace_id = v,
            Message::MobileEntityId(v) => self.mobile_entity_id = v,
            Message::MobilePassphrase(v) => self.mobile_passphrase = v,
            Message::ExportMobileReference => {
                ensure!(
                    self.mobile_passphrase.chars().count() >= 6,
                    "Isi kata sandi paket .fplus minimal 6 karakter"
                );
                ensure!(
                    !self.mobile_workspace_id.trim().is_empty(),
                    "Isi Workspace ID mobile"
                );
                return Ok(save(
                    FileAction::MobileReference,
                    "fplus",
                    "referensi-financeplus.fplus",
                ));
            }
            Message::ImportMobileFplus => {
                ensure!(
                    self.mobile_passphrase.chars().count() >= 6,
                    "Isi kata sandi paket .fplus minimal 6 karakter"
                );
                return Ok(Task::perform(
                    async {
                        rfd::AsyncFileDialog::new()
                            .add_filter("Paket FinancePlus Mobile", &["fplus"])
                            .pick_file()
                            .await
                            .map(|file| file.path().to_owned())
                    },
                    |path| Message::PathChosen(FileAction::MobileImport, path),
                ));
            }
            Message::ApproveMobileFplus => {
                ensure!(
                    self.mobile_preview.is_some(),
                    "Pilih dan pratinjau paket .fplus terlebih dahulu"
                );
                return Ok(save(
                    FileAction::MobileAckExport,
                    "fplus",
                    "ack-snapshot-financeplus.fplus",
                ));
            }
            Message::CancelMobileFplus => {
                self.mobile_preview = None;
            }
            Message::Company(value) => self.company_edit = value,
            Message::SaveCompany => {
                let name = self.company_edit.clone();
                self.backend()?.name_company(&name)?;
                self.refresh()?;
                self.success("Nama entitas disimpan.");
            }
            Message::Closing(value) => {
                self.date_edit = value;
                self.confirm_close = false;
            }
            Message::ConfirmClose => {
                ensure!(!self.date_edit.is_empty(), "Isi tanggal akhir penguncian");
                self.confirm_close = true;
            }
            Message::SubmitClose => {
                ensure!(self.confirm_close, "Periksa tanggal penguncian dahulu");
                let date = self.date_edit.clone();
                self.backend()?.close_through(&date)?;
                self.confirm_close = false;
                self.refresh()?;
                self.success("Periode dikunci.");
            }
            Message::VerifyAudit => {
                self.read()?.verify_audit()?;
                self.success(format!(
                    "Rantai hash konsisten. {} entri diperiksa.",
                    self.events.len()
                ));
            }
            Message::SetDark(enabled) => self.dark = enabled,
            Message::CaptureNext(page) => {
                self.page = page;
                if page == Page::Documents
                    && let Some(id) = self.documents.first().map(|doc| doc.id)
                {
                    self.select_document(id)?;
                }
                return Ok(Task::perform(
                    async {
                        std::thread::sleep(Duration::from_millis(350));
                    },
                    move |_| page,
                )
                .then(|page| {
                    window::oldest().then(move |id| {
                        id.map_or(Task::done(Message::Captured(page, None)), |id| {
                            window::screenshot(id)
                                .map(move |shot| Message::Captured(page, Some(shot)))
                        })
                    })
                }));
            }
            Message::Captured(page, shot) => {
                let screenshot = shot.context("Jendela tidak tersedia")?;
                let folder = self
                    .capture
                    .as_ref()
                    .context("Direktori tangkapan tidak tersedia")?;
                image::save_buffer(
                    folder.join(format!("{}.png", page.file())),
                    screenshot.rgba.as_ref(),
                    screenshot.size.width,
                    screenshot.size.height,
                    image::ColorType::Rgba8,
                )?;
                let next = Page::ALL
                    .iter()
                    .position(|item| *item == page)
                    .and_then(|index| Page::ALL.get(index + 1));
                return Ok(next.map_or_else(iced::exit, |&page| delayed(page)));
            }
        }
        Ok(Task::none())
    }

    fn edit(&mut self) -> Result<&mut Editor> {
        self.editor.as_mut().context("Buka formulir jurnal")
    }

    fn line(&mut self, index: usize) -> Result<&mut EntryLine> {
        let editor = self.edit()?;
        editor.confirm = false;
        editor
            .lines
            .get_mut(index)
            .context("Baris jurnal tidak ditemukan")
    }
}

fn delayed(page: Page) -> Task<Message> {
    Task::perform(
        async {
            std::thread::sleep(Duration::from_millis(350));
        },
        move |_| Message::CaptureNext(page),
    )
}

fn save(action: FileAction, extension: &'static str, name: &str) -> Task<Message> {
    let dialog = rfd::AsyncFileDialog::new().set_file_name(name);
    let dialog = if extension.is_empty() {
        dialog
    } else {
        dialog.add_filter(extension, &[extension])
    };
    Task::perform(
        async move {
            dialog.save_file().await.map(|file| {
                let mut path = file.path().to_owned();
                if path.extension().is_none() && !extension.is_empty() {
                    path.set_extension(extension);
                }
                path
            })
        },
        move |path| Message::PathChosen(action, path),
    )
}

fn today() -> String {
    Local::now().date_naive().to_string()
}

fn amount(input: &str) -> Result<i64> {
    let input = input.trim();
    ensure!(
        input.bytes().all(|b| b.is_ascii_digit()),
        "Masukkan nominal rupiah bulat tanpa titik atau koma"
    );
    if input.is_empty() {
        return Ok(0);
    }
    input.parse().context("Nominal rupiah melewati batas")
}

fn draft(editor: &Editor) -> Result<Draft> {
    let lines = editor
        .lines
        .iter()
        .map(|line| {
            let account = line
                .account
                .as_ref()
                .context("Pilih akun untuk setiap baris")?;
            let code = account.split_once(" · ").context("Akun tidak valid")?.0;
            Ok(Line {
                code: code.into(),
                debit: amount(&line.debit)?,
                credit: amount(&line.credit)?,
            })
        })
        .collect::<Result<Vec<_>>>()?;
    Ok(Draft {
        date: editor.date.clone(),
        note: editor.note.clone(),
        document_id: editor.document,
        lines,
    })
}

fn totals(lines: &[Line]) -> Result<(i64, i64)> {
    lines.iter().try_fold((0_i64, 0_i64), |(a, b), line| {
        Ok((
            a.checked_add(line.debit)
                .context("Total debit melewati batas")?,
            b.checked_add(line.credit)
                .context("Total kredit melewati batas")?,
        ))
    })
}
