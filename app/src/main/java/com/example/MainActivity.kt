package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.TradingCopilotService
import com.example.data.firebase.PortfolioRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.market.MarketDataService
import com.example.ui.screens.CopilotScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.TradingDeskScreen
import com.example.ui.screens.formatDisplaySymbol
import com.example.ui.theme.DayTraderTheme
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.QuantCyanContainer
import com.example.ui.theme.TerminalSurface
import com.example.ui.viewmodel.DeskTab
import com.example.ui.viewmodel.TradingDeskViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase AI calls.
        configureAppCheck(this, intent)

        // STEP 2: Full edge-to-edge dark terminal chrome.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        // STEP 3: Open straight into DayTrader Desk with zero login screen.
        setContent {
            DayTraderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianCanvas
                ) {
                    DayTraderShell()
                }
            }
        }
    }
}

private data class NavItemSpec(
    val tab: DeskTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun DayTraderShell() {
    val viewModel: TradingDeskViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                TradingDeskViewModel(
                    portfolioRepository = PortfolioRepository(app),
                    marketDataService = MarketDataService(),
                    copilotService = TradingCopilotService()
                )
            }
        }
    )

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val deskState by viewModel.deskState.collectAsStateWithLifecycle()
    val portfolio by viewModel.portfolioState.collectAsStateWithLifecycle()
    val copilotState by viewModel.copilotState.collectAsStateWithLifecycle()
    val liveQuotes by viewModel.liveQuotes.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    BackHandler(enabled = selectedTab != DeskTab.SCANNER) {
        viewModel.selectTab(DeskTab.SCANNER)
    }

    val navItems = remember {
        listOf(
            NavItemSpec(DeskTab.SCANNER, R.string.tab_scanner, Icons.Filled.Radar, Icons.Outlined.Radar, "nav_scanner"),
            NavItemSpec(DeskTab.DESK, R.string.tab_desk, Icons.Filled.CandlestickChart, Icons.Outlined.CandlestickChart, "nav_desk"),
            NavItemSpec(DeskTab.PORTFOLIO, R.string.tab_portfolio, Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_portfolio"),
            NavItemSpec(DeskTab.COPILOT, R.string.tab_copilot, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_copilot")
        )
    }

    val watchlist = portfolio.account?.watchlist.orEmpty()
    val totalEquity = remember(portfolio, liveQuotes) { viewModel.computeTotalEquity() }
    val riskEval = remember(deskState.exitPlan, deskState.customShares, portfolio, liveQuotes) {
        viewModel.computeCurrentRiskEvaluation()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = ObsidianCanvas,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = TerminalSurface) {
                        navItems.forEach { item ->
                            val isSelected = selectedTab == item.tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(id = item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(id = item.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = QuantCyan,
                                    selectedTextColor = QuantCyan,
                                    indicatorColor = QuantCyanContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = TerminalSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            val isSelected = selectedTab == item.tab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(id = item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(id = item.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = QuantCyan,
                                    selectedTextColor = QuantCyan,
                                    indicatorColor = QuantCyanContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        DeskTab.SCANNER -> ScannerScreen(
                            scannerState = scannerState,
                            watchlist = watchlist,
                            totalEquity = totalEquity,
                            onSelectMarketRegion = viewModel::selectMarketRegion,
                            onSearchQueryChange = viewModel::onSearchQueryChanged,
                            onSelectSymbol = viewModel::openSymbolInDesk,
                            onSelectFilter = viewModel::setScannerFilter,
                            onToggleWatchlistOnly = viewModel::toggleWatchlistOnlyFilter,
                            onToggleWatchlistSymbol = viewModel::toggleWatchlist,
                            onRefresh = viewModel::refreshScanner
                        )

                        DeskTab.DESK -> TradingDeskScreen(
                            deskState = deskState,
                            riskEval = riskEval,
                            isWatchlisted = deskState.activeSymbol in watchlist,
                            onSelectTimeframe = viewModel::selectTimeframe,
                            onSelectSubSection = viewModel::selectDeskSubSection,
                            onRefreshChart = viewModel::refreshActiveChart,
                            onToggleWatchlist = { viewModel.toggleWatchlist(deskState.activeSymbol) },
                            onUpdateExitLevels = { stop, target -> viewModel.updateExitLevels(stop, target) },
                            onSetTargetMultiple = viewModel::setTargetMultiple,
                            onUpdateShares = viewModel::updatePlannedShares,
                            onRunTimeMachine = { viewModel.runTimeMachine() },
                            onConfirmPaperBuy = viewModel::executeConfirmedPaperBuy,
                            onCreatePriceAlert = viewModel::createPriceAlert,
                            onAskCopilot = { prompt -> viewModel.askCopilot(prompt, switchToCopilotTab = true) }
                        )

                        DeskTab.PORTFOLIO -> PortfolioScreen(
                            portfolio = portfolio,
                            liveQuotes = liveQuotes,
                            currencySymbol = scannerState.marketRegion.currencySymbol,
                            onOpenSymbol = viewModel::openSymbolInDesk,
                            onClosePosition = { pos -> viewModel.closePaperPosition(pos) },
                            onDeleteAlert = viewModel::deletePriceAlert,
                            onUpdateRiskSettings = viewModel::updateRiskGuardrails,
                            onResetPaperAccount = viewModel::resetPaperAccount
                        )

                        DeskTab.COPILOT -> CopilotScreen(
                            copilotState = copilotState,
                            activeSymbol = deskState.chartBundle?.quote?.displaySymbol
                                ?: formatDisplaySymbol(deskState.activeSymbol),
                            activePrice = deskState.chartBundle?.quote?.price,
                            currencySymbol = deskState.chartBundle?.quote?.currencySymbol
                                ?: scannerState.marketRegion.currencySymbol,
                            totalEquity = totalEquity,
                            onSendMessage = { q -> viewModel.askCopilot(q, switchToCopilotTab = false) }
                        )
                    }
                }
            }
        }
    }
}
