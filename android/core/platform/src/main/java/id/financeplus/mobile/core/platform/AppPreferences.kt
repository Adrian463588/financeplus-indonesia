package id.financeplus.mobile.core.platform

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private val Context.dataStore by preferencesDataStore(name = "financeplus_ui_prefs")

data class KnownWorkspace(
    val id: String,
    val name: String,
    val mode: String,
)

fun workspaceModeLabel(mode: String): String =
    if (mode == "business") "Perusahaan" else "Pribadi"

fun fallbackWorkspaceName(workspaceId: String): String = when {
    workspaceId.startsWith("perusahaan") -> "Operasional Perusahaan"
    workspaceId.startsWith("pribadi") -> "Keuangan Pribadi"
    else -> workspaceId
}

fun encodeWorkspaceDirectory(entries: List<KnownWorkspace>): String =
    entries.joinToString("\n") { entry ->
        val enc = { s: String -> URLEncoder.encode(s, StandardCharsets.UTF_8.name()) }
        "${enc(entry.id)}|${enc(entry.name)}|${enc(entry.mode)}"
    }

fun decodeWorkspaceDirectory(rawMeta: String?, legacyCsv: String?): List<KnownWorkspace> {
    val dec = { s: String -> URLDecoder.decode(s, StandardCharsets.UTF_8.name()) }
    val parsed = rawMeta
        ?.lineSequence()
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.mapNotNull { line ->
            val parts = line.split("|", limit = 3)
            if (parts.size != 3) null
            else runCatching {
                KnownWorkspace(
                    id = dec(parts[0]),
                    name = dec(parts[1]),
                    mode = dec(parts[2]),
                )
            }.getOrNull()
        }
        ?.filter { it.id.isNotBlank() }
        ?.toMutableList()
        ?: mutableListOf()

    val knownIds = parsed.mapTo(mutableSetOf()) { it.id }
    legacyCsv
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() && knownIds.add(it) }
        ?.forEach { legacyId ->
            val mode = if (legacyId.startsWith("perusahaan")) "business" else "personal"
            parsed.add(KnownWorkspace(legacyId, fallbackWorkspaceName(legacyId), mode))
        }
    return parsed
}

fun upsertWorkspaceEntry(directory: List<KnownWorkspace>, entry: KnownWorkspace): List<KnownWorkspace> {
    var replaced = false
    val next = directory.map { existing ->
        if (existing.id == entry.id) {
            replaced = true
            entry
        } else {
            existing
        }
    }
    return if (replaced) next else next + entry
}

fun removeWorkspaceEntry(directory: List<KnownWorkspace>, workspaceId: String): List<KnownWorkspace> =
    directory.filterNot { it.id == workspaceId }

enum class AiProcessingMode {
    ON_DEVICE_ONLY,
    HYBRID_CLOUD_OPT_IN,
}

data class UserPreferences(
    val activeWorkspaceId: String = "",
    val activeWorkspaceMode: String = "personal",
    val knownWorkspaces: List<String> = emptyList(),
    val workspaceDirectory: List<KnownWorkspace> = emptyList(),
    val palette: BrandPalette = BrandPalette.EMERALD,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val hideBalances: Boolean = false,
    val aiProcessingMode: AiProcessingMode = AiProcessingMode.ON_DEVICE_ONLY,
    val piiRedactionEnabled: Boolean = true,
    val receiptRetentionDays: Int = 90,
    val cloudEndpointUrl: String = "",
    val showOpportunityCostNudges: Boolean = true,
    val safFolderUri: String = "",
    val safFolderLabel: String = "",
    val safAutoSyncEnabled: Boolean = true,
    val safPassphraseProtected: Boolean = false,
    val safLastSyncEpochMs: Long = 0L,
)

