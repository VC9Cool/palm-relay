package io.vc9.palmrelay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import android.util.Size
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

fun makeCode(text: String): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 4, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
    val side = matrix.width * 8
    val pixels = IntArray(side * side) { i ->
        if (matrix[(i % side) / 8, (i / side) / 8]) Color.rgb(9, 37, 33) else Color.WHITE
    }
    return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
}

private fun decode(source: LuminanceSource): String? = runCatching {
    QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
}.getOrNull()

fun decodeCode(bmp: Bitmap): String? {
    val pixels = IntArray(bmp.width * bmp.height)
    bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    return decode(RGBLuminanceSource(bmp.width, bmp.height, pixels))
}

fun readPhoto(context: Context, uri: Uri): String? = runCatching {
    require(uri.scheme == "content")
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    require(options.outWidth in 1..32768 && options.outHeight in 1..32768)
    while (maxOf(options.outHeight, options.outWidth) / options.inSampleSize.coerceAtLeast(1) > 2200) {
        options.inSampleSize = 2 * options.inSampleSize.coerceAtLeast(1)
    }
    options.inJustDecodeBounds = false
    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    bmp?.let { try { decodeCode(it) } finally { it.recycle() } }
}.getOrNull()

private fun fromFrame(image: ImageProxy): String? {
    val y = image.planes[0]
    val buffer = y.buffer
    if (y.pixelStride != 1) return null
    val gray = ByteArray(y.rowStride * image.height)
    buffer.get(gray, 0, minOf(buffer.remaining(), gray.size))
    return decode(PlanarYUVLuminanceSource(gray, y.rowStride, image.height, 0, 0, image.width, image.height, false))
}

@Composable
fun ScanCamera(modifier: Modifier, found: (String) -> Unit, unavailable: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    AndroidView({ preview }, modifier)
    DisposableEffect(owner, preview) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val camera = ProcessCameraProvider.getInstance(context)
        val stream = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
        val resolution = ResolutionSelector.Builder()
            .setResolutionStrategy(ResolutionStrategy(Size(1280, 960),
                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()
        val scanner = ImageAnalysis.Builder().setResolutionSelector(resolution)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var provider: ProcessCameraProvider? = null
        val closed = AtomicBoolean(false)
        val read = AtomicBoolean(false)
        scanner.setAnalyzer(worker) { frame ->
            try {
                if (!closed.get() && !read.get()) {
                    val text = fromFrame(frame)
                    if (text != null && read.compareAndSet(false, true)) main.execute { if (!closed.get()) found(text) }
                }
            } finally { frame.close() }
        }
        camera.addListener({
            if (!closed.get()) try {
                provider = camera.get()
                provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, stream, scanner)
            } catch (_: Exception) { unavailable() }
        }, main)
        onDispose {
            closed.set(true)
            scanner.clearAnalyzer()
            provider?.unbind(stream, scanner)
            worker.shutdown()
        }
    }
}
