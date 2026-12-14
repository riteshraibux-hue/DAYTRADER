package com.example.data.firebase

data class TraderAccount(
    val id: String = "local_trader",
    val displayName: String = "DayTrader Desk",
    val cashBalance: Double = DEFAULT_STARTING_CASH,
    val startingBalance: Double = DEFAULT_STARTING_CASH,
    val realizedPnl: Double = 0.0,
    val maxRiskPercent: Double = 1.5,
    val dailyLossLimit: Double = 2500.0,
    val minRiskReward: Double = 2.0,
    val watchlist: List<String> = DEFAULT_WATCHLIST,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        const val DEFAULT_STARTING_CASH = 1_000_000.0
        val DEFAULT_WATCHLIST = listOf(
            "RELIANCE.NS", "TCS.NS", "HDFCBANK.NS", "INFY.NS", "TATAMOTORS.NS", "SBIN.NS", "NVDA"
        )
    }
}

data class PaperPosition(
    val id: String = "",
    val symbol: String = "",
    val companyName: String = "",
    val shares: Long = 0L,
    val avgEntryPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit: Double = 0.0,
    val setupTag: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class TradeRecord(
    val id: String = "",
    val symbol: String = "",
    val side: String = "BUY",
    val shares: Long = 0L,
    val price: Double = 0.0,
    val totalValue: Double = 0.0,
    val realizedPnl: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit: Double = 0.0,
    val setupTag: String = "",
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class PriceAlert(
    val id: String = "",
    val symbol: String = "",
    val targetPrice: Double = 0.0,
    val direction: String = "ABOVE",
    val active: Boolean = true,
    val triggered: Boolean = false,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)
