package es.guardianos.senior.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import es.guardianos.senior.R
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape

/**
 * CÁMARA con lupa: el mayor ve lo que tiene delante y lo acerca con dos botones enormes. No hay
 * disparador ni galería: nada que guardar y nada que enviar sin querer. La luz de aquí ilumina
 * mientras la cámara está abierta y se apaga al salir.
 */
@Composable
fun CameraScreen(context: Context, onClose: () -> Unit) {
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var askedOnce by remember { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { allowed ->
        granted = allowed
        askedOnce = true
    }

    SeniorScreenScaffold(
        title = "CÁMARA",
        subtitle = "para ver de cerca",
        onBack = onClose,
    ) {
        if (granted) {
            CameraPanel(modifier = Modifier.weight(1f))
        } else {
            InfoCard(
                title = "Necesito la cámara",
                body = "Solo se enciende mientras estás aquí. No se guardan fotos ni se manda nada.",
            )
            SeniorTile(
                iconRes = R.drawable.ic_camera,
                label = "PERMITIR",
                caption = "usar la cámara",
                topColor = SeniorPalette.PhotoBlue,
                bottomColor = SeniorPalette.PhotoBlueDeep,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp),
                onClick = { askPermission.launch(Manifest.permission.CAMERA) },
            )
            if (askedOnce) {
                Text(
                    text = "Si no sale el aviso, la familia puede darlo en Ajustes → Aplicaciones → " +
                        "GuardianOS Senior → Permisos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Vista en directo con ACERCAR, ALEJAR y linterna. La cámara se libera al salir de la pantalla. */
@Composable
private fun CameraPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraRef = remember { mutableStateOf<Camera?>(null) }
    val providerRef = remember { mutableStateOf<ProcessCameraProvider?>(null) }

    var zoom by remember { mutableStateOf(1f) }
    var maxZoom by remember { mutableStateOf(1f) }
    var hasFlash by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            cameraRef.value?.cameraControl?.enableTorch(false)
            providerRef.value?.unbindAll()
            cameraRef.value = null
            providerRef.value = null
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(SeniorShape.Card)
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val failure = problem
            if (failure == null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            runCatching {
                                val provider = future.get()
                                providerRef.value = provider
                                val preview = Preview.Builder().build().apply {
                                    setSurfaceProvider(previewView.surfaceProvider)
                                }
                                provider.unbindAll()
                                val camera = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                )
                                cameraRef.value = camera
                                hasFlash = camera.cameraInfo.hasFlashUnit()
                                val state = camera.cameraInfo.zoomState.value
                                maxZoom = state?.maxZoomRatio ?: 1f
                                zoom = state?.zoomRatio ?: 1f
                            }.onFailure {
                                problem = "No he podido abrir la cámara. Cierra lo que la esté usando " +
                                    "y vuelve a entrar."
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = failure,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Text(
            text = if (zoom <= 1.01f) {
                "Estás viendo del tamaño normal"
            } else {
                "Estás viendo a ×${"%.1f".format(zoom)}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        val step = if (maxZoom > 3f) 1f else 0.5f
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeniorTile(
                iconRes = R.drawable.ic_zoom_in,
                label = "ACERCAR",
                caption = "ver más grande",
                topColor = SeniorPalette.PhotoBlue,
                bottomColor = SeniorPalette.PhotoBlueDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(104.dp),
                onClick = {
                    val target = (zoom + step).coerceAtMost(maxZoom)
                    cameraRef.value?.cameraControl?.setZoomRatio(target)
                    zoom = target
                },
            )
            SeniorTile(
                iconRes = R.drawable.ic_zoom_out,
                label = "ALEJAR",
                caption = "ver más lejos",
                topColor = SeniorPalette.TextSecondary,
                bottomColor = SeniorPalette.TextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .height(104.dp),
                onClick = {
                    val target = (zoom - step).coerceAtLeast(1f)
                    cameraRef.value?.cameraControl?.setZoomRatio(target)
                    zoom = target
                },
            )
        }

        if (hasFlash) {
            SeniorTile(
                iconRes = R.drawable.ic_flashlight,
                label = if (torchOn) "LUZ ENCENDIDA" else "LUZ",
                caption = if (torchOn) "toca para apagarla" else "para ver con poca luz",
                topColor = if (torchOn) SeniorPalette.Warning else SeniorPalette.TextSecondary,
                bottomColor = if (torchOn) SeniorPalette.Warning else SeniorPalette.TextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
                onClick = {
                    val next = !torchOn
                    cameraRef.value?.cameraControl?.enableTorch(next)
                    torchOn = next
                },
            )
        }
    }
}
