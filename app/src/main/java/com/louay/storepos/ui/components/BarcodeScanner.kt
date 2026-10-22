package com.louay.storepos.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.google.zxing.ResultPoint
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.DecoratedBarcodeView

/**
 * Continuous-mode acceptance gate: while the same code stays in the frame,
 * ZXing re-decodes it several times per second; an identical code is accepted
 * at most once per this window (then it counts as a genuinely new unit).
 * A different code always resets the gate and is accepted immediately.
 */
private const val SAME_CODE_WINDOW_MS = 2500L

/**
 * Full-screen barcode scanner (ZXing embedded, fully offline).
 * Single mode ([continuous] = false): the first decoded code is delivered and the
 * dialog closes itself. Continuous mode: codes keep flowing to [onCode] until the
 * user closes the dialog, but pass the acceptance gate in [ScannerView] — a code
 * identical to the last accepted one is swallowed entirely (no delivery, hence
 * no cart add / beep / toast in the caller) until [SAME_CODE_WINDOW_MS] have
 * passed; [feedback] (e.g. last added product + its cart quantity) is shown
 * under the viewfinder. The camera runtime permission is requested here, in
 * Arabic, the first time any entry point opens the scanner.
 */
@Composable
fun BarcodeScannerDialog(
    continuous: Boolean,
    feedback: String? = null,
    onCode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sounds = LocalSoundEffects.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { result -> granted = result }
    LaunchedEffect(Unit) {
        if (!granted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق الماسح")
                    }
                    Text(
                        if (continuous) "مسح مستمر — أضف منتجات بالباركود" else "مسح الباركود",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!granted) {
                    Column(
                        Modifier.weight(1f).padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.PhotoCamera, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "نحتاج إذن الكاميرا لمسح الباركود وإضافة المنتجات بسرعة عند البيع.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(16.dp))
                        GradientButton(
                            text = "منح إذن الكاميرا",
                            icon = Icons.Filled.PhotoCamera,
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(onClick = onDismiss) { Text("إلغاء") }
                    }
                } else {
                    Box(Modifier.weight(1f)) {
                        ScannerView(
                            continuous = continuous,
                            onBarcode = { code ->
                                // v1.10: the accepted decode beeps here —
                                // the single choke point both modes share
                                // (deduplicated upstream in continuous mode).
                                sounds(com.louay.storepos.util.SoundEvent.SCAN)
                                onCode(code)
                                if (!continuous) onDismiss()
                            }
                        )
                    }
                    Text(
                        feedback ?: "وجّه الكاميرا نحو باركود المنتج",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (feedback != null) FontWeight.Bold else FontWeight.Normal,
                        color = if (feedback != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    )
                }
            }
        }
    }
}

/** The ZXing viewfinder, resumed/paused with the composition lifecycle. */
@Composable
private fun ScannerView(continuous: Boolean, onBarcode: (String) -> Unit) {
    val context = LocalContext.current
    // Acceptance-gate state for continuous mode: the last code DELIVERED to the
    // caller and when. Held outside the view's remember block so the callback —
    // created once with the view — always reads the live values.
    var lastAcceptedCode by remember { mutableStateOf<String?>(null) }
    var lastAcceptedAt by remember { mutableStateOf(0L) }
    val barcodeView = remember {
        DecoratedBarcodeView(context).apply {
            setStatusText("وجّه الكاميرا نحو الباركود")
            decodeContinuous(object : BarcodeCallback {
                override fun barcodeResult(result: BarcodeResult?) {
                    val text = result?.text?.takeIf { it.isNotBlank() } ?: return
                    if (continuous) {
                        val now = System.currentTimeMillis()
                        if (text == lastAcceptedCode && now - lastAcceptedAt < SAME_CODE_WINDOW_MS) {
                            return // same code still in frame: swallow completely
                        }
                        lastAcceptedCode = text
                        lastAcceptedAt = now
                    }
                    onBarcode(text)
                }

                override fun possibleResultPoints(resultPoints: List<ResultPoint>?) = Unit
            })
        }
    }
    DisposableEffect(barcodeView) {
        barcodeView.resume()
        onDispose { barcodeView.pause() }
    }
    AndroidView(factory = { barcodeView }, modifier = Modifier.fillMaxSize())
}
