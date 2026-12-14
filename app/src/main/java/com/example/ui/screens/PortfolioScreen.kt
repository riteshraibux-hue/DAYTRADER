package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.PaperPosition
import com.example.data.firebase.PriceAlert
import com.example.data.firebase.TradeRecord
import com.example.data.firebase.TraderAccount
import com.example.data.market.StockQuote
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.BearCrimson
import com.example.ui.theme.BearCrimsonContainer
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldContainer
import com.example.ui.theme.MonoMetric
import com.example.ui.theme.MonoPriceLarge
import com.example.ui.theme.MonoPriceMedium
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.viewmodel.PortfolioSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PortfolioScreen(
    portfolio: PortfolioSnapshot,
    liveQuotes: Map<String, StockQuote>,
    currencySymbol: String = "₹",
    onOpenSymbol: (String) -> Unit,
    onClosePosition: (PaperPosition) -> Unit,
    onDeleteAlert: (String) -> Unit,
    onUpdateRiskSettings: (maxRiskPct: Double, dailyLossLimit: Double, minRR: Double) -> Unit,
    onResetPaperAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val account = portfolio.account ?: TraderAccount()
    val holdingsValue = portfolio.positions.sumOf { pos ->
        val mark = liveQuotes[pos.symbol]?.price ?: pos.avgEntryPrice
        pos.shares * mark
    }
    val unrealizedPnl = portfolio.positions.sumOf { pos ->
        val mark = liveQuotes[pos.symbol]?.price ?: pos.avgEntryPrice
        (mark - pos.avgEntryPrice) * pos.shares
    }
    val totalEquity = account.cashBalance + holdingsValue
    val totalReturnPct = if (account.startingBalance > 0.0) {
        ((totalEquity - account.startingBalance) / account.startingBalance) * 100.0
    } else 0.0

    val closedTrades = portfolio.trades.filter { it.side == "SELL" }
    val winRate = if (closedTrades.isNotEmpty()) {
        (closedTrades.count { it.realizedPnl > 0.0 }.toDouble() / closedTrades.size) * 100.0
    } else 0.0

    var positionToClose by remember { mutableStateOf<PaperPosition?>(null) }
    var showRiskDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Sign Out
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "PAPER PORTFOLIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = QuantCyan
                    )
                    Text(
                        text = account.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.testTag("reset_paper_account_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = "Reset paper account",
                        tint = AlertAmber
                    )
                }
            }
        }

        // Firestore Sync Error Banner if any
        if (portfolio.firestoreError != null) {
            item {
                Surface(
                    color = BearCrimsonContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BearCrimson),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = portfolio.firestoreError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Hero Equity Card
        item {
            val isTotalUp = totalReturnPct >= 0.0
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(TerminalSurfaceElevated, TerminalSurface)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TOTAL VIRTUAL EQUITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                color = if (isTotalUp) BullEmeraldContainer else BearCrimsonContainer,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "${if (isTotalUp) "+" else ""}${String.format(Locale.US, "%.2f", totalReturnPct)}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isTotalUp) BullEmerald else BearCrimson,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "$currencySymbol${formatMoney(totalEquity)}",
                            style = MonoPriceLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        HorizontalDivider(color = TerminalBorder)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            PortfolioStat("Cash Power", "$currencySymbol${formatMoney(account.cashBalance)}", QuantCyan)
                            PortfolioStat(
                                "Unrealized",
                                "${if (unrealizedPnl >= 0) "+" else ""}$currencySymbol${formatMoney(unrealizedPnl)}",
                                if (unrealizedPnl >= 0) BullEmerald else BearCrimson
                            )
                            PortfolioStat(
                                "Realized",
                                "${if (account.realizedPnl >= 0) "+" else ""}$currencySymbol${formatMoney(account.realizedPnl)}",
                                if (account.realizedPnl >= 0) BullEmerald else BearCrimson
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Closed Win Rate: ${if (closedTrades.isEmpty()) "—" else "${String.format(Locale.US, "%.0f", winRate)}%"} (${closedTrades.size} exits)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Open: ${portfolio.positions.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Risk Guardrails Configuration Card
        item {
            Surface(
                color = TerminalSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "RISK MANAGER RULES",
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertAmber
                        )
                        Text(
                            text = "Max Risk ${String.format(Locale.US, "%.1f", account.maxRiskPercent)}% • Daily Cap -$currencySymbol${formatMoney(account.dailyLossLimit)} • Min ${String.format(Locale.US, "%.1f", account.minRiskReward)}R",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { showRiskDialog = true },
                        modifier = Modifier.testTag("edit_risk_rules_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Edit risk guardrails",
                            tint = QuantCyan
                        )
                    }
                }
            }
        }

        // Open Positions Section
        item {
            Text(
                text = "OPEN POSITIONS (${portfolio.positions.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (portfolio.positions.isEmpty()) {
            item {
                Surface(
                    color = TerminalSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No open paper positions yet. Pick a setup in Scanner and plan your entry in the Trading Desk.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(portfolio.positions, key = { it.id.ifBlank { it.symbol } }) { pos ->
                val livePrice = liveQuotes[pos.symbol]?.price ?: pos.avgEntryPrice
                PositionCard(
                    position = pos,
                    livePrice = livePrice,
                    onOpenChart = { onOpenSymbol(pos.symbol) },
                    onCloseClick = { positionToClose = pos }
                )
            }
        }

        // Price Alerts Section
        item {
            Text(
                text = "PRICE ALERTS (${portfolio.alerts.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (portfolio.alerts.isEmpty()) {
            item {
                Surface(
                    color = TerminalSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No price alerts armed. Tap the bell icon in the Trading Desk header to monitor key levels.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(portfolio.alerts, key = { it.id }) { alert ->
                AlertItemCard(
                    alert = alert,
                    onOpen = { onOpenSymbol(alert.symbol) },
                    onDelete = { onDeleteAlert(alert.id) }
                )
            }
        }

        // Trade Execution History
        item {
            Text(
                text = "PAPER TRADE LEDGER (${portfolio.trades.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (portfolio.trades.isEmpty()) {
            item {
                Surface(
                    color = TerminalSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Your executed paper buys and sells will appear here with realized P&L.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(portfolio.trades.take(25), key = { it.id }) { trade ->
                TradeLedgerCard(trade)
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    // Confirm Close Position Modal
    val closingPos = positionToClose
    if (closingPos != null) {
        val markPrice = liveQuotes[closingPos.symbol]?.price ?: closingPos.avgEntryPrice
        val estPnl = (markPrice - closingPos.avgEntryPrice) * closingPos.shares
        val posCs = symbolCurrency(closingPos.symbol)
        AlertDialog(
            onDismissRequest = { positionToClose = null },
            containerColor = TerminalSurfaceElevated,
            title = { Text("Confirm Paper Sell • ${formatDisplaySymbol(closingPos.symbol)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Close all ${closingPos.shares} shares at live price $posCs${formatPrice(markPrice)}?")
                    Text(
                        text = "Estimated Realized P&L: ${if (estPnl >= 0) "+" else ""}$posCs${formatMoney(estPnl)}",
                        style = MonoMetric,
                        color = if (estPnl >= 0) BullEmerald else BearCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClosePosition(closingPos)
                        positionToClose = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BearCrimson)
                ) {
                    Text("Confirm Paper Sell")
                }
            },
            dismissButton = {
                TextButton(onClick = { positionToClose = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Risk Guardrails Modal
    if (showRiskDialog) {
        var riskInput by remember { mutableStateOf(String.format(Locale.US, "%.1f", account.maxRiskPercent)) }
        var lossInput by remember { mutableStateOf(String.format(Locale.US, "%.0f", account.dailyLossLimit)) }
        var rrInput by remember { mutableStateOf(String.format(Locale.US, "%.1f", account.minRiskReward)) }

        AlertDialog(
            onDismissRequest = { showRiskDialog = false },
            containerColor = TerminalSurfaceElevated,
            title = { Text("Risk Manager Guardrails") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = riskInput,
                        onValueChange = { riskInput = it },
                        label = { Text("Max Risk per Trade (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = lossInput,
                        onValueChange = { lossInput = it },
                        label = { Text("Daily Loss Limit ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = rrInput,
                        onValueChange = { rrInput = it },
                        label = { Text("Min Reward:Risk (e.g. 2.0)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val r = riskInput.toDoubleOrNull() ?: account.maxRiskPercent
                        val l = lossInput.toDoubleOrNull() ?: account.dailyLossLimit
                        val rr = rrInput.toDoubleOrNull() ?: account.minRiskReward
                        onUpdateRiskSettings(r, l, rr)
                        showRiskDialog = false
                    }
                ) {
                    Text("Save Rules")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRiskDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Reset Account Confirm Dialog
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = TerminalSurfaceElevated,
            title = { Text("Reset Paper Account?") },
            text = { Text("This clears all open positions and trade history and resets virtual cash to ₹10,00,000.00.") },
            confirmButton = {
                Button(
                    onClick = {
                        onResetPaperAccount()
                        showResetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BearCrimson)
                ) {
                    Text("Reset to ₹10L")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PositionCard(
    position: PaperPosition,
    livePrice: Double,
    onOpenChart: () -> Unit,
    onCloseClick: () -> Unit
) {
    val cs = symbolCurrency(position.symbol)
    val displaySym = formatDisplaySymbol(position.symbol)
    val pnl = (livePrice - position.avgEntryPrice) * position.shares
    val pnlPct = if (position.avgEntryPrice > 0.0) ((livePrice - position.avgEntryPrice) / position.avgEntryPrice) * 100.0 else 0.0
    val pnlColor = if (pnl >= 0.0) BullEmerald else BearCrimson

    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenChart)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = displaySym, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${position.shares} sh @ $cs${formatPrice(position.avgEntryPrice)}",
                            style = MonoMetric,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (position.setupTag.isNotBlank()) {
                        Text(text = position.setupTag, style = MaterialTheme.typography.labelSmall, color = QuantCyan)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${if (pnl >= 0) "+" else ""}$cs${formatMoney(pnl)}",
                        style = MonoPriceMedium,
                        color = pnlColor
                    )
                    Text(
                        text = "${if (pnlPct >= 0) "+" else ""}${String.format(Locale.US, "%.2f", pnlPct)}% • Now $cs${formatPrice(livePrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = pnlColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SL $cs${formatPrice(position.stopLoss)}  •  TP $cs${formatPrice(position.takeProfit)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onCloseClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BearCrimson.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text("Close", color = BearCrimson, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun AlertItemCard(
    alert: PriceAlert,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = if (alert.triggered) BullEmerald else AlertAmber
    val cs = symbolCurrency(alert.symbol)
    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (alert.triggered) BullEmerald.copy(alpha = 0.5f) else TerminalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(imageVector = Icons.Filled.NotificationsActive, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Column {
                    Text(
                        text = "${formatDisplaySymbol(alert.symbol)} ${alert.direction} $cs${formatPrice(alert.targetPrice)}",
                        style = MonoMetric,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (alert.triggered) "TRIGGERED • ${alert.note.ifBlank { "Level reached" }}" else "ARMED • ${alert.note.ifBlank { "Monitoring live feed" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(imageVector = Icons.Filled.Delete, contentDescription = "Delete alert", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TradeLedgerCard(trade: TradeRecord) {
    val isBuy = trade.side == "BUY"
    val sideColor = if (isBuy) QuantCyan else if (trade.realizedPnl >= 0) BullEmerald else BearCrimson
    val dateLabel = SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(trade.createdAtMillis))
    val cs = symbolCurrency(trade.symbol)

    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(text = trade.side, style = MaterialTheme.typography.labelMedium, color = sideColor, fontWeight = FontWeight.Bold)
                    Text(text = "${trade.shares} ${formatDisplaySymbol(trade.symbol)}", style = MaterialTheme.typography.titleSmall)
                    Text(text = "@ $cs${formatPrice(trade.price)}", style = MonoMetric, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = "$dateLabel${if (trade.setupTag.isNotBlank()) " • ${trade.setupTag}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isBuy) {
                Text(
                    text = "${if (trade.realizedPnl >= 0) "+" else ""}$cs${formatMoney(trade.realizedPnl)}",
                    style = MonoMetric,
                    color = sideColor,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = "$cs${formatMoney(trade.totalValue)}",
                    style = MonoMetric,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PortfolioStat(label: String, value: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MonoMetric, color = color, fontWeight = FontWeight.SemiBold)
    }
}
