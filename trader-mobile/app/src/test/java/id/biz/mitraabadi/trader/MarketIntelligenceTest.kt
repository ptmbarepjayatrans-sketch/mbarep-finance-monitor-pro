package id.biz.mitraabadi.trader

import org.junit.Assert.*
import org.junit.Test

class MarketIntelligenceTest {
    @Test fun rejectsInsufficientCandles() {
        val candles = (0 until 40).map { MarketIntelligence.Candle(10.0, 11.0, 9.0, 10.0) }
        assertNull(MarketIntelligence.analyze("M15", candles))
    }
    @Test fun detectsStrongRisingStructure() {
        val candles = (0 until 80).map { i -> val close=100.0+i*0.8
            MarketIntelligence.Candle(close-0.2,close+0.5,close-0.5,close) }
        val report=MarketIntelligence.analyze("H1",candles)
        assertNotNull(report); assertEquals(MarketIntelligence.Bias.BULLISH,report!!.bias)
        assertTrue(report.ema20>report.ema50); assertTrue(report.rsi14>55.0)
        assertEquals(MarketIntelligence.Bias.BULLISH,report.supertrendDirection)
        assertTrue(report.adx14 in 0.0..100.0)
    }
    @Test fun detectsFallingStructure() {
        val candles = (0 until 80).map { i -> val close=200.0-i*0.8
            MarketIntelligence.Candle(close+0.2,close+0.5,close-0.5,close) }
        val report=MarketIntelligence.analyze("H4",candles)
        assertNotNull(report); assertEquals(MarketIntelligence.Bias.BEARISH,report!!.bias)
        assertTrue(report.ema20<report.ema50); assertTrue(report.rsi14<45.0)
        assertEquals(MarketIntelligence.Bias.BEARISH,report.supertrendDirection)
        assertTrue(report.adx14 in 0.0..100.0)
    }
    @Test fun rejectsInvalidOhlc() {
        val candles = (0 until 60).map { i -> if(i==59) MarketIntelligence.Candle(10.0,8.0,9.0,10.0)
            else MarketIntelligence.Candle(10.0,11.0,9.0,10.0) }
        assertNull(MarketIntelligence.analyze("M1",candles))
    }

    @Test fun calculatesMacdAndThirtyCandleStructure() {
        val candles = (0 until 90).map { i ->
            val close = 2300.0 + i * 0.35
            MarketIntelligence.Candle(close - 0.1, close + 0.8, close - 0.7, close)
        }
        val report = MarketIntelligence.analyze("M15", candles)!!
        assertTrue(report.macd.isFinite())
        assertTrue(report.macdSignal.isFinite())
        assertTrue(report.support < report.resistance)
        assertTrue(report.confidence in 50..95)
        assertEquals("M15", report.timeframe)
    }

    @Test fun rejectsNonFiniteCandle() {
        val candles = (0 until 60).map { i ->
            if (i == 59) MarketIntelligence.Candle(10.0, Double.NaN, 9.0, 10.0)
            else MarketIntelligence.Candle(10.0, 11.0, 9.0, 10.0)
        }
        assertNull(MarketIntelligence.analyze("M5", candles))
    }

    @Test fun calculatesAdvancedTrendAndVolatilityIndicators() {
        val candles = (0 until 90).map { i ->
            val close = 2300.0 + i * 0.35 + kotlin.math.sin(i / 3.0) * 0.12
            MarketIntelligence.Candle(close - 0.1, close + 0.8, close - 0.7, close)
        }
        val report = MarketIntelligence.analyze("M15", candles)!!
        listOf(report.adx14, report.plusDi14, report.minusDi14, report.bollingerUpper,
            report.bollingerMiddle, report.bollingerLower, report.stochasticK,
            report.stochasticD, report.tenkan, report.kijun, report.senkouA,
            report.senkouB, report.supertrend).forEach { assertTrue(it.isFinite()) }
        assertTrue(report.adx14 in 0.0..100.0)
        assertTrue(report.stochasticK in 0.0..100.0)
        assertTrue(report.stochasticD in 0.0..100.0)
        assertTrue(report.bollingerLower <= report.bollingerMiddle)
        assertTrue(report.bollingerMiddle <= report.bollingerUpper)
    }
}
