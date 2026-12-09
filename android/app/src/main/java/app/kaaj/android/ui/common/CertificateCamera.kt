package app.kaaj.android.ui.common

import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kaaj.android.R
import app.kaaj.android.data.DocumentFiles
import app.kaaj.android.data.PickedFile
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun CertificateCamera(onDismiss: () -> Unit, onPicked: (PickedFile) -> Unit, onError: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    val camera = remember(context) {
        LifecycleCameraController(context).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE) }
    }
    var ready by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    val fail by rememberUpdatedState(onError)

    DisposableEffect(camera, owner) {
        var active = true
        val initialized = camera.initializationFuture
        initialized.addListener({
            if (active) {
                try {
                    initialized.get()
                    if (!camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        camera.cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    camera.bindToLifecycle(owner)
                    ready = true
                } catch (_: Exception) {
                    fail()
                }
            }
        }, executor)
        onDispose { active = false; camera.unbind() }
    }

    fun capture() {
        capturing = true
        val file = try {
            File.createTempFile("certificate-", ".jpg", context.cacheDir)
        } catch (_: java.io.IOException) {
            fail()
            return
        }
        val output = ImageCapture.OutputFileOptions.Builder(file).build()
        camera.takePicture(output, executor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                scope.launch {
                    when (val prepared = DocumentFiles.read(context, Uri.fromFile(file))) {
                        is DocumentFiles.Result.Ok -> onPicked(prepared.file)
                        else -> fail()
                    }
                }.invokeOnCompletion { file.delete() }
            }

            override fun onError(exception: ImageCaptureException) {
                file.delete()
                fail()
            }
        })
    }

    Dialog(onDismissRequest = { if (!capturing) onDismiss() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.cert_frame))
                AndroidView(factory = {
                    PreviewView(it).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        controller = camera
                    }
                }, modifier = Modifier.fillMaxWidth().aspectRatio(0.8f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss, enabled = !capturing) { Text(stringResource(R.string.common_cancel)) }
                    Button(enabled = ready && !capturing, onClick = ::capture) { Text(stringResource(R.string.upload_camera)) }
                }
            }
        }
    }
}