class AppPreferencesRepository(private val context: Context) {
    private object Keys {
        val ACTIVE_WS = stringPreferencesKey("active_workspace_id")
        val ACTIVE_MODE = stringPreferencesKey("active_workspace_mode")
        val KNOWN_WS = stringPreferencesKey("known_workspaces_csv")
        val WORKSPACE_META = stringPreferencesKey("known_workspaces_meta_v1")
        val PALETTE = stringPreferencesKey("brand_palette")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val AI_MODE = stringPreferencesKey("ai_processing_mode")
        val PII_REDACTION = booleanPreferencesKey("pii_redaction_enabled")
        val RETENTION_DAYS = stringPreferencesKey("receipt_retention_days")
        val CLOUD_ENDPOINT = stringPreferencesKey("cloud_endpoint_url")
        val SHOW_OPP_COST = booleanPreferencesKey("show_opportunity_cost_nudges")
        val SAF_FOLDER_URI = stringPreferencesKey("saf_folder_uri")
        val SAF_FOLDER_LABEL = stringPreferencesKey("saf_folder_label")
        val SAF_AUTO_SYNC_ENABLED = booleanPreferencesKey("saf_auto_sync_enabled")
        val SAF_PASSPHRASE_PROTECTED = booleanPreferencesKey("saf_passphrase_protected")
        val SAF_LAST_SYNC_EPOCH_MS = longPreferencesKey("saf_last_sync_epoch_ms")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val directory = decodeWorkspaceDirectory(
            rawMeta = prefs[Keys.WORKSPACE_META],
            legacyCsv = prefs[Keys.KNOWN_WS],
        )
        UserPreferences(
            activeWorkspaceId = prefs[Keys.ACTIVE_WS] ?: "",
            activeWorkspaceMode = prefs[Keys.ACTIVE_MODE] ?: "personal",
            knownWorkspaces = directory.map { it.id },
            workspaceDirectory = directory,
            palette = runCatching {
                BrandPalette.valueOf(prefs[Keys.PALETTE] ?: BrandPalette.EMERALD.name)
            }.getOrDefault(BrandPalette.EMERALD),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            useDynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            aiProcessingMode = runCatching {
                AiProcessingMode.valueOf(prefs[Keys.AI_MODE] ?: AiProcessingMode.ON_DEVICE_ONLY.name)
            }.getOrDefault(AiProcessingMode.ON_DEVICE_ONLY),
            piiRedactionEnabled = prefs[Keys.PII_REDACTION] ?: true,
            receiptRetentionDays = prefs[Keys.RETENTION_DAYS]?.toIntOrNull()?.coerceIn(30, 3650) ?: 90,
            cloudEndpointUrl = prefs[Keys.CLOUD_ENDPOINT] ?: "",
            showOpportunityCostNudges = prefs[Keys.SHOW_OPP_COST] ?: true,
            safFolderUri = prefs[Keys.SAF_FOLDER_URI] ?: "",
            safFolderLabel = prefs[Keys.SAF_FOLDER_LABEL] ?: "",
            safAutoSyncEnabled = prefs[Keys.SAF_AUTO_SYNC_ENABLED] ?: true,
            safPassphraseProtected = prefs[Keys.SAF_PASSPHRASE_PROTECTED] ?: false,
            safLastSyncEpochMs = prefs[Keys.SAF_LAST_SYNC_EPOCH_MS] ?: 0L,
        )
    }

    suspend fun setActiveWorkspace(workspaceId: String, mode: String, name: String = "") {
        context.dataStore.edit { prefs ->
            val current = decodeWorkspaceDirectory(prefs[Keys.WORKSPACE_META], prefs[Keys.KNOWN_WS])
            val resolvedName = name.trim().ifBlank {
                current.firstOrNull { it.id == workspaceId }?.name ?: fallbackWorkspaceName(workspaceId)
            }
            val updated = upsertWorkspaceEntry(current, KnownWorkspace(workspaceId, resolvedName, mode))
            prefs[Keys.ACTIVE_WS] = workspaceId
            prefs[Keys.ACTIVE_MODE] = mode
            prefs[Keys.WORKSPACE_META] = encodeWorkspaceDirectory(updated)
            prefs[Keys.KNOWN_WS] = updated.joinToString(",") { it.id }
        }
    }

    suspend fun upsertWorkspaceMeta(workspaceId: String, mode: String, name: String) {
        context.dataStore.edit { prefs ->
            val current = decodeWorkspaceDirectory(prefs[Keys.WORKSPACE_META], prefs[Keys.KNOWN_WS])
            val updated = upsertWorkspaceEntry(current, KnownWorkspace(workspaceId, name.trim(), mode))
            prefs[Keys.WORKSPACE_META] = encodeWorkspaceDirectory(updated)
            prefs[Keys.KNOWN_WS] = updated.joinToString(",") { it.id }
        }
    }

