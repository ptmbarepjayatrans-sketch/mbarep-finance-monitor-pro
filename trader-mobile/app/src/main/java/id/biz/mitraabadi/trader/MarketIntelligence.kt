package id.biz.mitraabadi.trader

import kotlin.math.abs

/** Deterministic on-device technical analysis; it never places orders or overrides EA risk gates. */
object MarketIntelligence {
    data class Candle(val open: Double, val high: Double, val low: Double, val close: Double)
    enum class Bias(val label: String) { BULLISH("NAIK"), BEARISH("TURUN"), NEUTRAL("NETRAL") }
    enum class Momentum(val label: String) { RISING("MENGUAT"), FALLING("MELEMAH"), FLAT("DATAR") }
    data class Report(
        val timeframe: String, val bias: Bias, val ema20: Double, val ema50: Double,
        val rsi14: Double, val atr14: Double, val momentum: Momentum, val confidence: Int,
        val macd: Double, val macdSignal: Double, val support: Double, val resistance: Double
    )

    fun analyze(timeframe: String, candles: List<Candle>): Report? {
        if (candles.size < 55 || candles.any {
            !it.open.isFinite() || !it.high.isFinite() || !it.low.isFinite() || !it.close.isFinite() ||
                it.high < it.low || it.high < maxOf(it.open, it.close) || it.low > minOf(it.open, it.close)
        }) return null
        val closes = candles.map { it.close }
        val e20 = ema(closes, 20)
        val e50 = ema(closes, 50)
        val r = rsi(closes, 14)
        val a = atr(candles, 14)
        val m = if (closes.last() > closes[closes.lastIndex - 3]) Momentum.RISING
                else if (closes.last() < closes[closes.lastIndex - 3]) Momentum.FALLING else Momentum.FLAT
        val macdSeries = closes.indices.map { i ->
            val prefix = closes.take(i + 1)
            if (prefix.size < 26) 0.0 else ema(prefix, 12) - ema(prefix, 26)
        }
        val macd = macdSeries.last()
        val signal = ema(macdSeries.drop(25), 9)
        val up = listOf(e20 > e50, closes.last() > e20, r >= 55.0,
            m == Momentum.RISING, macd > signal).count { it }
        val down = listOf(e20 < e50, closes.last() < e20, r <= 45.0,
            m == Momentum.FALLING, macd < signal).count { it }
        val bias = when { up >= 4 -> Bias.BULLISH; down >= 4 -> Bias.BEARISH; else -> Bias.NEUTRAL }
        val confidence = when (bias) {
            Bias.BULLISH -> (50 + up * 9).coerceAtMost(95)
            Bias.BEARISH -> (50 + down * 9).coerceAtMost(95)
            Bias.NEUTRAL -> 50
        }
        val recent = candles.takeLast(30)
        return Report(timeframe, bias, e20, e50, r, a, m, confidence,
            macd, signal, recent.minOf { it.low }, recent.maxOf { it.high })
    }

    private fun ema(v: List<Double>, p: Int): Double {
        if (v.isEmpty()) return 0.0
        val k = 2.0 / (p + 1.0)
        var out = v.take(p).average()
        for (i in p until v.size) out = v[i] * k + out * (1.0 - k)
        return out
    }
    private fun rsi(v: List<Double>, p: Int): Double {
        var gains = 0.0; var losses = 0.0
        for (i in 1..p) { val d = v[i] - v[i-1]; if (d >= 0) gains += d else losses -= d }
        var ag = gains / p; var al = losses / p
        for (i in p+1 until v.size) { val d = v[i] - v[i-1]
            ag = (ag * (p-1) + d.coerceAtLeast(0.0)) / p
            al = (al * (p-1) + (-d).coerceAtLeast(0.0)) / p
        }
        if (al == 0.0) return if (ag == 0.0) 50.0 else 100.0
        return 100.0 - 100.0 / (1.0 + ag / al)
    }
    private fun atr(c: List<Candle>, p: Int): Double = c.drop(1).mapIndexed { i, x ->
        val pc = c[i].close
        maxOf(x.high-x.low, abs(x.high-pc), abs(x.low-pc))
    }.takeLast(p).average()
}
