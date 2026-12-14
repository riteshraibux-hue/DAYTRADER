package com.example.data.market

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure Kotlin quantitative engine implementing the day-trader-skill workflow:
 * 1. Chart Scanner (ORB, VWAP Reclaim, Bull Flag, RSI Bounce, Volume Surge)
 * 2. Entry Timer (bar-by-bar checklist)
 * 3. Exit Planner (ATR-informed Stop-Loss & 1R/2R/3R targets)
 * 4. Time Machine (10,000-run Monte Carlo bootstrap simulation on real 5m log returns)
 * 5. Risk Manager & Budget Manager (position sizing + guardrail verification)
 */
object DayTraderEngine {

    fun computeTechnicals(candles: List<CandleBar>, fallbackPrice: Double): TechnicalSnapshot {
        if (candles.isEmpty()) {
            return TechnicalSnapshot(
                vwap = fallbackPrice,
                ema9 = fallbackPrice,
                ema21 = fallbackPrice,
                rsi14 = 50.0,
                atr14 = fallbackPrice * 0.01,
                relativeVolume = 1.0,
                openingRangeHigh = fallbackPrice,
                openingRangeLow = fallbackPrice,
                ema9Series = emptyList(),
                vwapSeries = emptyList()
            )
        }

        val closes = candles.map { it.close }
        val ema9Series = computeEmaSeries(closes, 9)
        val ema21Series = computeEmaSeries(closes, 21)

        // Intraday VWAP series
        var cumPV = 0.0
        var cumVol = 0.0
        val vwapSeries = candles.map { bar ->
            val typical = (bar.high + bar.low + bar.close) / 3.0
            val vol = max(bar.volume.toDouble(), 1.0)
            cumPV += typical * vol
            cumVol += vol
            if (cumVol > 0.0) cumPV / cumVol else bar.close
        }

        val rsi14 = computeRsi(closes, 14)
        val atr14 = computeAtr(candles, 14)

        // Relative volume: recent 3 bars avg vs session average
        val nonZeroVols = candles.map { it.volume }.filter { it > 0L }
        val avgVol = if (nonZeroVols.isNotEmpty()) nonZeroVols.average() else 1.0
        val recentVol = if (nonZeroVols.isNotEmpty()) nonZeroVols.takeLast(3).average() else avgVol
        val rvol = if (avgVol > 0.0) (recentVol / avgVol).coerceIn(0.2, 6.0) else 1.0

        // Opening range: first 6 bars (first 30 min on 5m chart)
        val openingBars = candles.take(min(6, candles.size))
        val orHigh = openingBars.maxOf { it.high }
        val orLow = openingBars.minOf { it.low }

        return TechnicalSnapshot(
            vwap = vwapSeries.last(),
            ema9 = ema9Series.last(),
            ema21 = ema21Series.last(),
            rsi14 = rsi14,
            atr14 = if (atr14 > 0.0) atr14 else fallbackPrice * 0.008,
            relativeVolume = rvol,
            openingRangeHigh = orHigh,
            openingRangeLow = orLow,
            ema9Series = ema9Series,
            vwapSeries = vwapSeries
        )
    }