    suspend fun removeKnownWorkspace(workspaceId: String): List<KnownWorkspace> {
        var remaining: List<KnownWorkspace> = emptyList()
        context.dataStore.edit { prefs ->
            val current = decodeWorkspaceDirectory(prefs[Keys.WORKSPACE_META], prefs[Keys.KNOWN_WS])
            remaining = removeWorkspaceEntry(current, workspaceId)
            prefs[Keys.WORKSPACE_META] = encodeWorkspaceDirectory(remaining)
            prefs[Keys.KNOWN_WS] = remaining.joinToString(",") { it.id }
            if (prefs[Keys.ACTIVE_WS] == workspaceId) {
                prefs[Keys.ACTIVE_WS] = ""
            }
        }
        return remaining
    }

    suspend fun setPalette(palette: BrandPalette) {
        context.dataStore.edit { it[Keys.PALETTE] = palette.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setHideBalances(hidden: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_BALANCES] = hidden }
    }

    suspend fun setAiProcessingMode(mode: AiProcessingMode) {
        context.dataStore.edit { it[Keys.AI_MODE] = mode.name }
    }

    suspend fun setPiiRedactionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PII_REDACTION] = enabled }
    }

    suspend fun setReceiptRetentionDays(days: Int) {
        context.dataStore.edit { it[Keys.RETENTION_DAYS] = days.coerceIn(30, 3650).toString() }
    }

    suspend fun setCloudEndpointUrl(url: String) {
        context.dataStore.edit { it[Keys.CLOUD_ENDPOINT] = url.trim() }
    }

    suspend fun setShowOpportunityCostNudges(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_OPP_COST] = enabled }
    }

    suspend fun setSafFolder(uri: String, label: String, passphraseProtected: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SAF_FOLDER_URI] = uri
            prefs[Keys.SAF_FOLDER_LABEL] = label
            prefs[Keys.SAF_PASSPHRASE_PROTECTED] = passphraseProtected
        }
    }

    suspend fun clearSafFolder() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SAF_FOLDER_URI)
            prefs.remove(Keys.SAF_FOLDER_LABEL)
            prefs[Keys.SAF_PASSPHRASE_PROTECTED] = false
            prefs[Keys.SAF_LAST_SYNC_EPOCH_MS] = 0L
        }
    }

    suspend fun setSafAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SAF_AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun setSafLastSyncEpochMs(epochMs: Long) {
        context.dataStore.edit { it[Keys.SAF_LAST_SYNC_EPOCH_MS] = epochMs }
    }

    suspend fun restoreFromSafSnapshot(
        activeWorkspaceId: String,
        activeWorkspaceMode: String,
        workspaces: List<KnownWorkspace>,
        palette: BrandPalette,
        themeMode: ThemeMode,
        useDynamicColor: Boolean,
        hideBalances: Boolean,
        aiProcessingMode: AiProcessingMode,
        piiRedactionEnabled: Boolean,
        receiptRetentionDays: Int,
        cloudEndpointUrl: String,
        showOpportunityCostNudges: Boolean,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_WS] = activeWorkspaceId
            prefs[Keys.ACTIVE_MODE] = activeWorkspaceMode
            prefs[Keys.WORKSPACE_META] = encodeWorkspaceDirectory(workspaces)
            prefs[Keys.KNOWN_WS] = workspaces.joinToString(",") { it.id }
            prefs[Keys.PALETTE] = palette.name
            prefs[Keys.THEME_MODE] = themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = useDynamicColor
            prefs[Keys.HIDE_BALANCES] = hideBalances
            prefs[Keys.AI_MODE] = aiProcessingMode.name
            prefs[Keys.PII_REDACTION] = piiRedactionEnabled
            prefs[Keys.RETENTION_DAYS] = receiptRetentionDays.coerceIn(30, 3650).toString()
            prefs[Keys.CLOUD_ENDPOINT] = cloudEndpointUrl.trim()
            prefs[Keys.SHOW_OPP_COST] = showOpportunityCostNudges
        }
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}
