package id.financeplus.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiAccountSubtype
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.CurrencyAmountField
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.parseRupiahDigits

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WalletsScreen(
    state: FinanceUiState,
    onAddWallet: (code: String, name: String, kind: FfiAccountKind, subtype: FfiAccountSubtype, openingMinor: Long) -> Unit,
    onBack: () -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    val wallets = state.accounts.filter {
        it.kind == FfiAccountKind.ASSET || it.kind == FfiAccountKind.LIABILITY
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                }
                Text("Dompet & Rekening", style = MaterialTheme.typography.titleLarge)
            }
            Button(
                onClick = { showAdd = true },
                modifier = Modifier
                    .padding(end = AppSpacing.sm)
                    .heightIn(min = AppSpacing.minTouchTarget),
            ) {
                Text("Tambah")
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.screen,
                end = AppSpacing.screen,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            items(wallets, key = { it.id }) { acc ->
                val subtypeLabel = when (acc.subtype) {
                    FfiAccountSubtype.CASH -> "Tunai"
                    FfiAccountSubtype.BANK -> "Bank"
                    FfiAccountSubtype.EWALLET -> "Dompet Digital"
                    FfiAccountSubtype.CREDIT_CARD -> "Kartu Kredit"
                    else -> acc.subtype.name
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.screen),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${acc.code} • ${acc.name}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                subtypeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            formatIdrMinor(acc.balanceMinor),
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        var code by remember { mutableStateOf("1140") }
        var name by remember { mutableStateOf("") }
        var openingDigits by remember { mutableStateOf("0") }
        var subtype by remember { mutableStateOf(FfiAccountSubtype.BANK) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Tambah Dompet / Rekening") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        listOf(
                            FfiAccountSubtype.CASH to "Tunai",
                            FfiAccountSubtype.BANK to "Bank",
                            FfiAccountSubtype.EWALLET to "E-Wallet",
                            FfiAccountSubtype.CREDIT_CARD to "Kartu Kredit",
                        ).forEach { (st, lbl) ->
                            FilterChip(
                                selected = subtype == st,
                                onClick = { subtype = st },
                                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                                label = { Text(lbl) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Kode akun (unik)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama dompet") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CurrencyAmountField(
                        digitsValue = openingDigits,
                        onDigitsChange = { openingDigits = it },
                        label = "Saldo awal",
                        imeAction = ImeAction.Done,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val kind = if (subtype == FfiAccountSubtype.CREDIT_CARD) FfiAccountKind.LIABILITY else FfiAccountKind.ASSET
                        onAddWallet(code, name, kind, subtype, parseRupiahDigits(openingDigits) ?: 0L)
                        showAdd = false
                    },
                    enabled = code.isNotBlank() && name.isNotBlank(),
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAdd = false },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text("Batal") }
            },
        )
    }
}