    fun evaluateScannerSetup(bundle: StockChartBundle): ScannerSetup {
        val quote = bundle.quote
        val cs = quote.currencySymbol
        val tech = bundle.technicals
        val price = quote.price
        val atr = max(tech.atr14, price * 0.004)

        val aboveVwap = price >= tech.vwap
        val emaBull = tech.ema9 > tech.ema21
        val orbBreakout = price > tech.openingRangeHigh && aboveVwap
        val oversoldBounce = tech.rsi14 <= 36.0 && bundle.candles.lastOrNull()?.let { it.close > it.open } == true
        val volumeSurge = tech.relativeVolume >= 1.55
        val bullFlag = emaBull && aboveVwap && abs(price - tech.ema9) <= atr * 0.75 && tech.rsi14 in 46.0..66.0

        val (category, label, note, baseScore) = when {
            orbBreakout && volumeSurge -> Quad(
                SetupCategory.ORB,
                "ORB Breakout",
                "Breaking above 30m opening range ($cs${fmt(tech.openingRangeHigh)}) on ${fmt1(tech.relativeVolume)}x RVOL",
                88
            )
            bullFlag -> Quad(
                SetupCategory.BULL_FLAG,
                "Bull Flag Pullback",
                "Tight consolidation near EMA9 ($cs${fmt(tech.ema9)}) above VWAP with RSI ${tech.rsi14.roundToInt()}",
                83
            )
            oversoldBounce -> Quad(
                SetupCategory.OVERSOLD,
                "Oversold RSI Bounce",
                "Reversal candle from RSI ${tech.rsi14.roundToInt()} seeking mean reversion toward VWAP",
                77
            )
            aboveVwap && emaBull -> Quad(
                SetupCategory.VWAP,
                "VWAP Momentum",
                "Holding above VWAP ($cs${fmt(tech.vwap)}) with bullish EMA9/21 trend alignment",
                74
            )
            volumeSurge -> Quad(
                SetupCategory.VOLUME_SURGE,
                "Volume Surge",
                "Elevated ${fmt1(tech.relativeVolume)}x tape activity — watch key VWAP pivot",
                70
            )
            else -> Quad(
                SetupCategory.VWAP,
                "Range Watch",
                "Consolidating below VWAP ($cs${fmt(tech.vwap)}) — wait for structure reclaim",
                54
            )
        }

        val bonus = buildList {
            if (aboveVwap) add(5)
            if (emaBull) add(4)
            if (tech.relativeVolume >= 1.3) add(3)
            if (quote.changePercent in 0.5..6.5) add(3)
        }.sum()
        val finalScore = (baseScore + bonus).coerceIn(38, 98)

        val suggestedStop = (price - atr * 1.4).coerceAtLeast(price * 0.94)
        val riskDist = max(price - suggestedStop, price * 0.004)
        val suggestedTarget = price + riskDist * 2.2

        return ScannerSetup(
            quote = quote,
            candles = bundle.candles,
            technicals = tech,
            setupType = category,
            setupLabel = label,
            score = finalScore,
            signalNote = note,
            suggestedEntry = price,
            suggestedStop = suggestedStop,
            suggestedTarget = suggestedTarget
        )
    }

    fun evaluateEntryTimer(quote: StockQuote, candles: List<CandleBar>, tech: TechnicalSnapshot): EntryTimerResult {
        val price = quote.price
        val cs = quote.currencySymbol
        val lastBar = candles.lastOrNull()
        val aboveVwap = price >= tech.vwap
        val emaAligned = tech.ema9 >= tech.ema21
        val rsiHealthy = tech.rsi14 in 40.0..69.0
        val rvolStrong = tech.relativeVolume >= 1.15
        val candleStrength = lastBar != null && lastBar.close >= lastBar.open
        val notOverextended = abs(price - tech.vwap) <= max(tech.atr14 * 3.0, price * 0.025)

        val checks = listOf(
            EntryCheckItem(
                title = "Price vs VWAP",
                detail = if (aboveVwap) "Trading above VWAP ($cs${fmt(tech.vwap)})" else "Below VWAP ($cs${fmt(tech.vwap)})",
                passed = aboveVwap
            ),
            EntryCheckItem(
                title = "EMA 9 / 21 Trend",
                detail = "EMA9 $cs${fmt(tech.ema9)} vs EMA21 $cs${fmt(tech.ema21)}",
                passed = emaAligned
            ),
            EntryCheckItem(
                title = "RSI(14) Sweet Spot",
                detail = "RSI at ${fmt1(tech.rsi14)} (ideal 40–69)",
                passed = rsiHealthy
            ),
            EntryCheckItem(
                title = "Relative Volume (RVOL)",
                detail = "${fmt1(tech.relativeVolume)}x session average volume",
                passed = rvolStrong
            ),
            EntryCheckItem(
                title = "Latest Bar Close",
                detail = if (candleStrength) "Green close showing buyer control" else "Red candle — wait for stabilization",
                passed = candleStrength
            ),
            EntryCheckItem(
                title = "Distance from VWAP",
                detail = if (notOverextended) "Clean risk distance (not chasing)" else "Extended far from VWAP",
                passed = notOverextended
            )
        )

        val passedCount = checks.count { it.passed }
        val score = ((passedCount.toDouble() / checks.size) * 100.0).roundToInt()
        val verdict = when {
            !notOverextended || tech.rsi14 > 76.0 -> EntryVerdict.AVOID
            passedCount >= 4 -> EntryVerdict.READY
            else -> EntryVerdict.WAIT
        }
        val summary = when (verdict) {
            EntryVerdict.READY -> "$passedCount/${checks.size} entry criteria aligned. Trigger conditions active."
            EntryVerdict.WAIT -> "$passedCount/${checks.size} aligned. Wait for VWAP/EMA9 reclaim or volume confirmation."
            EntryVerdict.AVOID -> "Price is overextended from VWAP or overbought. Let it pull back before entering."
        }
        return EntryTimerResult(
            verdict = verdict,
            readinessScore = score,
            summary = summary,
            checks = checks
        )
    }

