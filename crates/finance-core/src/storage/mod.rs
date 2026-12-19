mod backup;
mod business_repo;
mod enrichment_repo;
mod ledger_repo;
mod personal_repo;
mod receipt_repo;
mod schema;

pub use schema::default_reference_accounts;

use crate::domain::{CoreError, CoreResult};
use rusqlite::Connection;
use schema::{ensure_device_identity, init_connection, unwrap_signing_secret};
use std::path::{Path, PathBuf};

pub struct MobileStore {
    pub(crate) data_dir: PathBuf,
    pub(crate) db: Connection,
    pub(crate) master_key: [u8; 32],
}

impl MobileStore {
    pub fn open(data_dir: &Path, workspace_id: &str, master_key: [u8; 32]) -> CoreResult<Self> {
        if workspace_id.trim().is_empty()
            || workspace_id.contains(['/', '\\', '.', ':'])
            || workspace_id.len() > 64
        {
            return Err(CoreError::Validation("ID workspace tidak valid".into()));
        }
        let ws_dir = data_dir.join("workspaces").join(workspace_id);
        std::fs::create_dir_all(ws_dir.join("evidence"))?;
        let db_path = ws_dir.join("ledger.sqlite");
        let mut db = Connection::open(&db_path)?;
        init_connection(&mut db)?;
        ensure_device_identity(&db, &master_key)?;
        Ok(Self {
            data_dir: ws_dir,
            db,
            master_key,
        })
    }

    pub fn data_dir(&self) -> &Path {
        &self.data_dir
    }

    pub fn device_identity(&self) -> CoreResult<(String, String, String)> {
        let (device_id, stored_secret, pubkey_hex): (String, String, String) = self.db.query_row(
            "SELECT device_id, signing_secret_hex, signing_pubkey_hex FROM device_identity WHERE id=1",
            [],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )?;
        let secret_hex = unwrap_signing_secret(&self.master_key, &device_id, &stored_secret)?;
        Ok((device_id, secret_hex, pubkey_hex))
    }
}
