package id.biz.mitraabadi.trader

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Small on-device cache for broker deal history and the last AI report.
 * It is a read cache only: MT5/VPS remains the authoritative source.
 */
class LocalTradeDatabase(context: Context) :
    SQLiteOpenHelper(context, "mitra_abadi_trader_cache.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE deals (ticket TEXT PRIMARY KEY NOT NULL, deal_time INTEGER NOT NULL DEFAULT 0, raw_json TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX deals_time_idx ON deals(deal_time DESC)")
        db.execSQL(
            "CREATE TABLE ai_report (singleton_id INTEGER PRIMARY KEY CHECK(singleton_id = 1), generated_at TEXT NOT NULL, raw_json TEXT NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versioned migrations are added here; never silently discard cached user data.
    }

    fun saveDeals(deals: JSONArray) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (i in 0 until deals.length()) {
                val deal = deals.optJSONObject(i) ?: continue
                val ticket = deal.opt("ticket")?.toString()?.takeIf { it.isNotBlank() } ?: continue
                val values = ContentValues().apply {
                    put("ticket", ticket)
                    put("deal_time", deal.optLong("time", 0L))
                    put("raw_json", deal.toString())
                }
                db.insertWithOnConflict("deals", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val cutoff = System.currentTimeMillis() / 1000L - 90L * 24L * 60L * 60L
            db.delete("deals", "deal_time > 0 AND deal_time < ?", arrayOf(cutoff.toString()))
            db.execSQL("DELETE FROM deals WHERE ticket NOT IN (SELECT ticket FROM deals ORDER BY deal_time DESC LIMIT 500)")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadDeals(): JSONArray {
        val result = JSONArray()
        readableDatabase.rawQuery("SELECT raw_json FROM deals ORDER BY deal_time DESC LIMIT 100", null).use { cursor ->
            while (cursor.moveToNext()) {
                try { result.put(JSONObject(cursor.getString(0))) } catch (_: Exception) { }
            }
        }
        return result
    }

    fun saveAi(report: JSONObject) {
        val values = ContentValues().apply {
            put("singleton_id", 1)
            put("generated_at", report.optString("generatedAt", ""))
            put("raw_json", report.toString())
        }
        writableDatabase.insertWithOnConflict("ai_report", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun latestAi(): JSONObject? {
        readableDatabase.rawQuery("SELECT raw_json FROM ai_report WHERE singleton_id = 1 LIMIT 1", null).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return try { JSONObject(cursor.getString(0)) } catch (_: Exception) { null }
        }
    }
}