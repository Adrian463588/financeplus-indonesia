package id.financeplus.mobile.core.platform

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}
