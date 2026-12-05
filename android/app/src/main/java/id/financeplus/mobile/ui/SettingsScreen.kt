package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.BuildConfig
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode
import id.financeplus.mobile.core.platform.KnownWorkspace
import id.financeplus.mobile.core.platform.fallbackWorkspaceName
import id.financeplus.mobile.core.platform.workspaceModeLabel

@Composable
fun SettingsScreen(
    state: FinanceUiState,
    onBack: () -> Unit,
    onSelectPalette: (BrandPalette) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSwitchWorkspace: (String) -> Unit,
    onNewWorkspace: () -> Unit,
    onExportBackup: (String) -> Unit,
    onRestoreBackup: (String) -> Unit,
    onDeleteWorkspace: (String) -> Unit,
) {
    var backupPass by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<KnownWorkspace?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Pengaturan", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)) {
                Text("Tutup")
            }
        }

        Text("Tampilan", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            BrandPalette.entries.forEach { pal ->
                FilterChip(
                    selected = state.prefs.palette == pal,
                    onClick = { onSelectPalette(pal) },
                    label = { Text(pal.label) },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                )
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            ThemeMode.entries.forEach { tm ->
                FilterChip(
                    selected = state.prefs.themeMode == tm,
                    onClick = { onSelectThemeMode(tm) },
                    label = { Text(tm.label) },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Gunakan warna perangkat", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = state.prefs.useDynamicColor, onCheckedChange = onToggleDynamicColor)
        }

        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Kunci aplikasi", style = MaterialTheme.typography.bodyLarge)
                Text("Buka dengan biometrik atau PIN perangkat.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = state.prefs.biometricLockEnabled, onCheckedChange = onToggleBiometric)
        }

        HorizontalDivider()
        Text("Ruang kerja", style = MaterialTheme.typography.titleMedium)
        val activeWorkspace = state.workspace
        activeWorkspace?.let { workspace ->
            val activeModeLabel = if (workspace.mode == FfiWorkspaceMode.BUSINESS) "Perusahaan" else "Pribadi"
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(workspace.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Aktif · Mode $activeModeLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = {
                            deleteTarget = KnownWorkspace(
                                id = workspace.id,
                                name = workspace.name,
                                mode = if (workspace.mode == FfiWorkspaceMode.BUSINESS) "business" else "personal",
                            )
                        },
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Hapus ruang kerja ${workspace.name}",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        Button(
            onClick = onNewWorkspace,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        ) { Text("Tambah Ruang Kerja Baru") }

        val savedOthers = remember(state.prefs.workspaceDirectory, state.prefs.knownWorkspaces, activeWorkspace?.id) {
            val base = state.prefs.workspaceDirectory.ifEmpty {
                state.prefs.knownWorkspaces.map { id ->
                    KnownWorkspace(
                        id = id,
                        name = fallbackWorkspaceName(id),
                        mode = if (id.startsWith("perusahaan")) "business" else "personal",
                    )
                }
            }
            base.filterNot { it.id == activeWorkspace?.id }
        }
        if (savedOthers.isNotEmpty()) {
            Text(
                "Ruang kerja tersimpan",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            savedOthers.forEach { ws ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ws.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Mode ${workspaceModeLabel(ws.mode)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = { onSwitchWorkspace(ws.id) },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        ) { Text("Buka") }
                        IconButton(onClick = { deleteTarget = ws }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Hapus ruang kerja ${ws.name}",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider()
        Text("Cadangan terenkripsi", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = backupPass,
            onValueChange = { backupPass = it },
            label = { Text("Kata sandi cadangan (min. 6 karakter)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Button(
                onClick = { onExportBackup(backupPass) },
                enabled = backupPass.length >= 6 && !state.isBusy,
                modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
            ) { Text("Buat Cadangan") }
            OutlinedButton(
                onClick = { onRestoreBackup(backupPass) },
                enabled = backupPass.length >= 6 && !state.isBusy,
                modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
            ) { Text("Pulihkan") }
        }

        HorizontalDivider()
        Text(
            "FinancePlus Mobile v${BuildConfig.VERSION_NAME} · Data tersimpan di perangkat. Lampiran dan berkas cadangan dienkripsi.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(AppSpacing.listEnd))
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus Ruang Kerja?") },
            text = { Text("Semua catatan dan lampiran untuk ruang kerja ${target.name} akan dihapus permanen dari perangkat ini.") },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTarget = null
                        onDeleteWorkspace(target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Hapus Permanen") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Batal") } },
        )
    }
}
