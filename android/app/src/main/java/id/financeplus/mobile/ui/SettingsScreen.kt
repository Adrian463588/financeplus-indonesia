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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import id.financeplus.mobile.core.platform.AiProcessingMode
import id.financeplus.mobile.core.platform.KnownWorkspace
import id.financeplus.mobile.core.platform.fallbackWorkspaceName
import id.financeplus.mobile.core.platform.workspaceModeLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onSetAiMode: (AiProcessingMode) -> Unit = {},
    onTogglePiiRedaction: (Boolean) -> Unit = {},
    onSetRetentionDays: (Int) -> Unit = {},
    onSaveCloudConfig: (endpoint: String, apiKey: String) -> Unit = { _, _ -> },
    onClearCloudKey: () -> Unit = {},
    onRunRetentionCleanup: () -> Unit = {},
    onDeleteMerchantRule: (String) -> Unit = {},
    onConnectSafFolder: (String) -> Unit = {},
    onSyncSafNow: () -> Unit = {},
    onRestoreSafFolder: () -> Unit = {},
    onToggleSafAutoSync: (Boolean) -> Unit = {},
    onDisconnectSafFolder: () -> Unit = {},
) {
    var backupPass by remember { mutableStateOf("") }
    var safPass by remember { mutableStateOf("") }
    var endpointInput by remember(state.prefs.cloudEndpointUrl) { mutableStateOf(state.prefs.cloudEndpointUrl) }
    var byokInput by remember { mutableStateOf("") }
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
        ) { Text("+ Tambah Ruang Kerja") }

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
        Text("AI & Privasi", style = MaterialTheme.typography.titleMedium)
        val aiModes = listOf(
            AiProcessingMode.ON_DEVICE_ONLY to "Offline Saja",
            AiProcessingMode.HYBRID_CLOUD_OPT_IN to "Hybrid Opt-In",
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            aiModes.forEachIndexed { idx, (mode, label) ->
                SegmentedButton(
                    selected = state.prefs.aiProcessingMode == mode,
                    onClick = { onSetAiMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = aiModes.size),
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text(label, maxLines = 1) }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Samarkan PII", style = MaterialTheme.typography.bodyLarge)
                Text("Menyamarkan no. HP, email, kartu, dan alamat rumah.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = state.prefs.piiRedactionEnabled, onCheckedChange = onTogglePiiRedaction)
        }
        if (state.prefs.aiProcessingMode == AiProcessingMode.HYBRID_CLOUD_OPT_IN) {
            OutlinedTextField(
                value = endpointInput,
                onValueChange = { endpointInput = it },
                label = { Text("Endpoint HTTPS Cloud Opsional (BYOK)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = byokInput,
                onValueChange = { byokInput = it },
                label = { Text(if (state.cloudByokConfigured) "Kunci tersimpan di Keystore (isi untuk ganti)" else "API Key (disimpan di Android Keystore)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Button(
                    onClick = {
                        onSaveCloudConfig(endpointInput, byokInput)
                        byokInput = ""
                    },
                    modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Simpan Kunci") }
                if (state.cloudByokConfigured) {
                    OutlinedButton(
                        onClick = onClearCloudKey,
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Hapus") }
                }
            }
        }
        Text("Retensi foto struk penuh", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            listOf(30, 90, 365).forEach { days ->
                FilterChip(
                    selected = state.prefs.receiptRetentionDays == days,
                    onClick = { onSetRetentionDays(days) },
                    label = { Text("$days hari") },
                )
            }
        }
        OutlinedButton(
            onClick = onRunRetentionCleanup,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        ) { Text("Bersihkan Lampiran Lama") }

        if (state.merchantRules.isNotEmpty()) {
            Text("Aturan Cerdas (${state.merchantRules.size})", style = MaterialTheme.typography.titleSmall)
            state.merchantRules.forEach { rule ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.merchantPattern.ifBlank { rule.itemKeyword }, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Pos ${rule.targetBucket.name} · Kode ${rule.targetCategoryCode} · Dipakai ${rule.hitCount}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteMerchantRule(rule.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Hapus aturan ${rule.merchantPattern}")
                        }
                    }
                }
            }
        }

        HorizontalDivider()
        Text("Folder Penyimpanan Otomatis (SAF)", style = MaterialTheme.typography.titleMedium)
        val safConnected = state.prefs.safFolderUri.isNotBlank()
        val safPassError = safPass.isNotBlank() && safPass.trim().length < 6
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                Text(
                    if (safConnected) state.prefs.safFolderLabel.ifBlank { "Folder SAF terhubung" } else "Belum terhubung",
                    style = MaterialTheme.typography.titleSmall,
                )
                val statusText = if (safConnected) {
                    val modeText = if (state.prefs.safPassphraseProtected) "Sandi kustom" else "Pemulihan otomatis"
                    val timeText = if (state.prefs.safLastSyncEpochMs > 0L) {
                        val fmt = SimpleDateFormat("d MMM yyyy HH:mm", Locale("id", "ID"))
                        "Terakhir disimpan ${fmt.format(Date(state.prefs.safLastSyncEpochMs))}"
                    } else {
                        "Menunggu sinkronisasi pertama"
                    }
                    "$modeText · $timeText"
                } else {
                    "Simpan otomatis semua perubahan ke folder pilihan agar data aman saat reinstall atau crash."
                }
                Text(
                    statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.safSyncInProgress) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        "Menyimpan ke folder SAF...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                state.safLastError?.let { safErr ->
                    Text(
                        safErr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        OutlinedTextField(
            value = safPass,
            onValueChange = { safPass = it },
            label = { Text("Sandi folder SAF (opsional)") },
            supportingText = {
                Text(
                    if (safPassError) {
                        "Minimal 6 karakter, atau kosongkan untuk pemulihan otomatis."
                    } else {
                        "Kosongkan untuk pemulihan 1 ketuk, atau isi sandi agar terproteksi."
                    },
                )
            },
            isError = safPassError,
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (safConnected) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Simpan otomatis setiap perubahan", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Mencerminkan semua ruang kerja dan pengaturan ke folder SAF.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.prefs.safAutoSyncEnabled,
                    onCheckedChange = onToggleSafAutoSync,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Button(
                    onClick = onSyncSafNow,
                    enabled = !state.isBusy && !state.safSyncInProgress,
                    modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Simpan Sekarang") }
                OutlinedButton(
                    onClick = onRestoreSafFolder,
                    enabled = !state.isBusy && !state.safSyncInProgress,
                    modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Pulihkan Folder") }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { onConnectSafFolder(safPass.trim()) },
                    enabled = !safPassError && !state.isBusy && !state.safSyncInProgress,
                    modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Ganti Folder") }
                TextButton(
                    onClick = onDisconnectSafFolder,
                    enabled = !state.safSyncInProgress,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Putuskan") }
            }
        } else {
            Button(
                onClick = { onConnectSafFolder(safPass.trim()) },
                enabled = !safPassError && !state.isBusy && !state.safSyncInProgress,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
            ) { Text("Pilih Folder SAF") }
            OutlinedButton(
                onClick = onRestoreSafFolder,
                enabled = !state.isBusy && !state.safSyncInProgress,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
            ) { Text("Pulihkan dari Folder SAF") }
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
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
            ) { Text("Buat Cadangan") }
            OutlinedButton(
                onClick = { onRestoreBackup(backupPass) },
                enabled = backupPass.length >= 6 && !state.isBusy,
                colors = ButtonDefaults.outlinedButtonColors(
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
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
