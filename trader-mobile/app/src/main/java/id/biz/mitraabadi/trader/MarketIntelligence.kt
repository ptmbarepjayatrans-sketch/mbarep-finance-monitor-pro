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
        val macd: Double, val macdSignal: Double, val support: Double, val resistance: Double,
        val adx14: Double, val plusDi14: Double, val minusDi14: Double,
        val bollingerUpper: Double, val bollingerMiddle: Double, val bollingerLower: Double,
        val stochasticK: Double, val stochasticD: Double,
        val tenkan: Double, val kijun: Double, val senkouA: Double, val senkouB: Double,
        val supertrend: Double, val supertrendDirection: Bias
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
        val bb = bollinger(closes, 20, 2.0)
        val stoch = stochastic(candles, 14, 3)
        val adxValues = adx(candles, 14)
        val tenkan = midpoint(candles, 9)
        val kijun = midpoint(candles, 26)
        val senkouB = midpoint(candles, 52)
        val supertrendValues = supertrend(candles, 10, 3.0)
        return Report(timeframe, bias, e20, e50, r, a, m, confidence,
            macd, signal, recent.minOf { it.low }, recent.maxOf { it.high },
            adxValues.adx, adxValues.plusDi, adxValues.minusDi,
            bb.third, bb.first, bb.second, stoch.first, stoch.second,
            tenkan, kijun, (tenkan + kijun) / 2.0, senkouB,
            supertrendValues.first, supertrendValues.second)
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

    private fun bollinger(values: List<Double>, period: Int, deviations: Double): Triple<Double, Double, Double> {
        val sample = values.takeLast(period)
        val middle = sample.average()
        val variance = sample.sumOf { (it - middle) * (it - middle) } / sample.size
        val width = kotlin.math.sqrt(variance) * deviations
        return Triple(middle, middle - width, middle + width)
    }

    private fun stochastic(candles: List<Candle>, period: Int, smooth: Int): Pair<Double, Double> {
        val values = (0 until smooth).map { offset ->
            val end = candles.size - offset
            val window = candles.subList(end - period, end)
            val highest = window.maxOf { it.high }
            val lowest = window.minOf { it.low }
            if (highest <= lowest) 50.0 else
                ((candles[end - 1].close - lowest) / (highest - lowest) * 100.0).coerceIn(0.0, 100.0)
        }
        return values.first() to values.average()
    }

    private data class AdxValues(val adx: Double, val plusDi: Double, val minusDi: Double)

    private fun adx(candles: List<Candle>, period: Int): AdxValues {
        if (candles.size <= period + 1) return AdxValues(0.0, 0.0, 0.0)
        val tr = DoubleArray(candles.size)
        val plus = DoubleArray(candles.size)
        val minus = DoubleArray(candles.size)
        for (i in 1 until candles.size) {
            val current = candles[i]
            val previous = candles[i - 1]
            tr[i] = maxOf(current.high - current.low, abs(current.high - previous.close), abs(current.low - previous.close))
            val up = current.high - previous.high
            val down = previous.low - current.low
            plus[i] = if (up > down && up > 0.0) up else 0.0
            minus[i] = if (down > up && down > 0.0) down else 0.0
        }
        var smoothTr = (1..period).sumOf { tr[it] }
        var smoothPlus = (1..period).sumOf { plus[it] }
        var smoothMinus = (1..period).sumOf { minus[it] }
        val dxValues = ArrayList<Double>()
        var latestPlusDi = 0.0
        var latestMinusDi = 0.0
        for (i in period until candles.size) {
            if (i > period) {
                smoothTr += tr[i] - smoothTr / period
                smoothPlus += plus[i] - smoothPlus / period
                smoothMinus += minus[i] - smoothMinus / period
            }
            latestPlusDi = if (smoothTr > 0.0) 100.0 * smoothPlus / smoothTr else 0.0
            latestMinusDi = if (smoothTr > 0.0) 100.0 * smoothMinus / smoothTr else 0.0
            val denominator = latestPlusDi + latestMinusDi
            dxValues.add(if (denominator > 0.0) 100.0 * abs(latestPlusDi - latestMinusDi) / denominator else 0.0)
        }
        var adx = dxValues.take(period).average()
        for (dx in dxValues.drop(period)) adx = (adx * (period - 1) + dx) / period
        return AdxValues(adx.coerceIn(0.0, 100.0), latestPlusDi, latestMinusDi)
    }

    private fun midpoint(candles: List<Candle>, period: Int): Double {
        val window = candles.takeLast(period)
        return (window.maxOf { it.high } + window.minOf { it.low }) / 2.0
    }

    private fun supertrend(candles: List<Candle>, period: Int, multiplier: Double): Pair<Double, Bias> {
        val trueRanges = DoubleArray(candles.size)
        for (i in 1 until candles.size) {
            val c = candles[i]
            val previousClose = candles[i - 1].close
            trueRanges[i] = maxOf(c.high - c.low, abs(c.high - previousClose), abs(c.low - previousClose))
        }
        var finalUpper = 0.0
        var finalLower = 0.0
        var direction = 1
        var line = candles.last().close
        for (i in period until candles.size) {
            val atr = trueRanges.slice((i - period + 1)..i).average()
            val middle = (candles[i].high + candles[i].low) / 2.0
            val basicUpper = middle + multiplier * atr
            val basicLower = middle - multiplier * atr
            if (i == period) {
                finalUpper = basicUpper
                finalLower = basicLower
                direction = if (candles[i].close >= middle) 1 else -1
            } else {
                val previousClose = candles[i - 1].close
                finalUpper = if (basicUpper < finalUpper || previousClose > finalUpper) basicUpper else finalUpper
                finalLower = if (basicLower > finalLower || previousClose < finalLower) basicLower else finalLower
                if (direction > 0 && candles[i].close < finalLower) direction = -1
                else if (direction < 0 && candles[i].close > finalUpper) direction = 1
            }
            line = if (direction > 0) finalLower else finalUpper
        }
        return line to if (direction > 0) Bias.BULLISH else Bias.BEARISH
    }

    private fun atr(c: List<Candle>, p: Int): Double = c.drop(1).mapIndexed { i, x ->
        val pc = c[i].close
        maxOf(x.high-x.low, abs(x.high-pc), abs(x.low-pc))
    }.takeLast(p).average()
}
