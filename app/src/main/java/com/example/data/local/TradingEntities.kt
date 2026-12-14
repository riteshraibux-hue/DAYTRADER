package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.firebase.PaperPosition
import com.example.data.firebase.PriceAlert
import com.example.data.firebase.TradeRecord
import com.example.data.firebase.TraderAccount

@Entity(tableName = "trader_account")
data class TraderAccountEntity(
    @PrimaryKey val id: String = "local_trader",
    val displayName: String = "DayTrader Desk",
    val cashBalance: Double = TraderAccount.DEFAULT_STARTING_CASH,
    val startingBalance: Double = TraderAccount.DEFAULT_STARTING_CASH,
    val realizedPnl: Double = 0.0,
    val maxRiskPercent: Double = 1.5,
    val dailyLossLimit: Double = 2500.0,
    val minRiskReward: Double = 2.0,
    val watchlistCsv: String = TraderAccount.DEFAULT_WATCHLIST.joinToString(","),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): TraderAccount = TraderAccount(
        id = id,
        displayName = displayName,
        cashBalance = cashBalance,
        startingBalance = startingBalance,
        realizedPnl = realizedPnl,
        maxRiskPercent = maxRiskPercent,
        dailyLossLimit = dailyLossLimit,
        minRiskReward = minRiskReward,
        watchlist = watchlistCsv.split(",").map { it.trim() }.filter { it.isNotBlank() },
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

@Entity(tableName = "paper_positions")
data class PaperPositionEntity(
    @PrimaryKey val symbol: String,
    val companyName: String,
    val shares: Long,
    val avgEntryPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val setupTag: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): PaperPosition = PaperPosition(
        id = symbol,
        symbol = symbol,
        companyName = companyName,
        shares = shares,
        avgEntryPrice = avgEntryPrice,
        stopLoss = stopLoss,
        takeProfit = takeProfit,
        setupTag = setupTag,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

@Entity(tableName = "trade_records")
data class TradeRecordEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val side: String,
    val shares: Long,
    val price: Double,
    val totalValue: Double,
    val realizedPnl: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val setupTag: String,
    val notes: String,
    val createdAtMillis: Long
) {
    fun toDomain(): TradeRecord = TradeRecord(
        id = id,
        symbol = symbol,
        side = side,
        shares = shares,
        price = price,
        totalValue = totalValue,
        realizedPnl = realizedPnl,
        stopLoss = stopLoss,
        takeProfit = takeProfit,
        setupTag = setupTag,
        notes = notes,
        createdAtMillis = createdAtMillis
    )
}

@Entity(tableName = "price_alerts")
data class PriceAlertEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val targetPrice: Double,
    val direction: String,
    val active: Boolean,
    val triggered: Boolean,
    val note: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): PriceAlert = PriceAlert(
        id = id,
        symbol = symbol,
        targetPrice = targetPrice,
        direction = direction,
        active = active,
        triggered = triggered,
        note = note,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}
