package id.biz.mitraabadi.trader

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExporterTest {
    @Test fun quotesCommasQuotesAndNewlines(){
        val value=CsvExporter.escape("gold, \"XAUUSDc\"\\nclose")
        assertTrue(value.startsWith("\""))
        assertTrue(value.endsWith("\""))
        assertTrue(value.contains("\"\"XAUUSDc\"\""))
    }

    @Test fun exportsStableDealColumns(){
        val deals=JSONArray().put(JSONObject().put("ticket",123).put("symbol","XAUUSDc").put("profit",2.5))
        val csv=CsvExporter.encode(deals)
        assertTrue(csv.contains("ticket,order,time,symbol,type,entry,volume,price,profit,commission,swap,comment"))
        assertTrue(csv.contains("123,, ,XAUUSDc".replace(" ","")))
        assertTrue(csv.contains(",2.5,"))
    }
}