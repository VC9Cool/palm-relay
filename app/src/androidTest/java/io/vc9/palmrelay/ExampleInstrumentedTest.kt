package io.vc9.palmrelay

import android.graphics.Bitmap
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MarketAndImageTest {
    private val clock = 1797320000L
    private fun row() = JSONObject("""{"seen":$clock,"nanos":{"USD":50000000000,"HKD":399000000000,"EUR":46000000000,"JPY":8190000000000}}""")
    private fun board() = JSONObject().put("version",1).put("source",ATTRIBUTION).put("network","solana:mainnet")
        .put("mint", SKR_MINT).put("link",SOURCE).put("asOf",clock).put("SOL",row()).put("SKR",row())
    private fun slot(decimals: Int) = confirmedSlot(
        JSONObject("""{"id":1,"result":{"value":{"decimals":$decimals},"context":{"slot":47120}}}""")
    )

    @Test fun marketAndMintChecks() {
        assertEquals(47120L, slot(6))
        assertNull(slot(9))
        assertNull(confirmedSlot(JSONObject("""{"error":"unavailable"}""")))
        assertEquals(8, parseBoard(board(),clock,slot(6)).rows.size)
        val unavailable = parseBoard(board(),clock,null)
        assertEquals(4,unavailable.rows.size)
        assertNull(unavailable.get(Fiat.USD,Coin.SKR))
        assertNotNull(unavailable.get(Fiat.USD,Coin.SOL))
        assertNull(parseBoard(board().put("mint","unknown"),clock,slot(6)).slot)
    }

    @Test fun refuseInvalidBoard() {
        for (record in listOf(
            board().put("network","devnet"), board().put("asOf",clock-61),
            board().put("source",""), board().put("link",""),
            board().put("SOL",row().put("seen",clock-181)).put("SKR",row().put("seen",clock+6)),
            board().put("SOL",row().put("nanos",JSONObject().put("USD",0.1)))
        )) assertTrue(runCatching { parseBoard(record,clock,slot(6)) }.isFailure)
    }

    @Test fun readOnlyLocalBitmaps() {
        val test = "Palm Relay ".repeat(45)
        val code = makeCode(test)
        assertEquals(test, decodeCode(code))
        code.recycle()
        val blank = Bitmap.createBitmap(180,180,Bitmap.Config.ARGB_8888)
        assertNull(decodeCode(blank))
        blank.recycle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertNull(readPhoto(context, Uri.parse("https://example.invalid/counter.png")))
        assertNull(readPhoto(context, Uri.parse("file:///no-input.png")))
    }
}
