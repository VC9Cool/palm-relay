package io.vc9.palmrelay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs
import io.vc9.palmrelay.ui.theme.*
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PalmTheme { Counter(this) } }
    }
}

@Composable
private fun Counter(host: ComponentActivity, vm: MainViewModel = viewModel()) {
    val s by vm.uiState.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(Instant.now().epochSecond) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var refresh = 0L
            while (isActive) {
                now = Instant.now().epochSecond
                if (now >= refresh) {
                    vm.market()
                    refresh = now + 60
                }
                delay(1000)
            }
        }
    }
    val home = s.page == Page.SELL || s.page == Page.CHECK
    val back = {
        vm.page(if (s.page == Page.CAMERA || s.page == Page.RESULT) Page.CHECK else Page.SELL)
    }
    BackHandler(enabled = s.page != Page.SELL) { back() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment=Alignment.TopCenter) {
        val narrow = maxWidth < 370.dp
        val small = maxHeight < 735.dp
        Column(Modifier.widthIn(max=520.dp).fillMaxWidth().padding(horizontal=if (narrow) 14.dp else 21.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min=if (small) 57.dp else 70.dp),
                verticalAlignment=Alignment.CenterVertically) {
                BrandMark()
                Spacer(Modifier.width(9.dp))
                Label("Palm Relay",if (narrow) 18 else 22,bold=true)
                Spacer(Modifier.weight(1f))
                if (home) {
                    Row(Modifier.clip(CircleShape).background(Edge).padding(3.dp)) {
                        for (dest in listOf(Page.SELL, Page.CHECK)) {
                            val chosen = s.page == dest
                            Box(Modifier.clip(CircleShape).background(if (chosen) Pine else Color.Transparent)
                                .semantics { selected = chosen }
                                .clickable(role=Role.Tab) { vm.page(dest) }
                                .padding(horizontal=if (narrow) 11.dp else 15.dp, vertical=10.dp)) {
                                Label(if (dest == Page.SELL) "Sell" else "Check",14,if(chosen) Color.White else Pine,bold=true)
                            }
                        }
                    }
                } else TapText(if (s.page == Page.DISPLAY) "Done" else "Back",action=back)
            }
            key(s.page) {
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxWidth().weight(1f,fill=false).verticalScroll(scroll).padding(top=4.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    when (s.page) {
                        Page.SELL -> Sell(s,now,small,vm) { vm.connect(host) }
                        Page.REVIEW -> Review(s,now,vm) { vm.sign(host) }
                        Page.DISPLAY -> ShowCode(s.ticket!!,now,vm)
                        Page.CHECK -> Check(s,vm)
                        Page.CAMERA -> Camera(vm)
                        Page.RESULT -> Checked(s,now,vm)
                    }
                }
                if (s.page != Page.CAMERA && s.page != Page.CHECK) MarketCredit()
            }
        }
    }
    SeekerConnectDialogs(vm.dialogs)
}
