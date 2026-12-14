package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TradingDao {

    @Query("SELECT * FROM trader_account WHERE id = 'local_trader' LIMIT 1")
    fun observeAccount(): Flow<TraderAccountEntity?>

    @Query("SELECT * FROM trader_account WHERE id = 'local_trader' LIMIT 1")
    suspend fun getAccount(): TraderAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: TraderAccountEntity)

    @Query("UPDATE trader_account SET watchlistCsv = :csv, updatedAtMillis = :now WHERE id = 'local_trader'")
    suspend fun updateWatchlist(csv: String, now: Long)

    @Query("UPDATE trader_account SET maxRiskPercent = :maxRisk, dailyLossLimit = :dailyLoss, minRiskReward = :minRR, updatedAtMillis = :now WHERE id = 'local_trader'")
    suspend fun updateRiskSettings(maxRisk: Double, dailyLoss: Double, minRR: Double, now: Long)

    @Query("UPDATE trader_account SET cashBalance = :cash, realizedPnl = :realized, updatedAtMillis = :now WHERE id = 'local_trader'")
    suspend fun updateBalances(cash: Double, realized: Double, now: Long)

    @Query("SELECT * FROM paper_positions ORDER BY updatedAtMillis DESC")
    fun observePositions(): Flow<List<PaperPositionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPosition(position: PaperPositionEntity)

    @Query("DELETE FROM paper_positions WHERE symbol = :symbol")
    suspend fun deletePosition(symbol: String)

    @Query("DELETE FROM paper_positions")
    suspend fun clearAllPositions()

    @Query("SELECT * FROM trade_records ORDER BY createdAtMillis DESC")
    fun observeTrades(): Flow<List<TradeRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrade(trade: TradeRecordEntity)

    @Query("DELETE FROM trade_records")
    suspend fun clearAllTrades()

    @Query("SELECT * FROM price_alerts ORDER BY createdAtMillis DESC")
    fun observeAlerts(): Flow<List<PriceAlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: PriceAlertEntity)

    @Query("UPDATE price_alerts SET active = 0, triggered = 1, updatedAtMillis = :now WHERE id = :alertId")
    suspend fun markAlertTriggered(alertId: String, now: Long)

    @Query("DELETE FROM price_alerts WHERE id = :alertId")
    suspend fun deleteAlert(alertId: String)

    @Transaction
    suspend fun commitPaperBuy(
        newCash: Double,
        realizedPnl: Double,
        position: PaperPositionEntity,
        trade: TradeRecordEntity,
        now: Long
    ) {
        updateBalances(newCash, realizedPnl, now)
        upsertPosition(position)
        insertTrade(trade)
    }

    @Transaction
    suspend fun commitPaperSell(
        newCash: Double,
        newRealizedPnl: Double,
        updatedPosition: PaperPositionEntity?,
        closedSymbol: String,
        trade: TradeRecordEntity,
        now: Long
    ) {
        updateBalances(newCash, newRealizedPnl, now)
        if (updatedPosition == null) {
            deletePosition(closedSymbol)
        } else {
            upsertPosition(updatedPosition)
        }
        insertTrade(trade)
    }

    @Transaction
    suspend fun resetAccount(defaultCash: Double, now: Long) {
        updateBalances(defaultCash, 0.0, now)
        clearAllPositions()
        clearAllTrades()
    }
}
