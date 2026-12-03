package id.financeplus.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.ErrorBanner
import id.financeplus.mobile.core.designsystem.StatusPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    isBusy: Boolean,
    errorMessage: String?,
    canCancel: Boolean,
    onCreateWorkspace: (name: String, mode: FfiWorkspaceMode, walletName: String, openingMinor: Long) -> Unit,
    onRestoreBackup: () -> Unit,
    onCancel: () -> Unit,
) {
    var selectedMode by rememberSaveable { mutableStateOf(FfiWorkspaceMode.PERSONAL) }
    var workspaceName by rememberSaveable { mutableStateOf("") }
    var walletName by rememberSaveable { mutableStateOf("Rekening Utama") }
    var openingBalanceText by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.screen),
        ) {
            StatusPill(
                label = "100% Offline • SQLite Terenkripsi Lokal",
                icon = Icons.Outlined.Lock,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )

            Text(
                text = "Mulai Pembukuan Anda",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Pilih ruang kerja terpisah untuk keuangan pribadi atau pencatatan lapangan perusahaan. Tidak perlu login atau koneksi internet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (errorMessage != null) {
                ErrorBanner(message = errorMessage)
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                FilterChip(
                    selected = selectedMode == FfiWorkspaceMode.PERSONAL,
                    onClick = { selectedMode = FfiWorkspaceMode.PERSONAL },
                    label = { Text("Pribadi") },
                    leadingIcon = {
                        Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null)
                    },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                )
                FilterChip(
                    selected = selectedMode == FfiWorkspaceMode.BUSINESS,
                    onClick = { selectedMode = FfiWorkspaceMode.BUSINESS },
                    label = { Text("Perusahaan") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Business, contentDescription = null)
                    },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                )
            }

            OutlinedTextField(
                value = workspaceName,
                onValueChange = { workspaceName = it },
                label = {
                    Text(
                        if (selectedMode == FfiWorkspaceMode.PERSONAL) {
                            "Nama ruang kerja (mis. Pribadi)"
                        } else {
                            "Nama entitas / cabang (mis. PT Contoh)"
                        },
                    )
                },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            )

            if (selectedMode == FfiWorkspaceMode.PERSONAL) {
                OutlinedTextField(
                    value = walletName,
                    onValueChange = { walletName = it },
                    label = { Text("Nama dompet / rekening awal (opsional)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = openingBalanceText,
                    onValueChange = { input ->
                        openingBalanceText = input.filter { it.isDigit() }
                    },
                    label = { Text("Saldo awal (Rp, opsional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                        },
                    ),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = "Mode Perusahaan mencatat draf biaya, kas harian POS, dan stok opname cabang. Posting resmi dan tutup buku tetap berada di aplikasi desktop Windows.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    val opening = openingBalanceText.toLongOrNull() ?: 0L
                    val defaultName = if (selectedMode == FfiWorkspaceMode.PERSONAL) {
                        "Keuangan Pribadi"
                    } else {
                        "Operasional Perusahaan"
                    }
                    onCreateWorkspace(
                        workspaceName.trim().ifBlank { defaultName },
                        selectedMode,
                        walletName.trim(),
                        opening,
                    )
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppSpacing.minTouchTarget),
            ) {
                Text(if (isBusy) "Menyiapkan…" else "Buat Ruang Kerja")
            }

            OutlinedButton(
                onClick = onRestoreBackup,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppSpacing.minTouchTarget),
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.padding(4.dp))
                Text("Pulihkan Cadangan Terenkripsi (.fplusbak)")
            }

            if (canCancel) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = AppSpacing.minTouchTarget),
                ) {
                    Text("Kembali ke ruang kerja aktif")
                }
            }
        }
    }
}
