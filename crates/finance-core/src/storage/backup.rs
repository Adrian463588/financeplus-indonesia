use super::MobileStore;
use crate::crypto::{
    decrypt_passphrase_envelope, encrypt_passphrase_envelope, encrypt_with_key, sha256_hex,
};
use crate::domain::{CoreError, CoreResult};
use rusqlite::{Connection, params};
use std::collections::BTreeMap;
use std::path::Path;

const BACKUP_MAGIC: &[u8; 6] = b"FPBAK1";

impl MobileStore {
    pub fn export_encrypted_backup(
        &self,
        workspace_id: &str,
        passphrase: &str,
        dest_file: &Path,
    ) -> CoreResult<()> {
        self.get_workspace(workspace_id)?;
        let temp_dir = tempfile::tempdir()?;
        let sqlite_copy = temp_dir.path().join("backup.sqlite");
        self.db
            .backup("main", &sqlite_copy, None::<fn(rusqlite::backup::Progress)>)?;
        // Unwrap signing key inside temp snapshot before encrypting whole bundle in .fplusbak AEAD envelope
        let (_, sec_hex, _) = self.device_identity()?;
        {
            let temp_conn = Connection::open(&sqlite_copy)?;
            temp_conn.execute(
                "UPDATE device_identity SET signing_secret_hex=?1 WHERE id=1",
                params![sec_hex],
            )?;
        }
        let db_bytes = std::fs::read(&sqlite_copy)?;

        let ev_list = self.list_evidence(workspace_id)?;
        let mut ev_map = BTreeMap::new();
        for ev in ev_list {
            let (_, plain) = self.read_evidence_decrypted(workspace_id, &ev.id)?;
            ev_map.insert(ev.sha256, plain);
        }

        let payload = BackupBundle {
            version: 1,
            workspace_id: workspace_id.into(),
            sqlite_bytes: db_bytes,
            evidence_blobs: ev_map,
        };
        let json = serde_json::to_vec(&payload)?;
        let envelope = encrypt_passphrase_envelope(BACKUP_MAGIC, passphrase, &json)?;
        std::fs::write(dest_file, envelope)?;
        Ok(())
    }

    pub fn restore_encrypted_backup(
        data_dir: &Path,
        passphrase: &str,
        backup_file: &Path,
        new_master_key: [u8; 32],
    ) -> CoreResult<(Self, String)> {
        let envelope = std::fs::read(backup_file)?;
        let plain = decrypt_passphrase_envelope(BACKUP_MAGIC, passphrase, &envelope)?;
        let bundle: BackupBundle = serde_json::from_slice(&plain)?;
        if bundle.version != 1 {
            return Err(CoreError::Exchange("Versi cadangan tidak didukung".into()));
        }

        let ws_dir = data_dir.join("workspaces").join(&bundle.workspace_id);
        std::fs::create_dir_all(ws_dir.join("evidence"))?;
        let tmp = tempfile::NamedTempFile::new_in(&ws_dir)?;
        std::fs::write(tmp.path(), &bundle.sqlite_bytes)?;

        // Integrity check before swapping live DB
        let check_conn = Connection::open(tmp.path())?;
        let integrity: String =
            check_conn.query_row("PRAGMA integrity_check(1)", [], |r| r.get(0))?;
        if integrity != "ok" {
            return Err(CoreError::Crypto("Integritas SQLite cadangan gagal".into()));
        }
        drop(check_conn);

        let target_db = ws_dir.join("ledger.sqlite");
        if target_db.exists() {
            std::fs::remove_file(&target_db)?;
        }
        tmp.persist(&target_db)
            .map_err(|e| CoreError::Storage(e.error.to_string()))?;

        // Re-encrypt evidence blobs under the target device master key
        for (sha, blob) in &bundle.evidence_blobs {
            if sha256_hex(blob) != *sha {
                return Err(CoreError::Crypto(format!(
                    "Hash bukti {sha} tidak cocok saat pemulihan"
                )));
            }
            let aad = format!("{}:{sha}", bundle.workspace_id);
            let enc = encrypt_with_key(&new_master_key, blob, aad.as_bytes())?;
            std::fs::write(ws_dir.join("evidence").join(format!("{sha}.enc")), enc)?;
        }

        let store = Self::open(data_dir, &bundle.workspace_id, new_master_key)?;
        Ok((store, bundle.workspace_id))
    }
}

#[derive(serde::Serialize, serde::Deserialize)]
struct BackupBundle {
    version: u32,
    workspace_id: String,
    sqlite_bytes: Vec<u8>,
    evidence_blobs: BTreeMap<String, Vec<u8>>,
}
