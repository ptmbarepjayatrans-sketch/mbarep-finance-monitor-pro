package id.biz.mitraabadi.trader

object RiskPolicy {
    fun validate(riskPct: Double, maxRiskPct: Double, dailyStopPct: Double, maxPositions: Int, maxSpread: Int): String? = when {
        !riskPct.isFinite() || riskPct !in 0.05..0.50 -> "Risk per transaksi harus 0,05–0,50%."
        !maxRiskPct.isFinite() || maxRiskPct < riskPct || maxRiskPct > 1.0 -> "Batas total risiko tidak boleh melebihi 1%."
        !dailyStopPct.isFinite() || dailyStopPct !in 1.0..10.0 -> "Daily stop harus 1–10%."
        maxPositions !in 1..5 -> "Maksimum posisi harus 1–5."
        maxSpread !in 50..200 -> "Batas spread harus 50–200 points."
        else -> null
    }

    fun canOpenMore(openPositions: Int, maxPositions: Int): Boolean =
        openPositions >= 0 && maxPositions in 1..5 && openPositions < maxPositions
}
