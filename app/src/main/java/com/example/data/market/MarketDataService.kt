package com.example.data.market

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Live public market data client inspired by Jakeschincariol/day-trader-skill.
 * Supports both Indian Stock Market (NSE .NS / BSE .BO / NIFTY 50 / BANK NIFTY / SENSEX)
 * and US Equities using free public Yahoo Finance chart, search, and RSS news feeds.
 */
class MarketDataService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val userAgent =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    suspend fun fetchChartBundle(
        rawSymbol: String,
        timeframe: ChartTimeframe = ChartTimeframe.M5,
        preferIndia: Boolean = true
    ): Result<StockChartBundle> = withContext(Dispatchers.IO) {
        val cleaned = rawSymbol.trim().uppercase(Locale.US)
        if (cleaned.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Symbol cannot be empty"))
        }

        // Normalize friendly Indian index names if typed directly
        val normalized = when (cleaned) {
            "NIFTY", "NIFTY50", "NIFTY 50" -> "^NSEI"
            "BANKNIFTY", "BANK NIFTY" -> "^NSEBANK"
            "SENSEX" -> "^BSESN"
            else -> cleaned
        }

        val candidates = buildList {
            if (preferIndia && !normalized.contains(".") && !normalized.startsWith("^") && normalized !in US_POPULAR_SET) {
                add("$normalized.NS")
                add(normalized)
            } else {
                add(normalized)
                if (!normalized.contains(".") && !normalized.startsWith("^")) {
                    add("$normalized.NS")
                }
            }
        }

        var lastError: Exception? = null
        for (symbol in candidates) {
            try {
                val bundle = fetchSingleSymbolBundle(symbol, timeframe)
                if (bundle != null) {
                    return@withContext Result.success(bundle)
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("Unable to reach live market feed for $cleaned"))
    }

    private fun fetchSingleSymbolBundle(symbol: String, timeframe: ChartTimeframe): StockChartBundle? {
        val encoded = URLEncoder.encode(symbol, "UTF-8")
        val primaryUrl =
            "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=${timeframe.interval}&range=${timeframe.range}&includePrePost=false"
        val fallbackUrl =
            "https://query2.finance.yahoo.com/v8/finance/chart/$encoded?interval=${timeframe.interval}&range=${timeframe.range}&includePrePost=false"

        val body = executeGet(primaryUrl) ?: executeGet(fallbackUrl) ?: return null
        val bundle = parseYahooChartResponse(symbol, body, timeframe)
        if (bundle.candles.isEmpty()) {
            // Retry with 5d range if intraday 1d is empty (e.g. market closed / weekend / holiday)
            val retryRange = if (timeframe == ChartTimeframe.M5) "5d" else timeframe.range
            if (retryRange != timeframe.range) {
                val retryUrl =
                    "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=${timeframe.interval}&range=$retryRange&includePrePost=false"
                val retryBody = executeGet(retryUrl)
                if (retryBody != null) {
                    return parseYahooChartResponse(symbol, retryBody, timeframe)
                }
            }
        }
        return bundle
    }

    suspend fun scanUniverse(
        symbols: List<String>,
        preferIndia: Boolean = true
    ): List<ScannerSetup> = coroutineScope {
        symbols.distinct()
            .map { sym ->
                async(Dispatchers.IO) {
                    val bundle = fetchChartBundle(sym, ChartTimeframe.M5, preferIndia = preferIndia)
                        .getOrNull() ?: return@async null
                    DayTraderEngine.evaluateScannerSetup(bundle)
                }
            }
            .awaitAll()
            .filterNotNull()
            .sortedByDescending { it.score }
    }

    suspend fun fetchLivePrices(symbols: List<String>): Map<String, StockQuote> = coroutineScope {
        symbols.distinct()
            .map { sym ->
                async(Dispatchers.IO) {
                    val isIndian = sym.endsWith(".NS") || sym.endsWith(".BO") || sym.startsWith("^NSE") || sym == "^BSESN"
                    val bundle = fetchChartBundle(sym, ChartTimeframe.M5, preferIndia = isIndian).getOrNull()
                    if (bundle != null) sym.uppercase(Locale.US) to bundle.quote else null
                }
            }
            .awaitAll()
            .filterNotNull()
            .toMap()
    }

    suspend fun searchSymbols(query: String, region: MarketRegion): Result<List<SearchSymbolItem>> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isBlank()) return@withContext Result.success(emptyList())
        try {
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val regionParam = if (region == MarketRegion.INDIA) "&region=IN&lang=en-IN" else "&region=US&lang=en-US"
            val url = "https://query2.finance.yahoo.com/v1/finance/search?q=$encoded&quotesCount=14&newsCount=0$regionParam"
            val body = executeGet(url)
                ?: return@withContext Result.failure(IllegalStateException("Search feed unavailable"))
            val root = JSONObject(body)
            val quotes = root.optJSONArray("quotes") ?: return@withContext Result.success(emptyList())
            val results = buildList {
                for (i in 0 until quotes.length()) {
                    val item = quotes.optJSONObject(i) ?: continue
                    val quoteType = item.optString("quoteType", "")
                    if (quoteType !in setOf("EQUITY", "ETF", "INDEX", "")) continue
                    val sym = item.optString("symbol", "").trim()
                    if (sym.isBlank() || sym.length > 18) continue
                    val name = item.optString("shortname", "")
                        .ifBlank { item.optString("longname", sym) }
                    val exch = item.optString("exchDisp", item.optString("exchange", "NSE"))
                    add(SearchSymbolItem(symbol = sym, name = name, exchange = exch))
                }
            }
            val sorted = if (region == MarketRegion.INDIA) {
                results.sortedByDescending { item ->
                    when {
                        item.symbol.endsWith(".NS") || item.exchange.contains("NSE", ignoreCase = true) -> 3
                        item.symbol.endsWith(".BO") || item.exchange.contains("BSE", ignoreCase = true) -> 2
                        item.symbol.startsWith("^NSE") || item.symbol == "^BSESN" -> 3
                        else -> 1
                    }
                }
            } else {
                results
            }
            Result.success(sorted)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchNews(rawSymbol: String): Result<List<NewsArticle>> = withContext(Dispatchers.IO) {
        val symbol = rawSymbol.trim().uppercase(Locale.US)
        val isIndian = symbol.endsWith(".NS") || symbol.endsWith(".BO") ||
            symbol.startsWith("^NSE") || symbol == "^BSESN"
        try {
            val articles = mutableListOf<NewsArticle>()
            val querySym = when (symbol) {
                "^NSEI" -> "NIFTY 50"
                "^NSEBANK" -> "Bank Nifty"
                "^BSESN" -> "Sensex"
                else -> symbol
            }
            val encoded = URLEncoder.encode(querySym, "UTF-8")
            val regionParams = if (isIndian) "&region=IN&lang=en-IN" else "&region=US&lang=en-US"
            val searchUrl = "https://query2.finance.yahoo.com/v1/finance/search?q=$encoded&quotesCount=0&newsCount=10$regionParams"
            val jsonBody = executeGet(searchUrl)
            if (jsonBody != null) {
                val root = JSONObject(jsonBody)
                val newsArr = root.optJSONArray("news")
                if (newsArr != null) {
                    val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.US)
                    for (i in 0 until newsArr.length()) {
                        val obj = newsArr.optJSONObject(i) ?: continue
                        val title = obj.optString("title", "").trim()
                        if (title.isBlank()) continue
                        val publisher = obj.optString("publisher", "Market Wire")
                        val link = obj.optString("link", "")
                        val pubSec = obj.optLong("providerPublishTime", 0L)
                        val timeLabel = if (pubSec > 0L) formatter.format(Date(pubSec * 1000L)) else "Recent"
                        articles.add(
                            NewsArticle(
                                title = title,
                                publisher = publisher,
                                link = link,
                                publishedTimeLabel = timeLabel,
                                sentimentTag = classifyHeadlineSentiment(title)
                            )
                        )
                    }
                }
            }

            if (articles.isEmpty()) {
                val symEncoded = URLEncoder.encode(symbol, "UTF-8")
                val rssRegion = if (isIndian) "region=IN&lang=en-IN" else "region=US&lang=en-US"
                val rssUrl = "https://feeds.finance.yahoo.com/rss/2.0/headline?s=$symEncoded&$rssRegion"
                val xmlBody = executeGet(rssUrl)
                if (xmlBody != null) {
                    articles.addAll(parseYahooRss(xmlBody))
                }
            }
            Result.success(articles)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json,text/xml,*/*")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }

    private fun parseYahooChartResponse(
        fallbackSymbol: String,
        body: String,
        timeframe: ChartTimeframe
    ): StockChartBundle {
        val root = JSONObject(body)
        val chart = root.getJSONObject("chart")
        val errorObj = chart.optJSONObject("error")
        if (errorObj != null) {
            throw IllegalStateException(errorObj.optString("description", "Ticker not found"))
        }
        val resultArr = chart.getJSONArray("result")
        val result = resultArr.getJSONObject(0)
        val meta = result.getJSONObject("meta")

        val timestamps = result.optJSONArray("timestamp")
        val indicators = result.optJSONObject("indicators")
        val quoteArr = indicators?.optJSONArray("quote")
        val quoteObj = quoteArr?.optJSONObject(0)
        val opens = quoteObj?.optJSONArray("open")
        val highs = quoteObj?.optJSONArray("high")
        val lows = quoteObj?.optJSONArray("low")
        val closes = quoteObj?.optJSONArray("close")
        val volumes = quoteObj?.optJSONArray("volume")

        val candles = mutableListOf<CandleBar>()
        if (timestamps != null && opens != null && highs != null && lows != null && closes != null) {
            val count = timestamps.length()
            for (i in 0 until count) {
                if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) continue
                val o = opens.optDouble(i, Double.NaN)
                val h = highs.optDouble(i, Double.NaN)
                val l = lows.optDouble(i, Double.NaN)
                val c = closes.optDouble(i, Double.NaN)
                if (o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN() || c <= 0.0) continue
                val v = if (volumes != null && !volumes.isNull(i)) volumes.optLong(i, 0L) else 0L
                candles.add(
                    CandleBar(
                        timestampSec = timestamps.optLong(i, 0L),
                        open = o,
                        high = h,
                        low = l,
                        close = c,
                        volume = v
                    )
                )
            }
        }

        val symbol = meta.optString("symbol", fallbackSymbol).uppercase(Locale.US)
        val companyName = when (symbol) {
            "^NSEI" -> "NIFTY 50 Index (NSE)"
            "^NSEBANK" -> "NIFTY Bank Index (NSE)"
            "^BSESN" -> "BSE SENSEX Index"
            else -> meta.optString("shortName", "")
                .ifBlank { meta.optString("longName", symbol.removeSuffix(".NS").removeSuffix(".BO")) }
        }
        val rawExchange = meta.optString("exchangeName", "NSE")
        val exchange = when {
            rawExchange.equals("NSI", ignoreCase = true) || symbol.endsWith(".NS") || symbol.startsWith("^NSE") -> "NSE"
            rawExchange.equals("BSE", ignoreCase = true) || symbol.endsWith(".BO") || symbol == "^BSESN" -> "BSE"
            else -> rawExchange
        }
        val defaultCurrency = if (exchange == "NSE" || exchange == "BSE") "INR" else "USD"
        val currency = meta.optString("currency", defaultCurrency).ifBlank { defaultCurrency }
        val regularPrice = meta.optDouble("regularMarketPrice", candles.lastOrNull()?.close ?: 0.0)
        val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", regularPrice))
            .let { if (it.isNaN() || it <= 0.0) regularPrice else it }
        val change = regularPrice - prevClose
        val changePct = if (prevClose > 0.0) (change / prevClose) * 100.0 else 0.0
        val dayHigh = meta.optDouble("regularMarketDayHigh", candles.maxOfOrNull { it.high } ?: regularPrice)
        val dayLow = meta.optDouble("regularMarketDayLow", candles.minOfOrNull { it.low } ?: regularPrice)
        val totalVolume = meta.optLong("regularMarketVolume", candles.sumOf { it.volume })
        val marketState = meta.optString("marketState", "REGULAR")

        val quote = StockQuote(
            symbol = symbol,
            companyName = companyName,
            exchange = exchange,
            currency = currency,
            price = regularPrice,
            previousClose = prevClose,
            change = change,
            changePercent = changePct,
            dayHigh = if (dayHigh.isNaN()) regularPrice else dayHigh,
            dayLow = if (dayLow.isNaN()) regularPrice else dayLow,
            volume = totalVolume,
            marketState = marketState,
            lastUpdatedMillis = System.currentTimeMillis()
        )
        val technicals = DayTraderEngine.computeTechnicals(candles, regularPrice)
        return StockChartBundle(
            quote = quote,
            candles = candles,
            technicals = technicals,
            timeframe = timeframe
        )
    }

    private fun parseYahooRss(xml: String): List<NewsArticle> {
        val articles = mutableListOf<NewsArticle>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        var eventType = parser.eventType
        var insideItem = false
        var title = ""
        var link = ""
        var pubDate = ""
        while (eventType != XmlPullParser.END_DOCUMENT && articles.size < 10) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "item" -> {
                            insideItem = true
                            title = ""
                            link = ""
                            pubDate = ""
                        }
                        "title" -> if (insideItem) title = parser.nextText().trim()
                        "link" -> if (insideItem) link = parser.nextText().trim()
                        "pubDate" -> if (insideItem) pubDate = parser.nextText().trim()
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "item" && insideItem && title.isNotBlank()) {
                        articles.add(
                            NewsArticle(
                                title = title,
                                publisher = "Yahoo Finance",
                                link = link,
                                publishedTimeLabel = pubDate.take(22).ifBlank { "Recent" },
                                sentimentTag = classifyHeadlineSentiment(title)
                            )
                        )
                        insideItem = false
                    }
                }
            }
            eventType = parser.next()
        }
        return articles
    }

    private fun classifyHeadlineSentiment(title: String): String {
        val lower = title.lowercase(Locale.US)
        val bullish = listOf(
            "beats", "surge", "rally", "upgrade", "record", "soars", "growth",
            "breakout", "outperform", "raises", "strong", "buy", "bullish", "jumps", "profit rises"
        )
        val bearish = listOf(
            "misses", "falls", "drops", "downgrade", "cut", "lawsuit", "slump",
            "plunge", "warning", "weak", "sell", "bearish", "recall", "probe", "loss"
        )
        return when {
            bullish.any { it in lower } -> "BULLISH"
            bearish.any { it in lower } -> "BEARISH"
            else -> "NEUTRAL"
        }
    }

    companion object {
        val INDIA_PULSE_SYMBOLS = listOf("^NSEI", "^NSEBANK", "^BSESN", "RELIANCE.NS")

        val INDIA_NSE_UNIVERSE = listOf(
            "^NSEI",
            "^NSEBANK",
            "^BSESN",
            "RELIANCE.NS",
            "TCS.NS",
            "HDFCBANK.NS",
            "INFY.NS",
            "ICICIBANK.NS",
            "SBIN.NS",
            "TATAMOTORS.NS",
            "BHARTIARTL.NS",
            "BAJFINANCE.NS",
            "ITC.NS",
            "LT.NS",
            "ADANIENT.NS"
        )

        val US_PULSE_SYMBOLS = listOf("SPY", "QQQ", "NVDA", "AAPL")

        val US_SCAN_UNIVERSE = listOf(
            "NVDA", "AAPL", "TSLA", "MSFT", "META", "AMD",
            "AMZN", "GOOGL", "SPY", "QQQ", "PLTR", "COIN"
        )

        private val US_POPULAR_SET = setOf(
            "NVDA", "AAPL", "TSLA", "MSFT", "META", "AMD",
            "AMZN", "GOOGL", "SPY", "QQQ", "PLTR", "COIN", "NFLX"
        )
    }
}
