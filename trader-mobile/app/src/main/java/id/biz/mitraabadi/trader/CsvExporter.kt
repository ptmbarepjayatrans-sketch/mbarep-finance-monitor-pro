package id.biz.mitraabadi.trader

import org.json.JSONArray

object CsvExporter {
    private val columns = listOf("ticket","order","time","symbol","type","entry","volume","price","profit","commission","swap","comment")

    fun encode(deals: JSONArray): String {
        val out = StringBuilder("\uFEFF")
        out.append(columns.joinToString(",")).append("\r\n")
        for (i in 0 until deals.length()) {
            val row = deals.optJSONObject(i) ?: continue
            out.append(columns.joinToString(",") { key -> escape(row.opt(key)?.toString() ?: "") })
                .append("\r\n")
        }
        return out.toString()
    }

    internal fun escape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.any { it == ',' || it == '"' || it == '\\n' || it == '\\r' }) "\"$escaped\"" else escaped
    }
}