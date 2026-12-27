package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.StackedLineChart
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.bridge.uniffi.FfiWorkspaceMode
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.CurrencyAmountField
import id.financeplus.mobile.core.designsystem.ErrorBanner
import id.financeplus.mobile.core.designsystem.FinancePanel
import id.financeplus.mobile.core.designsystem.PrimaryActionButton
import id.financeplus.mobile.core.designsystem.parseRupiahDigits

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    isBusy: Boolean,
    errorMessage: String?,
    canCancel: Boolean,
    onCreateWorkspace: (name: String, mode: FfiWorkspaceMode, walletName: String, openingMinor: Long) -> Unit,
    onRestoreBackup: () -> Unit,
    onRestoreSafFolder: () -> Unit = {},
    onCancel: () -> Unit,
) {
    var selectedMode by rememberSaveable { mutableStateOf(FfiWorkspaceMode.PERSONAL) }
    var workspaceName by rememberSaveable { mutableStateOf("") }
    var walletName by rememberSaveable { mutableStateOf("Rekening Utama") }
    var initialBalanceDigits by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val fontScale = LocalDensity.current.fontScale

    fun submitCreate() {
        keyboard?.hide()
        val resolvedName = workspaceName.trim().ifBlank {
            if (selectedMode == FfiWorkspaceMode.PERSONAL) "Keuangan Pribadi" else "Operasional Perusahaan"
        }
        val openingMinor = parseRupiahDigits(initialBalanceDigits) ?: 0L
        onCreateWorkspace(resolvedName, selectedMode, walletName.trim(), openingMinor)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(AppSpacing.xs))
                    PrimaryActionButton(
                        label = if (isBusy) "Menyiapkan…" else "Mulai",
                        onClick = ::submitCreate,
                        loading = isBusy,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        TextButton(
                            onClick = onRestoreBackup,
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = AppSpacing.sm),
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pulihkan cadangan")
                        }
                        TextButton(
                            onClick = onRestoreSafFolder,
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = AppSpacing.sm),
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pulihkan dari Folder SAF")
                        }
                        if (canCancel) {
                            TextButton(
                                onClick = onCancel,
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                            ) {
                                Text("Batal")
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Box(
                    modifier = Modifier.size(52.dp).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.StackedLineChart, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                }
                Text(
                    text = "Mulai mencatat",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Pilih ruang kerja untuk keuangan pribadi atau kegiatan perusahaan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (errorMessage != null) {
                ErrorBanner(message = errorMessage)
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                maxItemsInEachRow = if (fontScale >= 1.4f) 1 else 2,
            ) {
                WorkspaceModeCard(
                    title = "Pribadi",
                    subtitle = "Kas & anggaran",
                    icon = Icons.Outlined.Wallet,
                    selected = selectedMode == FfiWorkspaceMode.PERSONAL,
                    onClick = { selectedMode = FfiWorkspaceMode.PERSONAL },
                    modifier = Modifier.weight(1f),
                )
                WorkspaceModeCard(
                    title = "Perusahaan",
                    subtitle = "Kas cabang",
                    icon = Icons.Outlined.Business,
                    selected = selectedMode == FfiWorkspaceMode.BUSINESS,
                    onClick = { selectedMode = FfiWorkspaceMode.BUSINESS },
                    modifier = Modifier.weight(1f),
                )
            }

            FinancePanel {
                Text("Ruang kerja", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = workspaceName,
                    onValueChange = { workspaceName = it },
                    label = { Text("Nama ruang kerja") },
                    placeholder = {
                        Text(if (selectedMode == FfiWorkspaceMode.PERSONAL) "Contoh: Keuangan Pribadi" else "Contoh: Cabang Jakarta")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = walletName,
                    onValueChange = { walletName = it },
                    label = { Text("Nama rekening awal") },
                    placeholder = { Text("Rekening Utama") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                )

                CurrencyAmountField(
                    digitsValue = initialBalanceDigits,
                    onDigitsChange = { initialBalanceDigits = it },
                    label = "Saldo awal (opsional)",
                    imeAction = ImeAction.Done,
                    onImeAction = { keyboard?.hide() },
                )
            }

            Text(
                text = "Catatan tersimpan di perangkat. Cadangan dilindungi kata sandi.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WorkspaceModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier.heightIn(min = 72.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.labelLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (selected) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}
