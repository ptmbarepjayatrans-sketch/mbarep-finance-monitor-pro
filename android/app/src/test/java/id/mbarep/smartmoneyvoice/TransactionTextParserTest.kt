package id.mbarep.smartmoneyvoice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionTextParserTest {
    @Test fun genericTransferDoesNotGuessDirection() {
        assertEquals(TransactionTextParser.Direction.UNKNOWN, TransactionTextParser.direction("Transfer berhasil Rp 50.000"))
    }

    @Test fun explicitIncomingAndOutgoingAreSeparated() {
        assertEquals(TransactionTextParser.Direction.INCOMING, TransactionTextParser.direction("Dana masuk diterima dari Andi"))
        assertEquals(TransactionTextParser.Direction.OUTGOING, TransactionTextParser.direction("Pembayaran berhasil"))
    }

    @Test fun walletTopUpIsIncoming() {
        assertEquals(TransactionTextParser.Direction.INCOMING, TransactionTextParser.direction("Top up saldo berhasil"))
    }

    @Test fun unrelatedWordContainingMasukIsNotATransaction() {
        org.junit.Assert.assertEquals(false, TransactionTextParser.isTransaction("Termasuk biaya administrasi"))
    }

    @Test fun parsesIndonesianGroupedRupiah() {
        assertEquals("satu juta dua ratus lima puluh ribu", TransactionTextParser.extractAmount("Dana masuk Rp 1.250.000"))
    }

    @Test fun parsesRupiahWithZeroCents() {
        assertEquals("satu juta dua ratus lima puluh ribu", TransactionTextParser.extractAmount("Nominal Rp 1.250.000,00"))
    }

    @Test fun parsesInternationalCurrencyGrouping() {
        assertEquals("satu juta dua ratus lima puluh ribu", TransactionTextParser.extractAmount("IDR 1,250,000.00"))
    }

    @Test fun ignoresZeroAndUnreasonableAmounts() {
        assertNull(TransactionTextParser.extractAmount("Rp 0"))
        assertNull(TransactionTextParser.extractAmount("Rp 9999999999999"))
    }

    @Test fun extractsSenderWithoutCapturingTransactionWords() {
        assertEquals("Andi Pratama", TransactionTextParser.extractSender("Transfer dari Andi Pratama berhasil sebesar Rp 50.000"))
    }

    @Test fun filtersSensitiveDescription() {
        assertNull(TransactionTextParser.extractDetails("Keterangan: kode OTP 123456"))
    }

    @Test fun spellsLargeAmountsInIndonesian() {
        assertEquals("satu juta", TransactionTextParser.numberToIndonesian(1_000_000))
        assertEquals("seribu dua ratus lima puluh", TransactionTextParser.numberToIndonesian(1_250))
    }
    @Test fun conflictingDirectionUsesFirstExplicitCue() {
        assertEquals(TransactionTextParser.Direction.OUTGOING,
            TransactionTextParser.direction("Dana keluar lalu dana masuk"))
        assertEquals(TransactionTextParser.Direction.INCOMING,
            TransactionTextParser.direction("Dana masuk lalu pembayaran"))
    }

    @Test fun earliestDirectionCueWinsWhenBothDirectionsAreMentioned() {
        assertEquals(TransactionTextParser.Direction.INCOMING,
            TransactionTextParser.direction("dana masuk dan dana keluar"))
    }

    @Test fun doesNotTreatBrandOrPartialWordsAsDirection() {
        assertEquals(TransactionTextParser.Direction.UNKNOWN,
            TransactionTextParser.direction("Informasi saldo dan pemasukan bulanan"))
    }

    @Test fun parsesAmountWithIndonesianAndInternationalDecimalSeparators() {
        assertEquals("dua juta lima ratus ribu",
            TransactionTextParser.extractAmount("Nominal Rp 2.500.000,00"))
        assertEquals("dua juta lima ratus ribu",
            TransactionTextParser.extractAmount("Amount IDR 2,500,000.00"))
    }

    @Test fun rejectsSensitiveSenderAndDescriptionFields() {
        assertNull(TransactionTextParser.extractDetails("Keterangan: OTP kode 123456"))
        assertNull(TransactionTextParser.extractSender("Pengirim: kode OTP 123456"))
    }

}
