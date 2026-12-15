package io.vc9.palmrelay

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.vc9.palmrelay.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Check(s: ScreenState, vm: MainViewModel) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.page(Page.CAMERA) else vm.notice("Camera permission unavailable. Open a saved QR image instead.")
    }
    val photo=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri!=null) scope.launch {
            val text=withContext(Dispatchers.IO) { readPhoto(context,uri) }
            if (vm.uiState.value.page == Page.CHECK) vm.receive(text)
        }
    }
    Heading("BUYER  /  NO WALLET NEEDED", "Check a quote")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp)).background(Pine).padding(23.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Canvas(Modifier.size(145.dp)) {
            val u = size.width/100
            val boxes = listOf(21 to 21, 55 to 21, 21 to 55)
            for ((x,y) in boxes) {
                drawRect(Color.White,Offset(u*x,u*y),Size(23*u,23*u),style=Stroke(5*u))
                drawRect(Color.White,Offset(u*(x+8),u*(y+8)),Size(7*u,7*u))
            }
            drawRect(Sunset,Offset(55*u,55*u),Size(9*u,9*u))
            drawRect(Sunset,Offset(69*u,69*u),Size(9*u,9*u))
            drawRect(Sunset,Offset(70*u,54*u),Size(8*u,5*u))
            for (x in listOf(6f,94f)) for (y in listOf(6f,94f)) {
                val start=Offset(u*x,u*y)
                drawLine(Lime,start,Offset(u*(if(x>50) 78 else 22),u*y),3*u,StrokeCap.Round)
                drawLine(Lime,start,Offset(u*x,u*(if(y>50) 78 else 22)),3*u,StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(10.dp))
        Label("Scan the seller’s code",20,Color.White,bold=true,centered=true)
        Spacer(Modifier.height(5.dp))
        Label("Compare the wallet fingerprint on both phones. Scanning cannot send funds.",15,Lime,centered=true)
    }
    Spacer(Modifier.height(16.dp))
    s.notice?.let { Note(it,true); Spacer(Modifier.height(12.dp)) }
    Action("Open camera") {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA))
            vm.notice("No rear camera found. Open a saved QR image instead.")
        else if (ContextCompat.checkSelfPermission(context,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)
            vm.page(Page.CAMERA)
        else permission.launch(Manifest.permission.CAMERA)
    }
    Spacer(Modifier.height(10.dp))
    Action("Open QR image",secondary=true) { photo.launch("image/*") }
    Spacer(Modifier.height(18.dp))
    Label("Images stay on your phone. An internet connection is required for the price comparison.",14,Muted,centered=true)
}

@Composable
fun Camera(vm: MainViewModel) {
    Heading("BUYER  /  CAMERA", "Center the code")
    ScanCamera(Modifier.fillMaxWidth().aspectRatio(.85f).clip(RoundedCornerShape(22.dp)),
        found=vm::receive, unavailable={
            vm.page(Page.CHECK)
            vm.notice("Could not open the camera. Try a saved QR image.")
        })
    Spacer(Modifier.height(18.dp))
    Label("Keep all four corners in view. Only signed Palm Relay codes are recognized.",15,Muted,centered=true)
}
