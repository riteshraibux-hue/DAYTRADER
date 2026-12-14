package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.market.CandleBar
import com.example.data.market.ExitPlan
import com.example.data.market.TechnicalSnapshot
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.BearCrimson
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.TerminalBorder
import kotlin.math.max
import kotlin.math.min

/**
 * Institutional Candlestick Chart with Volume Bars, VWAP line, EMA 9 line,
 * and live Exit Planner overlay levels (Target, Entry, Stop-Loss).
 */
@Composable
fun CandlestickTerminalChart(
    candles: List<CandleBar>,
    technicals: TechnicalSnapshot,
    exitPlan: ExitPlan?,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        if (candles.isEmpty()) return@Canvas

        val visible = candles.takeLast(52)
        val offsetIndex = candles.size - visible.size
        val vwapSlice = if (technicals.vwapSeries.size == candles.size) {
            technicals.vwapSeries.subList(offsetIndex, candles.size)
        } else emptyList()
        val ema9Slice = if (technicals.ema9Series.size == candles.size) {
            technicals.ema9Series.subList(offsetIndex, candles.size)
        } else emptyList()

        val chartHeight = size.height * 0.78f
        val volumeTop = size.height * 0.82f
        val volumeHeight = size.height - volumeTop
        val padTop = 10f
        val padBottom = 8f

        var minPrice = visible.minOf { it.low }
        var maxPrice = visible.maxOf { it.high }
        if (exitPlan != null) {
            minPrice = min(minPrice, exitPlan.stopLoss)
            maxPrice = max(maxPrice, exitPlan.selectedTarget)
        }
        val priceSpan = max(maxPrice - minPrice, maxPrice * 0.005)
        val paddedMin = minPrice - priceSpan * 0.08
        val paddedMax = maxPrice + priceSpan * 0.08
        val paddedSpan = max(paddedMax - paddedMin, 0.01)

        fun priceToY(price: Double): Float {
            val ratio = ((paddedMax - price) / paddedSpan).toFloat().coerceIn(0f, 1f)
            return padTop + ratio * (chartHeight - padTop - padBottom)
        }

        // Subtle horizontal grid lines
        val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        for (i in 0..3) {
            val y = padTop + (chartHeight - padTop - padBottom) * (i / 3f)
            drawLine(
                color = TerminalBorder.copy(alpha = 0.45f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
                pathEffect = gridDash
            )
        }

        val count = visible.size
        val stepX = size.width / max(count, 1)
        val bodyWidth = (stepX * 0.62f).coerceIn(3f, 14f)
        val maxVol = max(visible.maxOf { it.volume }, 1L).toFloat()

        // Candles & Volume
        visible.forEachIndexed { idx, bar ->
            val cx = idx * stepX + stepX / 2f
            val isBull = bar.close >= bar.open
            val barColor = if (isBull) BullEmerald else BearCrimson

            val highY = priceToY(bar.high)
            val lowY = priceToY(bar.low)
            val openY = priceToY(bar.open)
            val closeY = priceToY(bar.close)

            // Wick
            drawLine(
                color = barColor.copy(alpha = 0.85f),
                start = Offset(cx, highY),
                end = Offset(cx, lowY),
                strokeWidth = 1.6f
            )
            // Body
            val topY = min(openY, closeY)
            val h = max(kotlin.math.abs(closeY - openY), 2f)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(cx - bodyWidth / 2f, topY),
                size = Size(bodyWidth, h),
                cornerRadius = CornerRadius(2f, 2f)
            )
            // Volume bar
            val volH = ((bar.volume.toFloat() / maxVol) * volumeHeight).coerceAtLeast(2f)
            drawRect(
                color = barColor.copy(alpha = 0.28f),
                topLeft = Offset(cx - bodyWidth / 2f, size.height - volH),
                size = Size(bodyWidth, volH)
            )
        }

        // VWAP Line (Amber Gold)
        if (vwapSlice.size == count && count >= 2) {
            val vwapPath = Path()
            vwapSlice.forEachIndexed { idx, v ->
                val x = idx * stepX + stepX / 2f
                val y = priceToY(v)
                if (idx == 0) vwapPath.moveTo(x, y) else vwapPath.lineTo(x, y)
            }
            drawPath(
                path = vwapPath,
                color = AlertAmber,
                style = Stroke(width = 2.4f, cap = StrokeCap.Round)
            )
        }

        // EMA 9 Line (Quant Cyan)
        if (ema9Slice.size == count && count >= 2) {
            val emaPath = Path()
            ema9Slice.forEachIndexed { idx, v ->
                val x = idx * stepX + stepX / 2f
                val y = priceToY(v)
                if (idx == 0) emaPath.moveTo(x, y) else emaPath.lineTo(x, y)
            }
            drawPath(
                path = emaPath,
                color = QuantCyan,
                style = Stroke(width = 2.2f, cap = StrokeCap.Round)
            )
        }

        // Exit Planner Price Ladder Overlays (Target / Entry / Stop)
        if (exitPlan != null) {
            val levelDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
            val targetY = priceToY(exitPlan.selectedTarget)
            val entryY = priceToY(exitPlan.entryPrice)
            val stopY = priceToY(exitPlan.stopLoss)

            drawLine(
                color = BullEmerald.copy(alpha = 0.85f),
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 2f,
                pathEffect = levelDash
            )
            drawLine(
                color = Color.White.copy(alpha = 0.5f),
                start = Offset(0f, entryY),
                end = Offset(size.width, entryY),
                strokeWidth = 1.5f
            )
            drawLine(
                color = BearCrimson.copy(alpha = 0.9f),
                start = Offset(0f, stopY),
                end = Offset(size.width, stopY),
                strokeWidth = 2f,
                pathEffect = levelDash
            )
        }
    }
}

