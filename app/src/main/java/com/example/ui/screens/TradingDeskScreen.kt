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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.market.BudgetAndRiskEvaluation
import com.example.data.market.ChartTimeframe
import com.example.data.market.EntryTimerResult
import com.example.data.market.EntryVerdict
import com.example.data.market.ExitPlan
import com.example.data.market.NewsArticle
import com.example.data.market.RiskStatus
import com.example.data.market.TimeMachineResult
import com.example.ui.components.CandlestickTerminalChart
import com.example.ui.components.TimeMachineDistributionChart
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.BearCrimson
import com.example.ui.theme.BearCrimsonContainer
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldContainer
import com.example.ui.theme.MonoMetric
import com.example.ui.theme.MonoPriceLarge
import com.example.ui.theme.MonoPriceMedium
import com.example.ui.theme.OnBrightAccent
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.QuantCyanContainer
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.viewmodel.DeskDetailState
import com.example.ui.viewmodel.DeskSubSection
import java.util.Locale

@Composable
fun TradingDeskScreen(
    deskState: DeskDetailState,
    riskEval: BudgetAndRiskEvaluation?,
    isWatchlisted: Boolean,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onSelectSubSection: (DeskSubSection) -> Unit,
    onRefreshChart: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onUpdateExitLevels: (stopLoss: Double, targetPrice: Double) -> Unit,
    onSetTargetMultiple: (Double) -> Unit,
    onUpdateShares: (Int) -> Unit,
    onRunTimeMachine: () -> Unit,
    onConfirmPaperBuy: (notes: String) -> Unit,
    onCreatePriceAlert: (symbol: String, targetPrice: Double, direction: String, note: String) -> Unit,
    onAskCopilot: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showConfirmOrderDialog by remember { mutableStateOf(false) }
    var showAlertDialog by remember { mutableStateOf(false) }
    var orderNotes by remember { mutableStateOf("") }

    val bundle = deskState.chartBundle
    val quote = bundle?.quote
    val cs = quote?.currencySymbol ?: symbolCurrency(deskState.activeSymbol)
    val displayTicker = quote?.displaySymbol ?: formatDisplaySymbol(deskState.activeSymbol)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Quote Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = displayTicker,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (quote != null) {
                            Surface(
                                color = TerminalSurfaceElevated,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, TerminalBorder)
                            ) {
                                Text(
                                    text = quote.exchange,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = QuantCyan,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Surface(
                            color = BullEmeraldContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = stringResource(id = R.string.paper_mode_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = BullEmerald,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = quote?.companyName ?: "Loading live feed...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (quote != null) {
                        val isUp = quote.change >= 0.0
                        val deltaColor = if (isUp) BullEmerald else BearCrimson
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "$cs${formatPrice(quote.price)}",
                                style = MonoPriceLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${if (isUp) "+" else ""}${formatPrice(quote.change)} (${if (isUp) "+" else ""}${String.format(Locale.US, "%.2f", quote.changePercent)}%)",
                                style = MonoMetric,
                                color = deltaColor,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleWatchlist,
                        modifier = Modifier.testTag("desk_watchlist_toggle")
                    ) {
                        Icon(
                            imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Toggle watchlist",
                            tint = if (isWatchlisted) AlertAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showAlertDialog = true },
                        modifier = Modifier.testTag("desk_add_alert_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddAlert,
                            contentDescription = "Create price alert",
                            tint = QuantCyan
                        )
                    }
                    IconButton(
                        onClick = onRefreshChart,
                        modifier = Modifier.testTag("desk_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh live chart",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // 2. Live Interactive Candlestick Chart Card
        item {
            Surface(
                color = TerminalSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Timeframe Pills + Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChartTimeframe.entries.forEach { tf ->
                                val selected = deskState.timeframe == tf
                                Surface(
                                    color = if (selected) QuantCyanContainer else TerminalSurfaceElevated,
                                    shape = RoundedCornerShape(8.dp),
                                    border = if (selected) BorderStroke(1.dp, QuantCyan) else null,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectTimeframe(tf) }
                                        .testTag("tf_${tf.label}")
                                ) {
                                    Text(
                                        text = tf.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) QuantCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChartLegendDot("VWAP", AlertAmber)
                            ChartLegendDot("EMA9", QuantCyan)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(215.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            deskState.isLoadingChart && bundle == null -> {
                                CircularProgressIndicator(color = QuantCyan)
                            }
                            deskState.chartError != null && bundle == null -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = deskState.chartError,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = BearCrimson
                                    )
                                    TextButton(onClick = onRefreshChart) {
                                        Text("Retry Chart", color = QuantCyan)
                                    }
                                }
                            }
                            bundle != null -> {
                                CandlestickTerminalChart(
                                    candles = bundle.candles,
                                    technicals = bundle.technicals,
                                    exitPlan = deskState.exitPlan
                                )
                            }
                        }
                    }

                    // Indicator Footer
                    if (bundle != null) {
                        val t = bundle.technicals
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiniStat("VWAP", "$cs${formatPrice(t.vwap)}", AlertAmber)
                            MiniStat("EMA9", "$cs${formatPrice(t.ema9)}", QuantCyan)
                            MiniStat("RSI(14)", String.format(Locale.US, "%.1f", t.rsi14), MaterialTheme.colorScheme.onSurface)
                            MiniStat("RVOL", "${String.format(Locale.US, "%.1f", t.relativeVolume)}x", BullEmerald)
                            MiniStat("ATR", "$cs${formatPrice(t.atr14)}", MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // 3. Segmented Desk Sub-Tabs (Trade & Plan | Time Machine | News & Catalysts)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TerminalSurface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SubTabPill(
                    label = "Trade & Plan",
                    selected = deskState.subSection == DeskSubSection.TRADE_PLAN,
                    onClick = { onSelectSubSection(DeskSubSection.TRADE_PLAN) },
                    modifier = Modifier.weight(1f).testTag("subtab_trade_plan")
                )
                SubTabPill(
                    label = "Time Machine",
                    selected = deskState.subSection == DeskSubSection.TIME_MACHINE,
                    onClick = { onSelectSubSection(DeskSubSection.TIME_MACHINE) },
                    modifier = Modifier.weight(1f).testTag("subtab_time_machine")
                )
                SubTabPill(
                    label = "News (${deskState.news.size})",
                    selected = deskState.subSection == DeskSubSection.NEWS_CATALYSTS,
                    onClick = { onSelectSubSection(DeskSubSection.NEWS_CATALYSTS) },
                    modifier = Modifier.weight(1f).testTag("subtab_news")
                )
            }
        }

        // 4. Sub-Section Content
        when (deskState.subSection) {
            DeskSubSection.TRADE_PLAN -> {
                if (deskState.entryTimer != null) {
                    item { EntryTimerCard(deskState.entryTimer) }
                }
                if (deskState.exitPlan != null && riskEval != null) {
                    item {
                        ExitAndBudgetCard(
                            symbol = displayTicker,
                            currencySymbol = cs,
                            exitPlan = deskState.exitPlan,
                            riskEval = riskEval,
                            isExecuting = deskState.isExecutingOrder,
                            onUpdateExitLevels = onUpdateExitLevels,
                            onSetTargetMultiple = onSetTargetMultiple,
                            onUpdateShares = onUpdateShares,
                            onOpenConfirmDialog = { showConfirmOrderDialog = true },
                            onAskAiReview = {
                                onAskCopilot(
                                    "Review my current $displayTicker setup using Entry Timer, Exit Planner, Budget/Risk guardrails, and Time Machine odds. Should I take this paper trade or wait?"
                                )
                            }
                        )
                    }
                }
            }

            DeskSubSection.TIME_MACHINE -> {
                item {
                    TimeMachineCard(
                        symbol = displayTicker,
                        currencySymbol = cs,
                        exitPlan = deskState.exitPlan,
                        result = deskState.timeMachineResult,
                        isRunning = deskState.isRunningTimeMachine,
                        onRunSimulation = onRunTimeMachine,
                        onSetMultiple = onSetTargetMultiple,
                        onAskAiExplain = {
                            onAskCopilot(
                                "Interpret the 10,000-run Time Machine Monte Carlo odds for $displayTicker. How can I improve my expected value and stop/target placement?"
                            )
                        }
                    )
                }
            }

            DeskSubSection.NEWS_CATALYSTS -> {
                item {
                    NewsAndCatalystsSection(
                        symbol = displayTicker,
                        news = deskState.news,
                        isLoading = deskState.isLoadingNews,
                        onAskEarningsBrief = {
                            onAskCopilot(
                                "Give me an Earnings Analyst & Catalyst Brief for $displayTicker based on the latest headlines and intraday volatility. Mention key risks and what to watch."
                            )
                        }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(18.dp)) }
    }

    // Explicit Paper Order Confirmation Modal (Mandatory safety rule from day-trader-skill)
    if (showConfirmOrderDialog && quote != null && deskState.exitPlan != null && riskEval != null) {
        AlertDialog(
            onDismissRequest = { showConfirmOrderDialog = false },
            containerColor = TerminalSurfaceElevated,
            title = {
                Text(
                    text = stringResource(id = R.string.confirm_paper_order),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Simulated paper order — requires your explicit confirmation before execution.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = TerminalBorder)
                    ConfirmRow("Ticker", "${quote.displaySymbol} (${quote.exchange} • BUY)")
                    ConfirmRow("Quantity", "${riskEval.requestedShares} shares")
                    ConfirmRow("Market Price", "$cs${formatPrice(quote.price)}")
                    ConfirmRow("Order Cost", "$cs${formatMoney(riskEval.positionValue)}")
                    ConfirmRow("Stop-Loss", "$cs${formatPrice(deskState.exitPlan.stopLoss)}", BearCrimson)
                    ConfirmRow("Take-Profit", "$cs${formatPrice(deskState.exitPlan.selectedTarget)}", BullEmerald)
                    ConfirmRow("Max Risk", "$cs${formatMoney(riskEval.actualDollarRisk)} (${String.format(Locale.US, "%.1f", riskEval.actualRiskPercent)}%)")
                    ConfirmRow("Risk Manager", riskEval.overallStatus.name, statusColor(riskEval.overallStatus))
                    OutlinedTextField(
                        value = orderNotes,
                        onValueChange = { orderNotes = it.take(180) },
                        label = { Text("Trade Journal Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmOrderDialog = false
                        onConfirmPaperBuy(orderNotes)
                        orderNotes = ""
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BullEmerald,
                        contentColor = OnBrightAccent
                    ),
                    modifier = Modifier.testTag("confirm_execute_paper_buy")
                ) {
                    Text(stringResource(id = R.string.execute_order), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmOrderDialog = false }) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    // Create Price Alert Modal
    if (showAlertDialog && quote != null) {
        var targetInput by remember(quote.symbol) { mutableStateOf(formatPrice(quote.price * 1.02)) }
        var direction by remember { mutableStateOf("ABOVE") }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAlertDialog = false },
            containerColor = TerminalSurfaceElevated,
            title = { Text("New Price Alert • ${quote.displaySymbol}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Current live price: $cs${formatPrice(quote.price)}",
                        style = MonoMetric,
                        color = QuantCyan
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ABOVE", "BELOW").forEach { dir ->
                            val selected = direction == dir
                            Surface(
                                color = if (selected) QuantCyanContainer else TerminalSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) QuantCyan else TerminalBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { direction = dir }
                            ) {
                                Text(
                                    text = "Crosses $dir",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) QuantCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { targetInput = it },
                        label = { Text("Trigger Price ($cs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(100) },
                        label = { Text("Alert Note (e.g. Breakout level)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = targetInput.toDoubleOrNull()
                        if (parsed != null && parsed > 0.0) {
                            onCreatePriceAlert(quote.symbol, parsed, direction, note)
                            showAlertDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_price_alert_button")
                ) {
                    Text("Arm Alert")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAlertDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun EntryTimerCard(timer: EntryTimerResult) {
    val verdictColor = when (timer.verdict) {
        EntryVerdict.READY -> BullEmerald
        EntryVerdict.WAIT -> AlertAmber
        EntryVerdict.AVOID -> BearCrimson
    }

    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ENTRY TIMER",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = verdictColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "${timer.verdict.label} • ${timer.readinessScore}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = verdictColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = timer.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            timer.checks.forEach { check ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (check.passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (check.passed) BullEmerald else AlertAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = check.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = check.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExitAndBudgetCard(
    symbol: String,
    currencySymbol: String,
    exitPlan: ExitPlan,
    riskEval: BudgetAndRiskEvaluation,
    isExecuting: Boolean,
    onUpdateExitLevels: (Double, Double) -> Unit,
    onSetTargetMultiple: (Double) -> Unit,
    onUpdateShares: (Int) -> Unit,
    onOpenConfirmDialog: () -> Unit,
    onAskAiReview: () -> Unit
) {
    var stopText by remember(exitPlan.stopLoss) { mutableStateOf(formatPrice(exitPlan.stopLoss)) }
    var targetText by remember(exitPlan.selectedTarget) { mutableStateOf(formatPrice(exitPlan.selectedTarget)) }
    var sharesText by remember(riskEval.requestedShares) { mutableStateOf(riskEval.requestedShares.toString()) }

    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EXIT PLANNER & RISK GUARDRAILS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "R:R ${String.format(Locale.US, "%.1f", exitPlan.riskRewardRatio)}:1",
                    style = MonoMetric,
                    color = if (exitPlan.riskRewardRatio >= 2.0) BullEmerald else AlertAmber,
                    fontWeight = FontWeight.Bold
                )
            }

            // Quick R-Multiple Target Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1.5 to "1.5R", 2.0 to "2R", 3.0 to "3R").forEach { (mult, label) ->
                    OutlinedButton(
                        onClick = { onSetTargetMultiple(mult) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = QuantCyan)
                    }
                }
                OutlinedButton(
                    onClick = { onUpdateShares(riskEval.recommendedShares) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text("Auto Size", style = MaterialTheme.typography.labelMedium, color = BullEmerald)
                }
            }

            // Editable Stop, Target, Shares Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = stopText,
                    onValueChange = { value ->
                        stopText = value
                        val parsed = value.toDoubleOrNull()
                        if (parsed != null && parsed > 0.0 && parsed < exitPlan.entryPrice) {
                            onUpdateExitLevels(parsed, exitPlan.selectedTarget)
                        }
                    },
                    label = { Text("Stop $currencySymbol") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { value ->
                        targetText = value
                        val parsed = value.toDoubleOrNull()
                        if (parsed != null && parsed > exitPlan.entryPrice) {
                            onUpdateExitLevels(exitPlan.stopLoss, parsed)
                        }
                    },
                    label = { Text("Target $currencySymbol") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = sharesText,
                    onValueChange = { value ->
                        sharesText = value
                        val parsed = value.toIntOrNull()
                        if (parsed != null && parsed > 0) {
                            onUpdateShares(parsed)
                        }
                    },
                    label = { Text("Shares") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.9f)
                )
            }

            // Position Budget Summary
            Surface(
                color = TerminalSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MiniStat("Position Cost", "$currencySymbol${formatMoney(riskEval.positionValue)}", MaterialTheme.colorScheme.onSurface)
                    MiniStat("Risk ($currencySymbol)", "-$currencySymbol${formatMoney(riskEval.actualDollarRisk)}", BearCrimson)
                    MiniStat("Target (+)", "+$currencySymbol${formatMoney(riskEval.potentialReward)}", BullEmerald)
                }
            }

            // Risk Manager Checklist
            riskEval.checks.forEach { item ->
                val color = statusColor(item.status)
                val icon = when (item.status) {
                    RiskStatus.PASS -> Icons.Filled.CheckCircle
                    RiskStatus.WARN -> Icons.Filled.Warning
                    RiskStatus.BLOCK -> Icons.Filled.Error
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = item.ruleName, style = MaterialTheme.typography.titleSmall, color = color)
                        Text(text = item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Action Buttons: Paper Buy + Ask AI Copilot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenConfirmDialog,
                    enabled = !isExecuting && riskEval.overallStatus != RiskStatus.BLOCK,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BullEmerald,
                        contentColor = OnBrightAccent
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("paper_buy_button")
                ) {
                    if (isExecuting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = OnBrightAccent, strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = if (riskEval.overallStatus == RiskStatus.BLOCK) "Blocked by Risk" else "Paper Buy $symbol",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onAskAiReview,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, QuantCyan),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("desk_ask_ai_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = QuantCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI Review", color = QuantCyan)
                }
            }
        }
    }
}

@Composable
private fun TimeMachineCard(
    symbol: String,
    currencySymbol: String,
    exitPlan: ExitPlan?,
    result: TimeMachineResult?,
    isRunning: Boolean,
    onRunSimulation: () -> Unit,
    onSetMultiple: (Double) -> Unit,
    onAskAiExplain: () -> Unit
) {
    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TRADER TIME MACHINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = QuantCyan
                    )
                    Text(
                        text = "10,000-Run Monte Carlo Replay • $symbol",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onRunSimulation,
                    enabled = !isRunning,
                    modifier = Modifier.testTag("run_time_machine_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Run 10,000-path simulation",
                        tint = BullEmerald
                    )
                }
            }

            Text(
                text = "Bootstraps 10,000 future intraday paths directly from $symbol's actual fetched 5-minute log-returns against your active Stop-Loss & Target.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1.5 to "Test 1.5R", 2.0 to "Test 2R", 3.0 to "Test 3R").forEach { (r, label) ->
                    OutlinedButton(
                        onClick = { onSetMultiple(r) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = QuantCyan)
                    }
                }
            }

            if (isRunning) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = QuantCyan)
                }
            } else if (result != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BigProbStat("Target Win", "${String.format(Locale.US, "%.1f", result.winProbability)}%", BullEmerald)
                    BigProbStat("Stop Hit", "${String.format(Locale.US, "%.1f", result.lossProbability)}%", BearCrimson)
                    BigProbStat("Time Exit", "${String.format(Locale.US, "%.1f", result.timeoutProbability)}%", QuantCyan)
                }

                TimeMachineDistributionChart(buckets = result.outcomeBuckets)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    result.outcomeBuckets.forEach { (label, _) ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = TerminalBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val evColor = if (result.expectedValueDollars >= 0.0) BullEmerald else BearCrimson
                    MiniStat(
                        "Expected Value",
                        "${if (result.expectedValueDollars >= 0) "+" else ""}$currencySymbol${formatPrice(result.expectedValueDollars)}",
                        evColor
                    )
                    MiniStat("Profit Factor", String.format(Locale.US, "%.2f", result.profitFactor), QuantCyan)
                    MiniStat("5% Tail Risk", "${String.format(Locale.US, "%.2f", result.worstCaseDrawdownPercent)}%", BearCrimson)
                }

                if (exitPlan != null) {
                    Text(
                        text = "Levels tested: Entry $currencySymbol${formatPrice(exitPlan.entryPrice)} | Stop $currencySymbol${formatPrice(exitPlan.stopLoss)} | Target $currencySymbol${formatPrice(exitPlan.selectedTarget)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = onAskAiExplain,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, QuantCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("timemachine_ai_button")
                ) {
                    Icon(imageVector = Icons.Filled.AutoAwesome, contentDescription = null, tint = QuantCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ask AI Copilot to Optimize These Odds", color = QuantCyan)
                }
            }
        }
    }
}

@Composable
private fun NewsAndCatalystsSection(
    symbol: String,
    news: List<NewsArticle>,
    isLoading: Boolean,
    onAskEarningsBrief: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onAskEarningsBrief,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = QuantCyanContainer,
                contentColor = QuantCyan
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("earnings_catalyst_ai_button")
        ) {
            Icon(imageVector = Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Generate AI Earnings & Catalyst Brief for $symbol")
        }

        if (isLoading && news.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = QuantCyan)
            }
        } else if (news.isEmpty()) {
            Surface(
                color = TerminalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No breaking headlines returned for $symbol right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            news.forEach { article ->
                val tagColor = when (article.sentimentTag) {
                    "BULLISH" -> BullEmerald
                    "BEARISH" -> BearCrimson
                    else -> QuantCyan
                }
                Surface(
                    color = TerminalSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${article.publisher} • ${article.publishedTimeLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                color = tagColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = article.sentimentTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tagColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = article.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) TerminalSurfaceElevated else Color.Transparent,
        shape = RoundedCornerShape(10.dp),
        border = if (selected) BorderStroke(1.dp, QuantCyan.copy(alpha = 0.5f)) else null,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) QuantCyan else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MonoMetric, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BigProbStat(label: String, value: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MonoPriceMedium, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ConfirmRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MonoMetric, color = valueColor, fontWeight = FontWeight.SemiBold)
    }
}

private fun statusColor(status: RiskStatus): Color = when (status) {
    RiskStatus.PASS -> BullEmerald
    RiskStatus.WARN -> AlertAmber
    RiskStatus.BLOCK -> BearCrimson
}
