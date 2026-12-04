package id.financeplus.mobile.ui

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.BrandPalette
import id.financeplus.mobile.core.designsystem.ThemeMode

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
    onDeleteWorkspace: () -> Unit,
) {
    var backupPass by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
        state.prefs.knownWorkspaces.forEach { wsId ->
            val isCurrent = wsId == state.workspace?.id
            OutlinedButton(
                onClick = { if (!isCurrent) onSwitchWorkspace(wsId) },
                enabled = !isCurrent,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
            ) {
                Text(if (isCurrent) "Aktif · ${state.workspace?.name.orEmpty()}" else wsId)
            }
        }
        Button(
            onClick = onNewWorkspace,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        ) { Text("Tambah Ruang Kerja Baru") }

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
        OutlinedButton(
            onClick = { showDeleteConfirm = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        ) { Text("Hapus Data Ruang Kerja Aktif") }

        Text(
            "Data tersimpan di perangkat. Lampiran dan berkas cadangan dienkripsi.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(AppSpacing.listEnd))
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Ruang Kerja?") },
            text = { Text("Semua catatan dan lampiran untuk ruang kerja ${state.workspace?.name ?: ""} akan dihapus permanen dari perangkat ini.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteWorkspace()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Hapus Permanen") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Batal") } },
        )
    }
}
