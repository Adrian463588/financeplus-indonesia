#![cfg_attr(all(windows, not(debug_assertions)), windows_subsystem = "windows")]

mod ui;

use anyhow::{Context, Result, bail};
use financeplus::{demo, documents::Ingested, ledger::Ledger};
use std::{ffi::OsString, path::PathBuf};

fn main() -> iced::Result {
    iced::application(boot, ui::App::update, ui::App::view)
        .title(ui::title)
        .default_font(iced::Font::with_name("Segoe UI"))
        .window(iced::window::Settings {
            size: iced::Size::new(1280.0, 800.0),
            min_size: Some(iced::Size::new(920.0, 600.0)),
            ..Default::default()
        })
        .theme(ui::App::theme)
        .subscription(ui::App::subscription)
        .run()
}

fn boot() -> (ui::App, iced::Task<ui::Message>) {
    match options(std::env::args_os().skip(1)) {
        Ok((demo, capture, width)) => ui::App::start(demo, capture, width),
        Err(error) => (ui::App::fatal(error.to_string()), iced::Task::none()),
    }
}

fn options(
    mut args: impl Iterator<Item = OsString>,
) -> Result<(bool, Option<PathBuf>, Option<f32>)> {
    match args.next().as_deref().and_then(|arg| arg.to_str()) {
        None => Ok((false, None, None)),
        Some("--demo") if args.next().is_none() => Ok((true, None, None)),
        Some("--capture-demo") => {
            let path = PathBuf::from(args.next().context("Tentukan direktori tangkapan")?);
            std::fs::create_dir_all(&path)?;
            let width = args
                .next()
                .map(|value| value.to_string_lossy().parse::<f32>())
                .transpose()?;
            Ok((true, Some(path), width))
        }
        _ => bail!("Opsi startup tidak dikenali"),
    }
}

pub fn open(demo_mode: bool) -> Result<Ledger> {
    if demo_mode {
        let mut ledger = Ledger::memory()?;
        demo::seed(&mut ledger)?;
        if let Ok(root) = models() {
            let example = root
                .parent()
                .context("Lokasi aplikasi tidak ditemukan")?
                .join("templates")
                .join("contoh-bukti.xlsx");
            if example.is_file() {
                let evidence = Ingested::read(&example, &root)?;
                ledger.store_document(&evidence)?;
            }
        }
        return Ok(ledger);
    }
    let directory =
        PathBuf::from(std::env::var_os("LOCALAPPDATA").context("LOCALAPPDATA tidak tersedia")?)
            .join("FinancePlus Indonesia");
    std::fs::create_dir_all(&directory).context("Tidak bisa membuat direktori data lokal")?;
    Ledger::open(&directory.join("financeplus.db")).context("Tidak bisa membuka database lokal")
}

pub fn models() -> Result<PathBuf> {
    let exe = std::env::current_exe()?;
    Ok(exe
        .parent()
        .context("Lokasi aplikasi tidak ditemukan")?
        .join("models"))
}
