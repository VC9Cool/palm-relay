package io.vc9.palmrelay

import com.funkatronics.encoders.Base58
import java.math.BigDecimal
import org.bouncycastle.math.ec.rfc8032.Ed25519
import org.junit.Assert.*
import org.junit.Test

class QuoteTest {
    // Local generated test pair, never a wallet and never used outside this suite.
    private val secret = ByteArray(32).also { Ed25519.generatePrivateKey(java.security.SecureRandom(), it) }
    private val key = Base58.encodeToString(ByteArray(32).also { Ed25519.generatePublicKey(secret, 0, it, 0) })
    private val t = 1800000000L
    private val rate = Rate(60000000000, t-20)
    private val q = Quote("Shore print", Fiat.USD, BigDecimal("12.00"), Coin.SOL, rate, t, key, "0123456789ab")
    private fun signed(a: Quote = q): ByteArray {
        val msg = a.body.toByteArray()
        val sig = ByteArray(64)
        Ed25519.sign(secret, 0, msg, 0, msg.size, sig, 0)
        return msg + sig
    }
    private fun rejects(test: () -> Any) = assertTrue(runCatching { test() }.isFailure)

    @Test fun walletRoundTrip() {
        val ticket = q.seal(signed())
        assertEquals(q, Ticket.read(ticket.wire).quote)
        assertEquals("0.2", q.due.toPlainString())
        assertEquals(t+120, q.expires)
        assertEquals(Verdict.FRESH, ticket.verdict(t, rate))
    }

    @Test fun everyLineCovered() {
        val ticket = q.seal(signed())
        val lines = ticket.wire.lines()
        lines.indices.forEach { i ->
            val edited = lines.toMutableList().also { it[i] += "a" }
            rejects { Ticket.read(edited.joinToString("\n")) }
        }
        rejects { Ticket.read(ticket.wire.replace("12.00", "12.01")) }
        rejects { Ticket.read(ticket.wire.replace("0.2\n", "0.2001\n")) }
        rejects { Ticket.read(ticket.wire.replace("Shore", "Store")) }
        val other = q.copy(item="Fine print")
        rejects { other.seal(signed()) }
        rejects { q.seal(signed().dropLast(1).toByteArray()) }
        rejects { q.seal(signed().apply { this[lastIndex] = (last().toInt() xor 1).toByte() }) }
    }

    @Test fun expiryAndClock() {
        val ticket = q.seal(signed())
        assertEquals(Verdict.FUTURE, ticket.verdict(t-6, rate))
        assertEquals(Verdict.FRESH, ticket.verdict(t+119, rate))
        assertEquals(Verdict.EXPIRED, ticket.verdict(t+120, rate))
        assertEquals(Verdict.NO_MARKET, ticket.verdict(t, null))
        assertEquals(Verdict.NO_MARKET, ticket.verdict(t, rate.copy(seen=t-181)))
        assertEquals(t+90, q.copy(rate=rate.copy(seen=t-180)).expires)
        rejects { q.copy(rate=rate.copy(seen=t+6)) }
        rejects { q.copy(rate=rate.copy(seen=t-181)) }
    }

    @Test fun exactDeviationBothWays() {
        val ticket = q.seal(signed())
        for (direction in listOf(-1, 1)) {
            val edge = rate.copy(nanos=rate.nanos + direction * rate.nanos / 100)
            assertEquals(Verdict.FRESH, ticket.verdict(t, edge))
            assertEquals(Verdict.MOVED, ticket.verdict(t, edge.copy(nanos=edge.nanos + direction)))
        }
    }

    @Test fun marketsAndRounding() {
        for (fiat in Fiat.entries) for (coin in Coin.entries) {
            for (nanos in listOf(8000504L, 54765432101L, 12300000000000L)) {
                val quote = q.copy(fiat=fiat, coin=coin, rate=Rate(nanos,t), total=BigDecimal("43").setScale(fiat.digits))
                val atom = BigDecimal.ONE.movePointLeft(coin.decimals)
                assertTrue(quote.due * quote.rate.price >= quote.total)
                assertTrue((quote.due - atom) * quote.rate.price < quote.total)
                assertEquals(quote, Ticket.read(quote.seal(signed(quote)).wire).quote)
            }
        }
    }

    @Test fun rejectInvalidInputs() {
        for (item in listOf("", " leading", "x".repeat(25), "A\nSeller B", "A\u202e", "hi ")) rejects { q.copy(item=item) }
        for (amount in listOf("0.00", "-1.00", "0.001", "1000000.00")) rejects { q.copy(total=BigDecimal(amount)) }
        rejects { q.copy(seller="1".repeat(32)) }
        rejects { q.copy(seller="not-a-key") }
        rejects { q.copy(serial="abcd") }
        rejects { rate.copy(nanos=0) }
        rejects { Ticket.read("solana://unrelated") }
        rejects { Ticket.read("x".repeat(700)) }
        rejects { Ticket.read(q.seal(signed()).wire.replace("12.00", "1e999999")) }
    }
}
