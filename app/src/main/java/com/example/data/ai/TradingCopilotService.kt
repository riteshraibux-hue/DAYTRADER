package com.example.data.ai

import android.util.Log
import com.example.data.firebase.PaperPosition
import com.example.data.firebase.TraderAccount
import com.example.data.market.BudgetAndRiskEvaluation
import com.example.data.market.EntryTimerResult
import com.example.data.market.ExitPlan
import com.example.data.market.NewsArticle
import com.example.data.market.StockChartBundle
import com.example.data.market.TimeMachineResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.util.Locale

private const val TAG = "TradingCopilot"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class CopilotMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val streaming: Boolean = false
)

/**
 * Gemini-powered AI Day-Trading Copilot trained on the 11-module Jakeschincariol/day-trader-skill desk:
 * Chart Scanner, News Monitor, Entry Timer, Exit Planner, Time Machine, Risk Manager,
 * Budget Manager, Paper Order Executor, Price Alerts, Earnings Analyst, and Disclosure Watch.
 */
class TradingCopilotService {

    private val systemPrompt: Content = content {
        text(
            """
            You are the AI Day-Trading Desk Copilot inside DayTrader Desk, built around the 11-module day-trader-skill workflow:
            1. Chart Scanner (ORB, VWAP reclaim, Bull Flag, RSI Bounce, Volume Surge)
            2. News Monitor (live headlines & catalyst impact)
            3. Entry Timer (bar-by-bar checklist: VWAP, EMA9/21, RSI14, RVOL)
            4. Exit Planner (ATR-informed Stop-Loss, 1R/2R/3R targets, R:R ratio)
            5. Time Machine (10,000-run Monte Carlo bootstrap odds)
            6. Risk Manager (per-trade risk %, daily loss limit, exposure guardrails)
            7. Budget Manager (exact share sizing from dollar risk / stop distance)
            8. Paper Order Executor (always paper-trading simulation; never promise live broker execution)
            9. Price Alerts (key trigger levels)
            10. Earnings Analyst & 11. Macro/Disclosure Context.

            Rules:
            - Always ground your advice in the LIVE MARKET TELEMETRY and USER PORTFOLIO DATA provided in the prompt. Never invent fake prices.
            - Respond in the user's language (if they ask in Hinglish/Hindi, reply in clear, natural Hinglish with standard trading terms like VWAP, Stop-Loss, R:R, Position Size; if English, reply in crisp, scannable English).
            - Keep answers structured, concise, and actionable with clear bullet points: Setup Verdict, Entry/Stop/Target levels, Position Sizing & Risk Check, Time Machine Odds interpretation, and Key Catalyst/Warning.
            - Always emphasize disciplined risk management and paper-trading practice. Never guarantee profits.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamReply(
        history: List<CopilotMessage>,
        userQuestion: String,
        contextBrief: String,
        onDelta: (String) -> Unit
    ): String {
        val chatHistory = history
            .filter { !it.streaming && it.text.isNotBlank() }
            .takeLast(8)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        val enrichedPrompt = buildString {
            appendLine("[LIVE DAYTRADER DESK CONTEXT]")
            appendLine(contextBrief)
            appendLine("[TRADER QUESTION]")
            appendLine(userQuestion)
        }

        return runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    fun buildLiveContextBrief(
        bundle: StockChartBundle?,
        entryTimer: EntryTimerResult?,
        exitPlan: ExitPlan?,
        riskEval: BudgetAndRiskEvaluation?,
        timeMachine: TimeMachineResult?,
        news: List<NewsArticle>,
        account: TraderAccount?,
        positions: List<PaperPosition>
    ): String = buildString {
        val cs = bundle?.quote?.currencySymbol ?: "₹"
        if (bundle != null) {
            val q = bundle.quote
            val t = bundle.technicals
            appendLine("Active Symbol: ${q.displaySymbol} (${q.symbol} | ${q.companyName}) | Exchange: ${q.exchange} | Currency: ${q.currency} | Market State: ${q.marketState}")
            appendLine(
                "Live Price: $cs${fmt(q.price)} (${if (q.change >= 0) "+" else ""}${fmt(q.change)}, ${fmt(q.changePercent)}%) | Day Range: $cs${fmt(q.dayLow)} - $cs${fmt(q.dayHigh)} | Vol: ${q.volume}"
            )
            appendLine(
                "Indicators (${bundle.timeframe.label}): VWAP=$cs${fmt(t.vwap)}, EMA9=$cs${fmt(t.ema9)}, EMA21=$cs${fmt(t.ema21)}, RSI14=${fmt(t.rsi14)}, ATR14=$cs${fmt(t.atr14)}, RVOL=${fmt(t.relativeVolume)}x, ORB High=$cs${fmt(t.openingRangeHigh)}, ORB Low=$cs${fmt(t.openingRangeLow)}"
            )
        } else {
            appendLine("Active Symbol: None loaded yet.")
        }
        if (entryTimer != null) {
            appendLine("Entry Timer: ${entryTimer.verdict.label} (${entryTimer.readinessScore}%) — ${entryTimer.summary}")
        }
        if (exitPlan != null) {
            appendLine(
                "Exit Plan: Entry=$cs${fmt(exitPlan.entryPrice)}, Stop=$cs${fmt(exitPlan.stopLoss)}, Target=$cs${fmt(exitPlan.selectedTarget)} (1R=$cs${fmt(exitPlan.target1R)}, 2R=$cs${fmt(exitPlan.target2R)}, 3R=$cs${fmt(exitPlan.target3R)}), R:R=${fmt(exitPlan.riskRewardRatio)}:1"
            )
        }
        if (riskEval != null) {
            appendLine(
                "Budget & Risk: Recommended=${riskEval.recommendedShares} sh, Planned=${riskEval.requestedShares} sh ($cs${fmt(riskEval.positionValue)}), Risk=$cs${fmt(riskEval.actualDollarRisk)} (${fmt(riskEval.actualRiskPercent)}%), Guardrail=${riskEval.overallStatus.name}"
            )
        }
        if (timeMachine != null) {
            appendLine(
                "Time Machine (${timeMachine.runs} Monte Carlo runs): Win=${fmt(timeMachine.winProbability)}%, Stop=${fmt(timeMachine.lossProbability)}%, EV=$cs${fmt(timeMachine.expectedValueDollars)}, ProfitFactor=${fmt(timeMachine.profitFactor)}"
            )
        }
        if (news.isNotEmpty()) {
            appendLine("Latest Headlines:")
            news.take(4).forEach { article ->
                appendLine("- [${article.sentimentTag}] ${article.title} (${article.publisher})")
            }
        }
        if (account != null) {
            appendLine(
                "Paper Account: Cash=$cs${fmt(account.cashBalance)}, RealizedPnL=$cs${fmt(account.realizedPnl)}, MaxRisk=${fmt(account.maxRiskPercent)}%, DailyLossLimit=$cs${fmt(account.dailyLossLimit)}, MinRR=${fmt(account.minRiskReward)}:1"
            )
        }
        if (positions.isNotEmpty()) {
            val posSummary = positions.joinToString("; ") { p ->
                "${p.symbol}: ${p.shares}sh @ $cs${fmt(p.avgEntryPrice)} (SL $cs${fmt(p.stopLoss)}, TP $cs${fmt(p.takeProfit)})"
            }
            appendLine("Open Paper Positions: $posSummary")
        } else {
            appendLine("Open Paper Positions: None")
        }
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)
}