/**
 * Compact sparkline for Scanner cards.
 */
@Composable
fun MiniSparkline(
    candles: List<CandleBar>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (isPositive) BullEmerald else BearCrimson
    Canvas(modifier = modifier) {
        if (candles.size < 2) return@Canvas
        val slice = candles.takeLast(24)
        val minVal = slice.minOf { it.close }
        val maxVal = slice.maxOf { it.close }
        val span = max(maxVal - minVal, maxVal * 0.002)
        val stepX = size.width / (slice.size - 1)

        val linePath = Path()
        val fillPath = Path()
        slice.forEachIndexed { idx, bar ->
            val x = idx * stepX
            val y = size.height - (((bar.close - minVal) / span).toFloat() * (size.height - 6f) + 3f)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(accent.copy(alpha = 0.25f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = accent,
            style = Stroke(width = 2.4f, cap = StrokeCap.Round)
        )
    }
}

/**
 * Monte Carlo Time Machine outcome distribution bar chart.
 */
@Composable
fun TimeMachineDistributionChart(
    buckets: List<Pair<String, Float>>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
    ) {
        if (buckets.isEmpty()) return@Canvas
        val maxVal = max(buckets.maxOf { it.second }, 0.05f)
        val barSpacing = 18f
        val barWidth = (size.width - barSpacing * (buckets.size - 1)) / buckets.size
        val colors = listOf(BearCrimson, AlertAmber, QuantCyan, BullEmerald)

        buckets.forEachIndexed { idx, (_, ratio) ->
            val color = colors.getOrElse(idx) { QuantCyan }
            val h = ((ratio / maxVal) * (size.height - 16f)).coerceAtLeast(8f)
            val left = idx * (barWidth + barSpacing)
            val top = size.height - h
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(color, color.copy(alpha = 0.35f)),
                    startY = top,
                    endY = size.height
                ),
                topLeft = Offset(left, top),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(10f, 10f)
            )
        }
    }
}
