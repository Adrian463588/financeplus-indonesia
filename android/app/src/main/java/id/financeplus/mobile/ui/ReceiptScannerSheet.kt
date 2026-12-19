package id.financeplus.mobile.ui

import android.content.Context
import android.net.Uri
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.financeplus.mobile.core.designsystem.AppSpacing
import id.financeplus.mobile.core.platform.ImagePreprocessHelper
import java.io.File

@Composable
fun ReceiptScannerDialog(
    onDismiss: () -> Unit,
    onCapturedUris: (uris: List<Uri>, thermalBoost: Boolean) -> Unit,
    onPickGalleryBatch: () -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var multiShotMode by remember { mutableStateOf(false) }
    var thermalBoost by remember { mutableStateOf(false) }
    val segments = remember { mutableStateListOf<Uri>() }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Scan Struk AI", style = MaterialTheme.typography.titleMedium)
                IconButton(
                    onClick = {
                        val next = !torchEnabled
                        torchEnabled = next
                        runCatching { cameraRef?.cameraControl?.enableTorch(next) }
                    },
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                        contentDescription = if (torchEnabled) "Matikan lampu kilat" else "Nyalakan lampu kilat",
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    FilterChip(
                        selected = !multiShotMode,
                        onClick = { multiShotMode = false },
                        label = { Text("1 Foto") },
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                    FilterChip(
                        selected = multiShotMode,
                        onClick = { multiShotMode = true },
                        label = { Text("Struk Panjang (${segments.size}/${ImagePreprocessHelper.MAX_MULTI_SHOT_SEGMENTS})") },
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    FilterChip(
                        selected = thermalBoost,
                        onClick = { thermalBoost = !thermalBoost },
                        label = { Text("Kontras Termal") },
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                    OutlinedButton(
                        onClick = onPickGalleryBatch,
                        modifier = Modifier.heightIn(min = 40.dp),
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null)
                        Text(" Galeri")
                    }
                }
                AndroidView(
                    factory = { ctx: Context ->
                        val previewView = PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener(
                            {
                                runCatching {
                                    val provider = future.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    provider.unbindAll()
                                    cameraRef = provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageCapture,
                                    )
                                }.onFailure { err ->
                                    onError(err.message ?: "Kamera tidak tersedia")
                                }
                            },
                            ContextCompat.getMainExecutor(ctx),
                        )
                        previewView
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                )
                Text(
                    if (multiShotMode) {
                        "Potret bagian atas hingga bawah struk secara bertumpuk (maks 4 foto), lalu tekan Selesai."
                    } else {
                        "Pastikan nominal dan tanggal struk terlihat jelas. Semua pemrosesan berjalan offline di perangkat."
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                if (multiShotMode && segments.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onCapturedUris(segments.toList(), thermalBoost) },
                        modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                    ) { Text("Selesai (${segments.size})") }
                }
                Button(
                    enabled = !multiShotMode || segments.size < ImagePreprocessHelper.MAX_MULTI_SHOT_SEGMENTS,
                    onClick = {
                        val outFile = File(context.cacheDir, "receipt-${System.currentTimeMillis()}.jpg")
                        val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                        imageCapture.takePicture(
                            opts,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(res: ImageCapture.OutputFileResults) {
                                    val uri = res.savedUri ?: Uri.fromFile(outFile)
                                    if (multiShotMode) {
                                        segments.add(uri)
                                    } else {
                                        onCapturedUris(listOf(uri), thermalBoost)
                                    }
                                }

                                override fun onError(exc: ImageCaptureException) {
                                    onError(exc.message ?: "Gagal memotret struk")
                                }
                            },
                        )
                    },
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget),
                ) { Text(if (multiShotMode) "Tambah Foto" else "Ambil Foto") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
