package id.biz.mitraabadi.trader

object RiskPolicy {
    const val MAX_DAILY_HARD_STOP_PCT = 15.0

    fun validate(riskPct: Double, maxRiskPct: Double, dailyStopPct: Double, maxPositions: Int): String? = when {
        !riskPct.isFinite() || riskPct !in 0.05..0.50 -> "Risk per transaksi harus 0,05–0,50%."
        !maxRiskPct.isFinite() || maxRiskPct < riskPct || maxRiskPct > 1.0 -> "Batas total risiko tidak boleh melebihi 1%."
        !dailyStopPct.isFinite() || dailyStopPct !in 1.0..MAX_DAILY_HARD_STOP_PCT -> "Daily stop harus 1–15%."
        maxPositions !in 1..5 -> "Maksimum posisi harus 1–5."
        else -> null
    }

    /** Lot compounds with account equity through risk cash = equity × risk%. */
    fun riskCash(equity: Double, riskPct: Double): Double? {
        if (!equity.isFinite() || equity <= 0.0 || !riskPct.isFinite() || riskPct !in 0.05..0.50) return null
        return equity * riskPct / 100.0
    }

    fun canOpenMore(openPositions: Int, maxPositions: Int): Boolean =
        openPositions >= 0 && maxPositions in 1..5 && openPositions < maxPositions
}
