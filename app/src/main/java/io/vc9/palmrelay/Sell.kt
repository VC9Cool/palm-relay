package io.vc9.palmrelay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.vc9.palmrelay.ui.theme.*
import java.math.RoundingMode

@Composable
private fun SunsetStamp(modifier: Modifier) {
    Canvas(modifier) {
        val u = size.width / 100
        drawCircle(Sunset,34*u,Offset(60*u,44*u))
        for (i in 0..3) {
            val y = (58 + i*10)*u
            val line = Path().apply {
                moveTo(3*u,y)
                cubicTo(32*u,y-19*u,54*u,y+16*u,108*u,y-4*u)
            }
            drawPath(line,Pine,style=Stroke(16*u,cap=StrokeCap.Round))
            drawPath(line,if (i==0) Lime else Color(0xff8ac6a6),style=Stroke(3.5f*u,cap=StrokeCap.Round))
        }
        drawLine(Lime,Offset(5*u,21*u),Offset(12*u,24*u),2.4f*u,StrokeCap.Round)
        drawLine(Lime,Offset(12*u,24*u),Offset(18*u,17*u),2.4f*u,StrokeCap.Round)
    }
}

@Composable
private fun PriceSlip(s: ScreenState, rate: Rate?, small: Boolean, edit: () -> Unit, clear: () -> Unit) {
    val amount = s.fiat.mark + s.amount.ifEmpty { if (s.fiat == Fiat.JPY) "0" else "0.00" }
    val due = if (s.total != null && rate != null) rate.tokenAmount(s.total!!,s.coin).plain() else null
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Pine)) {
        Box(Modifier.fillMaxWidth()) {
            if (amount.length < 8) SunsetStamp(Modifier.align(Alignment.BottomEnd)
                .padding(end=9.dp,bottom=5.dp).size(if (small) 72.dp else 88.dp))
            Column(Modifier.padding(start=20.dp,end=12.dp,top=if(small) 5.dp else 10.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable(role=Role.Button,onClick=edit).padding(vertical=9.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Label(s.item,15,Color.White,Modifier.weight(1f,fill=false),bold=true)
                        Label("  ✎",17,Lime)
                    }
                    if (s.amount.isNotEmpty()) Box(Modifier.padding(end=if (amount.length<8) 87.dp else 0.dp)) {
                        TapText("Clear",Lime,clear)
                    }
                }
                Label(amount,if (amount.length>=10) 36 else if (amount.length>=7 || small) 44 else 53,Color.White,bold=true)
            }
        }
        Perforation()
        Row(Modifier.fillMaxWidth().padding(start=20.dp,end=20.dp,top=3.dp,bottom=14.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Label(if (s.total == null) "Enter a price" else "Quote",14,Color.White.copy(alpha=.82f))
            Spacer(Modifier.weight(1f))
            val out = (due ?: "—") + " " + s.coin
            Label(out,if (out.length > 16) 16 else 20,Lime,bold=true)
        }
    }
}

