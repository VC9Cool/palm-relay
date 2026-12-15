package io.vc9.palmrelay

import com.funkatronics.encoders.Base58
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import org.bouncycastle.math.ec.rfc8032.Ed25519

const val SKR_MINT = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
const val ATTRIBUTION = "Data powered by CoinGecko"
const val SOURCE = "https://www.coingecko.com/en/api"

enum class Fiat(val digits: Int, val mark: String) {
    USD(2, "$"), HKD(2, "HK$"), JPY(0, "¥"), EUR(2, "€")
}
enum class Coin(val decimals: Int) { SOL(9), SKR(6) }

data class Rate(val nanos: Long, val seen: Long) {
    init { require(nanos in 1..1_000_000_000_000_000 && seen in 1..4_102_444_800) }
    val price: BigDecimal get() = BigDecimal.valueOf(nanos, 9).stripTrailingZeros()
    fun fresh(now: Long) = now - seen in -5..180
    fun tokenAmount(total: BigDecimal, coin: Coin): BigDecimal =
        total.divide(price, coin.decimals, RoundingMode.CEILING).stripTrailingZeros()
}

data class Board(val rows: Map<Pair<Fiat, Coin>, Rate>, val slot: Long?) {
    fun get(currency: Fiat, token: Coin) = rows[currency to token]
}

fun tokenId(): String = ByteArray(6).also { SecureRandom().nextBytes(it) }.hex()
private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

fun walletCode(address: String): String =
    MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).hex()
        .take(12).uppercase().chunked(4).joinToString(" ")

private fun base58(s: String, length: Int): ByteArray {
    require(s.length in length..(length * 14 / 10 + 1) && s.all { it in "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz" })
    return Base58.decode(s).also { require(it.size == length && Base58.encodeToString(it) == s) }
}

// No orders, callbacks or transaction instructions. Sign the exact text that the checker reconstructs.
data class Quote(
    val item: String,
    val fiat: Fiat,
    val total: BigDecimal,
    val coin: Coin,
    val rate: Rate,
    val created: Long,
    val seller: String,
    val serial: String,
) {
    init {
        require(item.matches(Regex("[A-Za-z0-9][A-Za-z0-9 .&'+-]{0,23}")) && item == item.trim())
        require(total.signum() > 0 && total.scale() == fiat.digits && total.precision() <= 8)
        require(rate.fresh(created) && serial.matches(Regex("[0-9a-f]{12}")))
        require(Ed25519.validatePublicKeyFull(base58(seller, 32), 0))
    }
    val due = rate.tokenAmount(total, coin)
    val expires = minOf(created + 120, rate.seen + 270)
    val body = listOf(
        "Palm Relay 1 | Solana mainnet | No transfer",
        "Item $item",
        "Price $fiat ${total.toPlainString()}",
        "Quote $coin ${due.toPlainString()}",
        "Rate ${rate.price.toPlainString()}",
        "Market ${Instant.ofEpochSecond(rate.seen)}",
        "Issued ${Instant.ofEpochSecond(created)}",
        "Ends ${Instant.ofEpochSecond(expires)}",
        "Seller $seller",
        "ID $serial",
        ATTRIBUTION,
    ).joinToString("\n")
    fun seal(signed: ByteArray): Ticket {
        val message = body.toByteArray()
        require(signed.size == message.size + 64 && signed.copyOf(message.size).contentEquals(message))
        return Ticket(this, Base58.encodeToString(signed.copyOfRange(message.size, signed.size)))
    }
}

enum class Verdict { FRESH, MOVED, EXPIRED, FUTURE, NO_MARKET }

class Ticket(val quote: Quote, val proof: String) {
    init {
        val message = quote.body.toByteArray()
        require(Ed25519.verify(base58(proof, 64), 0, base58(quote.seller, 32), 0, message, 0, message.size))
    }
    val wire = quote.body + "\nProof " + proof

    fun verdict(now: Long, current: Rate?): Verdict = when {
        quote.created > now + 5 -> Verdict.FUTURE
        now >= quote.expires -> Verdict.EXPIRED
        current == null || !current.fresh(now) -> Verdict.NO_MARKET
        (quote.due * current.price - quote.total).abs() > quote.total.movePointLeft(2) -> Verdict.MOVED
        else -> Verdict.FRESH
    }

    companion object {
        fun read(wire: String): Ticket {
            require(wire.length in 250..620 && wire.all { it == '\n' || it.code in 32..126 })
            val line = wire.split('\n')
            require(line.size == 12)
            val fiat = Fiat.valueOf(line[2].split(' ')[1])
            val coin = Coin.valueOf(line[3].split(' ')[1])
            fun decimal(s: String): BigDecimal {
                require(s.matches(Regex("[0-9]{1,8}(?:[.][0-9]{1,9})?")))
                return BigDecimal(s)
            }
            val q = Quote(
                line[1].removePrefix("Item "), fiat, decimal(line[2].substringAfterLast(' ')), coin,
                Rate(decimal(line[4].substringAfter(' ')).movePointRight(9).longValueExact(),
                    Instant.parse(line[5].substringAfter(' ')).epochSecond),
                Instant.parse(line[6].substringAfter(' ')).epochSecond,
                line[8].substringAfter(' '), line[9].substringAfter(' ')
            )
            return Ticket(q, line[11].substringAfter(' ')).also { require(it.wire == wire) }
        }
    }
}
