package io.vc9.palmrelay

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import io.vc9.palmrelay.ui.theme.*
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun timeText(t: Long) =
    DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(t))

@Composable
private fun Space(dp: Int = 11) = Spacer(Modifier.height(dp.dp))

@Composable
fun Heading(kicker: String, title: String) {
    Column(Modifier.fillMaxWidth().padding(top=7.dp,bottom=16.dp)) {
        Label(kicker,12,Muted,bold=true,mono=true)
        Space(5)
        Label(title,32,bold=true)
    }
}

@Composable
private fun SellerKey(address: String, slot: Long? = null) {
    Label("WALLET FINGERPRINT",11,Muted,mono=true)
    Space(4)
    Label(walletCode(address),21,bold=true,mono=true)
    Space(5)
    SelectionContainer { Label(address,13,Muted,mono=true) }
    if (slot != null) {
        Space(6)
        Label("SKR mint checked at finalized slot $slot",12,Muted)
    }
}

@Composable
private fun TokenLine(q: Quote) {
    Label(q.item,17,Lime,bold=true)
    Space(6)
    val price = q.due.plain() + " " + q.coin
    Label(price, if (price.length>17) 22 else 28,Color.White,bold=true,centered=true)
    Label("${q.fiat} ${q.total.toPlainString()}",16,Color.White,centered=true)
}

@Composable
fun Review(s: ScreenState, now: Long, vm: MainViewModel, sign: () -> Unit) {
    val q=s.draft ?: return
    val current = s.board?.get(q.fiat, q.coin)
    val fresh = now in (q.created-5) until q.expires && current != null && current.fresh(now)
    val fair = current != null && (q.due * current.price - q.total).abs() <= q.total.movePointLeft(2)
    val canSign = fresh && fair && q.seller == s.seller
    Heading("SELL  /  02", "Review your quote")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Pine).padding(20.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        TokenLine(q)
        Space(14)
        Label(if (now >= q.expires) "Expired" else "Time left  ·  " + (q.expires-now).timer(),14,Lime,mono=true)
    }
    Space()
    CardPanel {
        Field("Rate at issue", "1 ${q.coin} = ${q.fiat.mark}${q.rate.price.plain()}")
        Field("Price update", timeText(q.rate.seen))
        Field("Expires", timeText(q.expires))
        Space()
        SellerKey(q.seller, if (q.coin==Coin.SKR) s.board?.slot else null)
    }
    Space()
    Note(if (canSign) "Sign a public quote only. The QR includes your wallet address and item. No funds move."
        else "Price, account or time changed. Refresh and review a new quote.",!canSign)
    s.notice?.let { Space(8); Note(it,true) }
    Space()
    if (canSign) Action(if(s.busy) "Waiting for wallet…" else "Sign quote", !s.busy, onTap=sign)
    else Action("Return to counter") { vm.page(Page.SELL); vm.market() }
}

@Composable
fun ShowCode(ticket: Ticket, now: Long, vm: MainViewModel) {
    val q = ticket.quote
    val bitmap = remember(ticket) { makeCode(ticket.wire) }
    val valid = now in (q.created-5) until q.expires
    val scope = rememberCoroutineScope()
    var flipped by remember { mutableStateOf(false) }
    val rotation = if (flipped) 180f else 0f
    Column(Modifier.fillMaxWidth().rotate(rotation).clip(RoundedCornerShape(25.dp)).background(Pine)
        .padding(top=16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        TokenLine(q)
        Space(11)
        if (valid) {
            Image(bitmap.asImageBitmap(),contentDescription="Signed quote QR",filterQuality=FilterQuality.None,
                modifier=Modifier.widthIn(max=305.dp).fillMaxWidth(.86f).aspectRatio(1f).clip(RoundedCornerShape(15.dp)))
        } else {
            Box(Modifier.fillMaxWidth().height(150.dp),contentAlignment=Alignment.Center) {
                Label("Quote expired",25,Color.White,bold=true)
            }
        }
        Space(12)
        Label(walletCode(q.seller),18,Color.White,bold=true,mono=true)
        Space(5)
        Perforation()
        Row(Modifier.fillMaxWidth().padding(start=21.dp,end=21.dp,top=4.dp,bottom=16.dp),
            horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
            Label("ID  "+q.serial.takeLast(6).uppercase(),14,Color.White,mono=true)
            Label(if(valid) "Valid for  "+(q.expires-now).timer() else "Closed",15,Lime,bold=true)
        }
    }
    Space(8)
    Label("Scan with Palm Relay and compare the fingerprint.",14,Muted,centered=true)
    Space(8)
    if(valid) {
        Action(if(flipped) "Turn back" else "Face the buyer") { flipped=!flipped }
        TapText("Check on this phone") {
            scope.launch {
                val text = withContext(Dispatchers.Default) { decodeCode(bitmap) }
                if (vm.uiState.value.page == Page.DISPLAY) vm.receive(text)
            }
        }
    } else Action("Refresh quote") { vm.page(Page.SELL); vm.market() }
}

@Composable
fun Checked(s: ScreenState, now: Long, vm: MainViewModel) {
    val ticket = s.scanned ?: return
    val q = ticket.quote
    val market = s.board?.get(q.fiat,q.coin)?.takeIf { it.fresh(now) }
    val verdict = ticket.verdict(now,market)
    val clear = verdict==Verdict.FRESH
    val label = when (verdict) {
        Verdict.FRESH -> "Within 1% of market"
        Verdict.MOVED -> "Outside the 1% range"
        Verdict.EXPIRED -> "Quote expired"
        Verdict.FUTURE -> "Check device time"
        Verdict.NO_MARKET -> if (s.loading) "Checking price…" else "No fresh market rate"
    }
    Heading("BUYER  /  ED25519", "Signature verified")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp))
        .background(if (clear) Lime else Blush).padding(16.dp)) {
        Label(label,21,if (clear) Pine else Warning,bold=true)
        Space(6)
        Label(if (clear) "Check the item and wallet with the seller. This does not confirm payment."
            else if (s.loading && verdict == Verdict.NO_MARKET) "Comparing the signed amount against the market."
            else "Pause here. Refresh the price or ask for a new code.",15)
    }
    Space()
    CardPanel {
        Label(q.item,20,bold=true)
        Space(6)
        Field("Listed", "${q.fiat} ${q.total.toPlainString()}")
        Field("Signed", "${q.due.plain()} ${q.coin}",true)
        if (market != null) {
            val live = market.price * q.due
            val delta = (live - q.total).movePointRight(2).divide(q.total,3,RoundingMode.HALF_UP)
            Field("Worth now", "${q.fiat} ${live.setScale(q.fiat.digits,RoundingMode.HALF_UP)}")
            Field("Difference", (if(delta.signum()>0) "+" else "") + delta.plain() + "%")
            Field("Price update",timeText(market.seen))
        }
        Field("Time left", (q.expires-now).timer())
        Space()
        SellerKey(q.seller,if(q.coin==Coin.SKR) s.board?.slot else null)
    }
    Space()
    Action("Check another code") { vm.page(Page.CHECK) }
    TapText(if(s.loading) "Updating…" else "Refresh comparison",action=vm::market)
}
