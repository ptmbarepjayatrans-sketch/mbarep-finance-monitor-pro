package id.mbarep.smartmoneyvoice

/**
 * Pure text parsing helpers for Indonesian bank/e-wallet notifications.
 * Intentionally avoids guessing transaction direction when the message only says "transfer".
 */
object TransactionTextParser {
    enum class Direction { INCOMING, OUTGOING, UNKNOWN }

    private val incomingMarkers = listOf(
        "dana masuk", "uang masuk", "diterima", "menerima", "penerimaan",
        "kredit", "incoming", "received", "transfer masuk", "transfer dari", "top up", "topup", "isi saldo", "saldo bertambah"
    )
    private val outgoingMarkers = listOf(
        "dana keluar", "uang keluar", "dikirim", "mengirim", "debit",
        "pembayaran", "dibayar", "payment", "outgoing", "transfer keluar", "transfer ke"
    )
    private val transactionMarkers = listOf(
        "transfer", "diterima", "pembayaran", "top up", "topup", "masuk",
        "keluar", "debit", "kredit", "transaksi", "menerima", "mengirim",
        "dibayar", "penerimaan", "mutasi", "payment", "received"
    )

    private fun containsMarker(text: String, marker: String): Boolean =
        Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(marker) + "(?![\\p{L}\\p{N}])")
            .containsMatchIn(text.lowercase())

    fun isTransaction(text: String): Boolean =
        transactionMarkers.any { containsMarker(text, it) }

    fun direction(text: String): Direction {
        // Choose the first explicit direction cue in the message. If both directions
        // appear at the same position or are otherwise ambiguous, do not guess.
        val incomingAt = incomingMarkers.mapNotNull { marker ->
            text.lowercase().indexOf(Regex.escape(marker).replace("\\ ", "\\\\s+").toRegex()).takeIf { it >= 0 }
        }.minOrNull()
        val outgoingAt = outgoingMarkers.mapNotNull { marker ->
            text.lowercase().indexOf(Regex.escape(marker).replace("\\ ", "\\\\s+").toRegex()).takeIf { it >= 0 }
        }.minOrNull()
        return when {
            incomingAt == null && outgoingAt == null -> Direction.UNKNOWN
            incomingAt != null && outgoingAt == null -> Direction.INCOMING
            incomingAt == null && outgoingAt != null -> Direction.OUTGOING
            incomingAt!! < outgoingAt!! -> Direction.INCOMING
            outgoingAt < incomingAt -> Direction.OUTGOING
            else -> Direction.UNKNOWN
        }
    }

    fun extractAmount(text: String): String? {
        val match = Regex(
            "(?i)(?:rp\\.?|idr)\\s*([0-9][0-9.,]*)|(?:nominal|sebesar|jumlah)\\s*(?:rp\\.?|idr)?\\s*([0-9][0-9.,]*)"
        ).find(text) ?: return null
        val raw = (match.groups[1]?.value ?: match.groups[2]?.value ?: return null).trim()
        val digits = normalizeRupiahDigits(raw) ?: return null
        val amount = digits.toLongOrNull() ?: return null
        if (amount <= 0L || amount > 999_999_999_999L) return null
        return numberToIndonesian(amount)
    }

    private fun normalizeRupiahDigits(raw: String): String? {
        val value = raw.trim()
        if (!value.any { it.isDigit() }) return null
        val lastDot = value.lastIndexOf('.')
        val lastComma = value.lastIndexOf(',')
        val lastSeparator = maxOf(lastDot, lastComma)
        val hasBoth = lastDot >= 0 && lastComma >= 0
        val hasDecimalCents = lastSeparator >= 0 &&
            value.length - lastSeparator - 1 == 2 &&
            value.substring(lastSeparator + 1).all { it.isDigit() }

        // Currency notifications commonly use Indonesian grouping (1.250.000,00)
        // or international grouping (1,250,000.00). Drop only a two-digit cents part.
        val integerPart = if (hasDecimalCents && (hasBoth || value.count { it == '.' || it == ',' } == 1)) {
            value.substring(0, lastSeparator)
        } else value
        val digits = integerPart.filter { it.isDigit() }
        return digits.takeIf { it.isNotEmpty() }
    }

    fun extractSender(text: String): String? {
        val patterns = listOf(
            Regex("(?i)(?:nama pengirim|pengirim|sender|from)\\s*[:：-]?\\s*([\\p{L}][\\p{L} .'-]{1,38}?)(?=\\s+(?:berhasil|telah|pada|sebesar|senilai|dengan|untuk|melalui|ke rekening|dari rekening)\\b|[,.;\\n]|$)"),
            Regex("(?i)transfer\\s+dari\\s+([\\p{L}][\\p{L} .'-]{1,38}?)(?=\\s+(?:berhasil|sebesar|senilai|rp|idr)\\b|[,.;\\n]|$)")
        )
        for (pattern in patterns) {
            val value = pattern.find(text)?.groupValues?.getOrNull(1)?.trim()
                ?.trimEnd('.', ',', ';', ':')?.replace(Regex("\\s+"), " ")
            if (!value.isNullOrBlank() && value.length <= 40 &&
                !Regex("(?i)\\b(otp|pin|password|kode|rekening|account)\\b").containsMatchIn(value)) return value
        }
        return null
    }

    fun extractDetails(text: String): String? {
        val match = Regex("(?i)(?:keterangan|berita|catatan|deskripsi)\\s*[:：-]?\\s*([^\\n.;]{3,60})").find(text)
            ?: return null
        val value = match.groupValues.getOrNull(1)?.trim()?.replace(Regex("\\s+"), " ")
            ?.trim(',', ':', '-', ' ') ?: return null
        if (value.length !in 3..60 || Regex("\\d{6,}").containsMatchIn(value)) return null
        if (Regex("(?i)\\b(otp|pin|password|kata sandi|kode|rekening|account)\\b").containsMatchIn(value)) return null
        return value
    }

    fun numberToIndonesian(value: Long): String {
        require(value >= 0L && value <= 999_999_999_999L)
        val words = listOf("nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan", "sepuluh", "sebelas")
        fun say(n: Long): String = when {
            n < 12 -> words[n.toInt()]
            n < 20 -> say(n - 10) + " belas"
            n < 100 -> say(n / 10) + " puluh" + if (n % 10 > 0) " " + say(n % 10) else ""
            n < 200 -> "seratus" + if (n > 100) " " + say(n - 100) else ""
            n < 1000 -> say(n / 100) + " ratus" + if (n % 100 > 0) " " + say(n % 100) else ""
            n < 2000 -> "seribu" + if (n > 1000) " " + say(n - 1000) else ""
            n < 1_000_000 -> say(n / 1000) + " ribu" + if (n % 1000 > 0) " " + say(n % 1000) else ""
            n < 1_000_000_000 -> say(n / 1_000_000) + " juta" + if (n % 1_000_000 > 0) " " + say(n % 1_000_000) else ""
            else -> say(n / 1_000_000_000) + " miliar" + if (n % 1_000_000_000 > 0) " " + say(n % 1_000_000_000) else ""
        }
        return say(value)
    }
}