    fun buildExitPlan(entryPrice: Double, stopLoss: Double, targetPrice: Double): ExitPlan {
        val safeEntry = max(entryPrice, 0.01)
        val safeStop = stopLoss.coerceIn(0.01, safeEntry * 0.999)
        val riskPerShare = max(safeEntry - safeStop, 0.01)
        val safeTarget = max(targetPrice, safeEntry + riskPerShare * 0.5)
        val rewardPerShare = max(safeTarget - safeEntry, 0.01)
        val rr = rewardPerShare / riskPerShare
        return ExitPlan(
            entryPrice = safeEntry,
            stopLoss = safeStop,
            target1R = safeEntry + riskPerShare,
            target2R = safeEntry + riskPerShare * 2.0,
            target3R = safeEntry + riskPerShare * 3.0,
            selectedTarget = safeTarget,
            riskPerShare = riskPerShare,
            rewardPerShare = rewardPerShare,
            riskRewardRatio = rr
        )
    }

    fun evaluateBudgetAndRisk(
        accountEquity: Double,
        availableCash: Double,
        realizedDailyPnl: Double,
        openPositionCount: Int,
        maxRiskPercent: Double,
        dailyLossLimit: Double,
        minRiskReward: Double,
        exitPlan: ExitPlan,
        requestedShares: Int?,
        currencySymbol: String = "₹"
    ): BudgetAndRiskEvaluation {
        val cs = currencySymbol
        val maxDollarRisk = max(accountEquity * (maxRiskPercent / 100.0), 10.0)
        val riskBasedShares = floor(maxDollarRisk / exitPlan.riskPerShare).toInt().coerceAtLeast(1)
        val cashCapShares = floor(availableCash / exitPlan.entryPrice).toInt().coerceAtLeast(0)
        val recommendedShares = min(riskBasedShares, max(cashCapShares, 1))
        val shares = (requestedShares ?: recommendedShares).coerceAtLeast(1)

        val positionValue = shares * exitPlan.entryPrice
        val actualDollarRisk = shares * exitPlan.riskPerShare
        val actualRiskPercent = if (accountEquity > 0.0) (actualDollarRisk / accountEquity) * 100.0 else 0.0
        val potentialReward = shares * exitPlan.rewardPerShare

        val checks = mutableListOf<RiskCheckItem>()

        // 1. Buying Power Check
        val hasCash = positionValue <= availableCash
        checks.add(
            RiskCheckItem(
                ruleName = "Buying Power",
                detail = if (hasCash) "Needs $cs${fmt(positionValue)} of $cs${fmt(availableCash)} cash"
                else "Insufficient cash: needs $cs${fmt(positionValue)}, have $cs${fmt(availableCash)}",
                status = if (hasCash) RiskStatus.PASS else RiskStatus.BLOCK
            )
        )

        // 2. Per-Trade Risk % Check
        val riskStatus = when {
            actualRiskPercent <= maxRiskPercent + 0.05 -> RiskStatus.PASS
            actualRiskPercent <= maxRiskPercent * 1.5 -> RiskStatus.WARN
            else -> RiskStatus.BLOCK
        }
        checks.add(
            RiskCheckItem(
                ruleName = "Max Risk Limit (${fmt1(maxRiskPercent)}%)",
                detail = "Risking $cs${fmt(actualDollarRisk)} (${fmt1(actualRiskPercent)}% of equity; budget $cs${fmt(maxDollarRisk)})",
                status = riskStatus
            )
        )

        // 3. Risk/Reward Ratio Check
        val rrStatus = when {
            exitPlan.riskRewardRatio >= minRiskReward -> RiskStatus.PASS
            exitPlan.riskRewardRatio >= 1.0 -> RiskStatus.WARN
            else -> RiskStatus.BLOCK
        }
        checks.add(
            RiskCheckItem(
                ruleName = "Reward:Risk Minimum (${fmt1(minRiskReward)}:1)",
                detail = "Planned R:R is ${fmt1(exitPlan.riskRewardRatio)}:1 (+$cs${fmt(potentialReward)} vs -$cs${fmt(actualDollarRisk)})",
                status = rrStatus
            )
        )

        // 4. Daily Loss Guardrail
        val dailyLossExceeded = realizedDailyPnl <= -dailyLossLimit
        checks.add(
            RiskCheckItem(
                ruleName = "Daily Loss Guardrail (-$cs${fmt(dailyLossLimit)})",
                detail = if (dailyLossExceeded) "Realized P&L ($cs${fmt(realizedDailyPnl)}) breached limit — stop trading today"
                else "Realized P&L $cs${fmt(realizedDailyPnl)} within daily drawdown limit",
                status = if (dailyLossExceeded) RiskStatus.BLOCK else RiskStatus.PASS
            )
        )

        // 5. Concentration / Open Positions
        val posStatus = when {
            openPositionCount < 5 -> RiskStatus.PASS
            openPositionCount < 8 -> RiskStatus.WARN
            else -> RiskStatus.BLOCK
        }
        checks.add(
            RiskCheckItem(
                ruleName = "Open Position Exposure",
                detail = "$openPositionCount open positions (recommended max 5 concurrent day trades)",
                status = posStatus
            )
        )

        val overall = when {
            checks.any { it.status == RiskStatus.BLOCK } -> RiskStatus.BLOCK
            checks.any { it.status == RiskStatus.WARN } -> RiskStatus.WARN
            else -> RiskStatus.PASS
        }

        return BudgetAndRiskEvaluation(
            recommendedShares = recommendedShares,
            requestedShares = shares,
            positionValue = positionValue,
            maxDollarRisk = maxDollarRisk,
            actualDollarRisk = actualDollarRisk,
            actualRiskPercent = actualRiskPercent,
            potentialReward = potentialReward,
            overallStatus = overall,
            checks = checks
        )
    }

