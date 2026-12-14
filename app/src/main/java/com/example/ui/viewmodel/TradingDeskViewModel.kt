package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.CopilotMessage
import com.example.data.ai.TradingCopilotService
import com.example.data.firebase.PaperPosition
import com.example.data.firebase.PortfolioRepository
import com.example.data.firebase.PriceAlert
import com.example.data.firebase.TradeRecord
import com.example.data.firebase.TraderAccount
import com.example.data.market.BudgetAndRiskEvaluation
import com.example.data.market.ChartTimeframe
import com.example.data.market.DayTraderEngine
import com.example.data.market.EntryTimerResult
import com.example.data.market.ExitPlan
import com.example.data.market.MarketDataService
import com.example.data.market.MarketRegion
import com.example.data.market.NewsArticle
import com.example.data.market.ScannerSetup
import com.example.data.market.SearchSymbolItem
import com.example.data.market.SetupCategory
import com.example.data.market.StockChartBundle
import com.example.data.market.StockQuote
import com.example.data.market.TimeMachineResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private const val TAG = "TradingDeskVM"

enum class DeskTab { SCANNER, DESK, PORTFOLIO, COPILOT }
enum class DeskSubSection { TRADE_PLAN, TIME_MACHINE, NEWS_CATALYSTS }

data class ScannerUiState(
    val marketRegion: MarketRegion = MarketRegion.INDIA,
    val isLoading: Boolean = true,
    val setups: List<ScannerSetup> = emptyList(),
    val selectedFilter: SetupCategory = SetupCategory.ALL,
    val watchlistOnly: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<SearchSymbolItem> = emptyList(),
    val isSearching: Boolean = false,
    val error: String? = null,
    val lastScanTimeMillis: Long = 0L
)

data class DeskDetailState(
    val activeSymbol: String = "RELIANCE.NS",
    val timeframe: ChartTimeframe = ChartTimeframe.M5,
    val subSection: DeskSubSection = DeskSubSection.TRADE_PLAN,
    val isLoadingChart: Boolean = true,
    val chartBundle: StockChartBundle? = null,
    val chartError: String? = null,
    val entryTimer: EntryTimerResult? = null,
    val customStopLoss: Double? = null,
    val customTargetPrice: Double? = null,
    val customShares: Int? = null,
    val exitPlan: ExitPlan? = null,
    val timeMachineResult: TimeMachineResult? = null,
    val isRunningTimeMachine: Boolean = false,
    val news: List<NewsArticle> = emptyList(),
    val isLoadingNews: Boolean = false,
    val isExecutingOrder: Boolean = false
)

data class CopilotUiState(
    val messages: List<CopilotMessage> = listOf(
        CopilotMessage(
            id = "welcome",
            isUser = false,
            text = "Welcome to your AI Day-Trading Desk. I track live Indian NSE/BSE stocks (NIFTY 50, BANK NIFTY, RELIANCE, TCS, HDFCBANK) & US markets with your 11-module day-trader-skill indicators (Scanner, Entry Timer, Exit Planner, 10k-run Time Machine, Risk guardrails).\n\nTap a quick brief below or ask me anything in English or Hinglish!"
        )
    ),
    val isStreaming: Boolean = false,
    val error: String? = null
)

data class PortfolioSnapshot(
    val account: TraderAccount? = null,
    val positions: List<PaperPosition> = emptyList(),
    val trades: List<TradeRecord> = emptyList(),
    val alerts: List<PriceAlert> = emptyList(),
    val firestoreError: String? = null
)