@Composable
private fun Keypad(small: Boolean, whole: Boolean, hit: (String) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(verticalArrangement=Arrangement.spacedBy(if (small) 5.dp else 8.dp)) {
        for (row in listOf("123","456","789",if (whole) "C0x" else ".0x")) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                for (digit in row) {
                    val key = when(digit) { 'x' -> "back"; 'C' -> "clear"; else -> digit.toString() }
                    Box(Modifier.weight(1f).heightIn(min=if (small) 48.dp else 54.dp)
                        .clip(shape).background(if (digit.isDigit()) Color.White else Edge.copy(alpha=.62f))
                        .semantics { if (digit == 'x') contentDescription = "Backspace" }
                        .clickable(role=Role.Button) { hit(key) },contentAlignment=Alignment.Center) {
                        if (digit != 'x') Label(digit.toString(),25,bold=true)
                        else Canvas(Modifier.size(25.dp,19.dp)) {
                            val w = size.width / 25
                            val path = Path().apply {
                                moveTo(1*w,9.5f*w);lineTo(8*w,2*w);lineTo(23*w,2*w)
                                lineTo(23*w,17*w);lineTo(8*w,17*w);close()
                                moveTo(11*w,6*w);lineTo(18*w,13*w);moveTo(11*w,13*w);lineTo(18*w,6*w)
                            }
                            drawPath(path,Pine,style=Stroke(1.9f*w,cap=StrokeCap.Round))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Sell(s: ScreenState, now: Long, small: Boolean, vm: MainViewModel, connect: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var newLabel by remember { mutableStateOf(s.item) }
    if (editing) {
        val valid = newLabel.trim().matches(Regex("[A-Za-z0-9][A-Za-z0-9 .&'+-]{0,23}"))
        AlertDialog(onDismissRequest={ editing = false },title={ Label("Name your item",22,bold=true) },
            text={ OutlinedTextField(value=newLabel,onValueChange={ newLabel=it.take(24) },singleLine=true,
                supportingText={ Label("Use up to 24 Latin letters, digits and simple punctuation.",13) }) },
            confirmButton={ if(valid) TapText("Save") { vm.item(newLabel.trim()); editing=false } },
            dismissButton={ TapText("Cancel") { editing=false } })
    }
    val rate = s.rate?.takeIf { it.fresh(now) }
    val gap = if (small) 8.dp else 11.dp
    Row(Modifier.fillMaxWidth().padding(bottom=gap),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        for (c in Fiat.entries) {
            val active = c == s.fiat
            Box(Modifier.weight(1f).heightIn(min=40.dp).clip(CircleShape)
                .background(if(active) Lime else Color.Transparent)
                .border(1.dp,if(active) Pine else Edge,CircleShape)
                .semantics { selected = active }.clickable(role=Role.RadioButton) { vm.fiat(c) },
                contentAlignment=Alignment.Center) { Label(c.name,14,bold=true) }
        }
    }
    PriceSlip(s,rate,small,{ newLabel=s.item; editing=true },{ vm.key("clear") })
    Spacer(Modifier.height(gap))
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        for (token in Coin.entries) {
            val active = token == s.coin
            val point = s.board?.get(s.fiat,token)?.takeIf { it.fresh(now) }
            val shape = RoundedCornerShape(19.dp)
            Column(Modifier.weight(1f).clip(shape).background(if(active) Color.White else Color.Transparent)
                .border(if(active) 1.8.dp else 1.dp,if(active) Pine else Edge,shape)
                .semantics { selected = active }.clickable(role=Role.RadioButton) { vm.coin(token) }
                .padding(horizontal=14.dp, vertical=if(small) 8.dp else 12.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Label(token.name,17,bold=true)
                    Spacer(Modifier.weight(1f))
                    Canvas(Modifier.size(17.dp)) {
                        drawCircle(if(active) Pine else Edge,style=Stroke(1.7.dp.toPx()))
                        if (active) drawCircle(Pine,radius=size.width*.27f)
                    }
                }
                val precision = if(token == Coin.SKR) 7 else 4
                val price = point?.price?.setScale(precision,RoundingMode.HALF_UP)?.plain()
                Label(if(price != null) s.fiat.mark+price else if(s.loading) "Checking…" else "Unavailable",13,Muted)
            }
        }
    }
    Spacer(Modifier.height(gap))
    Keypad(small,s.fiat==Fiat.JPY,vm::key)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.SpaceBetween) {
        TapText(when {
            s.loading -> "Refreshing…"
            rate != null -> "↻  ${maxOf(0,now-rate.seen)}s ago"
            else -> "↻  Retry prices"
        },Muted,vm::market)
        if (s.seller != null) TapText(s.seller.short()+" · Forget") { vm.forget() }
        else Label("Mainnet · No transfer",13,Muted)
    }
    if (!s.loading && rate == null) Note(
        if (s.board == null) "No fresh rate. Check your connection and automatic time, then retry."
        else "This asset is unavailable. Try another token or refresh.", true)
    s.notice?.let { Note(it,true); Spacer(Modifier.height(8.dp)) }
    when {
        s.seller == null -> Action(if(s.busy) "Connecting…" else "Connect wallet",!s.busy,onTap=connect)
        else -> Action("Review quote",!s.busy && rate != null && s.total != null,onTap=vm::review)
    }
}
