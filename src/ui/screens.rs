use super::{App, Filter, Format, Message, Month, Page, amount, style::*};
use financeplus::{ledger::Report, reporting::rupiah};
use iced::{
    Alignment, Element, Length, Theme,
    widget::{
        Column, Row, Space, checkbox, column, container, image, pick_list, row, rule, scrollable,
        text,
    },
};

const FILL: Length = Length::Fill;

impl App {
    pub fn view(&self) -> Element<'_, Message> {
        let navigation = Page::ALL.into_iter().fold(
            column![
                strong("FinancePlus", 22),
                muted(if self.demo {
                    "Mode contoh"
                } else {
                    "Pembukuan lokal"
                }),
                Space::new().height(16)
            ]
            .spacing(6),
            |list, page| list.push(nav(page.label(), Message::Go(page), self.page == page)),
        );
        let sidebar = container(
            column![
                navigation,
                Space::new().height(FILL),
                muted(concat!("Windows · Offline · v", env!("CARGO_PKG_VERSION"))),
                muted("F1–F6 untuk berpindah menu")
            ]
            .spacing(6),
        )
        .width(if self.width < 1024.0 { 170 } else { 216 })
        .height(FILL)
        .padding([24, 16])
        .style(side);

        let page = if self.ledger.is_none() {
            column![
                strong("Database belum tersedia", 30),
                muted("Periksa izin folder data lokal, lalu buka kembali FinancePlus.")
            ]
            .spacing(12)
            .into()
        } else {
            match self.page {
                Page::Summary => self.summary(),
                Page::Documents => self.show_documents(),
                Page::Accounting => self.accounting(),
                Page::Reports => self.reports(),
                Page::Audit => self.audit(),
                Page::Settings => self.settings(),
            }
        };
        let context = row![
            muted(self.company.clone()).width(FILL),
            muted(if self.demo {
                "Data sintetis"
            } else {
                "Pratinjau edukasi"
            })
        ]
        .spacing(12);
        let mut body = column![context, rule::horizontal(1)].spacing(16);
        if let Some((is_error, msg)) = &self.status {
            body = body.push(info(msg.clone(), *is_error));
        }
        body = body.push(page);
        row![
            sidebar,
            scrollable(
                body.padding(if self.width < 1024.0 { 20 } else { 28 })
                    .width(FILL)
            )
            .width(FILL)
            .height(FILL)
        ]
        .height(FILL)
        .into()
    }

    fn period_inputs(&self) -> Row<'_, Message> {
        let months: Vec<_> = (1..=12).map(Month).collect();
        let year = field("Tahun buku", "YYYY", &self.year, Message::Year).width(100);
        let filter = column![
            muted("Rentang"),
            pick_list(Filter::ALL, Some(self.filter), Message::Filter)
                .padding(12)
                .width(136)
        ]
        .spacing(4);
        let mut controls = row![year, filter].spacing(12).align_y(Alignment::End);
        if self.filter != Filter::Year {
            controls = controls.push(
                column![
                    muted("Bulan acuan"),
                    pick_list(months, Some(self.month), Message::Month)
                        .padding(12)
                        .width(114)
                ]
                .spacing(4),
            );
        }
        if let Some(period) = &self.period {
            controls = controls.push(
                container(muted(format!("{} sampai {}", period.start, period.end))).padding(
                    iced::Padding {
                        bottom: 12.0,
                        ..Default::default()
                    },
                ),
            );
        }
        controls
    }

    fn summary(&self) -> Element<'_, Message> {
        let mut view = column![strong("Ringkasan keuangan", 30), self.period_inputs()].spacing(16);
        let Some(report) = &self.report else {
            return view
                .push(info(
                    "Masukkan tahun buku dengan 4 digit untuk melihat ringkasan.",
                    false,
                ))
                .into();
        };
        if report.journals == 0 {
            view = view.push(panel(
                column![
                    strong("Belum ada jurnal pada periode ini", 18),
                    muted("Saldo akhir tetap memuat transaksi yang diposting sebelum periode ini."),
                    action("Buka Akuntansi", Message::Go(Page::Accounting))
                ]
                .spacing(10),
            ));
        }
        let metrics = [
            ("Pendapatan", report.revenue, MINT),
            ("Laba periode", report.profit(), LAVENDER),
            ("Kas & bank per akhir periode", report.cash, OCEAN),
            ("Beban dan HPP", report.expense + report.cost, SAND),
        ];
        let tiles = metrics
            .into_iter()
            .map(|(label, value, color)| {
                tone(
                    column![muted(label), strong(rupiah(value), 23)].spacing(6),
                    color,
                )
                .into()
            })
            .collect::<Vec<Element<'_, Message>>>();
        if self.width >= 1160.0 {
            view = view.push(Row::with_children(tiles).spacing(12));
        } else {
            let mut tiles = tiles.into_iter();
            for _ in 0..2 {
                view = view.push(Row::with_children(tiles.by_ref().take(2)).spacing(12));
            }
        }
        let missing = self.documents.iter().filter(|doc| !doc.reviewed).count();
        let ready = self
            .documents
            .iter()
            .filter(|doc| doc.reviewed && doc.journal_id.is_none())
            .count();
        let workflow = panel(
            column![
                strong("Perlu ditinjau", 18),
                key_value("Menunggu verifikasi", missing.to_string()),
                key_value("Terverifikasi, belum diposting", ready.to_string()),
                action("Buka Dokumen", Message::Go(Page::Documents))
            ]
            .spacing(14),
        )
        .width(Length::FillPortion(2));
        let changes = panel(
            column![
                strong("Pendapatan & beban", 18),
                muted("Aktivitas jurnal di rentang terpilih"),
                bars(report),
                secondary("Buka Laporan", Message::Go(Page::Reports))
            ]
            .spacing(12),
        )
        .width(Length::FillPortion(3));
        view.push(row![changes, workflow].spacing(12)).into()
    }

    fn show_documents(&self) -> Element<'_, Message> {
        let import = if self.busy {
            info("Memilih atau membaca bukti …", false)
        } else {
            action("Impor bukti", Message::OpenImport).into()
        };
        let heading = section_head("Dokumen", import);
        let mut queue = column![strong("Antrean bukti", 17)].spacing(8);
        if self.documents.is_empty() {
            queue = queue.push(muted(
                "Belum ada bukti. Mulai dengan mengimpor XLSX, DOCX, PDF, JPG, atau PNG.",
            ));
        }
        for document in self.documents.iter().take(100) {
            let state = if document.journal_id.is_some() {
                "Diposting"
            } else if document.reviewed {
                "Terverifikasi"
            } else {
                "Perlu verifikasi"
            };
            queue = queue
                .push(
                    secondary(
                        format!("#{} · {}", document.id, short(&document.name, 29)),
                        Message::OpenDocument(document.id),
                    )
                    .width(FILL),
                )
                .push(muted(format!("{} · {state}", document.kind)));
        }
        if self.documents.len() > 100 {
            queue = queue.push(muted("Menampilkan 100 impor terbaru."));
        }
        let Some(doc) = &self.document else {
            return column![heading, panel(queue)].spacing(14).into();
        };
        let mut source = column![
            strong(short(&doc.summary.name, 58), 17),
            muted(doc.summary.kind.clone())
        ]
        .spacing(8);
        if let Some(bytes) = &doc.preview {
            source = source
                .push(
                    image(image::Handle::from_bytes(bytes.clone()))
                        .width(FILL)
                        .height(190),
                )
                .push(muted("Pratinjau halaman pertama"));
        }
        let extracted = if doc.text.trim().is_empty() {
            "Teks belum terbaca. Periksa bukti asli dan isi kolom verifikasi.".into()
        } else {
            doc.text.clone()
        };
        source = source
            .push(strong("Teks terbaca", 15))
            .push(container(scrollable(text(extracted).size(13)).height(160)).padding(8))
            .push(secondary("Simpan salinan asli", Message::ExportOriginal))
            .push(muted(format!("SHA-256 {}…", &doc.sha256[..16])));
        let mut review = column![strong("Verifikasi bukti", 17)].spacing(8);
        if let Some(id) = doc.summary.journal_id {
            review = review
                .push(key_value("Pemasok", doc.suggested.vendor.clone()))
                .push(key_value("Nomor bukti", doc.suggested.reference.clone()))
                .push(key_value("Tanggal", doc.suggested.date.clone()))
                .push(key_value("Total (Rp)", doc.suggested.total.clone()))
                .push(action(
                    format!("Buka jurnal #{id}"),
                    Message::OpenJournal(id),
                ));
        } else {
            review = review
                .push(field(
                    "Pemasok",
                    "Nama pada dokumen",
                    &self.review.vendor,
                    Message::Vendor,
                ))
                .push(field(
                    "Nomor bukti",
                    "Contoh INV-001",
                    &self.review.reference,
                    Message::Reference,
                ))
                .push(field(
                    "Tanggal transaksi",
                    "YYYY-MM-DD",
                    &self.review.date,
                    Message::DocumentDate,
                ))
                .push(field(
                    "Total rupiah",
                    "125000",
                    &self.review.total,
                    Message::DocumentTotal,
                ))
                .push(action("Simpan verifikasi", Message::ReviewDocument));
            if doc.summary.reviewed {
                review = review.push(secondary(
                    "Buat jurnal dari bukti",
                    Message::StartDocumentJournal,
                ));
            }
        }
        let main: Element<'_, Message> = if self.width >= 1160.0 {
            row![
                panel(queue).width(Length::FillPortion(2)),
                panel(source).width(Length::FillPortion(3)),
                panel(review).width(Length::FillPortion(3))
            ]
            .spacing(12)
            .into()
        } else {
            column![panel(queue), row![panel(source), panel(review)].spacing(12)]
                .spacing(12)
                .into()
        };
        column![
            heading,
            muted(
                "XLSX dan DOCX dibaca langsung. PDF, JPG dan PNG dipindai lokal. Batas file 16 MB."
            ),
            main
        ]
        .spacing(14)
        .into()
    }

    fn accounting(&self) -> Element<'_, Message> {
        let header = section_head(
            "Akuntansi",
            action("Jurnal baru", Message::NewJournal).into(),
        );
        let mut page = column![header].spacing(14);
        if let Some(editor) = &self.editor {
            let mut form = column![
                strong("Jurnal umum", 19),
                row![
                    field("Tanggal", "YYYY-MM-DD", &editor.date, Message::JournalDate).width(160),
                    field(
                        "Keterangan",
                        "Keperluan transaksi",
                        &editor.note,
                        Message::JournalNote
                    )
                    .width(FILL)
                ]
                .spacing(12)
            ]
            .spacing(10);
            if let Some(id) = editor.document {
                form = form.push(muted(format!("Bukti transaksi #{id}")));
            }
            let account_names: Vec<_> = self
                .accounts
                .iter()
                .map(|a| format!("{} · {}", a.code, a.name))
                .collect();
            form = form.push(
                row![
                    muted("Akun").width(Length::FillPortion(3)),
                    muted("Debit (Rp)").width(FILL),
                    muted("Kredit (Rp)").width(FILL),
                    Space::new().width(84)
                ]
                .spacing(12),
            );
            let mut debit = 0_i128;
            let mut credit = 0_i128;
            for (index, line) in editor.lines.iter().enumerate() {
                debit += i128::from(amount(&line.debit).unwrap_or_default());
                credit += i128::from(amount(&line.credit).unwrap_or_default());
                let remove: Element<'_, Message> = if editor.lines.len() > 2 {
                    secondary("Hapus", Message::RemoveLine(index))
                        .width(84)
                        .into()
                } else {
                    Space::new().width(84).into()
                };
                form = form.push(
                    row![
                        pick_list(account_names.clone(), line.account.clone(), move |value| {
                            Message::JournalAccount(index, value)
                        })
                        .placeholder("Pilih akun")
                        .padding(12)
                        .width(Length::FillPortion(3)),
                        iced::widget::text_input("0", &line.debit)
                            .on_input(move |val| Message::JournalDebit(index, val))
                            .padding(12)
                            .width(FILL),
                        iced::widget::text_input("0", &line.credit)
                            .on_input(move |val| Message::JournalCredit(index, val))
                            .padding(12)
                            .width(FILL),
                        remove
                    ]
                    .spacing(12)
                    .align_y(Alignment::Center),
                );
            }
            form = form
                .push(key_value("Total debit", rupiah(debit)))
                .push(key_value("Total kredit", rupiah(credit)))
                .push(muted(if debit == credit && debit > 0 {
                    "Jurnal berimbang.".into()
                } else {
                    format!("Selisih {}", rupiah(debit - credit))
                }));
            if editor.confirm {
                form = form
                    .push(info(
                        format!(
                            "Posting tanggal {} sebesar {}. Koreksi memakai jurnal pembalik.",
                            editor.date,
                            rupiah(debit)
                        ),
                        false,
                    ))
                    .push(
                        row![
                            secondary("Batal draf", Message::CancelJournal),
                            action("Posting jurnal", Message::SubmitPost)
                        ]
                        .spacing(8),
                    );
            } else {
                form = form.push(
                    row![
                        secondary("Tambah baris", Message::AddLine),
                        secondary("Batal draf", Message::CancelJournal),
                        action("Tinjau posting", Message::ConfirmPost)
                    ]
                    .spacing(8),
                );
            }
            return page.push(panel(form)).into();
        }
        if let Some(id) = self.journal
            && let Some(journal) = self.journals.iter().find(|j| j.id == id)
        {
            let mut details = column![
                strong(format!("Jurnal #{id}"), 19),
                muted(journal.draft.date.clone()),
                text(&journal.draft.note)
            ]
            .spacing(10);
            for line in &journal.draft.lines {
                let label = self
                    .accounts
                    .iter()
                    .find(|item| item.code == line.code)
                    .map_or(line.code.as_str(), |a| a.name.as_str());
                details = details.push(key_value(
                    label,
                    if line.debit > 0 {
                        format!("Debit {}", rupiah(line.debit.into()))
                    } else {
                        format!("Kredit {}", rupiah(line.credit.into()))
                    },
                ));
            }
            if let Some(doc) = journal.draft.document_id {
                details = details.push(secondary(
                    format!("Lihat bukti #{doc}"),
                    Message::OpenDocument(doc),
                ));
            }
            if let Some(original) = journal.reversal_of {
                details = details.push(secondary(
                    format!("Lihat jurnal awal #{original}"),
                    Message::OpenJournal(original),
                ));
            } else if self.journals.iter().any(|j| j.reversal_of == Some(id)) {
                details = details.push(muted("Jurnal sudah dibalik."));
            } else if self.reversing {
                details = details.push(
                    row![
                        field(
                            "Tanggal pembalik",
                            "YYYY-MM-DD",
                            &self.reverse_date,
                            Message::ReverseDate
                        )
                        .width(160),
                        field(
                            "Alasan",
                            "Sebab koreksi",
                            &self.reverse_reason,
                            Message::ReverseReason
                        )
                        .width(FILL)
                    ]
                    .spacing(12),
                );
                if self.confirm_reverse {
                    details = details
                        .push(info(
                            format!(
                                "Konfirmasi pembalik jurnal #{id} pada {}.",
                                self.reverse_date
                            ),
                            false,
                        ))
                        .push(action("Posting pembalik", Message::SubmitReverse));
                } else {
                    details = details.push(action("Tinjau pembalik", Message::RequestReverse));
                }
            } else {
                details = details.push(secondary("Buat jurnal pembalik", Message::RequestReverse));
            }
            page = page.push(panel(details));
        }
        let mut list = column![strong("Jurnal terposting", 18), rule::horizontal(1)].spacing(8);
        if self.journals.is_empty() {
            list = list.push(muted(
                "Belum ada jurnal. Pilih Jurnal baru atau verifikasi bukti di Dokumen.",
            ));
        }
        for journal in self.journals.iter().take(100) {
            let total: i128 = journal
                .draft
                .lines
                .iter()
                .map(|line| i128::from(line.debit))
                .sum();
            list = list.push(
                row![
                    muted(journal.draft.date.clone()).width(100),
                    secondary(
                        format!("#{} · {}", journal.id, short(&journal.draft.note, 47)),
                        Message::OpenJournal(journal.id)
                    )
                    .width(FILL),
                    text(rupiah(total))
                        .size(14)
                        .width(155)
                        .align_x(Alignment::End)
                ]
                .spacing(8)
                .align_y(Alignment::Center),
            );
        }
        if self.journals.len() > 100 {
            list = list.push(muted("Menampilkan 100 jurnal terbaru."));
        }
        page.push(panel(list)).into()
    }

    fn reports(&self) -> Element<'_, Message> {
        let mut view = column![strong("Laporan", 30), self.period_inputs()].spacing(16);
        let Some(report) = &self.report else {
            return view
                .push(muted("Pilih tahun buku untuk melihat laporan."))
                .into();
        };
        let actions = row![
            secondary("Ekspor CSV", Message::Export(Format::Csv)),
            secondary("Ekspor XLSX", Message::Export(Format::Xlsx)),
            action("Ekspor PDF", Message::Export(Format::Pdf))
        ]
        .spacing(8);
        view = view.push(actions);
        let position = panel(
            column![
                strong("Posisi keuangan", 18),
                key_value("Aset", rupiah(report.assets)),
                key_value("Liabilitas", rupiah(report.liabilities)),
                key_value("Ekuitas termasuk laba", rupiah(report.equity)),
                key_value("Kas & bank", rupiah(report.cash))
            ]
            .spacing(8),
        );
        let performance = panel(
            column![
                strong("Laba rugi", 18),
                key_value("Pendapatan", rupiah(report.revenue)),
                key_value("Harga pokok penjualan", rupiah(report.cost)),
                key_value("Beban operasional", rupiah(report.expense)),
                key_value("Laba periode", rupiah(report.profit()))
            ]
            .spacing(8),
        );
        let mut table = column![
            strong("Neraca saldo", 18),
            muted("Aktivitas dalam periode dan saldo bersih pada akhir periode."),
            report_row(
                "Akun",
                "Debit periode",
                "Kredit periode",
                "Saldo debit bersih"
            ),
            rule::horizontal(1)
        ]
        .spacing(8);
        for balance in &report.rows {
            let amount = |value: i128| {
                if value == 0 {
                    "—".into()
                } else {
                    rupiah(value)
                }
            };
            table = table.push(report_row(
                &format!("{} · {}", balance.account.code, balance.account.name),
                &amount(balance.debit),
                &amount(balance.credit),
                &amount(balance.ending),
            ));
        }
        view.push(row![position, performance].spacing(12))
            .push(panel(table))
            .into()
    }

    fn audit(&self) -> Element<'_, Message> {
        let mut log = column![
            strong("Aktivitas pembukuan", 19),
            muted("Jejak lokal mencatat impor, verifikasi, posting, koreksi dan penguncian."),
            rule::horizontal(1)
        ]
        .spacing(12);
        if self.events.is_empty() {
            log = log.push(muted(
                "Aktivitas pertama akan muncul setelah perubahan tersimpan.",
            ));
        }
        for event in self.events.iter().rev().take(100) {
            let day = event.occurred_at.get(..10).unwrap_or(&event.occurred_at);
            let label = match event.action.as_str() {
                "jurnal.posting" => "Posting jurnal",
                "jurnal.balik" => "Posting pembalik",
                "bukti.impor" => "Impor bukti",
                "bukti.verifikasi" => "Verifikasi bukti",
                "periode.tutup" => "Kunci periode",
                "entitas.nama" => "Nama entitas",
                other => other,
            };
            log = log.push(
                row![
                    muted(format!("#{} · {day}", event.seq)).width(132),
                    column![strong(label, 14), muted(short(&event.payload, 96))]
                        .spacing(3)
                        .width(FILL),
                    muted(format!("{}…", &event.hash[..12])).width(120)
                ]
                .spacing(12),
            );
        }
        if self.events.len() > 100 {
            log = log.push(muted(
                "Menampilkan 100 aktivitas terbaru. Verifikasi mencakup semua entri.",
            ));
        }
        column![
            section_head(
                "Audit",
                action("Periksa rantai hash", Message::VerifyAudit).into()
            ),
            panel(log)
        ]
        .spacing(16)
        .into()
    }

    fn settings(&self) -> Element<'_, Message> {
        let mut company = column![
            strong("Entitas & tampilan", 18),
            field(
                "Nama entitas",
                "Nama pembukuan",
                &self.company_edit,
                Message::Company
            )
            .width(FILL),
            action("Simpan nama", Message::SaveCompany),
            checkbox(self.dark)
                .label("Tema gelap")
                .on_toggle(Message::SetDark)
        ]
        .spacing(12);
        if self.demo {
            company = company.push(muted(
                "Perubahan dalam mode contoh hanya berlaku untuk sesi ini.",
            ));
        }
        let mut closing = column![
            strong("Kunci periode", 18),
            muted(self.locked.as_ref().map_or_else(
                || "Belum ada periode terkunci.".into(),
                |day| format!("Terkunci sampai {day}.")
            )),
            field(
                "Tanggal akhir",
                "YYYY-MM-DD",
                &self.date_edit,
                Message::Closing
            )
            .width(200)
        ]
        .spacing(12);
        closing = if self.confirm_close {
            closing
                .push(info(
                    format!("Jurnal bertanggal sampai {} akan ditolak.", self.date_edit),
                    false,
                ))
                .push(action("Kunci sampai tanggal ini", Message::SubmitClose))
        } else {
            closing.push(secondary("Tinjau penguncian", Message::ConfirmClose))
        };
        let backups = panel(column![strong("Cadangan lokal", 18),
            muted("Simpan cadangan database dan bukti dalam satu file. Pemulihan memeriksa isi sebelum membuat salinan."),
            row![action("Buat cadangan", Message::ChooseBackup), secondary("Pulihkan ke salinan", Message::ChooseRestore)].spacing(8),
            muted("Cadangan memuat isi dokumen. Simpan di penyimpanan yang aksesnya Anda kendalikan.")
        ].spacing(12));
        let mut mobile_exchange = column![
            strong("Pertukaran Mobile (.fplus)", 18),
            muted("Ekspor referensi entitas/COA ke Android atau tinjau paket capture .fplus dari Android sebelum diposting ke buku besar desktop."),
            row![
                field("Workspace ID", "biz-demo", &self.mobile_workspace_id, Message::MobileWorkspaceId).width(FILL),
                field("Entity ID", "ENT-CONTOH", &self.mobile_entity_id, Message::MobileEntityId).width(FILL),
                field("Kata sandi .fplus", "Min 6 karakter", &self.mobile_passphrase, Message::MobilePassphrase).width(FILL)
            ].spacing(12),
            row![
                secondary("Ekspor Referensi (.fplus)", Message::ExportMobileReference),
                action("Impor & Tinjau (.fplus)", Message::ImportMobileFplus)
            ].spacing(8)
        ].spacing(12);
        if let Some(preview) = &self.mobile_preview {
            let mut preview_col = column![
                strong(
                    format!(
                        "Pratinjau paket {} ({} entri)",
                        preview.package_id, preview.event_count
                    ),
                    15
                ),
                muted(format!(
                    "Workspace: {} • Entitas: {}",
                    preview.workspace_id,
                    preview.entity_id.as_deref().unwrap_or("-")
                ))
            ]
            .spacing(6);
            for line in &preview.summary_lines {
                preview_col = preview_col.push(muted(line.clone()));
            }
            preview_col = preview_col.push(
                row![
                    action(
                        "Setujui, Posting & Simpan ACK (.fplus)",
                        Message::ApproveMobileFplus
                    ),
                    secondary("Batalkan Pratinjau", Message::CancelMobileFplus)
                ]
                .spacing(8),
            );
            mobile_exchange = mobile_exchange.push(preview_col);
        }
        column![
            strong("Pengaturan", 30),
            row![panel(company), panel(closing)].spacing(12),
            backups,
            panel(mobile_exchange)
        ]
        .spacing(16)
        .into()
    }
}

