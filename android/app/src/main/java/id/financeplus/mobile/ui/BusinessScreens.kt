package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiCaptureKind
import id.financeplus.mobile.bridge.uniffi.FfiCaptureState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.BentoMetricCard
import id.financeplus.mobile.core.designsystem.EmptyStateCard
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.StatusPill
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import java.time.LocalDate

@Composable
fun BusinessHomeScreen(
    state: FinanceUiState,
    onSelectBranch: (String) -> Unit,
    onOpenCapture: () -> Unit,
    onOpenPosCount: () -> Unit,
    onOpenStockOpname: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val semantic = LocalFinanceSemanticColors.current
    val snap = state.snapshot
    val pendingCount = state.captures.count {
        it.state == FfiCaptureState.DRAFT || it.state == FfiCaptureState.REVIEWED ||
            it.state == FfiCaptureState.QUEUED || it.state == FfiCaptureState.EXPORTED
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.screen,
            top = AppSpacing.screen,
            end = AppSpacing.screen,
            bottom = 96.dp,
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
                            "Snapshot resmi per ${snap.asOfUtc.take(10)} (Rev #${snap.ledgerRevision})"
                        } else {
                            "Belum ada snapshot desktop terverifikasi"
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

        if (state.branches.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    state.branches.forEach { b ->
                        FilterChip(
                            selected = state.selectedBranchId == b.id,
                            onClick = { onSelectBranch(b.id) },
                            label = { Text("${b.id} • ${b.name}") },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                        )
                    }
                }
            }
        }

        item {
            if (snap == null) {
                EmptyStateCard(
                    title = "Menunggu Paket Referensi Desktop",
                    description = "Impor berkas .fplus dari FinancePlus Windows untuk menampilkan angka buku besar resmi perusahaan. Anda tetap dapat mencatat draf biaya atau kas harian offline.",
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    val fontScale = LocalDensity.current.fontScale
                    Text("Angka Resmi Desktop (Terposting)", style = MaterialTheme.typography.titleMedium)
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val twoCol = maxWidth >= 300.dp && fontScale < 1.6f
                        if (twoCol) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                                    BentoMetricCard(
                                        title = "Kas Resmi",
                                        valueText = formatIdrMinor(snap.cashMinor),
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    BentoMetricCard(
                                        title = "Laba Periode",
                                        valueText = formatIdrMinor(snap.profitMinor),
                                        accentColor = semantic.income,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                                    BentoMetricCard(
                                        title = "Piutang (AR)",
                                        valueText = formatIdrMinor(snap.arMinor),
                                        modifier = Modifier.weight(1f),
                                    )
                                    BentoMetricCard(
                                        title = "Utang (AP)",
                                        valueText = formatIdrMinor(snap.apMinor),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                BentoMetricCard("Kas Resmi", formatIdrMinor(snap.cashMinor), accentColor = MaterialTheme.colorScheme.primary)
                                BentoMetricCard("Laba Periode", formatIdrMinor(snap.profitMinor), accentColor = semantic.income)
                                BentoMetricCard("Piutang (AR)", formatIdrMinor(snap.arMinor))
                                BentoMetricCard("Utang (AP)", formatIdrMinor(snap.apMinor))
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(
                    modifier = Modifier.padding(AppSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    StatusPill(
                        label = "Antrean Lapangan (Terpisah dari Saldo Resmi)",
                        icon = Icons.Outlined.PendingActions,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "$pendingCount draf transaksi • ${state.posCounts.size} tutup kasir POS • ${state.stockItems.size} stok opname",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }

        item {
            Text("Aksi Cepat Cabang", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Button(
                    onClick = onOpenCapture,
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Catat Biaya / Reimbursement / Faktur Draf") }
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
    if (state.captures.isEmpty() && state.posCounts.isEmpty()) {
        Column(modifier = Modifier.padding(AppSpacing.screen)) {
            EmptyStateCard(
                title = "Belum ada aktivitas cabang",
                description = "Catat biaya lapangan, reimbursement, atau hitung kas POS harian.",
                actionLabel = "Catat Capture",
                onAction = onOpenCapture,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.screen,
            top = AppSpacing.screen,
            end = AppSpacing.screen,
            bottom = 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        items(state.captures, key = { it.id }) { cap ->
            val (bg, fg, icon, statusLabel) = when (cap.state) {
                FfiCaptureState.POSTED -> listOf(semantic.incomeContainer, semantic.income, Icons.Outlined.CheckCircleOutline, "Diposting #${cap.desktopJournalId ?: "-"}")
                FfiCaptureState.REJECTED, FfiCaptureState.CONFLICT -> listOf(semantic.expenseContainer, semantic.expense, Icons.Outlined.ErrorOutline, cap.state.name)
                else -> listOf(semantic.warningContainer, semantic.warning, Icons.Outlined.PendingActions, cap.state.name)
            }
            @Suppress("UNCHECKED_CAST")
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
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
                        Text("${cap.branchId} • ${cap.note}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(formatIdrMinor(cap.amountMinor), style = MaterialTheme.typography.titleMedium)
                    }
                    Text("${cap.localDate} • ${cap.counterparty.ifBlank { cap.kind.name }}", style = MaterialTheme.typography.bodyMedium)
                    StatusPill(
                        label = statusLabel as String,
                        icon = icon as androidx.compose.ui.graphics.vector.ImageVector,
                        containerColor = bg as androidx.compose.ui.graphics.Color,
                        contentColor = fg as androidx.compose.ui.graphics.Color,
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
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(AppSpacing.screen), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text("Kas POS ${pos.branchId} • ${pos.localDate}", style = MaterialTheme.typography.titleMedium)
                    Text("Ekspektasi: ${formatIdrMinor(pos.expectedCashMinor)} • Fisik: ${formatIdrMinor(pos.physicalCountMinor)}")
                    Text(
                        "Selisih (Variance): ${formatIdrMinor(pos.varianceMinor)}",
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
            bottom = 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        item {
            Text("Brankas Bukti Terenkripsi", style = MaterialTheme.typography.titleLarge)
            Row(modifier = Modifier.padding(top = AppSpacing.sm), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Button(onClick = onCaptureCamera, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Kamera")
                }
                OutlinedButton(onClick = onPickPhoto, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Pilih Berkas")
                }
            }
        }

        if (state.evidenceList.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum ada bukti tersimpan",
                    description = "Foto atau pilih struk/faktur. Semua berkas dienkripsi AEAD lokal dan di-hash SHA-256.",
                )
            }
        } else {
            items(state.evidenceList, key = { it.id }) { ev ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(AppSpacing.screen), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        Text(ev.vendor.ifBlank { "Menunggu verifikasi manual" }, style = MaterialTheme.typography.titleMedium)
                        Text("Tanggal: ${ev.docDate.ifBlank { "-" }} • Nominal: ${ev.totalMinor?.let(::formatIdrMinor) ?: "Belum diisi"}")
                        Text("SHA-256: ${ev.sha256.take(16)}… • Status: ${if (ev.reviewed) "Terverifikasi" else "Perlu Tinjauan"}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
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
    var passphrase by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Text("Pertukaran Data Desktop (.fplus)", style = MaterialTheme.typography.titleLarge)
        Text(
            "Transfer offline terenkripsi AEAD & bertanda tangan Ed25519 antara Android dan FinancePlus Desktop Windows. Ekspor tidak berarti sudah diposting sampai disetujui di desktop.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = passphrase,
            onValueChange = { passphrase = it },
            label = { Text("Kata sandi paket .fplus (minimal 6 karakter)") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = { onExportFplus(passphrase) },
            enabled = passphrase.length >= 6 && !state.isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        ) {
            Icon(Icons.Outlined.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Ekspor Antrean ke .fplus")
        }

        OutlinedButton(
            onClick = { onImportFplus(passphrase) },
            enabled = passphrase.length >= 6 && !state.isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
        ) {
            Icon(Icons.Outlined.UploadFile, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Impor Referensi / ACK / Snapshot (.fplus)")
        }

        HorizontalDivider()
        Text("Ekspor Sekunder (Baca Manusia / Mapping)", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            OutlinedButton(onClick = onExportCsv, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)) {
                Text("Ekspor CSV")
            }
            OutlinedButton(onClick = onExportPdf, enabled = state.report != null, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget)) {
                Text("Ekspor PDF")
            }
        }
        Spacer(Modifier.height(72.dp))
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
            Text("Catat Capture Cabang (${state.selectedBranchId})", style = MaterialTheme.typography.titleLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                listOf(
                    FfiCaptureKind.EXPENSE to "Biaya",
                    FfiCaptureKind.REIMBURSEMENT to "Reimbursement",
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
                ) { Text("Simpan Draf Capture") }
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
                        Text("Ekspektasi: ${formatIdrMinor(expected)}", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "Selisih (Variance): ${formatIdrMinor(variance)}",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium,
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