    /**
     * Module 5: Trader Time Machine
     * Bootstraps 10,000 simulated intraday paths from actual fetched candle log-returns
     * to estimate real empirical win probability, expected value, and profit factor.
     */
    fun runTimeMachineSimulation(
        candles: List<CandleBar>,
        exitPlan: ExitPlan,
        shares: Int,
        runs: Int = 10_000,
        horizonBars: Int = 36
    ): TimeMachineResult {
        val logReturns = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val prev = candles[i - 1].close
            val curr = candles[i].close
            if (prev > 0.0 && curr > 0.0) {
                logReturns.add(ln(curr / prev))
            }
        }
        // Fallback volatility band if very few bars returned (e.g. market just opened)
        if (logReturns.size < 8) {
            val stepVol = (exitPlan.riskPerShare / exitPlan.entryPrice).coerceIn(0.0015, 0.012) / 3.0
            val synthetic = listOf(-2.0, -1.2, -0.7, -0.3, 0.1, 0.4, 0.8, 1.3, 2.1, -0.5, 0.6, 1.0)
            synthetic.forEach { logReturns.add(it * stepVol) }
        }

        val rng = Random(
            (exitPlan.entryPrice * 100).toLong() xor
                (exitPlan.stopLoss * 100).toLong() xor
                (exitPlan.selectedTarget * 100).toLong() xor
                candles.size.toLong()
        )

        var wins = 0
        var losses = 0
        var timeouts = 0
        var totalProfit = 0.0
        var totalLossAbs = 0.0
        val pnlDollars = DoubleArray(runs)
        val returnPcts = DoubleArray(runs)
        val retCount = logReturns.size

