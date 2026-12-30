// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive.ui

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.concurrent.futures.await
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import gg.neighbor.musedive.R
import gg.neighbor.musedive.ui.theme.Key
import gg.neighbor.musedive.ui.theme.MuseType
import gg.neighbor.musedive.ui.theme.Space
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executors

@Composable
internal fun QrCamera(onDismiss: () -> Unit, onError: (Int) -> Unit, onCode: (ByteArray) -> Unit) {
    val owner = LocalLifecycleOwner.current
    Dialog(onDismiss, properties = DialogProperties(
        securePolicy = SecureFlagPolicy.SecureOn,
        dismissOnClickOutside = false,
        usePlatformDefaultWidth = false,
    )) {
        val context = LocalContext.current
        val preview = remember(context) {
            PreviewView(context).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FIT_CENTER
            }
        }
        var showHelp by remember { mutableStateOf(false) }
        LaunchedEffect(preview) {
            delay(10_000)
            showHelp = true
        }
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(Space.m)) {
            Text(stringResource(if (showHelp) R.string.qr_aim_help else R.string.qr_aim), color = Color.White, style = MuseType.note)
            AndroidView({ preview }, Modifier.fillMaxWidth().weight(1f))
            Key(stringResource(R.string.back), onDismiss, Modifier.fillMaxWidth())
        }
        LaunchedEffect(owner, preview) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val result = try {
                    scan(preview, owner)
                } catch (_: TimeoutCancellationException) {
                    Scan.Error(R.string.qr_camera_timeout)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: SecurityException) {
                    Scan.Error(R.string.qr_permission)
                } catch (_: Exception) {
                    Scan.Error(R.string.qr_camera_error)
                }
                when (result) {
                    is Scan.Code -> onCode(result.bytes)
                    is Scan.Error -> onError(result.message)
                }
            }
        }
    }
}

private sealed interface Scan {
    class Code(val bytes: ByteArray) : Scan
    class Error(val message: Int) : Scan
}

internal fun cameraErrorText(code: Int): Int = when (code) {
    CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE -> R.string.qr_camera_busy
    CameraState.ERROR_CAMERA_DISABLED, CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> R.string.qr_camera_disabled
    else -> R.string.qr_camera_error
}

private suspend fun scan(preview: PreviewView, owner: LifecycleOwner): Scan {
    val context = preview.context
    if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
        return Scan.Error(R.string.qr_permission)
    }
    val controller = LifecycleCameraController(context)
    val worker = Executors.newSingleThreadExecutor()
    val decoder = QrDecoder()
    val ready = CompletableDeferred<Unit>()
    val result = CompletableDeferred<Scan>()
    val observer = Observer<CameraState> { state ->
        state.error?.let {
            result.complete(Scan.Error(cameraErrorText(it.code)))
            ready.complete(Unit)
        }
    }
    try {
        // Bound startup only. A person aiming a working camera has no deadline.
        withTimeout(12_000) {
            controller.initializationFuture.await()
            val selector = listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)
                .firstOrNull(controller::hasCamera)
            if (selector == null) {
                result.complete(Scan.Error(R.string.qr_no_camera))
                return@withTimeout
            }
            controller.cameraSelector = selector
            controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            controller.imageAnalysisResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(
                    Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                )).build()
            controller.setImageAnalysisAnalyzer(worker) { image ->
                try {
                    ready.complete(Unit)
                    if (!result.isCompleted) {
                        val y = image.planes[0]
                        val bytes = decoder.decode(y.buffer, image.width, image.height, y.rowStride)
                        if (bytes != null && !result.complete(Scan.Code(bytes))) bytes.fill(0)
                    }
                } catch (_: RuntimeException) {
                    result.complete(Scan.Error(R.string.qr_camera_error))
                } finally {
                    image.close()
                }
            }
            preview.controller = controller
            controller.bindToLifecycle(owner)
            controller.cameraInfo?.cameraState?.observe(owner, observer)
            ready.await()
        }
        return result.await()
    } finally {
        result.cancel()
        try {
            controller.cameraInfo?.cameraState?.removeObserver(observer)
            controller.clearImageAnalysisAnalyzer()
            preview.controller = null
            controller.unbind()
        } finally {
            worker.shutdown()
        }
    }
}
