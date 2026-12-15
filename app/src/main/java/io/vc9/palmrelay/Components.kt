package io.vc9.palmrelay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.vc9.palmrelay.ui.theme.*
import java.math.BigDecimal

fun BigDecimal.plain() = stripTrailingZeros().toPlainString()
fun String.short() = take(4) + "…" + takeLast(4)
fun Long.timer(): String = coerceAtLeast(0).let { (it / 60).toString() + ":" + (it % 60).toString().padStart(2, '0') }

@Composable
fun Label(
    value: String,
    size: Int = 15,
    color: Color = Pine,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    mono: Boolean = false,
    centered: Boolean = false,
) {
    Text(value, modifier, color, fontSize = size.sp, lineHeight = (size * 1.26).sp,
        fontFamily = if (mono) FontFamily.Monospace else Grotesk,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        letterSpacing = if (size > 19 && !mono) (-size * .045).sp else 0.sp,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start)
}

@Composable
fun BrandMark() {
    Canvas(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Pine)) {
        val u = size.width / 88f
        drawCircle(Sunset, 20*u, Offset(51*u, 39*u))
        for (y in listOf(48f,61f)) {
            val line = Path().apply {
                moveTo(15*u,y*u)
                cubicTo(33*u,(y-12)*u,45*u,(y+14)*u,73*u,(y-1)*u)
            }
            drawPath(line, Pine, style=Stroke(20*u, cap=StrokeCap.Round))
            drawPath(line, Lime, style=Stroke(6*u, cap=StrokeCap.Round))
        }
    }
}

@Composable
fun Perforation(dark: Boolean = true) {
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val middle = center.y
        val pad = 18.dp.toPx()
        drawLine(if (dark) Color.White.copy(alpha=.35f) else Edge,
            Offset(pad, middle), Offset(size.width-pad,middle), 1.dp.toPx(),
            pathEffect=PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),4.dp.toPx())))
        drawCircle(Paper,middle,Offset(0f,middle))
        drawCircle(Paper,middle,Offset(size.width,middle))
    }
}

@Composable
fun Action(title: String, enabled: Boolean = true, secondary: Boolean = false, onTap: () -> Unit) {
    val bg = when {
        !enabled -> Edge
        secondary -> Color.White
        else -> Pine
    }
    val fg = if (enabled && !secondary) Color.White else if (enabled) Pine else Muted
    Row(Modifier.fillMaxWidth().heightIn(min=54.dp).clip(CircleShape)
        .background(bg).clickable(enabled=enabled, role=Role.Button, onClick=onTap)
        .padding(horizontal=22.dp, vertical=13.dp), verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.Center) {
        Label(title,17,fg,bold=true,centered=true)
    }
}

@Composable
fun TapText(title: String, color: Color = Pine, action: () -> Unit) {
    Box(Modifier.clip(CircleShape).clickable(role=Role.Button, onClick=action)
        .heightIn(min=43.dp).padding(horizontal=8.dp, vertical=6.dp), contentAlignment=Alignment.Center) {
        Label(title,14,color,bold=true)
    }
}

@Composable
fun MarketCredit() {
    val browser = LocalUriHandler.current
    Box(Modifier.fillMaxWidth(), contentAlignment=Alignment.Center) {
        Text(ATTRIBUTION, Modifier.clip(CircleShape).clickable { runCatching { browser.openUri(SOURCE) } }
            .padding(vertical=9.dp,horizontal=8.dp), fontFamily=Grotesk, fontSize=13.sp,
            color=Muted, textDecoration=TextDecoration.Underline)
    }
}

@Composable
fun Note(text: String, alert: Boolean = false) {
    Label(text,14,if (alert) Warning else Pine,Modifier.fillMaxWidth()
        .background(if (alert) Blush else Lime.copy(alpha=.47f),RoundedCornerShape(17.dp))
        .padding(horizontal=15.dp,vertical=12.dp))
}

@Composable
fun Field(name: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical=3.dp), horizontalArrangement=Arrangement.spacedBy(10.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Label(name,14,Muted,Modifier.weight(.85f))
        Box(Modifier.weight(1.6f),contentAlignment=Alignment.CenterEnd) {
            Label(value, if (strong) 18 else 15, Pine, bold=strong)
        }
    }
}

@Composable
fun CardPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White)
        .border(1.dp,Edge,RoundedCornerShape(22.dp)).padding(18.dp),content=content)
}
