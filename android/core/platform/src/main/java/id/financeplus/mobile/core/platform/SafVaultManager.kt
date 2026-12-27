package id.financeplus.mobile.core.platform

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
import id.financeplus.mobile.core.bridge.FinanceRepository
import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom

sealed interface SafVaultInspection {
    data object Empty : SafVaultInspection
    data class Valid(val manifest: SafVaultManifest) : SafVaultInspection
    data class Invalid(val reason: String) : SafVaultInspection
}

data class SafSyncResult(
    val syncedWorkspaces: Int,
    val updatedAtEpochMs: Long,
)

data class SafRestoreResult(
    val restoredWorkspaces: Int,
    val activeWorkspaceId: String,
    val updatedAtEpochMs: Long,
)

object SafVaultManager {
    const val MANIFEST_FILE = "financeplus-manifest.json"
    const val VAULT_KEY_FILE = "financeplus-vault.key"
    private const val MIME_JSON = "application/json"
    private const val MIME_BIN = "application/octet-stream"
    private const val MIME_TEXT = "text/plain"

    fun hasPersistedReadWritePermission(context: Context, treeUri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == treeUri && perm.isReadPermission && perm.isWritePermission
        }

    fun resolveTreeDisplayName(context: Context, treeUri: Uri): String {
        val docUri = runCatching {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        }.getOrNull()
        if (docUri != null) {
            runCatching {
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        val segment = treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
        return segment?.takeIf { it.isNotBlank() } ?: "Folder SAF"
    }

    suspend fun inspectVault(context: Context, treeUri: Uri): SafVaultInspection = withContext(Dispatchers.IO) {
        val children = runCatching { listChildDocuments(context, treeUri) }.getOrElse { err ->
            return@withContext SafVaultInspection.Invalid(err.message ?: "Folder SAF tidak dapat dibaca.")
        }
        val manifestUri = children[MANIFEST_FILE] ?: return@withContext SafVaultInspection.Empty
        val raw = runCatching { readBytes(context, manifestUri).toString(Charsets.UTF_8) }.getOrElse {
            return@withContext SafVaultInspection.Invalid("Manifest folder SAF tidak dapat dibaca.")
        }
        val manifest = decodeSafManifest(raw)
            ?: return@withContext SafVaultInspection.Invalid("Format manifest folder SAF tidak valid atau versi tidak didukung.")
        if (manifest.workspaces.isEmpty()) {
            return@withContext SafVaultInspection.Invalid("Folder SAF tidak memuat ruang kerja yang dapat dipulihkan.")
        }
        if (!manifest.passphraseProtected && VAULT_KEY_FILE !in children) {
            return@withContext SafVaultInspection.Invalid("Berkas kunci brankas SAF tidak ditemukan.")
        }
        SafVaultInspection.Valid(manifest)
    }

    suspend fun syncVault(
        context: Context,
        treeUri: Uri,
        repo: FinanceRepository,
        prefs: UserPreferences,
        dirtyWorkspaceIds: Set<String>?,
        forceAll: Boolean,
        passphraseOverride: String? = null,
    ): SafSyncResult = withContext(Dispatchers.IO) {
        if (!hasPersistedReadWritePermission(context, treeUri)) {
            throw IllegalStateException("Izin akses folder SAF telah dicabut. Pilih ulang folder SAF.")
        }
        val existingChildren = listChildDocuments(context, treeUri).toMutableMap()
        val previousManifest = existingChildren[MANIFEST_FILE]?.let { uri ->
            runCatching { decodeSafManifest(readBytes(context, uri).toString(Charsets.UTF_8)) }.getOrNull()
        }
        val previousById = previousManifest?.workspaces?.associateBy { it.id }.orEmpty()

        val secret = if (prefs.safPassphraseProtected) {
            val resolved = passphraseOverride?.takeIf { it.length >= 6 }
                ?: KeystoreManager.getSafPassphrase(context)
                ?: throw IllegalStateException("Kata sandi folder SAF belum tersedia. Hubungkan ulang folder SAF.")
            deleteChildIfExists(context, existingChildren, VAULT_KEY_FILE)
            resolved
        } else {
            val existingKey = existingChildren[VAULT_KEY_FILE]?.let { uri ->
                runCatching { readBytes(context, uri).toString(Charsets.UTF_8).trim() }.getOrNull()
            }
            if (!existingKey.isNullOrBlank() && existingKey.length >= 32) {
                existingKey
            } else {
                val randomBytes = ByteArray(32)
                SecureRandom().nextBytes(randomBytes)
                val freshKey = randomBytes.joinToString("") { "%02x".format(it) }
                writeBytes(
                    context = context,
                    treeUri = treeUri,
                    existingChildren = existingChildren,
                    displayName = VAULT_KEY_FILE,
                    mimeType = MIME_TEXT,
                    bytes = freshKey.toByteArray(Charsets.UTF_8),
                )
                freshKey
            }
        }

        val candidates = prefs.workspaceDirectory.ifEmpty {
            prefs.knownWorkspaces.map { id ->
                KnownWorkspace(
                    id = id,
                    name = fallbackWorkspaceName(id),
                    mode = if (id.startsWith("perusahaan")) "business" else "personal",
                )
            }
        }.toMutableList()
        if (prefs.activeWorkspaceId.isNotBlank() && candidates.none { it.id == prefs.activeWorkspaceId }) {
            candidates.add(
                KnownWorkspace(
                    id = prefs.activeWorkspaceId,
                    name = fallbackWorkspaceName(prefs.activeWorkspaceId),
                    mode = prefs.activeWorkspaceMode,
                ),
            )
        }
        val targets = candidates.filter { repo.hasWorkspaceDb(it.id) }
        val nowMs = System.currentTimeMillis()
        val updatedRecords = mutableListOf<SafWorkspaceRecord>()

        for (ws in targets) {
            val existingRecord = previousById[ws.id]
            val canReuse = !forceAll &&
                dirtyWorkspaceIds != null &&
                ws.id !in dirtyWorkspaceIds &&
                existingRecord != null &&
                existingRecord.backupFile in existingChildren &&
                existingRecord.name == ws.name &&
                existingRecord.mode == ws.mode &&
                previousManifest?.passphraseProtected == prefs.safPassphraseProtected

            if (canReuse) {
                updatedRecords.add(existingRecord)
                continue
            }

            val safeId = ws.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val backupFileName = "workspace-$safeId-$nowMs.fplusbak"
            val tempFile = File(context.cacheDir, "saf-export-$safeId-$nowMs.fplusbak")
            try {
                repo.exportBackup(ws.id, secret, tempFile)
                val bytes = tempFile.readBytes()
                val sha256 = computeSha256Hex(bytes)
                writeBytes(
                    context = context,
                    treeUri = treeUri,
                    existingChildren = existingChildren,
                    displayName = backupFileName,
                    mimeType = MIME_BIN,
                    bytes = bytes,
                )
                updatedRecords.add(
                    SafWorkspaceRecord(
                        id = ws.id,
                        name = ws.name,
                        mode = ws.mode,
                        backupFile = backupFileName,
                        sha256 = sha256,
                    ),
                )
            } finally {
                tempFile.delete()
            }
        }

        val manifest = SafVaultManifest(
            schemaVersion = 1,
            updatedAtEpochMs = nowMs,
            passphraseProtected = prefs.safPassphraseProtected,
            activeWorkspaceId = prefs.activeWorkspaceId,
            workspaces = updatedRecords,
            preferences = SafPreferencesSnapshot.fromPrefs(prefs),
        )
        // Write manifest only after every new .fplusbak file has been flushed to SAF.
        writeBytes(
            context = context,
            treeUri = treeUri,
            existingChildren = existingChildren,
            displayName = MANIFEST_FILE,
            mimeType = MIME_JSON,
            bytes = encodeSafManifest(manifest).toByteArray(Charsets.UTF_8),
        )

        val staleFiles = findStaleBackupFileNames(existingChildren.keys, manifest)
        staleFiles.forEach { staleName ->
            deleteChildIfExists(context, existingChildren, staleName)
        }

        SafSyncResult(syncedWorkspaces = updatedRecords.size, updatedAtEpochMs = nowMs)
    }

    suspend fun restoreVault(
        context: Context,
        treeUri: Uri,
        repo: FinanceRepository,
        prefsRepo: AppPreferencesRepository,
        passphrase: String? = null,
    ): SafRestoreResult = withContext(Dispatchers.IO) {
        val inspection = inspectVault(context, treeUri)
        val manifest = when (inspection) {
            is SafVaultInspection.Valid -> inspection.manifest
            SafVaultInspection.Empty -> throw IllegalStateException("Folder SAF belum berisi data FinancePlus.")
            is SafVaultInspection.Invalid -> throw IllegalStateException(inspection.reason)
        }
        val children = listChildDocuments(context, treeUri)
        val secret = if (manifest.passphraseProtected) {
            passphrase?.takeIf { it.length >= 6 }
                ?: throw IllegalStateException("Masukkan kata sandi folder SAF (min. 6 karakter).")
        } else {
            val keyUri = children[VAULT_KEY_FILE]
                ?: throw IllegalStateException("Berkas kunci brankas SAF tidak ditemukan.")
            readBytes(context, keyUri).toString(Charsets.UTF_8).trim().takeIf { it.length >= 32 }
                ?: throw IllegalStateException("Berkas kunci brankas SAF tidak valid.")
        }

        val restoredWorkspaces = mutableListOf<KnownWorkspace>()
        for (record in manifest.workspaces) {
            val backupUri = children[record.backupFile]
                ?: throw IllegalStateException("Berkas cadangan '${record.backupFile}' tidak ditemukan di folder SAF.")
            val bytes = readBytes(context, backupUri)
            val actualSha = computeSha256Hex(bytes)
            if (!actualSha.equals(record.sha256, ignoreCase = true)) {
                throw IllegalStateException("Integritas berkas '${record.name}' rusak (SHA-256 tidak cocok).")
            }
            val safeId = record.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val tempFile = File(context.cacheDir, "saf-restore-$safeId.fplusbak")
            try {
                tempFile.writeBytes(bytes)
                val restoredId = repo.restoreBackup(secret, tempFile)
                val ws = repo.openExisting(restoredId)
                val wsMode = if (ws.mode == FfiWorkspaceMode.BUSINESS) "business" else "personal"
                restoredWorkspaces.add(KnownWorkspace(id = ws.id, name = ws.name, mode = wsMode))
            } finally {
                tempFile.delete()
            }
        }

        if (manifest.passphraseProtected) {
            KeystoreManager.saveSafPassphrase(context, secret)
        } else {
            KeystoreManager.clearSafPassphrase(context)
        }

        val targetActive = restoredWorkspaces.firstOrNull { it.id == manifest.activeWorkspaceId }
            ?: restoredWorkspaces.first()
        val snap = manifest.preferences
        prefsRepo.restoreFromSafSnapshot(
            activeWorkspaceId = targetActive.id,
            activeWorkspaceMode = targetActive.mode,
            workspaces = restoredWorkspaces,
            palette = runCatching { BrandPalette.valueOf(snap.palette) }.getOrDefault(BrandPalette.EMERALD),
            themeMode = runCatching { ThemeMode.valueOf(snap.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
            useDynamicColor = snap.useDynamicColor,
            hideBalances = snap.hideBalances,
            aiProcessingMode = runCatching { AiProcessingMode.valueOf(snap.aiProcessingMode) }
                .getOrDefault(AiProcessingMode.ON_DEVICE_ONLY),
            piiRedactionEnabled = snap.piiRedactionEnabled,
            receiptRetentionDays = snap.receiptRetentionDays,
            cloudEndpointUrl = snap.cloudEndpointUrl,
            showOpportunityCostNudges = snap.showOpportunityCostNudges,
        )
        prefsRepo.setSafFolder(
            uri = treeUri.toString(),
            label = resolveTreeDisplayName(context, treeUri),
            passphraseProtected = manifest.passphraseProtected,
        )
        prefsRepo.setSafLastSyncEpochMs(manifest.updatedAtEpochMs)

        SafRestoreResult(
            restoredWorkspaces = restoredWorkspaces.size,
            activeWorkspaceId = targetActive.id,
            updatedAtEpochMs = manifest.updatedAtEpochMs,
        )
    }

    private fun listChildDocuments(context: Context, treeUri: Uri): Map<String, Uri> {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val result = LinkedHashMap<String, Uri>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idIdx) ?: continue
                val name = cursor.getString(nameIdx) ?: continue
                result[name] = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            }
        }
        return result
    }

    private fun readBytes(context: Context, docUri: Uri): ByteArray {
        val stream = context.contentResolver.openInputStream(docUri)
            ?: throw IllegalStateException("Gagal membuka berkas SAF.")
        return stream.use { it.readBytes() }
    }

    private fun writeBytes(
        context: Context,
        treeUri: Uri,
        existingChildren: MutableMap<String, Uri>,
        displayName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Uri {
        val cr = context.contentResolver
        val existingUri = existingChildren[displayName]
        val targetUri = existingUri ?: run {
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
            DocumentsContract.createDocument(cr, rootDocUri, mimeType, displayName)
                ?: throw IllegalStateException("Gagal membuat berkas '$displayName' di folder SAF.")
        }
        val stream = runCatching { cr.openOutputStream(targetUri, "wt") }.getOrNull()
            ?: cr.openOutputStream(targetUri, "w")
            ?: throw IllegalStateException("Gagal menulis berkas '$displayName' ke folder SAF.")
        stream.use { out ->
            out.write(bytes)
            out.flush()
        }
        existingChildren[displayName] = targetUri
        return targetUri
    }

    private fun deleteChildIfExists(
        context: Context,
        existingChildren: MutableMap<String, Uri>,
        displayName: String,
    ) {
        val uri = existingChildren[displayName] ?: return
        val deleted = runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
        if (deleted) {
            existingChildren.remove(displayName)
        }
    }
}
