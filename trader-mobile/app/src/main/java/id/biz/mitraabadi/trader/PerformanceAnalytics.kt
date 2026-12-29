package id.biz.mitraabadi.trader

import org.json.JSONArray

data class PerformanceSummary(
    val tradeCount:Int,val wins:Int,val losses:Int,val netProfit:Double,
    val grossProfit:Double,val grossLoss:Double,val winRate:Double,
    val profitFactor:Double,val maxDrawdown:Double,val expectancy:Double,
    val equityCurve:List<Double>
)

object PerformanceAnalytics {
    private data class ClosedDeal(val time:Long,val index:Int,val net:Double)

    fun calculate(deals:JSONArray):PerformanceSummary{
        val closed=ArrayList<ClosedDeal>()
        for(i in 0 until deals.length()){
            val d=deals.optJSONObject(i)?:continue
            val entryRaw=d.opt("entry")
            val entryText=entryRaw?.toString()?.uppercase()
            val entry=entryText?.toIntOrNull()
            val isClosed=entryRaw==null||entry in listOf(1,2,3)||entryText in listOf("OUT","OUT_BY","INOUT")
            if(!isClosed)continue
            fun number(key:String):Double{val v=d.optDouble(key,0.0);return if(v.isFinite())v else 0.0}
            val net=number("profit")+number("commission")+number("swap")
            if(net==0.0&&entryRaw==null)continue
            closed.add(ClosedDeal(d.optLong("time",i.toLong()),i,net))
        }
        closed.sortWith(compareBy<ClosedDeal>{it.time}.thenBy{it.index})
        var cumulative=0.0;var peak=0.0;var drawdown=0.0;var grossProfit=0.0;var grossLoss=0.0;var wins=0;var losses=0
        val curve=ArrayList<Double>()
        closed.forEach{deal->
            cumulative+=deal.net
            if(deal.net>0){wins++;grossProfit+=deal.net}else if(deal.net<0){losses++;grossLoss+=deal.net}
            peak=maxOf(peak,cumulative);drawdown=maxOf(drawdown,peak-cumulative);curve.add(cumulative)
        }
        val count=closed.size
        return PerformanceSummary(count,wins,losses,cumulative,grossProfit,grossLoss,
            if(count>0)wins*100.0/count else 0.0,
            if(grossLoss<0)grossProfit/kotlin.math.abs(grossLoss) else 0.0,
            drawdown,if(count>0)cumulative/count else 0.0,curve)
    }
}