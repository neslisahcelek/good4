package com.good4.campuscats

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.camera2.CameraCharacteristics
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.good4.core.util.Logger
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Back camera (CameraX) with on-device ML Kit; no frame leaves the phone for the detection. */
@Composable
actual fun CatCameraView(
    controller: CatCameraController,
    onDetection: (CatDetection?) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val detection by rememberUpdatedState(onDetection)
    val unavailable by rememberUpdatedState(onUnavailable)
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        if (!it) unavailable()
    }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    if (!granted) return

    val camera = remember { AndroidCatCamera(context, { detection(it) }, { unavailable() }) }
    DisposableEffect(controller, camera, lifecycleOwner) {
        camera.start(lifecycleOwner)
        controller.photoProvider = camera::catPhotoPng
        controller.torchSetter = camera::setTorch
        controller.torchAvailable = camera::hasTorch
        // The Android app asks for no location permission, so catches carry no place.
        controller.locationProvider = { null }
        onDispose {
            controller.photoProvider = { null }
            controller.torchSetter = {}
            controller.torchAvailable = { false }
            camera.stop()
        }
    }
    AndroidView(factory = { camera.view }, modifier = modifier)
}

private class AndroidCatCamera(
    private val context: Context,
    private val onDetection: (CatDetection?) -> Unit,
    private val onUnavailable: () -> Unit
) {
    private class Frame(val image: Bitmap, val box: Rect)

    val view = PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
        // A TextureView, so the Compose controls always draw above the picture.
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val objects = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder().setDetectorMode(ObjectDetectorOptions.STREAM_MODE).enableMultipleObjects().build()
    )
    private val labeler = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(MIN_LABEL).build())

    // Main thread only.
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var analysis: ImageAnalysis? = null
    private var stopped = false

    @Volatile private var lastFrame: Frame? = null
    @Volatile private var portraitFov = CatDistance.PORTRAIT_HFOV_DEG

    // Analysis thread only.
    private var smoothed: RectF? = null
    private var lastCatSeen = 0L
    private var lastScreenCheck = 0L
    private var lastScreenScore = 0f
    private val screenHistory = ArrayDeque<Boolean>()

    fun start(owner: LifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (stopped) return@addListener
            try {
                bind(future.get(), owner)
            } catch (error: Exception) {
                Logger.e("CampusCats", "Camera could not start", error)
                onUnavailable()
            }
        }, mainExecutor)
    }

    private fun bind(cameras: ProcessCameraProvider, owner: LifecycleOwner) {
        // Preview and analysis share one shape, so a box in the analysed frame lands on the same spot on screen.
        val shape = AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)
        val preview = Preview.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape).build())
            .build().also { it.surfaceProvider = view.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder().setAspectRatioStrategy(shape)
                    .setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build()
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build().also { it.setAnalyzer(analysisExecutor, ::analyze) }
        cameras.unbindAll()
        this.analysis = analysis
        val bound = cameras.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        provider = cameras
        camera = bound
        readPortraitFov(bound.cameraInfo)?.let { portraitFov = it }
    }

    fun stop() {
        stopped = true
        analysis?.clearAnalyzer()
        provider?.unbindAll()
        camera = null
        lastFrame = null
        // After any frame still being analysed.
        analysisExecutor.execute {
            objects.close()
            labeler.close()
        }
        analysisExecutor.shutdown()
    }

    fun hasTorch(): Boolean = camera?.cameraInfo?.hasFlashUnit() ?: false

    fun setTorch(on: Boolean) {
        camera?.takeIf { it.cameraInfo.hasFlashUnit() }?.cameraControl?.enableTorch(on)
    }

    private fun analyze(proxy: ImageProxy) {
        try {
            val image = proxy.use { it.toBitmap().upright(it.imageInfo.rotationDegrees) }
            report(image, findCat(image))
        } catch (error: Exception) {
            // One bad frame is not the end of the camera; the next one is tried.
            Logger.e("CampusCats", "Camera frame could not be analysed", error)
        }
    }

    /** ML Kit finds things in the picture; the biggest one its labeler calls a cat is the cat. */
    private fun findCat(image: Bitmap): Rect? =
        Tasks.await(objects.process(InputImage.fromBitmap(image, 0)))
            .map { it.boundingBox }
            .filter { it.intersect(0, 0, image.width, image.height) && it.width() >= MIN_SIDE && it.height() >= MIN_SIDE }
            .sortedByDescending { it.width() * it.height() }
            .take(MAX_CANDIDATES)
            .firstOrNull { box -> (labels(image, box)[CAT_LABEL] ?: 0f) >= MIN_CAT }

    private fun labels(image: Bitmap, box: Rect): Map<String, Float> {
        val crop = Bitmap.createBitmap(image, box.left, box.top, box.width(), box.height())
        return Tasks.await(labeler.process(InputImage.fromBitmap(crop, 0))).associate { it.text to it.confidence }
    }

    private fun report(image: Bitmap, box: Rect?) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (box == null) {
            // Keep the last box briefly so one missed frame doesn't make the frame blink.
            if (smoothed != null && now - lastCatSeen > 700) {
                smoothed = null
                lastFrame = null
                screenHistory.clear()
                publish(null)
            }
            return
        }
        lastCatSeen = now
        lastFrame = Frame(image, box)

        if (now - lastScreenCheck > 350) {
            lastScreenCheck = now
            // The cat box grown by 60%, so a real cat beside a laptop is not judged by the laptop.
            val around = Rect(box).apply { inset(-(box.width() * 0.3f).roundToInt(), -(box.height() * 0.3f).roundToInt()) }
            around.intersect(0, 0, image.width, image.height)
            lastScreenScore = labels(image, around).filterKeys { it in SCREEN_LABELS }.values.maxOrNull() ?: 0f
            screenHistory.addLast(lastScreenScore > SCREEN_THRESHOLD)
            if (screenHistory.size > 6) screenHistory.removeFirst()
        }

        val target = RectF(box.left / image.width.toFloat(), box.top / image.height.toFloat(), box.right / image.width.toFloat(), box.bottom / image.height.toFloat())
        val blended = smoothed?.let { previous ->
            fun mix(from: Float, to: Float) = from + (to - from) * 0.45f
            RectF(mix(previous.left, target.left), mix(previous.top, target.top), mix(previous.right, target.right), mix(previous.bottom, target.bottom))
        } ?: target
        smoothed = blended

        val viewWidth = view.width.toFloat()
        val viewHeight = view.height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f) return
        // Same maths as FILL_CENTER: scale the image to cover the view, centred.
        val scale = max(viewWidth / image.width, viewHeight / image.height)
        val shownWidth = image.width * scale
        val shownHeight = image.height * scale
        publish(
            CatDetection(
                centerX = (blended.centerX() * shownWidth - (shownWidth - viewWidth) / 2) / viewWidth,
                centerY = (blended.centerY() * shownHeight - (shownHeight - viewHeight) / 2) / viewHeight,
                widthFraction = blended.width() * shownWidth / viewWidth,
                heightFraction = blended.height() * shownHeight / viewHeight,
                imageWidthFraction = blended.width(),
                fovDeg = portraitFov,
                depthMeters = null,
                // Null means "still checking", until two checks have run.
                screenScore = lastScreenScore.takeIf { screenHistory.size >= 2 },
                looksLikeScreen = screenHistory.takeLast(3).any { it }
            )
        )
    }

    private fun publish(detection: CatDetection?) = mainExecutor.execute { if (!stopped) onDetection(detection) }

    /** The last frame with a cat, cropped square around it, at most [MAX_PHOTO_SIDE] px. */
    fun catPhotoPng(): ByteArray? {
        val frame = lastFrame ?: return null
        val image = frame.image
        val side = (max(frame.box.width(), frame.box.height()) * 1.25f).roundToInt().coerceAtMost(min(image.width, image.height))
        val left = (frame.box.centerX() - side / 2).coerceIn(0, image.width - side)
        val top = (frame.box.centerY() - side / 2).coerceIn(0, image.height - side)
        val crop = Bitmap.createBitmap(image, left, top, side, side)
        val photo = if (side > MAX_PHOTO_SIDE) Bitmap.createScaledBitmap(crop, MAX_PHOTO_SIDE, MAX_PHOTO_SIDE, true) else crop
        return ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private companion object {
        const val CAT_LABEL = "Cat"
        const val MIN_LABEL = 0.3f
        const val MIN_CAT = 0.5f
        const val MIN_SIDE = 32
        const val MAX_CANDIDATES = 3
        const val MAX_PHOTO_SIDE = 768
        const val SCREEN_THRESHOLD = 0.5f
        /** ML Kit labels that mean "this cat is a picture". */
        val SCREEN_LABELS = setOf("Computer", "Television", "Mobile phone", "Poster", "Paper", "Presentation", "Newspaper")
    }
}

private fun Bitmap.upright(degrees: Int): Bitmap =
    if (degrees == 0) this
    else Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

/** How wide the camera sees across the phone's short side; null when the phone does not say. */
@OptIn(ExperimentalCamera2Interop::class)
private fun readPortraitFov(info: CameraInfo): Float? {
    val camera = Camera2CameraInfo.from(info)
    val sensor = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
    val focal = camera.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return null
    if (focal <= 0f) return null
    return (2 * atan(min(sensor.width, sensor.height) / (2 * focal)) * 180 / PI).toFloat().takeIf { it in 25f..100f }
}