fn short(label: &str, limit: usize) -> String {
    let mut chars = label.chars();
    let mut value: String = chars.by_ref().take(limit).collect();
    if chars.next().is_some() {
        value.push('…');
    }
    value
}

fn section_head<'a>(label: &'static str, action: Element<'a, Message>) -> Row<'a, Message> {
    row![strong(label, 30).width(FILL), action]
        .spacing(12)
        .align_y(Alignment::Center)
}

fn key_value<'a>(label: &str, value: String) -> Row<'a, Message> {
    row![
        text(label.to_owned()).size(14).width(FILL),
        strong(value, 14)
    ]
    .spacing(8)
}

fn report_row<'a>(name: &str, debit: &str, credit: &str, balance: &str) -> Row<'a, Message> {
    let value = |text_value: &str| {
        text(text_value.to_owned())
            .size(13)
            .width(FILL)
            .align_x(Alignment::End)
    };
    row![
        text(name.to_owned()).size(13).width(Length::FillPortion(2)),
        value(debit),
        value(credit),
        value(balance)
    ]
    .spacing(8)
}

fn bars(report: &Report) -> Column<'static, Message> {
    let amounts = [
        ("Pendapatan", report.revenue),
        ("Harga pokok penjualan", report.cost),
        ("Beban operasional", report.expense),
    ];
    let max = amounts
        .iter()
        .map(|(_, value)| value.unsigned_abs())
        .max()
        .unwrap_or(0)
        .max(1) as f64;
    amounts
        .into_iter()
        .fold(column![].spacing(12), |chart, (label, amount)| {
            let filled = ((amount.unsigned_abs() as f64 / max) * 100.0).round() as u16;
            let mut track = row![].height(8);
            if filled > 0 {
                track = track.push(
                    container(Space::new().height(8))
                        .width(Length::FillPortion(filled))
                        .style(|theme: &Theme| container::Style {
                            background: Some(theme.palette().primary.into()),
                            border: iced::Border::default().rounded(4),
                            ..Default::default()
                        }),
                );
            }
            if filled < 100 {
                track = track.push(
                    container(Space::new().height(8))
                        .width(Length::FillPortion(100 - filled))
                        .style(|_| container::Style {
                            background: Some(BORDER.into()),
                            border: iced::Border::default().rounded(4),
                            ..Default::default()
                        }),
                );
            }
            chart.push(column![key_value(label, rupiah(amount)), track].spacing(5))
        })
}