class TradingDeskViewModel(
    private val portfolioRepository: PortfolioRepository,
    private val marketDataService: MarketDataService,
    private val copilotService: TradingCopilotService
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(DeskTab.SCANNER)
    val selectedTab: StateFlow<DeskTab> = _selectedTab.asStateFlow()

    private val _scannerState = MutableStateFlow(ScannerUiState())
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private val _deskState = MutableStateFlow(DeskDetailState())
    val deskState: StateFlow<DeskDetailState> = _deskState.asStateFlow()

    private val _copilotState = MutableStateFlow(CopilotUiState())
    val copilotState: StateFlow<CopilotUiState> = _copilotState.asStateFlow()

    private val _liveQuotes = MutableStateFlow<Map<String, StockQuote>>(emptyMap())
    val liveQuotes: StateFlow<Map<String, StockQuote>> = _liveQuotes.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _firestoreError = MutableStateFlow<String?>(null)

    private var searchJob: Job? = null

    val portfolioState: StateFlow<PortfolioSnapshot> = combine(
        portfolioRepository.observeAccount()
            .catch { error ->
                handleStreamError(error, "account")
                emit(null)
            },
        portfolioRepository.observePositions()
            .catch { error ->
                handleStreamError(error, "positions")
                emit(emptyList())
            },
        portfolioRepository.observeTrades()
            .catch { error ->
                handleStreamError(error, "trades")
                emit(emptyList())
            },
        portfolioRepository.observeAlerts()
            .catch { error ->
                handleStreamError(error, "alerts")
                emit(emptyList())
            },
        _firestoreError
    ) { account, positions, trades, alerts, dbError ->
        PortfolioSnapshot(
            account = account,
            positions = positions,
            trades = trades,
            alerts = alerts,
            firestoreError = dbError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PortfolioSnapshot()
    )

    init {
        viewModelScope.launch {
            val res = portfolioRepository.ensureAccount()
            res.onFailure { e ->
                _firestoreError.value = e.localizedMessage ?: "Failed to initialize trading account"
            }
        }
        refreshScanner()
        loadSymbolChart("RELIANCE.NS", ChartTimeframe.M5, resetPlan = true)
        startLivePollingLoop()
    }

    private fun handleStreamError(error: Throwable, label: String) {
        if (error is CancellationException) throw error
        Log.w(TAG, "Error observing $label", error)
        _firestoreError.value = error.message ?: "Failed to load $label"
    }

    private fun startLivePollingLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                val currentSymbol = _deskState.value.activeSymbol
                val currentTf = _deskState.value.timeframe
                val preferIndia = isIndianSymbol(currentSymbol) || _scannerState.value.marketRegion == MarketRegion.INDIA
                // Quietly refresh active desk chart + portfolio position quotes
                val bundleRes = marketDataService.fetchChartBundle(currentSymbol, currentTf, preferIndia = preferIndia)
                bundleRes.onSuccess { bundle ->
                    applyChartBundle(bundle, resetPlan = false)
                    _liveQuotes.update { it + (bundle.quote.symbol to bundle.quote) }
                }
                val portfolio = portfolioState.value
                val extraSymbols = (portfolio.positions.map { it.symbol } + portfolio.alerts.filter { it.active }.map { it.symbol })
                    .distinct()
                    .filterNot { it == currentSymbol }
                if (extraSymbols.isNotEmpty()) {
                    val quotes = marketDataService.fetchLivePrices(extraSymbols)
                    if (quotes.isNotEmpty()) {
                        _liveQuotes.update { it + quotes }
                    }
                }
                evaluateActiveAlerts()
            }
        }
    }

    private suspend fun evaluateActiveAlerts() {
        val alerts = portfolioState.value.alerts.filter { it.active && !it.triggered }
        if (alerts.isEmpty()) return
        val quotes = _liveQuotes.value
        for (alert in alerts) {
            val quote = quotes[alert.symbol] ?: continue
            val crossed = when (alert.direction) {
                "ABOVE" -> quote.price >= alert.targetPrice
                "BELOW" -> quote.price <= alert.targetPrice
                else -> false
            }
            if (crossed && alert.id.isNotBlank()) {
                portfolioRepository.markAlertTriggered(alert.id)
                val cs = quote.currencySymbol
                _bannerMessage.value =
                    "ALERT TRIGGERED: ${quote.displaySymbol} hit $cs${fmt(quote.price)} (${alert.direction} $cs${fmt(alert.targetPrice)})"
            }
        }
    }

    fun selectTab(tab: DeskTab) {
        _selectedTab.value = tab
    }

    fun selectDeskSubSection(section: DeskSubSection) {
        _deskState.update { it.copy(subSection = section) }
        if (section == DeskSubSection.TIME_MACHINE && _deskState.value.timeMachineResult == null) {
            runTimeMachine()
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun openSymbolInDesk(symbol: String) {
        val clean = symbol.trim().uppercase(Locale.US)
        if (clean.isBlank()) return
        _selectedTab.value = DeskTab.DESK
        _scannerState.update { it.copy(searchQuery = "", searchResults = emptyList()) }
        loadSymbolChart(clean, _deskState.value.timeframe, resetPlan = true)
    }

    fun selectMarketRegion(region: MarketRegion) {
        if (_scannerState.value.marketRegion == region) return
        _scannerState.update {
            it.copy(
                marketRegion = region,
                selectedFilter = SetupCategory.ALL,
                watchlistOnly = false,
                searchQuery = "",
                searchResults = emptyList(),
                setups = emptyList(),
                isLoading = true,
                error = null
            )
        }
        refreshScanner()
        val defaultSymbol = if (region == MarketRegion.INDIA) "RELIANCE.NS" else "NVDA"
        loadSymbolChart(defaultSymbol, _deskState.value.timeframe, resetPlan = true)
    }

    fun refreshScanner() {
        viewModelScope.launch {
            val region = _scannerState.value.marketRegion
            val preferIndia = region == MarketRegion.INDIA
            _scannerState.update { it.copy(isLoading = true, error = null) }
            try {
                val baseUniverse = if (preferIndia) {
                    MarketDataService.INDIA_NSE_UNIVERSE
                } else {
                    MarketDataService.US_SCAN_UNIVERSE
                }
                val regionWatchlist = portfolioState.value.account?.watchlist.orEmpty().filter { sym ->
                    if (preferIndia) isIndianSymbol(sym) else !isIndianSymbol(sym)
                }
                val universe = (baseUniverse + regionWatchlist).distinct().take(16)
                val setups = marketDataService.scanUniverse(universe, preferIndia = preferIndia)
                // Ignore stale result if user switched market region mid-flight
                if (_scannerState.value.marketRegion != region) return@launch
                if (setups.isEmpty()) {
                    _scannerState.update {
                        it.copy(
                            isLoading = false,
                            error = "Unable to load live ${region.label} quotes. Check network connectivity and retry."
                        )
                    }
                } else {
                    _liveQuotes.update { old ->
                        old + setups.associate { it.quote.symbol to it.quote }
                    }
                    _scannerState.update {
                        it.copy(
                            isLoading = false,
                            setups = setups,
                            error = null,
                            lastScanTimeMillis = System.currentTimeMillis()
                        )
                    }
                    evaluateActiveAlerts()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scannerState.update {
                    it.copy(isLoading = false, error = e.localizedMessage ?: "Market scan failed")
                }
            }
        }
    }

    fun setScannerFilter(category: SetupCategory) {
        _scannerState.update { it.copy(selectedFilter = category) }
    }

    fun toggleWatchlistOnlyFilter() {
        _scannerState.update { it.copy(watchlistOnly = !it.watchlistOnly) }
    }

    fun onSearchQueryChanged(query: String) {
        _scannerState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < 1) {
            _scannerState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(320L)
            _scannerState.update { it.copy(isSearching = true) }
            val result = marketDataService.searchSymbols(query, _scannerState.value.marketRegion)
            result.onSuccess { list ->
                _scannerState.update { it.copy(searchResults = list, isSearching = false) }
            }.onFailure {
                _scannerState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            }
        }
    }

    fun selectTimeframe(timeframe: ChartTimeframe) {
        val sym = _deskState.value.activeSymbol
        loadSymbolChart(sym, timeframe, resetPlan = false)
    }

    fun refreshActiveChart() {
        val st = _deskState.value
        loadSymbolChart(st.activeSymbol, st.timeframe, resetPlan = false)
    }

    fun loadSymbolChart(symbol: String, timeframe: ChartTimeframe, resetPlan: Boolean) {
        viewModelScope.launch {
            val preferIndia = _scannerState.value.marketRegion == MarketRegion.INDIA
            _deskState.update {
                it.copy(
                    activeSymbol = symbol,
                    timeframe = timeframe,
                    isLoadingChart = true,
                    chartError = null,
                    timeMachineResult = if (resetPlan) null else it.timeMachineResult
                )
            }
            val result = marketDataService.fetchChartBundle(symbol, timeframe, preferIndia = preferIndia)
            result.onSuccess { bundle ->
                _liveQuotes.update { it + (bundle.quote.symbol to bundle.quote) }
                _deskState.update { it.copy(activeSymbol = bundle.quote.symbol) }
                applyChartBundle(bundle, resetPlan = resetPlan)
                if (resetPlan) {
                    loadNewsForSymbol(bundle.quote.symbol)
                    runTimeMachine()
                }
                evaluateActiveAlerts()
            }.onFailure { e ->
                _deskState.update {
                    it.copy(
                        isLoadingChart = false,
                        chartError = e.localizedMessage ?: "Failed to fetch live chart for $symbol"
                    )
                }
            }
        }
    }

    private fun applyChartBundle(bundle: StockChartBundle, resetPlan: Boolean) {
        val entryTimer = DayTraderEngine.evaluateEntryTimer(bundle.quote, bundle.candles, bundle.technicals)
        val price = bundle.quote.price
        val atr = bundle.technicals.atr14.coerceAtLeast(price * 0.004)
        val defaultStop = (price - atr * 1.4).coerceAtLeast(price * 0.93)
        val defaultTarget = price + (price - defaultStop) * 2.2

        _deskState.update { current ->
            val stop = if (resetPlan || current.customStopLoss == null) defaultStop else current.customStopLoss
            val target = if (resetPlan || current.customTargetPrice == null) defaultTarget else current.customTargetPrice
            val plan = DayTraderEngine.buildExitPlan(price, stop, target)
            current.copy(
                isLoadingChart = false,
                chartBundle = bundle,
                chartError = null,
                entryTimer = entryTimer,
                customStopLoss = plan.stopLoss,
                customTargetPrice = plan.selectedTarget,
                customShares = if (resetPlan) null else current.customShares,
                exitPlan = plan
            )
        }
    }

    fun loadNewsForSymbol(symbol: String) {
        viewModelScope.launch {
            _deskState.update { it.copy(isLoadingNews = true) }
            val result = marketDataService.fetchNews(symbol)
            result.onSuccess { list ->
                _deskState.update { it.copy(news = list, isLoadingNews = false) }
            }.onFailure {
                _deskState.update { it.copy(isLoadingNews = false) }
            }
        }
    }

    fun updateExitLevels(stopLoss: Double, targetPrice: Double, shares: Int? = _deskState.value.customShares) {
        val price = _deskState.value.chartBundle?.quote?.price ?: return
        val plan = DayTraderEngine.buildExitPlan(price, stopLoss, targetPrice)
        _deskState.update {
            it.copy(
                customStopLoss = plan.stopLoss,
                customTargetPrice = plan.selectedTarget,
                customShares = shares,
                exitPlan = plan
            )
        }
    }

    fun setTargetMultiple(rMultiple: Double) {
        val plan = _deskState.value.exitPlan ?: return
        val newTarget = plan.entryPrice + plan.riskPerShare * rMultiple
        updateExitLevels(plan.stopLoss, newTarget)
        runTimeMachine()
    }

    fun updatePlannedShares(shares: Int) {
        _deskState.update { it.copy(customShares = shares.coerceIn(1, 100_000)) }
    }

    fun runTimeMachine(runs: Int = 10_000) {
        val state = _deskState.value
        val bundle = state.chartBundle ?: return
        val plan = state.exitPlan ?: return
        val eval = computeCurrentRiskEvaluation()
        val shares = eval?.requestedShares ?: 10

        viewModelScope.launch {
            _deskState.update { it.copy(isRunningTimeMachine = true) }
            val sim = withContext(Dispatchers.Default) {
                DayTraderEngine.runTimeMachineSimulation(
                    candles = bundle.candles,
                    exitPlan = plan,
                    shares = shares,
                    runs = runs,
                    horizonBars = 36
                )
            }
            _deskState.update { it.copy(timeMachineResult = sim, isRunningTimeMachine = false) }
        }
    }

    fun computeTotalEquity(): Double {
        val portfolio = portfolioState.value
        val cash = portfolio.account?.cashBalance ?: TraderAccount.DEFAULT_STARTING_CASH
        val quotes = _liveQuotes.value
        val holdingsValue = portfolio.positions.sumOf { pos ->
            val mark = quotes[pos.symbol]?.price ?: pos.avgEntryPrice
            pos.shares * mark
        }
        return cash + holdingsValue
    }

    fun computeCurrentRiskEvaluation(): BudgetAndRiskEvaluation? {
        val plan = _deskState.value.exitPlan ?: return null
        val portfolio = portfolioState.value
        val account = portfolio.account ?: TraderAccount()
        val totalEquity = computeTotalEquity()
        val currencySymbol = _deskState.value.chartBundle?.quote?.currencySymbol
            ?: _scannerState.value.marketRegion.currencySymbol
        return DayTraderEngine.evaluateBudgetAndRisk(
            accountEquity = totalEquity,
            availableCash = account.cashBalance,
            realizedDailyPnl = account.realizedPnl,
            openPositionCount = portfolio.positions.size,
            maxRiskPercent = account.maxRiskPercent,
            dailyLossLimit = account.dailyLossLimit,
            minRiskReward = account.minRiskReward,
            exitPlan = plan,
            requestedShares = _deskState.value.customShares,
            currencySymbol = currencySymbol
        )
    }

    fun toggleWatchlist(symbol: String) {
        val account = portfolioState.value.account ?: return
        viewModelScope.launch {
            val res = portfolioRepository.toggleWatchlist(symbol, account.watchlist)
            res.onSuccess {
                val nowIn = symbol !in account.watchlist
                val display = displaySymbolFor(symbol)
                _bannerMessage.value = if (nowIn) "Added $display to Watchlist" else "Removed $display from Watchlist"
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Could not update watchlist"
            }
        }
    }

    fun executeConfirmedPaperBuy(notes: String) {
        val portfolio = portfolioState.value
        val account = portfolio.account ?: run {
            _bannerMessage.value = "Account still syncing. Try again in a moment."
            return
        }
        val state = _deskState.value
        val bundle = state.chartBundle ?: return
        val plan = state.exitPlan ?: return
        val eval = computeCurrentRiskEvaluation() ?: return
        val existing = portfolio.positions.firstOrNull { it.symbol.equals(bundle.quote.symbol, ignoreCase = true) }
        val setupTag = _scannerState.value.setups
            .firstOrNull { it.quote.symbol == bundle.quote.symbol }
            ?.setupLabel ?: "Manual Setup"

        viewModelScope.launch {
            _deskState.update { it.copy(isExecutingOrder = true) }
            val result = portfolioRepository.executePaperBuy(
                account = account,
                existingPosition = existing,
                symbol = bundle.quote.symbol,
                companyName = bundle.quote.companyName,
                shares = eval.requestedShares,
                price = bundle.quote.price,
                stopLoss = plan.stopLoss,
                takeProfit = plan.selectedTarget,
                setupTag = setupTag,
                notes = notes
            )
            _deskState.update { it.copy(isExecutingOrder = false) }
            result.onSuccess {
                val cs = bundle.quote.currencySymbol
                _bannerMessage.value =
                    "PAPER BUY FILLED: ${eval.requestedShares} ${bundle.quote.displaySymbol} @ $cs${fmt(bundle.quote.price)}"
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Paper buy order failed"
            }
        }
    }

    fun closePaperPosition(position: PaperPosition, sharesToSell: Int = position.shares.toInt()) {
        val account = portfolioState.value.account ?: return
        val livePrice = _liveQuotes.value[position.symbol]?.price ?: position.avgEntryPrice
        val cs = symbolCurrency(position.symbol)
        viewModelScope.launch {
            val res = portfolioRepository.executePaperSell(
                account = account,
                position = position,
                sharesToSell = sharesToSell.coerceIn(1, position.shares.toInt()),
                sellPrice = livePrice,
                notes = "Closed paper position from Desk"
            )
            res.onSuccess { realized ->
                val sign = if (realized >= 0) "+" else ""
                _bannerMessage.value =
                    "PAPER SELL FILLED: $sharesToSell ${displaySymbolFor(position.symbol)} @ $cs${fmt(livePrice)} (${sign}$cs${fmt(realized)})"
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Failed to close position"
            }
        }
    }

    fun createPriceAlert(symbol: String, targetPrice: Double, direction: String, note: String) {
        viewModelScope.launch {
            val res = portfolioRepository.createPriceAlert(symbol, targetPrice, direction, note)
            res.onSuccess {
                val cs = symbolCurrency(symbol)
                _bannerMessage.value = "Alert armed: ${displaySymbolFor(symbol)} $direction $cs${fmt(targetPrice)}"
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Failed to create alert"
            }
        }
    }

    fun deletePriceAlert(alertId: String) {
        viewModelScope.launch {
            portfolioRepository.deleteAlert(alertId)
        }
    }

    fun updateRiskGuardrails(maxRiskPercent: Double, dailyLossLimit: Double, minRiskReward: Double) {
        viewModelScope.launch {
            val res = portfolioRepository.updateRiskSettings(maxRiskPercent, dailyLossLimit, minRiskReward)
            res.onSuccess {
                _bannerMessage.value = "Risk guardrails updated"
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Could not save risk rules"
            }
        }
    }

    fun resetPaperAccount() {
        viewModelScope.launch {
            val res = portfolioRepository.resetPaperAccount()
            res.onSuccess {
                _bannerMessage.value = "Paper account reset to ₹10,00,000.00"
            }.onFailure { e ->
                _bannerMessage.value = e.localizedMessage ?: "Reset failed"
            }
        }
    }

    fun askCopilot(promptText: String, switchToCopilotTab: Boolean = false) {
        val trimmed = promptText.trim()
        if (trimmed.isBlank() || _copilotState.value.isStreaming) return
        if (switchToCopilotTab) {
            _selectedTab.value = DeskTab.COPILOT
        }

        val userMsg = CopilotMessage(id = UUID.randomUUID().toString(), isUser = true, text = trimmed)
        val assistantId = UUID.randomUUID().toString()
        val placeholderMsg = CopilotMessage(id = assistantId, isUser = false, text = "", streaming = true)
        val historySnapshot = _copilotState.value.messages

        _copilotState.update {
            it.copy(
                messages = it.messages + userMsg + placeholderMsg,
                isStreaming = true,
                error = null
            )
        }

        val desk = _deskState.value
        val portfolio = portfolioState.value
        val contextBrief = copilotService.buildLiveContextBrief(
            bundle = desk.chartBundle,
            entryTimer = desk.entryTimer,
            exitPlan = desk.exitPlan,
            riskEval = computeCurrentRiskEvaluation(),
            timeMachine = desk.timeMachineResult,
            news = desk.news,
            account = portfolio.account,
            positions = portfolio.positions
        )

        viewModelScope.launch {
            try {
                val finalReply = copilotService.streamReply(
                    history = historySnapshot,
                    userQuestion = trimmed,
                    contextBrief = contextBrief
                ) { partial ->
                    _copilotState.update { state ->
                        state.copy(
                            messages = state.messages.map { m ->
                                if (m.id == assistantId) m.copy(text = partial, streaming = true) else m
                            }
                        )
                    }
                }
                if (finalReply.isBlank()) {
                    _copilotState.update { state ->
                        state.copy(
                            messages = state.messages.filterNot { it.id == assistantId },
                            isStreaming = false,
                            error = "AI Desk returned an empty response. Please try again."
                        )
                    }
                } else {
                    _copilotState.update { state ->
                        state.copy(
                            messages = state.messages.map { m ->
                                if (m.id == assistantId) m.copy(text = finalReply, streaming = false) else m
                            },
                            isStreaming = false,
                            error = null
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Copilot timed out", e)
                _copilotState.update { state ->
                    state.copy(
                        messages = state.messages.filterNot { it.id == assistantId && it.text.isBlank() },
                        isStreaming = false,
                        error = "AI Copilot timed out. Please retry."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Copilot streaming failed", e)
                _copilotState.update { state ->
                    state.copy(
                        messages = state.messages.filterNot { it.id == assistantId && it.text.isBlank() },
                        isStreaming = false,
                        error = e.localizedMessage ?: "Unable to reach AI Copilot."
                    )
                }
            }
        }
    }

    private fun isIndianSymbol(symbol: String): Boolean {
        val up = symbol.uppercase(Locale.US)
        return up.endsWith(".NS") || up.endsWith(".BO") || up.startsWith("^NSE") || up == "^BSESN"
    }

    private fun symbolCurrency(symbol: String): String = if (isIndianSymbol(symbol)) "₹" else "$"

    private fun displaySymbolFor(symbol: String): String = when (symbol.uppercase(Locale.US)) {
        "^NSEI" -> "NIFTY 50"
        "^NSEBANK" -> "BANK NIFTY"
        "^BSESN" -> "SENSEX"
        else -> symbol.removeSuffix(".NS").removeSuffix(".BO")
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)
}
