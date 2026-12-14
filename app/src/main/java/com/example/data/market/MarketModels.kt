package com.example.data.market

data class CandleBar(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

enum class ChartTimeframe(val label: String, val interval: String, val range: String) {
    M5("5m", "5m", "1d"),
    M15("15m", "15m", "5d"),
    H1("1H", "60m", "1mo"),
    D1("1D", "1d", "6mo")
}

enum class MarketRegion(val label: String, val currencySymbol: String) {
    INDIA("India NSE", "₹"),
    US("US Market", "$")
}

data class StockQuote(
    val symbol: String,
    val companyName: String,
    val exchange: String,
    val currency: String,
    val price: Double,
    val previousClose: Double,
    val change: Double,
    val changePercent: Double,
    val dayHigh: Double,
    val dayLow: Double,
    val volume: Long,
    val marketState: String,
    val lastUpdatedMillis: Long
) {
    val currencySymbol: String
        get() = if (currency.equals("INR", ignoreCase = true) ||
            symbol.endsWith(".NS") || symbol.endsWith(".BO") ||
            symbol.startsWith("^NSE") || symbol == "^BSESN"
        ) "₹" else "$"

    val displaySymbol: String
        get() = when (symbol) {
            "^NSEI" -> "NIFTY 50"
            "^NSEBANK" -> "BANK NIFTY"
            "^BSESN" -> "SENSEX"
            else -> symbol.removeSuffix(".NS").removeSuffix(".BO")
        }
}

data class TechnicalSnapshot(
    val vwap: Double,
    val ema9: Double,
    val ema21: Double,
    val rsi14: Double,
    val atr14: Double,
    val relativeVolume: Double,
    val openingRangeHigh: Double,
    val openingRangeLow: Double,
    val ema9Series: List<Double>,
    val vwapSeries: List<Double>
)

enum class SetupCategory(val label: String) {
    ALL("All Setups"),
    ORB("ORB Breakout"),
    VWAP("VWAP Reclaim"),
    BULL_FLAG("Bull Flag"),
    OVERSOLD("RSI Bounce"),
    VOLUME_SURGE("Volume Surge")
}

data class ScannerSetup(
    val quote: StockQuote,
    val candles: List<CandleBar>,
    val technicals: TechnicalSnapshot,
    val setupType: SetupCategory,
    val setupLabel: String,
    val score: Int,
    val signalNote: String,
    val suggestedEntry: Double,
    val suggestedStop: Double,
    val suggestedTarget: Double
)

enum class EntryVerdict(val label: String) {
    READY("ENTRY READY"),
    WAIT("WAIT PULLBACK"),
    AVOID("EXTENDED / AVOID")
}

data class EntryCheckItem(
    val title: String,
    val detail: String,
    val passed: Boolean
)

data class EntryTimerResult(
    val verdict: EntryVerdict,
    val readinessScore: Int,
    val summary: String,
    val checks: List<EntryCheckItem>
)

data class ExitPlan(
    val entryPrice: Double,
    val stopLoss: Double,
    val target1R: Double,
    val target2R: Double,
    val target3R: Double,
    val selectedTarget: Double,
    val riskPerShare: Double,
    val rewardPerShare: Double,
    val riskRewardRatio: Double
)

enum class RiskStatus { PASS, WARN, BLOCK }

data class RiskCheckItem(
    val ruleName: String,
    val detail: String,
    val status: RiskStatus
)

data class BudgetAndRiskEvaluation(
    val recommendedShares: Int,
    val requestedShares: Int,
    val positionValue: Double,
    val maxDollarRisk: Double,
    val actualDollarRisk: Double,
    val actualRiskPercent: Double,
    val potentialReward: Double,
    val overallStatus: RiskStatus,
    val checks: List<RiskCheckItem>
)

data class TimeMachineResult(
    val runs: Int,
    val horizonBars: Int,
    val winProbability: Double,
    val lossProbability: Double,
    val timeoutProbability: Double,
    val expectedValueDollars: Double,
    val profitFactor: Double,
    val medianReturnPercent: Double,
    val worstCaseDrawdownPercent: Double,
    val outcomeBuckets: List<Pair<String, Float>>
)

data class NewsArticle(
    val title: String,
    val publisher: String,
    val link: String,
    val publishedTimeLabel: String,
    val sentimentTag: String
)

data class SearchSymbolItem(
    val symbol: String,
    val name: String,
    val exchange: String
)

data class StockChartBundle(
    val quote: StockQuote,
    val candles: List<CandleBar>,
    val technicals: TechnicalSnapshot,
    val timeframe: ChartTimeframe
)