        for (r in 0 until runs) {
            var simPrice = exitPlan.entryPrice
            var exitedPrice = simPrice
            var hitOutcome = 0 // 1 = win, -1 = loss, 0 = timeout

            for (bar in 0 until horizonBars) {
                val sampleRet = logReturns[rng.nextInt(retCount)]
                simPrice *= exp(sampleRet)
                if (simPrice <= exitPlan.stopLoss) {
                    exitedPrice = exitPlan.stopLoss
                    hitOutcome = -1
                    break
                }
                if (simPrice >= exitPlan.selectedTarget) {
                    exitedPrice = exitPlan.selectedTarget
                    hitOutcome = 1
                    break
                }
                exitedPrice = simPrice
            }

            val tradePnl = (exitedPrice - exitPlan.entryPrice) * shares
            val tradePct = ((exitedPrice - exitPlan.entryPrice) / exitPlan.entryPrice) * 100.0
            pnlDollars[r] = tradePnl
            returnPcts[r] = tradePct

            when (hitOutcome) {
                1 -> wins++
                -1 -> losses++
                else -> timeouts++
            }
            if (tradePnl >= 0.0) totalProfit += tradePnl else totalLossAbs += abs(tradePnl)
        }

        returnPcts.sort()
        val medianRet = returnPcts[runs / 2]
        val p5Worst = returnPcts[(runs * 0.05).toInt().coerceIn(0, runs - 1)]
        val evDollars = pnlDollars.average()
        val profitFactor = if (totalLossAbs > 0.0) totalProfit / totalLossAbs else if (totalProfit > 0.0) 9.9 else 0.0

        // 5-bucket outcome distribution for Canvas visualization
        val bStop = losses.toFloat() / runs
        val bNegTimeout = pnlDollars.indices.count {
            pnlDollars[it] < 0.0 && returnPcts[it] > -((exitPlan.riskPerShare / exitPlan.entryPrice) * 100.0) + 0.01
        }.toFloat() / runs
        val bFlat = timeouts.toFloat() / runs
        val bTarget = wins.toFloat() / runs

        val buckets = listOf(
            "Stop Hit" to bStop,
            "Red Drift" to (bNegTimeout * 0.6f).coerceIn(0f, bFlat),
            "Time Exit" to (bFlat * 0.6f).coerceIn(0f, 1f),
            "Target Hit" to bTarget
        )

        return TimeMachineResult(
            runs = runs,
            horizonBars = horizonBars,
            winProbability = (wins.toDouble() / runs) * 100.0,
            lossProbability = (losses.toDouble() / runs) * 100.0,
            timeoutProbability = (timeouts.toDouble() / runs) * 100.0,
            expectedValueDollars = evDollars,
            profitFactor = profitFactor.coerceIn(0.0, 9.99),
            medianReturnPercent = medianRet,
            worstCaseDrawdownPercent = p5Worst,
            outcomeBuckets = buckets
        )
    }

    private fun computeEmaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1)
        val result = ArrayList<Double>(values.size)
        var ema = values.first()
        result.add(ema)
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            result.add(ema)
        }
        return result
    }

    private fun computeRsi(closes: List<Double>, period: Int): Double {
        if (closes.size < 2) return 50.0
        val lookback = min(period, closes.size - 1)
        var gainSum = 0.0
        var lossSum = 0.0
        val start = closes.size - lookback
        for (i in start until closes.size) {
            val diff = closes[i] - closes[i - 1]
            if (diff > 0) gainSum += diff else lossSum += abs(diff)
        }
        val avgGain = gainSum / lookback
        val avgLoss = lossSum / lookback
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    private fun computeAtr(candles: List<CandleBar>, period: Int): Double {
        if (candles.size < 2) return candles.firstOrNull()?.let { it.high - it.low } ?: 0.0
        val trs = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            val tr = max(
                cur.high - cur.low,
                max(abs(cur.high - prevClose), abs(cur.low - prevClose))
            )
            trs.add(tr)
        }
        return trs.takeLast(min(period, trs.size)).average()
    }

    private fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
    private fun fmt1(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
