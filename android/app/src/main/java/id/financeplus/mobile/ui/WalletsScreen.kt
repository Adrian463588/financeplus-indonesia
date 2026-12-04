package id.financeplus.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.financeplus.mobile.FinanceUiState
import id.financeplus.mobile.bridge.uniffi.FfiAccount
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiAccountSubtype
import id.financeplus.mobile.core.designsystem.AppEmptyState
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.designsystem.CurrencyAmountField
import id.financeplus.mobile.core.designsystem.FinanceMetricStrip
import id.financeplus.mobile.core.designsystem.FinancePanel
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import id.financeplus.mobile.core.designsystem.parseRupiahDigits
import java.math.BigInteger

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WalletsScreen(
    state: FinanceUiState,
    onAddWallet: (code: String, name: String, kind: FfiAccountKind, subtype: FfiAccountSubtype, openingMinor: Long) -> Unit,
    onBack: () -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    val assets = state.accounts.filter { it.kind == FfiAccountKind.ASSET }
    val liabilities = state.accounts.filter { it.kind == FfiAccountKind.LIABILITY }
    val hidden = state.prefs.hideBalances
    val assetTotal = assets.fold(BigInteger.ZERO) { sum, account -> sum + account.balanceMinor.toBigInteger() }
    val liabilityTotal = liabilities.fold(BigInteger.ZERO) { sum, account -> sum + account.balanceMinor.toBigInteger() }
    val cashAccounts = setOf(FfiAccountSubtype.CASH, FfiAccountSubtype.BANK, FfiAccountSubtype.EWALLET)
    val groups = listOf(
        "Kas & Bank" to assets.filter { it.subtype in cashAccounts },
        "Piutang" to assets.filter { it.subtype == FfiAccountSubtype.RECEIVABLE },
        "Aset lain" to assets.filter { it.subtype !in cashAccounts && it.subtype != FfiAccountSubtype.RECEIVABLE },
        "Utang & Kartu Kredit" to liabilities,
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
            }
            Text(
                "Dompet & Rekening",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showAdd = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah rekening")
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.screen,
                end = AppSpacing.screen,
                bottom = AppSpacing.listEnd,
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            item {
                FinancePanel {
                    Text("Kekayaan Bersih", style = MaterialTheme.typography.titleSmall)
                    Text(totalLabel(assetTotal - liabilityTotal, hidden), style = MaterialTheme.typography.displaySmall)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FinanceMetricStrip(
                        listOf(
                            "Total Aset" to totalLabel(assetTotal, hidden),
                            "Total Kewajiban" to totalLabel(liabilityTotal, hidden),
                        ),
                    )
                }
            }

            if (assets.isEmpty() && liabilities.isEmpty()) {
                item {
                    AppEmptyState(
                        title = "Belum ada rekening",
                        description = "Tambahkan rekening untuk melihat saldo di sini.",
                    )
                }
            }

            groups.filter { it.second.isNotEmpty() }.forEach { (label, accounts) ->
                item(key = label) { Text(label, style = MaterialTheme.typography.titleMedium) }
                items(accounts, key = { it.id }) { account ->
                    WalletRow(account, hidden)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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

private fun totalLabel(total: BigInteger, hidden: Boolean): String =
    if (hidden) "Rp •••" else formatIdrMinor(total)

@Composable
private fun WalletRow(account: FfiAccount, hidden: Boolean) {
    val (label, icon) = when (account.subtype) {
        FfiAccountSubtype.CASH -> "Tunai" to Icons.Outlined.Payments
        FfiAccountSubtype.BANK -> "Bank" to Icons.Outlined.AccountBalance
        FfiAccountSubtype.EWALLET -> "Dompet digital" to Icons.Outlined.AccountBalanceWallet
        FfiAccountSubtype.CREDIT_CARD -> "Kartu kredit" to Icons.Outlined.CreditCard
        FfiAccountSubtype.RECEIVABLE -> "Piutang" to Icons.AutoMirrored.Outlined.ReceiptLong
        FfiAccountSubtype.PAYABLE -> "Utang" to Icons.AutoMirrored.Outlined.ReceiptLong
        FfiAccountSubtype.GENERAL -> "Rekening" to Icons.Outlined.AccountBalanceWallet
    }
    val colors = LocalFinanceSemanticColors.current
    val liability = account.kind == FfiAccountKind.LIABILITY
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).background(
                if (liability) colors.expenseContainer else MaterialTheme.colorScheme.primaryContainer,
                CircleShape,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (liability) colors.expense else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(account.name, style = MaterialTheme.typography.titleSmall)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            visibleIdr(account.balanceMinor, hidden),
            modifier = Modifier.weight(0.72f),
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            textAlign = TextAlign.End,
        )
    }
}
