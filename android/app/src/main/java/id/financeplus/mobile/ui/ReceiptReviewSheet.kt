package id.financeplus.mobile.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.ActiveReceiptReview
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiBucketType
import id.financeplus.mobile.bridge.uniffi.FfiExtractedReceipt
import id.financeplus.mobile.bridge.uniffi.FfiReceiptLineItemDraft
import id.financeplus.mobile.bridge.uniffi.FfiReceiptMathStatus
import id.financeplus.mobile.bridge.uniffi.FfiReceiptTxType
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.StatusPill
import id.financeplus.mobile.core.designsystem.bpsPercentLabel
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.formatIndonesianDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptReviewSheet(
    state: FinanceUiState,
    review: ActiveReceiptReview,
    onUpdateDraft: (FfiExtractedReceipt, Boolean) -> Unit,
    onEnhanceCloud: () -> Unit,
    onConfirm: (draft: FfiExtractedReceipt, walletCode: String, splitMixed: Boolean, learnRule: Boolean, note: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val semantic = LocalFinanceSemanticColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val wallets = remember(state.accounts) {
        state.accounts.filter { it.kind == FfiAccountKind.ASSET && it.code !in setOf("1150", "1160") }
    }
    var selectedWallet by remember { mutableStateOf(wallets.firstOrNull()?.code ?: "1100") }
    var merchant by remember(review.queueId) { mutableStateOf(review.draft.merchant) }
    var totalText by remember(review.queueId) { mutableStateOf(review.draft.grandTotalMinor.toString()) }
    var dateText by remember(review.queueId) { mutableStateOf(review.draft.occurredDate) }
    var noteText by remember(review.queueId) { mutableStateOf("") }
    var learnRule by remember(review.queueId) { mutableStateOf(true) }
    var showImage by remember { mutableStateOf(review.imageBytes != null) }
    var showFees by remember { mutableStateOf(false) }
    var showRedacted by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val previewBitmap = remember(review.imageBytes) {
        review.imageBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    val liveDraft = review.draft.copy(
        merchant = merchant,
        grandTotalMinor = totalText.filter(Char::isDigit).toLongOrNull() ?: 0L,
        occurredDate = dateText.ifBlank { review.draft.occurredDate },
    )
    val hidden = state.prefs.hideBalances
    val confidencePct = (review.draft.confidence.overallBps.toInt() / 100)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tinjau Struk AI", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Keyakinan $confidencePct% · ${review.draft.serviceType.name.replace('_', ' ')}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Tutup")
                }
            }

            // Status pills: Math verification + Top-up transfer indicator
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                when (review.draft.mathStatus) {
                    FfiReceiptMathStatus.MATH_VERIFIED -> StatusPill(
                        label = "MATH_VERIFIED",
                        containerColor = semantic.incomeContainer,
                        contentColor = semantic.income,
                        icon = Icons.Outlined.CheckCircleOutline,
                    )
                    FfiReceiptMathStatus.ROUNDING_ADJUSTED -> StatusPill(
                        label = "Pembulatan ${formatIdrMinor(review.draft.mathDeltaMinor)}",
                        containerColor = semantic.warningContainer,
                        contentColor = semantic.warning,
                        icon = Icons.Outlined.WarningAmber,
                    )
                    FfiReceiptMathStatus.NEEDS_REVIEW -> StatusPill(
                        label = if (review.draft.mathDeltaMinor > 0) "Selisih ${formatIdrMinor(review.draft.mathDeltaMinor)}" else "Perlu Tinjau",
                        containerColor = semantic.expenseContainer,
                        contentColor = semantic.expense,
                        icon = Icons.Outlined.ErrorOutline,
                    )
                }
                if (review.draft.txType == FfiReceiptTxType.WALLET_TOPUP) {
                    StatusPill(
                        label = "Transfer Top-Up (Bukan Biaya Hidup)",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        icon = Icons.Outlined.SwapHoriz,
                    )
                }
            }

            // Duplicate warning banner
            review.duplicate?.let { dup ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = semantic.warningContainer,
                    border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.5f)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm)) {
                        Text(
                            "Peringatan kemungkinan duplikat",
                            style = MaterialTheme.typography.titleSmall,
                            color = semantic.warning,
                        )
                        Text(
                            "${dup.matchReason} · ${dup.merchant} (${formatIndonesianDate(dup.occurredDate)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Live Salary Allocation & Safe-to-Spend Impact Banner
            review.impact?.let { imp ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (imp.pushesOverPace) semantic.warningContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            if (imp.excludedAsTransfer) "Dampak Anggaran: Tidak Mengubah Biaya Hidup"
                            else "Dampak Alokasi Gaji (${bucketShortLabel(imp.targetBucket)})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (!imp.excludedAsTransfer && !hidden) {
                            Text(
                                "Pemakaian: ${bpsPercentLabel(imp.beforeUtilizationBps)} → ${bpsPercentLabel(imp.afterUtilizationBps)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                "Aman/hari: ${formatIdrMinor(imp.beforeSafeToSpendMinor)} → ${formatIdrMinor(imp.afterSafeToSpendMinor)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (imp.pushesOverPace) {
                                Text(
                                    "Peringatan: transaksi ini mendorong Burn Rate > 105%.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.warning,
                                )
                            }
                        }
                    }
                }
            }

            // Collapsible Zoomable Receipt Image Preview with total bounding-box highlight
            if (previewBitmap != null) {
                OutlinedButton(
                    onClick = { showImage = !showImage },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                ) {
                    Icon(if (showImage) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
                    Text(if (showImage) " Sembunyikan Pratinjau Struk" else " Lihat Pratinjau Struk")
                }
                AnimatedVisibility(visible = showImage) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.06f))
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    zoom = (zoom * gestureZoom).coerceIn(1f, 3.5f)
                                    if (zoom > 1f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            },
                    ) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = "Foto struk hasil pindai",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .graphicsLayer(
                                    scaleX = zoom,
                                    scaleY = zoom,
                                    translationX = offsetX,
                                    translationY = offsetY,
                                ),
                        )
                        review.totalBox?.let { box ->
                            Canvas(
                                modifier = Modifier.matchParentSize().graphicsLayer(
                                    scaleX = zoom,
                                    scaleY = zoom,
                                    translationX = offsetX,
                                    translationY = offsetY,
                                ),
                            ) {
                                drawRect(
                                    color = Color(0xFF18794E),
                                    topLeft = Offset(box.left * size.width, box.top * size.height),
                                    size = Size((box.right - box.left) * size.width, (box.bottom - box.top) * size.height),
                                    style = Stroke(width = 3.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }

            // Core editable fields
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("Merchant / Toko") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = it.filter(Char::isDigit) },
                    label = { Text("Total Bayar (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Tanggal (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "Pratinjau nominal: ${if (hidden) "Rp •••••••" else formatIdrMinor(liveDraft.grandTotalMinor)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            // Payment wallet selector
            Text("Dompet / Rekening Pembayaran", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                wallets.forEach { w ->
                    FilterChip(
                        selected = selectedWallet == w.code,
                        onClick = { selectedWallet = w.code },
                        label = { Text(w.name) },
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                }
            }

            // Low-confidence cloud assist CTA (respects privacy opt-in)
            if (confidencePct < 60) {
                OutlinedButton(
                    onClick = onEnhanceCloud,
                    modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
                ) {
                    Text(
                        if (state.cloudByokConfigured) "Perjelas dengan Cloud AI (PII tersamarkan)"
                        else "Keyakinan rendah · Aktifkan Cloud Opsional di Pengaturan",
                    )
                }
            }

            // Hypermart Mixed-Basket Split Editor
            if (review.draft.lineItems.isNotEmpty()) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Item Struk & Split Keranjang", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = review.splitMixedBasket,
                        onCheckedChange = { onUpdateDraft(liveDraft, it) },
                    )
                }
                if (review.splitMixedBasket) {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        TextButton(onClick = {
                            val updated = liveDraft.copy(
                                lineItems = liveDraft.lineItems.map { it.copy(bucketType = FfiBucketType.NEEDS, accountCode = "6130") },
                            )
                            onUpdateDraft(updated, true)
                        }) { Text("Semua Kebutuhan") }
                        TextButton(onClick = {
                            val updated = liveDraft.copy(
                                lineItems = liveDraft.lineItems.map { it.copy(bucketType = FfiBucketType.WANTS, accountCode = "6140") },
                            )
                            onUpdateDraft(updated, true)
                        }) { Text("Semua Keinginan") }
                    }
                    review.draft.lineItems.forEachIndexed { idx, item ->
                        LineItemSplitRow(
                            item = item,
                            hidden = hidden,
                            onFlip = { targetBucket ->
                                val acc = if (targetBucket == FfiBucketType.NEEDS) "6130" else "6140"
                                val nextItems = liveDraft.lineItems.toMutableList()
                                nextItems[idx] = item.copy(bucketType = targetBucket, accountCode = acc)
                                onUpdateDraft(liveDraft.copy(lineItems = nextItems), true)
                            },
                        )
                    }
                }
            }

            // Fee Breakdown Accordion
            OutlinedButton(
                onClick = { showFees = !showFees },
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
            ) {
                Text(if (showFees) "Tutup Rincian Biaya & Diskon" else "Rincian Biaya, Pajak & Diskon")
            }
            AnimatedVisibility(visible = showFees) {
                val f = review.draft.fees
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        FeeRow("Subtotal", f.subtotalMinor, hidden)
                        FeeRow("Pajak (PPN/PB1)", f.taxMinor, hidden)
                        FeeRow("Biaya Layanan", f.serviceFeeMinor, hidden)
                        FeeRow("Ongkos Kirim", f.deliveryFeeMinor, hidden)
                        FeeRow("Biaya Platform/Kemasan", f.platformFeeMinor, hidden)
                        FeeRow("Tip", f.tipMinor, hidden)
                        FeeRow("Diskon / Voucher", -f.discountMinor, hidden)
                        FeeRow("Pembulatan", f.roundingMinor, hidden)
                    }
                }
            }

            // Redacted text preview expander
            if (review.draft.rawTextRedacted.isNotBlank()) {
                TextButton(onClick = { showRedacted = !showRedacted }) {
                    Text(
                        if (showRedacted) "Sembunyikan Teks OCR (${review.draft.detectedPiiCount} PII disamarkan)"
                        else "Lihat Teks OCR (${review.draft.detectedPiiCount} PII disamarkan)",
                    )
                }
                AnimatedVisibility(visible = showRedacted) {
                    Text(
                        review.draft.rawTextRedacted,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                            .padding(AppSpacing.sm),
                    )
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Catatan tambahan (opsional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Pelajari aturan kategori merchant ini", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = learnRule, onCheckedChange = { learnRule = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Batal") }
                Button(
                    onClick = {
                        onConfirm(liveDraft, selectedWallet, review.splitMixedBasket, learnRule, noteText)
                    },
                    enabled = liveDraft.grandTotalMinor > 0 && !state.isBusy,
                    modifier = Modifier.weight(1.4f).heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Konfirmasi & Simpan") }
            }
        }
    }
}

@Composable
private fun LineItemSplitRow(
    item: FfiReceiptLineItemDraft,
    hidden: Boolean,
    onFlip: (FfiBucketType) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Text(
                if (hidden) "Rp •••" else formatIdrMinor(item.lineTotalMinor),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilterChip(
            selected = item.bucketType == FfiBucketType.NEEDS,
            onClick = { onFlip(FfiBucketType.NEEDS) },
            label = { Text("Kebutuhan") },
        )
        FilterChip(
            selected = item.bucketType == FfiBucketType.WANTS,
            onClick = { onFlip(FfiBucketType.WANTS) },
            label = { Text("Keinginan") },
        )
    }
}

@Composable
private fun FeeRow(label: String, amount: Long, hidden: Boolean) {
    if (amount == 0L) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (hidden) "Rp •••" else formatIdrMinor(amount),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

private fun bucketShortLabel(bucket: FfiBucketType): String = when (bucket) {
    FfiBucketType.NEEDS -> "Kebutuhan"
    FfiBucketType.WANTS -> "Keinginan"
    FfiBucketType.EMERGENCY_FUND -> "Dana Darurat"
    FfiBucketType.INVESTMENT -> "Investasi"
    FfiBucketType.GIVING -> "Donasi"
}
