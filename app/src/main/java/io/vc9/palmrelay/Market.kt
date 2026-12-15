package io.vc9.palmrelay

import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import org.json.JSONObject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

const val ORIGIN = "https://palm-relay.carelessfish.chatgpt.site"

suspend fun loadMarket(): Board = coroutineScope {
    val mint = async {
        runCatching {
            val body = """{"jsonrpc":"2.0","id":1,"method":"getTokenSupply","params":["$SKR_MINT",{"commitment":"finalized"}]}"""
            confirmedSlot(readJson("https://api.mainnet-beta.solana.com", body))
        }.getOrNull()
    }
    val data = readJson("$ORIGIN/api/board")
    val slot = mint.await()
    parseBoard(data, Instant.now().epochSecond, slot)
}

fun confirmedSlot(data: JSONObject): Long? {
    val info = data.optJSONObject("result") ?: return null
    val decimals = info.optJSONObject("value")?.optInt("decimals")
    val slot = info.optJSONObject("context")?.optLong("slot") ?: return null
    return slot.takeIf { data.optInt("id") == 1 && decimals == Coin.SKR.decimals && it > 0 }
}

private fun readJson(url: String, body: String? = null): JSONObject {
    val connection = URL(url).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 6500
        connection.readTimeout = 8500
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.setRequestProperty("Accept", "application/json")
        if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.readTimeout = 4500
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        check(connection.responseCode == 200 && connection.contentType.orEmpty().startsWith("application/json"))
        val text = connection.inputStream.bufferedReader().use { reader ->
            val result = StringBuilder()
            val part = CharArray(1024)
            while (true) {
                val n = reader.read(part)
                if (n == -1) break
                result.append(part, 0, n)
                check(result.length <= 4096)
            }
            result.toString()
        }
        JSONObject(text)
    } finally {
        connection.disconnect()
    }
}

fun parseBoard(root: JSONObject, now: Long, mintSlot: Long?): Board {
    check(root.getInt("version") == 1 && root.getString("network") == "solana:mainnet")
    check(root.getString("source") == ATTRIBUTION && root.getString("link") == SOURCE)
    val asOf = root.getLong("asOf")
    check(asOf in (now - 60)..(now + 10))
    val slot = mintSlot?.takeIf { it > 0 && root.optString("mint") == SKR_MINT }
    val rows = buildMap {
        for (coin in Coin.entries) {
            if (coin == Coin.SKR && slot == null) continue
            val row = root.optJSONObject(coin.name) ?: continue
            val seen = row.getLong("seen")
            for (fiat in Fiat.entries) {
                val raw = row.getJSONObject("nanos").get(fiat.name)
                check(raw is Long || raw is Int)
                val rate = Rate((raw as Number).toLong(), seen)
                if (rate.fresh(now) && rate.fresh(asOf)) put(fiat to coin, rate)
            }
        }
    }
    check(rows.isNotEmpty())
    return Board(rows, slot)
}
