package id.financeplus.mobile.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import id.financeplus.mobile.bridge.uniffi.FfiAccount
import id.financeplus.mobile.bridge.uniffi.FfiAccountKind
import id.financeplus.mobile.bridge.uniffi.FfiJournalEntry
import id.financeplus.mobile.core.designsystem.LocalFinanceSemanticColors
import id.financeplus.mobile.core.designsystem.TransactionListItem
import id.financeplus.mobile.core.designsystem.formatIdrMinor
import java.math.BigDecimal

internal enum class JournalMoneyDirection {
    INCOME, EXPENSE, NEUTRAL,
}

/** Presentation only. One-sided income/expense legs establish a sign for the displayed total. */
internal fun journalMoneyDirection(legs: List<Pair<FfiAccountKind?, Boolean>>): JournalMoneyDirection {
    if (legs.any { it.first == null }) return JournalMoneyDirection.NEUTRAL
    val flow = legs.filter { it.first == FfiAccountKind.REVENUE || it.first == FfiAccountKind.EXPENSE }
    if (flow.map { it.first }.distinct().size != 1) return JournalMoneyDirection.NEUTRAL
    val debit = flow.map { it.second }.distinct().singleOrNull() ?: return JournalMoneyDirection.NEUTRAL
    return if (debit) JournalMoneyDirection.EXPENSE else JournalMoneyDirection.INCOME
}

internal fun journalStatusLabel(status: String): String = when (status.lowercase()) {
    "posted" -> "Tercatat"
    "draft" -> "Draf"
    "reversed" -> "Dikoreksi"
    "void", "voided" -> "Dibatalkan"
    else -> "Status belum tersedia"
}

internal fun savingsRateLabel(bps: Long?): String =
    bps?.let { BigDecimal.valueOf(it, 2).stripTrailingZeros().toPlainString().replace('.', ',') + "%" } ?: "—"

internal fun visibleIdr(amount: Long, hidden: Boolean): String =
    if (hidden) "Rp •••" else formatIdrMinor(amount)

@Composable
internal fun JournalListRow(
    journal: FfiJournalEntry,
    accounts: Map<String, FfiAccount>,
    hideAmount: Boolean,
    onClick: () -> Unit,
    context: String? = null,
) {
    val semantic = LocalFinanceSemanticColors.current
    val lines = journal.lines.filter { it.debitMinor != 0L || it.creditMinor != 0L }
    val kinds = lines.map { accounts[it.accountCode]?.kind to (it.debitMinor > 0L) }
    val direction = journalMoneyDirection(kinds)
    val category = lines.mapNotNull { accounts[it.accountCode] }
        .firstOrNull { it.kind == FfiAccountKind.EXPENSE || it.kind == FfiAccountKind.REVENUE }
    val categoryName = category?.name?.lowercase().orEmpty()
    val isOpening = FfiAccountKind.EQUITY in kinds.map { it.first } && category == null
    val isTransfer = kinds.size == 2 && kinds.all { it.first == FfiAccountKind.ASSET }
    val icon = when {
        "makan" in categoryName || "minum" in categoryName -> Icons.Outlined.Restaurant
        "belanja" in categoryName -> Icons.Outlined.ShoppingBag
        isOpening -> Icons.Outlined.AccountBalanceWallet
        isTransfer -> Icons.Outlined.SwapHoriz
        category?.kind == FfiAccountKind.REVENUE -> Icons.Outlined.Payments
        else -> Icons.AutoMirrored.Outlined.ReceiptLong
    }
    val color = when (direction) {
        JournalMoneyDirection.INCOME -> semantic.income
        JournalMoneyDirection.EXPENSE -> semantic.expense
        JournalMoneyDirection.NEUTRAL -> MaterialTheme.colorScheme.onSurface
    }
    val prefix = when (direction) {
        JournalMoneyDirection.INCOME -> "+ "
        JournalMoneyDirection.EXPENSE -> "- "
        JournalMoneyDirection.NEUTRAL -> ""
    }
    val grouping = when {
        journal.reversalOf != null -> "Koreksi transaksi"
        isOpening -> "Saldo awal"
        isTransfer -> "Transfer"
        else -> category?.name
    }
    TransactionListItem(
        title = journal.note.ifBlank { grouping ?: "Transaksi" },
        subtitle = listOfNotNull(context, grouping, journalStatusLabel(journal.status)).joinToString(" · "),
        amountMinor = journal.totalMinor,
        hideAmount = hideAmount,
        icon = icon,
        iconTint = color,
        amountColor = color,
        amountPrefix = if (journal.totalMinor > 0L) prefix else "",
        onClick = onClick,
    )
}
