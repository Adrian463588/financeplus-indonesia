package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiRolloverPolicy
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.CurrencyAmountField
import id.financeplus.mobile.core.designsystem.FinanceChartCard
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.ParetoBarData
import id.financeplus.mobile.core.designsystem.ParetoComboChart
import id.financeplus.mobile.core.designsystem.bpsPercentLabel
import id.financeplus.mobile.core.designsystem.parseRupiahDigits

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WealthLabSheet(
    state: FinanceUiState,
    onDismiss: () -> Unit,
    onSaveEnvelope: (categoryCode: String, policy: FfiRolloverPolicy, locked: Boolean, reserveMinor: Long) -> Unit,
    onSaveDebt: (name: String, isReceivable: Boolean, principalMinor: Long, annualRateBps: Long, minPayMinor: Long, dueDay: UInt) -> Unit,
    onDeleteDebt: (id: String) -> Unit,
    onSaveHolding: (assetClass: String, label: String, valueMinor: Long, targetWeightBps: Long, goldWeightMg: Long) -> Unit,
    onDeleteHolding: (id: String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onExportQif: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleOppCost: (Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantic = LocalFinanceSemanticColors.current
    val hidden = state.prefs.hideBalances
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selectedParetoKey by remember { mutableStateOf<String?>(null) }
    var showAddDebt by remember { mutableStateOf(false) }
    var showAddHolding by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lab Kekayaan", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Analisis 80/20, Aset, Amplop & Utang",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Tutup")
                }
            }

            val tabs = listOf("Analisis 80/20", "Aset & Utang")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }

            when (tab) {
                0 -> {
                    val pareto = state.paretoAnalysis
                    FinanceChartCard(
                        title = "Pengeluaran 80/20",
                        subtitle = if (pareto == null || pareto.totalMinor <= 0L) {
                            "Belum ada pengeluaran konsumsi bulan ini."
                        } else {
                            "${pareto.vitalFewCount} dari ${pareto.totalCategories} kategori = ${bpsPercentLabel(pareto.vitalFewShareBps)} pengeluaran"
                        },
                    ) {
                        val bars = pareto?.entries?.map {
                            ParetoBarData(it.key, it.label, it.amountMinor, it.cumulativeBps, it.isVitalFew)
                        } ?: emptyList()
                        ParetoComboChart(
                            entries = bars,
                            hideValues = hidden,
                            selectedKey = selectedParetoKey,
                            onSelect = { selectedParetoKey = it },
                        )
                        if (pareto != null && pareto.totalMinor > 0L) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            ) {
                                Column(
                                    modifier = Modifier.padding(AppSpacing.md),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text("Simulasi Hemat 15%", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Potensi hemat: ${visibleIdr(pareto.trim15MonthlySavingMinor, hidden)}/bln",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Portofolio Aset", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showAddHolding = true }) { Text("+ Tambah Aset") }
                    }
                    if (state.holdings.isEmpty()) {
                        Text(
                            "Belum ada aset investasi yang dicatat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.holdings.forEach { h ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(h.label, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${visibleIdr(h.valueMinor, hidden)}${if (h.goldWeightMg > 0L) " · ${h.goldWeightMg / 1000.0}g emas" else ""}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteHolding(h.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Hapus aset")
                                    }
                                }
                            }
                        }
                    }

                    Text("Kebijakan Amplop", style = MaterialTheme.typography.titleMedium)
                    if (state.budgets.isEmpty()) {
                        Text(
                            "Atur anggaran kategori di tab Anggaran untuk mengelola kebijakan sisa dana.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val policies = listOf(
                        FfiRolloverPolicy.RESET to "Reset",
                        FfiRolloverPolicy.CARRY_POSITIVE to "Carry+",
                        FfiRolloverPolicy.CARRY_SIGNED to "Carry±",
                        FfiRolloverPolicy.SWEEP_TO_WEALTH to "Sweep",
                    )
                    state.budgets.forEach { b ->
                        val cfg = state.envelopeConfigs.firstOrNull { it.categoryCode == b.categoryCode }
                        val currentPolicy = cfg?.rolloverPolicy ?: FfiRolloverPolicy.RESET
                        val locked = cfg?.reserveLocked ?: false
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        b.categoryName,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        if (locked) "Terkunci" else "Bebas",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Switch(
                                        checked = locked,
                                        onCheckedChange = {
                                            onSaveEnvelope(b.categoryCode, currentPolicy, it, if (it) b.limitMinor else 0L)
                                        },
                                    )
                                }
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    policies.forEachIndexed { idx, (p, lbl) ->
                                        SegmentedButton(
                                            selected = currentPolicy == p,
                                            onClick = { onSaveEnvelope(b.categoryCode, p, locked, if (locked) b.limitMinor else 0L) },
                                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = policies.size),
                                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                        ) {
                                            Text(
                                                lbl,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Utang", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showAddDebt = true }) { Text("+ Tambah") }
                    }
                    val activeDebtsCount = state.debts.count { !it.isReceivable }
                    if (activeDebtsCount >= 2) {
                        state.debtComparison?.let { cmp ->
                            if (cmp.avalanche.monthsToPayoff > 0u || cmp.snowball.monthsToPayoff > 0u) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                ) {
                                    Column(modifier = Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Avalanche vs Snowball", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Avalanche: ${cmp.avalanche.monthsToPayoff} bln · Bunga ${visibleIdr(cmp.avalanche.totalInterestMinor, hidden)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        )
                                        Text(
                                            "Snowball: ${cmp.snowball.monthsToPayoff} bln · Bunga ${visibleIdr(cmp.snowball.totalInterestMinor, hidden)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        )
                                        if (cmp.interestSavedAvalancheMinor > 0L) {
                                            Text(
                                                "Hemat bunga Avalanche: ${visibleIdr(cmp.interestSavedAvalancheMinor, hidden)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = semantic.income,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (state.debts.isEmpty()) {
                        Text(
                            "Tidak ada utang aktif.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.debts.forEach { d ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(AppSpacing.md),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            if (d.isReceivable) "${d.name} (Piutang)" else d.name,
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            "${visibleIdr(d.principalMinor, hidden)} · Bunga ${bpsPercentLabel(d.annualRateBps)}/thn",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteDebt(d.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Hapus utang")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.minTouchTarget),
            ) { Text("Selesai") }
        }
    }

    if (showAddDebt) {
        var name by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var rate by remember { mutableStateOf("12") }
        var minPay by remember { mutableStateOf("") }
        var isRec by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddDebt = false },
            title = { Text("Tambah Utang / Piutang") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama") }, singleLine = true)
                    CurrencyAmountField(digitsValue = amount, onDigitsChange = { amount = it }, label = "Pokok")
                    OutlinedTextField(value = rate, onValueChange = { rate = it.filter { c -> c.isDigit() } }, label = { Text("Bunga % / thn") }, singleLine = true)
                    CurrencyAmountField(digitsValue = minPay, onDigitsChange = { minPay = it }, label = "Cicilan min / bln")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Piutang (dipinjamkan)", modifier = Modifier.weight(1f))
                        Switch(checked = isRec, onCheckedChange = { isRec = it })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = parseRupiahDigits(amount) ?: 0L
                    val m = parseRupiahDigits(minPay) ?: 0L
                    val r = (rate.toLongOrNull() ?: 0L) * 100L
                    if (name.isNotBlank() && p > 0L) {
                        onSaveDebt(name.trim(), isRec, p, r, m, 15u)
                        showAddDebt = false
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddDebt = false }) { Text("Batal") } },
        )
    }

    if (showAddHolding) {
        var label by remember { mutableStateOf("") }
        var assetClass by remember { mutableStateOf("gold") }
        var valText by remember { mutableStateOf("") }
        var targetPct by remember { mutableStateOf("20") }
        var goldGrams by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddHolding = false },
            title = { Text("Tambah Aset Investasi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Nama aset (mis. Emas Antam)") }, singleLine = true)
                    OutlinedTextField(value = assetClass, onValueChange = { assetClass = it }, label = { Text("Kelas (money_market/index/gold)") }, singleLine = true)
                    CurrencyAmountField(digitsValue = valText, onDigitsChange = { valText = it }, label = "Nilai saat ini")
                    OutlinedTextField(value = targetPct, onValueChange = { targetPct = it.filter(Char::isDigit) }, label = { Text("Target bobot %") }, singleLine = true)
                    OutlinedTextField(value = goldGrams, onValueChange = { goldGrams = it }, label = { Text("Berat emas (gram, opsional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = parseRupiahDigits(valText) ?: 0L
                    val tb = ((targetPct.toLongOrNull() ?: 0L).coerceIn(0L, 100L)) * 100L
                    val mg = ((goldGrams.replace(',', '.').toDoubleOrNull() ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L)
                    if (label.isNotBlank() && v > 0L) {
                        onSaveHolding(assetClass.trim().ifBlank { "other" }, label.trim(), v, tb, mg)
                        showAddHolding = false
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddHolding = false }) { Text("Batal") } },
        )
    }
}
