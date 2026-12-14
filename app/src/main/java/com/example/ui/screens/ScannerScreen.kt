package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.market.MarketDataService
import com.example.data.market.MarketRegion
import com.example.data.market.ScannerSetup
import com.example.data.market.SetupCategory
import com.example.ui.components.MiniSparkline
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.BearCrimson
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.MonoMetric
import com.example.ui.theme.MonoPriceMedium
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.QuantCyanContainer
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.viewmodel.ScannerUiState
import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ScannerScreen(
    scannerState: ScannerUiState,
    watchlist: List<String>,
    totalEquity: Double,
    onSelectMarketRegion: (MarketRegion) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectSymbol: (String) -> Unit,
    onSelectFilter: (SetupCategory) -> Unit,
    onToggleWatchlistOnly: () -> Unit,
    onToggleWatchlistSymbol: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val region = scannerState.marketRegion
    val regionCurrency = region.currencySymbol
    val filteredSetups = scannerState.setups.filter { setup ->
        val matchesCategory = scannerState.selectedFilter == SetupCategory.ALL ||
            setup.setupType == scannerState.selectedFilter
        val matchesWatchlist = !scannerState.watchlistOnly || setup.quote.symbol in watchlist
        matchesCategory && matchesWatchlist
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(BullEmerald)
                        )
                        Text(
                            text = if (region == MarketRegion.INDIA) "LIVE NSE / BSE SCANNER" else "LIVE US CHART SCANNER",
                            style = MaterialTheme.typography.labelSmall,
                            color = BullEmerald
                        )
                    }
                    Text(
                        text = "DayTrader Desk",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = TerminalSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TerminalBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "PAPER EQUITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$regionCurrency${formatMoney(totalEquity)}",
                                style = MonoMetric,
                                color = QuantCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("scanner_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh live scanner",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Market Region Switcher (India NSE ₹ | US Market $)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TerminalSurface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MarketRegion.entries.forEach { option ->
                    val selected = region == option
                    val tag = if (option == MarketRegion.INDIA) "market_region_india" else "market_region_us"
                    Surface(
                        color = if (selected) QuantCyanContainer else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        border = if (selected) BorderStroke(1.dp, QuantCyan.copy(alpha = 0.7f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectMarketRegion(option) }
                            .testTag(tag)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${option.label} (${option.currencySymbol})",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) QuantCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Market Pulse Strip (NIFTY 50, BANK NIFTY, SENSEX, RELIANCE or SPY, QQQ, NVDA, AAPL)
        val pulseOrder = if (region == MarketRegion.INDIA) {
            MarketDataService.INDIA_PULSE_SYMBOLS
        } else {
            MarketDataService.US_PULSE_SYMBOLS
        }
        val pulseItems = pulseOrder.mapNotNull { sym ->
            scannerState.setups.firstOrNull { it.quote.symbol == sym }
        }
        if (pulseItems.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pulseItems.forEach { item ->
                        val isUp = item.quote.change >= 0.0
                        val color = if (isUp) BullEmerald else BearCrimson
                        Surface(
                            color = TerminalSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TerminalBorder),
                            modifier = Modifier
                                .clickable { onSelectSymbol(item.quote.symbol) }
                                .testTag("pulse_${item.quote.symbol}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = item.quote.displaySymbol,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${item.quote.currencySymbol}${formatPrice(item.quote.price)}",
                                    style = MonoMetric,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${if (isUp) "+" else ""}${String.format(Locale.US, "%.2f", item.quote.changePercent)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }

        // Ticker Search Box (live Yahoo Finance search for ANY Indian NSE/BSE or US stock)
        item {
            OutlinedTextField(
                value = scannerState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = if (region == MarketRegion.INDIA) {
                            "Search NSE/BSE stock (RELIANCE, TCS, NIFTY, TATA)..."
                        } else {
                            "Search US ticker (NVDA, AAPL, TSLA, SPY)..."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Search ticker",
                        tint = QuantCyan
                    )
                },
                trailingIcon = {
                    if (scannerState.searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = QuantCyan,
                    unfocusedBorderColor = TerminalBorder,
                    focusedContainerColor = TerminalSurface,
                    unfocusedContainerColor = TerminalSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ticker_search_input")
            )
        }

        // Search Results Dropdown Card
        if (scannerState.searchQuery.isNotBlank()) {
            item {
                Surface(
                    color = TerminalSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, QuantCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        if (scannerState.isSearching) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = QuantCyan
                                )
                                Text(
                                    text = "Searching live tickers...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (scannerState.searchResults.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectSymbol(scannerState.searchQuery) }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Open \"${scannerState.searchQuery.uppercase(Locale.US)}\" directly in Desk",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = QuantCyan
                                )
                            }
                        } else {
                            scannerState.searchResults.take(6).forEach { result ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectSymbol(result.symbol) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = result.symbol,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = result.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = result.exchange,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = QuantCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = scannerState.watchlistOnly,
                    onClick = onToggleWatchlistOnly,
                    label = { Text("Watchlist (${watchlist.size})") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (scannerState.watchlistOnly) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AlertAmber.copy(alpha = 0.2f),
                        selectedLabelColor = AlertAmber,
                        selectedLeadingIconColor = AlertAmber
                    ),
                    modifier = Modifier.testTag("filter_watchlist_chip")
                )
                SetupCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = scannerState.selectedFilter == cat,
                        onClick = { onSelectFilter(cat) },
                        label = { Text(cat.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = QuantCyan.copy(alpha = 0.2f),
                            selectedLabelColor = QuantCyan
                        ),
                        modifier = Modifier.testTag("filter_${cat.name.lowercase(Locale.US)}")
                    )
                }
            }
        }

        // Last Updated Caption
        if (scannerState.lastScanTimeMillis > 0L) {
            item {
                val timeStr = SimpleDateFormat("h:mm:ss a", Locale.US).format(Date(scannerState.lastScanTimeMillis))
                Text(
                    text = "${filteredSetups.size} setups scored from live 5m bars • Updated $timeStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Loading / Error / Empty / List
        if (scannerState.isLoading && scannerState.setups.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = QuantCyan)
                        Text(
                            text = if (region == MarketRegion.INDIA) {
                                "Scanning live Indian NSE/BSE 5m candles..."
                            } else {
                                "Scanning live US equities on 5m candles..."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (scannerState.error != null && scannerState.setups.isEmpty()) {
            item {
                Surface(
                    color = TerminalSurfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, BearCrimson.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Live Market Feed Unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = BearCrimson
                        )
                        Text(
                            text = scannerState.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onRefresh) {
                            Text("Retry Live Scan", color = QuantCyan)
                        }
                    }
                }
            }
        } else if (filteredSetups.isEmpty()) {
            item {
                Surface(
                    color = TerminalSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, TerminalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No setups match this filter right now",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Switch to All Setups or search any NSE/BSE or US stock above to inspect its live chart and run Time Machine odds.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredSetups, key = { it.quote.symbol }) { setup ->
                ScannerSetupCard(
                    setup = setup,
                    isWatchlisted = setup.quote.symbol in watchlist,
                    onClick = { onSelectSymbol(setup.quote.symbol) },
                    onToggleStar = { onToggleWatchlistSymbol(setup.quote.symbol) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ScannerSetupCard(
    setup: ScannerSetup,
    isWatchlisted: Boolean,
    onClick: () -> Unit,
    onToggleStar: () -> Unit
) {
    val cs = setup.quote.currencySymbol
    val isUp = setup.quote.change >= 0.0
    val changeColor = if (isUp) BullEmerald else BearCrimson
    val scoreColor = when {
        setup.score >= 82 -> BullEmerald
        setup.score >= 70 -> QuantCyan
        else -> AlertAmber
    }

    Surface(
        color = TerminalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TerminalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("scanner_card_${setup.quote.symbol}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onToggleStar,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Toggle watchlist for ${setup.quote.displaySymbol}",
                            tint = if (isWatchlisted) AlertAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = setup.quote.displaySymbol,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                color = TerminalSurfaceElevated,
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = setup.quote.exchange,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = scoreColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "${setup.setupLabel} • ${setup.score}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scoreColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = setup.quote.companyName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                MiniSparkline(
                    candles = setup.candles,
                    isPositive = isUp,
                    modifier = Modifier
                        .width(52.dp)
                        .height(30.dp)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$cs${formatPrice(setup.quote.price)}",
                        style = MonoPriceMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${if (isUp) "+" else ""}${String.format(Locale.US, "%.2f", setup.quote.changePercent)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = changeColor
                    )
                }
            }

            Text(
                text = setup.signalNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Quantitative Indicator Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricPill("VWAP", "$cs${formatPrice(setup.technicals.vwap)}")
                MetricPill("RSI", String.format(Locale.US, "%.0f", setup.technicals.rsi14))
                MetricPill("RVOL", "${String.format(Locale.US, "%.1f", setup.technicals.relativeVolume)}x")
                MetricPill("ATR", "$cs${formatPrice(setup.technicals.atr14)}")
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Surface(
        color = TerminalSurfaceElevated,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

internal fun formatPrice(value: Double): String = String.format(Locale.US, "%.2f", value)
internal fun formatMoney(value: Double): String = String.format(Locale.US, "%,.2f", value)
internal fun symbolCurrency(symbol: String): String {
    val up = symbol.uppercase(Locale.US)
    return if (up.endsWith(".NS") || up.endsWith(".BO") || up.startsWith("^NSE") || up == "^BSESN") "₹" else "$"
}
internal fun formatDisplaySymbol(symbol: String): String = when (symbol.uppercase(Locale.US)) {
    "^NSEI" -> "NIFTY 50"
    "^NSEBANK" -> "BANK NIFTY"
    "^BSESN" -> "SENSEX"
    else -> symbol.removeSuffix(".NS").removeSuffix(".BO")
}
