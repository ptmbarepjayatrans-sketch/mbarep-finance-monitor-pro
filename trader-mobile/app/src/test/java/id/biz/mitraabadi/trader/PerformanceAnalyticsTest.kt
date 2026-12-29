package id.biz.mitraabadi.trader

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceAnalyticsTest {
    @Test fun calculatesClosedTradeStatisticsAndDrawdown(){
        val deals=JSONArray()
            .put(JSONObject().put("time",1).put("entry",1).put("profit",10.0))
            .put(JSONObject().put("time",2).put("entry",1).put("profit",-5.0))
            .put(JSONObject().put("time",3).put("entry",1).put("profit",2.0))
            .put(JSONObject().put("time",4).put("entry",0).put("profit",999.0))
        val p=PerformanceAnalytics.calculate(deals)
        assertEquals(3,p.tradeCount)
        assertEquals(2,p.wins)
        assertEquals(1,p.losses)
        assertEquals(7.0,p.netProfit,0.0001)
        assertEquals(2.4,p.profitFactor,0.0001)
        assertEquals(5.0,p.maxDrawdown,0.0001)
        assertEquals(3,p.equityCurve.size)
    }

    @Test fun emptyHistoryHasSafeZeroMetrics(){
        val p=PerformanceAnalytics.calculate(JSONArray())
        assertEquals(0,p.tradeCount)
        assertEquals(0.0,p.winRate,0.0001)
        assertTrue(p.equityCurve.isEmpty())
    }
}