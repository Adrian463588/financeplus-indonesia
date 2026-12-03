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

private val Context.dataStore by preferencesDataStore(name = "financeplus_ui_prefs")

data class UserPreferences(
    val activeWorkspaceId: String = "",
    val activeWorkspaceMode: String = "personal",
    val knownWorkspaces: List<String> = emptyList(),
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
        val PALETTE = stringPreferencesKey("brand_palette")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val known = prefs[Keys.KNOWN_WS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        UserPreferences(
            activeWorkspaceId = prefs[Keys.ACTIVE_WS] ?: "",
            activeWorkspaceMode = prefs[Keys.ACTIVE_MODE] ?: "personal",
            knownWorkspaces = known,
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

    suspend fun setActiveWorkspace(workspaceId: String, mode: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_WS] = workspaceId
            prefs[Keys.ACTIVE_MODE] = mode
            val existing = prefs[Keys.KNOWN_WS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            existing.add(workspaceId)
            prefs[Keys.KNOWN_WS] = existing.joinToString(",")
        }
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
