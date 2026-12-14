package com.example.data.firebase

import android.content.Context
import com.example.data.local.PaperPositionEntity
import com.example.data.local.PriceAlertEntity
import com.example.data.local.TradeRecordEntity
import com.example.data.local.TraderAccountEntity
import com.example.data.local.TradingDao
import com.example.data.local.TradingDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale
import java.util.UUID

/**
 * Local on-device portfolio repository backed by Room SQLite.
 * Requires zero login while durably persisting paper equity, open positions, trade history,
 * watchlist, risk guardrails, and price alerts.
 */
class PortfolioRepository(private val dao: TradingDao) {

    constructor(context: Context) : this(TradingDatabase.getInstance(context).tradingDao())

    suspend fun ensureAccount(): Result<Unit> = try {
        if (dao.getAccount() == null) {
            dao.upsertAccount(TraderAccountEntity())
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun observeAccount(): Flow<TraderAccount?> =
        dao.observeAccount().map { it?.toDomain() }

    fun observePositions(): Flow<List<PaperPosition>> =
        dao.observePositions().map { list -> list.map { it.toDomain() } }

    fun observeTrades(): Flow<List<TradeRecord>> =
        dao.observeTrades().map { list -> list.map { it.toDomain() } }

    fun observeAlerts(): Flow<List<PriceAlert>> =
        dao.observeAlerts().map { list -> list.map { it.toDomain() } }

    suspend fun toggleWatchlist(symbol: String, currentWatchlist: List<String>): Result<Unit> {
        val cleanSym = symbol.trim().uppercase(Locale.US).take(12)
        return try {
            require(cleanSym.isNotBlank()) { "Invalid symbol" }
            val updated = if (cleanSym in currentWatchlist) {
                currentWatchlist.filterNot { it == cleanSym }
            } else {
                (listOf(cleanSym) + currentWatchlist).distinct().take(30)
            }
            dao.updateWatchlist(updated.joinToString(","), System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRiskSettings(
        maxRiskPercent: Double,
        dailyLossLimit: Double,
        minRiskReward: Double
    ): Result<Unit> = try {
        dao.updateRiskSettings(
            maxRisk = maxRiskPercent.coerceIn(0.1, 10.0),
            dailyLoss = dailyLossLimit.coerceIn(50.0, 1_000_000.0),
            minRR = minRiskReward.coerceIn(0.5, 10.0),
            now = System.currentTimeMillis()
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun executePaperBuy(
        account: TraderAccount,
        existingPosition: PaperPosition?,
        symbol: String,
        companyName: String,
        shares: Int,
        price: Double,
        stopLoss: Double,
        takeProfit: Double,
        setupTag: String,
        notes: String
    ): Result<Unit> {
        val cleanSym = symbol.trim().uppercase(Locale.US).take(12)
        return try {
            require(cleanSym.isNotBlank()) { "Symbol required" }
            require(shares in 1..1_000_000) { "Shares must be between 1 and 1,000,000" }
            require(price > 0.0) { "Live price must be positive" }

            val totalCost = shares * price
            if (totalCost > account.cashBalance + 0.01) {
                return Result.failure(IllegalStateException("Insufficient virtual buying power for this order."))
            }

            val now = System.currentTimeMillis()
            val newCash = (account.cashBalance - totalCost).coerceAtLeast(0.0)
            val safeCompany = companyName.trim().take(80).ifBlank { cleanSym }
            val safeTag = setupTag.trim().take(40)
            val safeNotes = notes.trim().take(240)
            val safeStop = stopLoss.coerceIn(0.0, 10_000_000.0)
            val safeTarget = takeProfit.coerceIn(0.0, 10_000_000.0)

            val positionEntity = if (existingPosition != null && existingPosition.shares > 0L) {
                val totalShares = (existingPosition.shares + shares.toLong()).coerceAtMost(1_000_000L)
                val weightedAvg =
                    ((existingPosition.shares * existingPosition.avgEntryPrice) + (shares * price)) / totalShares
                PaperPositionEntity(
                    symbol = cleanSym,
                    companyName = safeCompany,
                    shares = totalShares,
                    avgEntryPrice = weightedAvg,
                    stopLoss = safeStop,
                    takeProfit = safeTarget,
                    setupTag = safeTag,
                    createdAtMillis = existingPosition.createdAtMillis,
                    updatedAtMillis = now
                )
            } else {
                PaperPositionEntity(
                    symbol = cleanSym,
                    companyName = safeCompany,
                    shares = shares.toLong(),
                    avgEntryPrice = price,
                    stopLoss = safeStop,
                    takeProfit = safeTarget,
                    setupTag = safeTag,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            }

            val tradeEntity = TradeRecordEntity(
                id = UUID.randomUUID().toString(),
                symbol = cleanSym,
                side = "BUY",
                shares = shares.toLong(),
                price = price,
                totalValue = totalCost,
                realizedPnl = 0.0,
                stopLoss = safeStop,
                takeProfit = safeTarget,
                setupTag = safeTag,
                notes = safeNotes,
                createdAtMillis = now
            )

            dao.commitPaperBuy(
                newCash = newCash,
                realizedPnl = account.realizedPnl,
                position = positionEntity,
                trade = tradeEntity,
                now = now
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun executePaperSell(
        account: TraderAccount,
        position: PaperPosition,
        sharesToSell: Int,
        sellPrice: Double,
        notes: String
    ): Result<Double> {
        val cleanSym = position.symbol.trim().uppercase(Locale.US).take(12)
        return try {
            require(sharesToSell in 1..position.shares.toInt()) { "Invalid share count to sell" }
            require(sellPrice > 0.0) { "Sell price must be positive" }

            val now = System.currentTimeMillis()
            val proceeds = sharesToSell * sellPrice
            val realizedDelta = (sellPrice - position.avgEntryPrice) * sharesToSell
            val newCash = (account.cashBalance + proceeds).coerceIn(0.0, 100_000_000.0)
            val newRealized = (account.realizedPnl + realizedDelta).coerceIn(-100_000_000.0, 100_000_000.0)
            val remainingShares = position.shares - sharesToSell.toLong()

            val updatedPos = if (remainingShares <= 0L) null else PaperPositionEntity(
                symbol = cleanSym,
                companyName = position.companyName,
                shares = remainingShares,
                avgEntryPrice = position.avgEntryPrice,
                stopLoss = position.stopLoss,
                takeProfit = position.takeProfit,
                setupTag = position.setupTag,
                createdAtMillis = position.createdAtMillis,
                updatedAtMillis = now
            )

            val tradeEntity = TradeRecordEntity(
                id = UUID.randomUUID().toString(),
                symbol = cleanSym,
                side = "SELL",
                shares = sharesToSell.toLong(),
                price = sellPrice,
                totalValue = proceeds,
                realizedPnl = realizedDelta,
                stopLoss = position.stopLoss,
                takeProfit = position.takeProfit,
                setupTag = position.setupTag.take(40),
                notes = notes.trim().take(240),
                createdAtMillis = now
            )

            dao.commitPaperSell(
                newCash = newCash,
                newRealizedPnl = newRealized,
                updatedPosition = updatedPos,
                closedSymbol = cleanSym,
                trade = tradeEntity,
                now = now
            )
            Result.success(realizedDelta)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createPriceAlert(
        symbol: String,
        targetPrice: Double,
        direction: String,
        note: String
    ): Result<Unit> {
        val cleanSym = symbol.trim().uppercase(Locale.US).take(12)
        val safeDir = if (direction == "BELOW") "BELOW" else "ABOVE"
        return try {
            require(cleanSym.isNotBlank()) { "Symbol required" }
            require(targetPrice > 0.0) { "Target price must be positive" }
            val now = System.currentTimeMillis()
            dao.insertAlert(
                PriceAlertEntity(
                    id = UUID.randomUUID().toString(),
                    symbol = cleanSym,
                    targetPrice = targetPrice,
                    direction = safeDir,
                    active = true,
                    triggered = false,
                    note = note.trim().take(120),
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAlertTriggered(alertId: String): Result<Unit> = try {
        require(alertId.isNotBlank())
        dao.markAlertTriggered(alertId, System.currentTimeMillis())
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteAlert(alertId: String): Result<Unit> = try {
        require(alertId.isNotBlank())
        dao.deleteAlert(alertId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun resetPaperAccount(): Result<Unit> = try {
        dao.resetAccount(TraderAccount.DEFAULT_STARTING_CASH, System.currentTimeMillis())
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
