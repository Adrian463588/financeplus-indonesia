package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAllocationBucket
import id.financeplus.mobile.bridge.uniffi.FfiBucketInput
import id.financeplus.mobile.bridge.uniffi.FfiBucketType
import id.financeplus.mobile.bridge.uniffi.FfiSalaryPreset
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.CurrencyAmountField
import id.financeplus.mobile.core.designsystem.ErrorBanner
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.parseRupiahDigits

fun salaryPresetLabel(preset: FfiSalaryPreset): String = when (preset) {
    FfiSalaryPreset.PARETO80_20 -> "Pareto 80/20"
    FfiSalaryPreset.CLASSIC50_30_20 -> "Klasik 50/30/20"
    FfiSalaryPreset.WEALTH_BUILDER50_20_20_10 -> "50/20/20/10"
    FfiSalaryPreset.STARTER70_20_10 -> "70/20/10"
    FfiSalaryPreset.CUSTOM -> "Kustom"
}

fun bucketTypeLabel(type: FfiBucketType): String = when (type) {
    FfiBucketType.NEEDS -> "Kebutuhan"
    FfiBucketType.WANTS -> "Keinginan"
    FfiBucketType.EMERGENCY_FUND -> "Dana Darurat"
    FfiBucketType.INVESTMENT -> "Investasi"
    FfiBucketType.GIVING -> "Donasi"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SalarySetupSheet(
    state: FinanceUiState,
    onPreviewSplit: (Long, FfiSalaryPreset, List<FfiBucketInput>, Boolean) -> List<FfiAllocationBucket>,
    onSavePlan: (
        netIncomeMinor: Long,
        sideIncomeMinor: Long,
        preset: FfiSalaryPreset,
        customBuckets: List<FfiBucketInput>,
        paydayDay: UInt,
        efMultiplierMonths: UInt,
        autoCascadeEf: Boolean,
    ) -> Unit,
    onSetCategoryBucket: (accountCode: String, bucketType: FfiBucketType) -> Unit,
    onDismiss: () -> Unit,
) {
    val existing = state.salaryPlan
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantic = LocalFinanceSemanticColors.current

    var netDigits by rememberSaveable { mutableStateOf(existing?.netIncomeMinor?.takeIf { it > 0 }?.toString() ?: "") }
    var sideDigits by rememberSaveable { mutableStateOf(existing?.sideIncomeMinor?.takeIf { it > 0 }?.toString() ?: "") }
    var selectedPreset by rememberSaveable { mutableStateOf(existing?.preset ?: FfiSalaryPreset.WEALTH_BUILDER50_20_20_10) }
    var paydayText by rememberSaveable { mutableStateOf((existing?.paydayDay ?: 1u).toString()) }
    var efMonths by rememberSaveable { mutableIntStateOf((existing?.efMultiplierMonths ?: 6u).toInt()) }
    var autoCascade by rememberSaveable { mutableStateOf(existing?.autoCascadeEf ?: false) }

    var customNeedsPct by rememberSaveable { mutableStateOf("50") }
    var customWantsPct by rememberSaveable { mutableStateOf("20") }
    var customEfPct by rememberSaveable { mutableStateOf("15") }
    var customInvPct by rememberSaveable { mutableStateOf("15") }

    val netMinor = parseRupiahDigits(netDigits) ?: 0L
    val sideMinor = parseRupiahDigits(sideDigits) ?: 0L
    val totalIncome = netMinor + sideMinor
    val paydayInt = paydayText.toIntOrNull()?.coerceIn(1, 31) ?: 1

    val customInputs = remember(customNeedsPct, customWantsPct, customEfPct, customInvPct) {
        listOf(
            FfiBucketInput(FfiBucketType.NEEDS, "Kebutuhan Harian", (customNeedsPct.toUByteOrNull() ?: 0u)),
            FfiBucketInput(FfiBucketType.WANTS, "Gaya Hidup", (customWantsPct.toUByteOrNull() ?: 0u)),
            FfiBucketInput(FfiBucketType.EMERGENCY_FUND, "Dana Darurat", (customEfPct.toUByteOrNull() ?: 0u)),
            FfiBucketInput(FfiBucketType.INVESTMENT, "Investasi", (customInvPct.toUByteOrNull() ?: 0u)),
        )
    }
    val customSum = customInputs.sumOf { it.percent.toInt() }
    val customValid = selectedPreset != FfiSalaryPreset.CUSTOM || customSum == 100

    val previewError = remember(totalIncome, selectedPreset, customInputs, autoCascade) {
        if (!customValid) "Total persentase kustom harus tepat 100% (saat ini $customSum%)." else null
    }
    val previewBuckets = remember(totalIncome, selectedPreset, customInputs, autoCascade) {
        if (!customValid) emptyList()
        else runCatching { onPreviewSplit(totalIncome, selectedPreset, customInputs, autoCascade) }.getOrDefault(emptyList())
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.screen),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Rencana Alokasi Gaji", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss, modifier = Modifier.size(AppSpacing.minTouchTarget)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Tutup pengaturan gaji")
                }
            }
            if (previewError != null) {
                ErrorBanner(
                    message = previewError,
                    modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                CurrencyAmountField(
                    digitsValue = netDigits,
                    onDigitsChange = { netDigits = it },
                    label = "Gaji bersih bulanan",
                    imeAction = ImeAction.Next,
                )
                CurrencyAmountField(
                    digitsValue = sideDigits,
                    onDigitsChange = { sideDigits = it },
                    label = "Pendapatan sampingan / bonus (opsional)",
                    imeAction = ImeAction.Done,
                )

                Text("Pilih Kerangka Alokasi", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    FfiSalaryPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = { selectedPreset = preset },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                            label = { Text(salaryPresetLabel(preset)) },
                        )
                    }
                }

                if (selectedPreset == FfiSalaryPreset.CUSTOM) {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        PercentField("Kebutuhan %", customNeedsPct, { customNeedsPct = it }, Modifier.weight(1f))
                        PercentField("Keinginan %", customWantsPct, { customWantsPct = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        PercentField("Darurat %", customEfPct, { customEfPct = it }, Modifier.weight(1f))
                        PercentField("Investasi %", customInvPct, { customInvPct = it }, Modifier.weight(1f))
                    }
                }

                if (previewBuckets.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            Text(
                                "Simulasi Distribusi (Hamilton · presisi penuh)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            previewBuckets.forEach { b ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${b.label} (${b.percent}%)", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        formatIdrMinor(b.allocatedMinor),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Siklus Gajian & Dana Darurat", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = paydayText,
                    onValueChange = { paydayText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Tanggal gajian (1–31)") },
                    supportingText = { Text("Tanggal 31 otomatis menyesuaikan akhir Februari / bulan 30 hari.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    listOf(
                        6 to "Lajang (6 bln)",
                        9 to "Keluarga (9 bln)",
                        12 to "Freelancer (12 bln)",
                    ).forEach { (months, label) ->
                        FilterChip(
                            selected = efMonths == months,
                            onClick = { efMonths = months },
                            modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Alihkan ke Investasi jika penuh", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Porsi Dana Darurat otomatis mengalir ke Investasi saat target 100% tercapai.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = autoCascade, onCheckedChange = { autoCascade = it })
                }

                if (state.categoryBuckets.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Pemetaan Kategori Pengeluaran", style = MaterialTheme.typography.titleSmall)
                    state.categoryBuckets.forEach { map ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(map.accountName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                                listOf(FfiBucketType.NEEDS, FfiBucketType.WANTS, FfiBucketType.GIVING).forEach { bt ->
                                    FilterChip(
                                        selected = map.bucketType == bt,
                                        onClick = { onSetCategoryBucket(map.accountCode, bt) },
                                        label = { Text(bucketTypeLabel(bt)) },
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(AppSpacing.sm))
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 2.dp,
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.screen, vertical = AppSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Batal") }
                    Button(
                        onClick = {
                            onSavePlan(
                                netMinor,
                                sideMinor,
                                selectedPreset,
                                customInputs,
                                paydayInt.toUInt(),
                                efMonths.toUInt(),
                                autoCascade,
                            )
                        },
                        enabled = customValid && !state.isBusy,
                        modifier = Modifier.weight(2f).heightIn(min = AppSpacing.minTouchTarget),
                    ) {
                        Text(if (totalIncome > 0L) "Simpan Rencana" else "Simpan (Tanpa Gaji)")
                    }
                }
            }
            if (state.personalAnalytics?.emergencyFund?.recommendCascadeToInvestment == true) {
                Text(
                    "Dana Darurat Anda sudah 100% tercapai — disarankan mengaktifkan pengalihan ke Investasi.",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.income,
                    modifier = Modifier.padding(horizontal = AppSpacing.screen, vertical = AppSpacing.xs),
                )
            }
        }
    }
}

@Composable
private fun PercentField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(3)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier,
    )
}
