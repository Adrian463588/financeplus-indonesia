use crate::domain::{CoreError, CoreResult};
use argon2::{Algorithm, Argon2, Params, Version};
use chacha20poly1305::{
    ChaCha20Poly1305, KeyInit, Nonce,
    aead::{Aead, Payload},
};
use ed25519_dalek::{Signature, Signer, SigningKey, Verifier, VerifyingKey};
use rand_core::{OsRng, RngCore};
use sha2::{Digest, Sha256};
use zeroize::Zeroizing;

pub const SALT_LEN: usize = 16;
pub const NONCE_LEN: usize = 12;
pub const KEY_LEN: usize = 32;

pub fn sha256_hex(bytes: &[u8]) -> String {
    hex::encode(Sha256::digest(bytes))
}

pub fn random_bytes<const N: usize>() -> [u8; N] {
    let mut buf = [0_u8; N];
    OsRng.fill_bytes(&mut buf);
    buf
}

pub fn derive_key_argon2id(passphrase: &str, salt: &[u8]) -> CoreResult<Zeroizing<[u8; KEY_LEN]>> {
    if passphrase.trim().is_empty() {
        return Err(CoreError::Crypto(
            "Kata sandi enkripsi tidak boleh kosong".into(),
        ));
    }
    // Tuned for mobile + desktop responsiveness while preserving Argon2id memory-hardness (16 MiB, 2 iterations)
    let params = Params::new(16 * 1024, 2, 1, Some(KEY_LEN))
        .map_err(|e| CoreError::Crypto(format!("Parameter Argon2id tidak valid: {e}")))?;
    let argon2 = Argon2::new(Algorithm::Argon2id, Version::V0x13, params);
    let mut key = Zeroizing::new([0_u8; KEY_LEN]);
    argon2
        .hash_password_into(passphrase.as_bytes(), salt, key.as_mut())
        .map_err(|e| CoreError::Crypto(format!("Derivasi kunci gagal: {e}")))?;
    Ok(key)
}

pub fn encrypt_with_key(key: &[u8; KEY_LEN], plaintext: &[u8], aad: &[u8]) -> CoreResult<Vec<u8>> {
    let cipher = ChaCha20Poly1305::new(key.into());
    let nonce_bytes = random_bytes::<NONCE_LEN>();
    let nonce = Nonce::from_slice(&nonce_bytes);
    let ciphertext = cipher
        .encrypt(
            nonce,
            Payload {
                msg: plaintext,
                aad,
            },
        )
        .map_err(|_| CoreError::Crypto("Enkripsi AEAD gagal".into()))?;
    let mut out = Vec::with_capacity(NONCE_LEN + ciphertext.len());
    out.extend_from_slice(&nonce_bytes);
    out.extend_from_slice(&ciphertext);
    Ok(out)
}

pub fn decrypt_with_key(key: &[u8; KEY_LEN], blob: &[u8], aad: &[u8]) -> CoreResult<Vec<u8>> {
    if blob.len() < NONCE_LEN + 16 {
        return Err(CoreError::Crypto(
            "Data terenkripsi rusak atau terlalu pendek".into(),
        ));
    }
    let (nonce_bytes, ciphertext) = blob.split_at(NONCE_LEN);
    let cipher = ChaCha20Poly1305::new(key.into());
    let nonce = Nonce::from_slice(nonce_bytes);
    cipher
        .decrypt(
            nonce,
            Payload {
                msg: ciphertext,
                aad,
            },
        )
        .map_err(|_| CoreError::Crypto("Dekripsi gagal: kunci salah atau data berubah".into()))
}

pub fn encrypt_passphrase_envelope(
    magic: &[u8; 6],
    passphrase: &str,
    plaintext: &[u8],
) -> CoreResult<Vec<u8>> {
    let salt = random_bytes::<SALT_LEN>();
    let key = derive_key_argon2id(passphrase, &salt)?;
    let mut aad = Vec::with_capacity(magic.len() + SALT_LEN);
    aad.extend_from_slice(magic);
    aad.extend_from_slice(&salt);
    let encrypted = encrypt_with_key(&key, plaintext, &aad)?;
    let mut out = Vec::with_capacity(magic.len() + SALT_LEN + encrypted.len());
    out.extend_from_slice(magic);
    out.extend_from_slice(&salt);
    out.extend_from_slice(&encrypted);
    Ok(out)
}

pub fn decrypt_passphrase_envelope(
    magic: &[u8; 6],
    passphrase: &str,
    envelope: &[u8],
) -> CoreResult<Vec<u8>> {
    let header_len = magic.len() + SALT_LEN;
    if envelope.len() < header_len + NONCE_LEN + 16 {
        return Err(CoreError::Crypto(
            "Format kontainer terenkripsi tidak valid".into(),
        ));
    }
    if &envelope[..magic.len()] != magic {
        return Err(CoreError::Crypto("Header kontainer tidak dikenali".into()));
    }
    let salt = &envelope[magic.len()..header_len];
    let key = derive_key_argon2id(passphrase, salt)?;
    decrypt_with_key(&key, &envelope[header_len..], &envelope[..header_len])
}

pub fn generate_signing_keypair() -> (String, String) {
    let secret = random_bytes::<32>();
    let signing = SigningKey::from_bytes(&secret);
    let verifying = signing.verifying_key();
    (
        hex::encode(signing.to_bytes()),
        hex::encode(verifying.to_bytes()),
    )
}

pub fn sign_payload(secret_hex: &str, message: &[u8]) -> CoreResult<(String, String)> {
    let secret_vec = hex::decode(secret_hex)
        .map_err(|_| CoreError::Crypto("Kunci privat perangkat tidak valid".into()))?;
    let secret_arr: [u8; 32] = secret_vec
        .try_into()
        .map_err(|_| CoreError::Crypto("Panjang kunci Ed25519 harus 32 byte".into()))?;
    let signing = SigningKey::from_bytes(&secret_arr);
    let pubkey = hex::encode(signing.verifying_key().to_bytes());
    let sig: Signature = signing.sign(message);
    Ok((pubkey, hex::encode(sig.to_bytes())))
}

pub fn verify_signature(pubkey_hex: &str, message: &[u8], sig_hex: &str) -> CoreResult<()> {
    let pk_vec = hex::decode(pubkey_hex)
        .map_err(|_| CoreError::Crypto("Format public key tidak valid".into()))?;
    let pk_arr: [u8; 32] = pk_vec
        .try_into()
        .map_err(|_| CoreError::Crypto("Panjang public key Ed25519 tidak valid".into()))?;
    let verifying = VerifyingKey::from_bytes(&pk_arr)
        .map_err(|_| CoreError::Crypto("Public key Ed25519 rusak".into()))?;

    let sig_vec = hex::decode(sig_hex)
        .map_err(|_| CoreError::Crypto("Format tanda tangan tidak valid".into()))?;
    let sig_arr: [u8; 64] = sig_vec
        .try_into()
        .map_err(|_| CoreError::Crypto("Panjang tanda tangan Ed25519 tidak valid".into()))?;
    let sig = Signature::from_bytes(&sig_arr);

    verifying
        .verify(message, &sig)
        .map_err(|_| CoreError::Crypto("Tanda tangan Ed25519 paket tidak sah".into()))
}
