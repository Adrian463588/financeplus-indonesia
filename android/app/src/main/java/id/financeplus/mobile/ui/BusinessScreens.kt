package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiCaptureKind
import id.financeplus.mobile.bridge.uniffi.FfiCaptureState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.AppTopBar
import id.financeplus.mobile.core.designsystem.BentoMetricCard
import id.financeplus.mobile.core.designsystem.FinanceMetricStrip
import id.financeplus.mobile.core.designsystem.FinancePanel
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.StatusPill
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate
import java.time.LocalDate

@Composable
fun BusinessHomeScreen(
    state: FinanceUiState,
    onSelectBranch: (String) -> Unit,
    onOpenCapture: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenPosCount: () -> Unit,
    onOpenStockOpname: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val semantic = LocalFinanceSemanticColors.current
    val snap = state.snapshot
    val hidden = state.prefs.hideBalances
    var branchMenu by remember { mutableStateOf(false) }
    val pendingStates = setOf(FfiCaptureState.DRAFT, FfiCaptureState.REVIEWED, FfiCaptureState.QUEUED, FfiCaptureState.EXPORTED)
    val pendingCount = state.captures.count { it.branchId == state.selectedBranchId && it.state in pendingStates }
    val posCount = state.posCounts.count { it.branchId == state.selectedBranchId }
    val stockCount = state.stockItems.count { it.branchId == state.selectedBranchId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.screen,
            top = AppSpacing.screen,
            end = AppSpacing.screen,
            bottom = AppSpacing.listEnd,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.workspace?.name ?: "Perusahaan",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = if (snap != null) {
                            "Laporan desktop per ${formatIndonesianDate(snap.asOfUtc.take(10))}"
                        } else {
                            "Kelola catatan dan kas cabang"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(AppSpacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Pengaturan")
                }
            }
        }

        val branch = state.branches.firstOrNull { it.id == state.selectedBranchId }
        if (branch != null) {
            item {
                if (state.branches.size == 1) {
                    StatusPill(
                        label = branch.name,
                        icon = Icons.Outlined.Business,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                } else {
                    Box {
                        OutlinedButton(
                            onClick = { branchMenu = true },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        ) {
                            Text(branch.name)
                            Icon(Icons.Outlined.ExpandMore, contentDescription = null)
                        }
                        DropdownMenu(expanded = branchMenu, onDismissRequest = { branchMenu = false }) {
                            state.branches.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.name) },
                                    onClick = {
                                        branchMenu = false
                                        onSelectBranch(item.id)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            if (snap == null) {
                FinancePanel {
                    Text("Hubungkan catatan desktop", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Impor paket dari FinancePlus Windows untuk melihat kas, laba, piutang, dan utang perusahaan.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = onOpenImport,
                        enabled = !state.isBusy,
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Impor file .fplus") }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    val fontScale = LocalDensity.current.fontScale
                    Text("Ringkasan dari desktop", style = MaterialTheme.typography.titleMedium)
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val twoCol = maxWidth >= 300.dp && fontScale < 1.6f
                        if (twoCol) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                                    BentoMetricCard(
                                        title = "Kas Resmi",
                                        valueText = visibleIdr(snap.cashMinor, hidden),
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    BentoMetricCard(
                                        title = "Laba Periode",
                                        valueText = visibleIdr(snap.profitMinor, hidden),
                                        accentColor = semantic.income,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                                    BentoMetricCard(
                                        title = "Piutang",
                                        valueText = visibleIdr(snap.arMinor, hidden),
                                        modifier = Modifier.weight(1f),
                                    )
                                    BentoMetricCard(
                                        title = "Utang",
                                        valueText = visibleIdr(snap.apMinor, hidden),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                BentoMetricCard("Kas Resmi", visibleIdr(snap.cashMinor, hidden), accentColor = MaterialTheme.colorScheme.primary)
                                BentoMetricCard("Laba Periode", visibleIdr(snap.profitMinor, hidden), accentColor = semantic.income)
                                BentoMetricCard("Piutang", visibleIdr(snap.arMinor, hidden))
                                BentoMetricCard("Utang", visibleIdr(snap.apMinor, hidden))
                            }
                        }
                    }
                }
            }
        }

        item {
            FinancePanel {
                Text("Antrean Lapangan", style = MaterialTheme.typography.titleMedium)
                FinanceMetricStrip(
                    listOf(
                        "Dalam antrean" to pendingCount.toString(),
                        "Tutup kasir" to posCount.toString(),
                        "Stok opname" to stockCount.toString(),
                    ),
                )
            }
        }

        item {
            Text("Aksi Cepat Cabang", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Button(
                    onClick = onOpenCapture,
                    colors = if (snap == null) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Catat transaksi cabang") }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    OutlinedButton(
                        onClick = onOpenPosCount,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Outlined.PointOfSale, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Kas Harian POS")
                    }
                    OutlinedButton(
                        onClick = onOpenStockOpname,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Outlined.Inventory2, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Stok Opname")
                    }
                }
            }
        }
    }
}

@Composable
fun BusinessActivityScreen(
    state: FinanceUiState,
    onOpenCapture: () -> Unit,
) {
    val semantic = LocalFinanceSemanticColors.current
    val empty = state.captures.isEmpty() && state.posCounts.isEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.screen,
            top = AppSpacing.screen,
            end = AppSpacing.screen,
            bottom = AppSpacing.listEnd,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        item {
            AppTopBar(title = "Aktivitas Cabang", actions = {
                if (!empty) {
                    IconButton(onClick = onOpenCapture) {
                        Icon(Icons.Outlined.Add, contentDescription = "Catat transaksi cabang")
                    }
                }
            })
        }
        if (empty) {
            item {
                BusinessEmptyPanel(
                    title = "Belum ada aktivitas",
                    description = "Catat biaya, penggantian biaya, penerimaan, atau draf faktur cabang.",
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                ) {
                    Button(onClick = onOpenCapture, modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)) {
                        Text("Catat transaksi cabang")
                    }
                }
            }
        }
        items(state.captures, key = { it.id }) { cap ->
            val statusLabel = when (cap.state) {
                FfiCaptureState.DRAFT -> "Draf"
                FfiCaptureState.REVIEWED -> "Ditinjau"
                FfiCaptureState.QUEUED -> "Dalam antrean"
                FfiCaptureState.EXPORTED -> "Diekspor"
                FfiCaptureState.STAGED -> "Menunggu persetujuan"
                FfiCaptureState.POSTED -> "Tercatat"
                FfiCaptureState.REJECTED -> "Ditolak"
                FfiCaptureState.CONFLICT -> "Perlu diperiksa"
            }
            val (bg, fg, icon) = when (cap.state) {
                FfiCaptureState.POSTED -> Triple(semantic.incomeContainer, semantic.income, Icons.Outlined.CheckCircleOutline)
                FfiCaptureState.REJECTED, FfiCaptureState.CONFLICT -> Triple(semantic.expenseContainer, semantic.expense, Icons.Outlined.ErrorOutline)
                else -> Triple(semantic.warningContainer, semantic.warning, Icons.Outlined.PendingActions)
            }
            val kindLabel = when (cap.kind) {
                FfiCaptureKind.EXPENSE -> "Biaya"
                FfiCaptureKind.REVENUE -> "Penerimaan"
                FfiCaptureKind.REIMBURSEMENT -> "Penggantian biaya"
                FfiCaptureKind.INVOICE_DRAFT -> "Draf faktur"
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(AppSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(cap.note.ifBlank { kindLabel }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(visibleIdr(cap.amountMinor, state.prefs.hideBalances), style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
                    }
                    val branchName = state.branches.firstOrNull { it.id == cap.branchId }?.name
                    Text(
                        listOfNotNull(formatIndonesianDate(cap.localDate), branchName, cap.counterparty.ifBlank { kindLabel }).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    StatusPill(
                        label = statusLabel,
                        icon = icon,
                        containerColor = bg,
                        contentColor = fg,
                    )
                    if (!cap.rejectionReason.isNullOrBlank()) {
                        Text("Alasan: ${cap.rejectionReason}", color = semantic.expense, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        items(state.posCounts, key = { it.id }) { pos ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(AppSpacing.screen), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("Kas POS ${pos.branchId} · ${formatIndonesianDate(pos.localDate)}", style = MaterialTheme.typography.titleMedium)
                    Text("Menurut catatan: ${visibleIdr(pos.expectedCashMinor, state.prefs.hideBalances)} · Tunai: ${visibleIdr(pos.physicalCountMinor, state.prefs.hideBalances)}", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                    Text(
                        "Selisih: ${visibleIdr(pos.varianceMinor, state.prefs.hideBalances)}",
                        color = if (pos.varianceMinor == 0L) semantic.income else semantic.warning,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun BusinessDocumentsScreen(
    state: FinanceUiState,
    onCaptureCamera: () -> Unit,
    onPickPhoto: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.screen,
            top = AppSpacing.screen,
            end = AppSpacing.screen,
            bottom = AppSpacing.listEnd,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item {
            AppTopBar(title = "Dokumen")
            StatusPill(
                label = "Terenkripsi di perangkat",
                icon = Icons.Outlined.Lock,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        if (state.evidenceList.isEmpty()) {
            item {
                BusinessEmptyPanel(
                    title = "Belum ada dokumen",
                    description = "Simpan foto nota, faktur, atau bukti pengeluaran.",
                    icon = Icons.Outlined.FolderOpen,
                ) {
                    DocumentActions(onCaptureCamera, onPickPhoto)
                }
            }
        } else {
            item { DocumentActions(onCaptureCamera, onPickPhoto) }
            items(state.evidenceList, key = { it.id }) { ev ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(AppSpacing.screen), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        Text(ev.vendor.ifBlank { "Menunggu verifikasi manual" }, style = MaterialTheme.typography.titleMedium)
                        Text("${ev.docDate.takeIf { it.isNotBlank() }?.let(::formatIndonesianDate) ?: "Tanpa tanggal"} · ${ev.totalMinor?.let { visibleIdr(it, state.prefs.hideBalances) } ?: "Nominal belum diisi"}", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                        Text(if (ev.reviewed) "Ditinjau" else "Perlu ditinjau", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessEmptyPanel(
    title: String,
    description: String,
    icon: ImageVector,
    actions: @Composable () -> Unit,
) {
    FinancePanel {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Box(
                Modifier.size(56.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            actions()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentActions(onCamera: () -> Unit, onPhoto: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Button(onClick = onCamera, modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)) {
            Icon(Icons.Outlined.PhotoCamera, contentDescription = null)
            Spacer(Modifier.width(AppSpacing.sm))
            Text("Ambil foto")
        }
        OutlinedButton(onClick = onPhoto, modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)) {
            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
            Spacer(Modifier.width(AppSpacing.sm))
            Text("Pilih foto")
        }
    }
}

@Composable
fun TransferDataScreen(
    state: FinanceUiState,
    onExportFplus: (passphrase: String) -> Unit,
    onImportFplus: (passphrase: String) -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        AppTopBar(title = "Sinkron ke Windows")
        StatusPill(
            label = "Berkas terenkripsi",
            icon = Icons.Outlined.Lock,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Text(
            "Kirim antrean atau impor paket referensi dari FinancePlus Windows tanpa internet. Transaksi masuk ke laporan setelah disetujui di desktop.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = passphrase,
            onValueChange = { passphrase = it },
            label = { Text("Kata sandi paket (min. 6 karakter)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = { onExportFplus(passphrase) },
            enabled = passphrase.length >= 6 && !state.isBusy,
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        ) {
            Icon(Icons.Outlined.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Ekspor Antrean ke .fplus")
        }

        OutlinedButton(
            onClick = { onImportFplus(passphrase) },
            enabled = passphrase.length >= 6 && !state.isBusy,
            colors = ButtonDefaults.outlinedButtonColors(
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        ) {
            Icon(Icons.Outlined.UploadFile, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Impor file .fplus")
        }

        HorizontalDivider()
        Text("Unduh salinan laporan", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            OutlinedButton(onClick = onExportCsv, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)) {
                Text("Ekspor CSV")
            }
            OutlinedButton(onClick = onExportPdf, enabled = state.report != null, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)) {
                Text("Ekspor PDF")
            }
        }
        Spacer(Modifier.height(AppSpacing.listEnd))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BusinessCaptureSheet(
    state: FinanceUiState,
    onDismiss: () -> Unit,
    onSubmit: (
        kind: FfiCaptureKind,
        costCenter: String,
        counterparty: String,
        localDate: String,
        amountMinor: Long,
        accountCode: String,
        paymentCode: String,
        note: String,
    ) -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(FfiCaptureKind.EXPENSE) }
    var counterparty by rememberSaveable { mutableStateOf("") }
    var costCenter by rememberSaveable { mutableStateOf("OPS") }
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }

    val captureSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = captureSheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(AppSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Text("Catat transaksi cabang", style = MaterialTheme.typography.titleLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                listOf(
                    FfiCaptureKind.EXPENSE to "Biaya",
                    FfiCaptureKind.REIMBURSEMENT to "Penggantian biaya",
                    FfiCaptureKind.REVENUE to "Penerimaan",
                    FfiCaptureKind.INVOICE_DRAFT to "Draf Faktur",
                ).forEach { (k, lbl) ->
                    FilterChip(
                        selected = kind == k,
                        onClick = { kind = k },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        label = { Text(lbl) },
                    )
                }
            }
            OutlinedTextField(value = counterparty, onValueChange = { counterparty = it }, label = { Text("Pemasok / Karyawan / Pelanggan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = costCenter, onValueChange = { costCenter = it }, label = { Text("Pusat Biaya (Cost Center)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter(Char::isDigit) },
                label = { Text("Nominal (Rp)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(value = dateText, onValueChange = { dateText = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Keterangan") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)) { Text("Batal") }
                Button(
                    onClick = {
                        val acc = if (kind == FfiCaptureKind.REVENUE || kind == FfiCaptureKind.INVOICE_DRAFT) "4100" else "6100"
                        onSubmit(kind, costCenter, counterparty, dateText, amountText.toLongOrNull() ?: 0L, acc, "1110", note)
                    },
                    enabled = (amountText.toLongOrNull() ?: 0L) > 0L && note.isNotBlank(),
                    modifier = Modifier.weight(2f).heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Simpan draf") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun PosCashCountDialog(
    onDismiss: () -> Unit,
    onSubmit: (date: String, opening: Long, sales: Long, refunds: Long, otherIn: Long, otherOut: Long, physical: Long, note: String) -> Unit,
) {
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var opening by remember { mutableStateOf("0") }
    var sales by remember { mutableStateOf("0") }
    var refunds by remember { mutableStateOf("0") }
    var otherIn by remember { mutableStateOf("0") }
    var otherOut by remember { mutableStateOf("0") }
    var physical by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("Tutup kasir harian") }

    val expected = (opening.toLongOrNull() ?: 0L) + (sales.toLongOrNull() ?: 0L) -
        (refunds.toLongOrNull() ?: 0L) + (otherIn.toLongOrNull() ?: 0L) - (otherOut.toLongOrNull() ?: 0L)
    val variance = (physical.toLongOrNull() ?: 0L) - expected

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tutup Kasir & Hitung Kas POS") },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Tanggal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    OutlinedTextField(
                        value = opening,
                        onValueChange = { opening = it.filter(Char::isDigit) },
                        label = { Text("Modal awal (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = sales,
                        onValueChange = { sales = it.filter(Char::isDigit) },
                        label = { Text("Penjualan (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    OutlinedTextField(
                        value = refunds,
                        onValueChange = { refunds = it.filter(Char::isDigit) },
                        label = { Text("Refund (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = otherIn,
                        onValueChange = { otherIn = it.filter(Char::isDigit) },
                        label = { Text("Kas masuk (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    OutlinedTextField(
                        value = otherOut,
                        onValueChange = { otherOut = it.filter(Char::isDigit) },
                        label = { Text("Kas keluar (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = physical,
                        onValueChange = { physical = it.filter(Char::isDigit) },
                        label = { Text("Fisik laci (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan shift") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        Text("Menurut catatan: ${formatIdrMinor(expected)}", style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                        Text(
                            "Selisih: ${formatIdrMinor(variance)}",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        date,
                        opening.toLongOrNull() ?: 0L,
                        sales.toLongOrNull() ?: 0L,
                        refunds.toLongOrNull() ?: 0L,
                        otherIn.toLongOrNull() ?: 0L,
                        otherOut.toLongOrNull() ?: 0L,
                        physical.toLongOrNull() ?: 0L,
                        note,
                    )
                },
                enabled = note.isNotBlank(),
                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
            ) { Text("Simpan Hitungan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
fun StockOpnameDialog(
    onDismiss: () -> Unit,
    onSubmit: (warehouse: String, date: String, sku: String, name: String, qtyMilli: Long, note: String) -> Unit,
) {
    var warehouse by remember { mutableStateOf("GUDANG-UTAMA") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var sku by remember { mutableStateOf("") }
    var itemName by remember { mutableStateOf("") }
    var qtyWhole by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("Stok opname fisik") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stok Opname Cabang (Bukti Fisik)") },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    OutlinedTextField(
                        value = warehouse,
                        onValueChange = { warehouse = it },
                        label = { Text("Gudang") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("Tanggal") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU / Kode Barang") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = itemName, onValueChange = { itemName = it }, label = { Text("Nama Barang") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = qtyWhole, onValueChange = { qtyWhole = it.filter(Char::isDigit) }, label = { Text("Jumlah fisik (unit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qtyMilli = (qtyWhole.toLongOrNull() ?: 0L) * 1000L
                    onSubmit(warehouse, date, sku, itemName, qtyMilli, note)
                },
                enabled = sku.isNotBlank() && itemName.isNotBlank() && qtyWhole.isNotBlank(),
            ) { Text("Simpan Bukti") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
