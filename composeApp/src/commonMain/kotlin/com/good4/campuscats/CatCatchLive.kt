package com.good4.campuscats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.analytics.AnalyticsTracker
import com.good4.analytics.Interaction
import com.good4.analytics.NoOpAnalyticsTracker
import com.good4.community.GateType
import com.good4.community.PrimaryPill
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.core.util.AppEnvironment
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/**
 * The catch screen on the phone's real camera: point it at a campus cat, walk to about a metre and
 * play the catch game. Without a camera or its permission it says so: a drawn cat must never reach
 * the album or the shared record.
 */
@Composable
fun CatCatchLive(
    onBack: () -> Unit = {},
    onOpenAlbum: () -> Unit = {},
    analytics: AnalyticsTracker = NoOpAnalyticsTracker
) {
    val controller = remember { CatCameraController() }
    var detection by remember { mutableStateOf<CatDetection?>(null) }
    var unavailable by remember { mutableStateOf(false) }

    // If the user visits system Settings to grant camera permission and returns, re-mount the camera.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    var sawPauseWhileUnavailable by remember { mutableStateOf(false) }
    LaunchedEffect(unavailable, lifecycleState) {
        if (!unavailable) {
            sawPauseWhileUnavailable = false
        } else if (lifecycleState != Lifecycle.State.RESUMED) {
            sawPauseWhileUnavailable = true
        } else if (sawPauseWhileUnavailable) {
            sawPauseWhileUnavailable = false
            unavailable = false
        }
    }

    if (unavailable) {
        CatCameraUnavailable(onBack = onBack, onOpenSettings = ::openCameraAppSettings)
        return
    }
    val catch = rememberJournalCatch(analytics)
    var torchOn by remember { mutableStateOf(false) }
    var torchAvailable by remember { mutableStateOf(false) }
    // The torch is only known once the camera is running, so look for it for a few seconds.
    LaunchedEffect(controller) {
        repeat(20) {
            if (controller.hasTorch()) {
                torchAvailable = true
                return@LaunchedEffect
            }
            delay(500)
        }
    }
    CatCatchScreen(
        detection = detection,
        onBack = onBack,
        onOpenAlbum = onOpenAlbum,
        cameraLayer = {
            CatCameraView(
                controller = controller,
                onDetection = { detection = it },
                onUnavailable = { unavailable = true },
                modifier = Modifier.fillMaxSize()
            )
        },
        catPortrait = { CatPortraitArt(GingerTabbyCoat, it) },
        captureCatPhoto = {
            // Place and frame are taken at once, before the camera closes; the photo is finished in the background.
            val shot = catch.begin(controller.currentLocation())
            var bytes: ByteArray? = null
            try {
                bytes = controller.takeCatPhotoPng()
            } finally {
                catch.finish(shot, bytes)
            }
            catch.decode(bytes)
        },
        showMeasurements = AppEnvironment.isDebug,
        candidates = catch.candidates,
        zone = catch.zone,
        nearestTag = catch.nearestTag,
        onMet = catch::met,
        onUnmet = catch::unmet,
        onDiscovered = catch::discovered,
        torchAvailable = torchAvailable,
        torchOn = torchOn,
        onToggleTorch = {
            torchOn = !torchOn
            controller.setTorch(torchOn)
        }
    )
}

@Composable
private fun CatCameraUnavailable(onBack: () -> Unit, onOpenSettings: () -> Unit) = ProvideGateType {
    Column(
        Modifier.fillMaxSize().background(GatePalette.background).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(Res.string.cat_camera_unavailable_title), color = GatePalette.textPrimary, style = GateType.headline, textAlign = TextAlign.Center)
        Text(stringResource(Res.string.cat_camera_unavailable_body), color = GatePalette.textSecondary, style = GateType.body, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        PrimaryPill(stringResource(Res.string.cat_camera_open_settings), null, onClick = onOpenSettings)
        PillButton(stringResource(Res.string.back), primary = false, onClick = onBack, modifier = Modifier.padding(horizontal = 24.dp))
    }
}

/**
 * One catch as the journal sees it: where it happened, its photo, and which cats to offer. The game
 * starts as soon as "Yakala" is tapped, while the photo is still being made, so a meeting chosen
 * before the photo is ready waits for it and is saved in the order the player chose.
 */
internal class JournalCatch(
    private val entries: State<List<JournalEntry>>,
    private val cloud: State<CloudAtlas?>,
    private val scope: CoroutineScope,
    private val analytics: AnalyticsTracker = NoOpAnalyticsTracker
) {
    internal class Shot(val place: GeoPoint?) {
        val photo = CompletableDeferred<ByteArray?>()
    }

    var place by mutableStateOf<GeoPoint?>(null)
    private var shot = Shot(null).also { it.photo.complete(null) }
    private var saving: Job? = null

    val candidates: List<CampusCat> get() = candidatesNear(atlasCats(entries.value, cloud.value), place)
    val zone: String get() = zoneFor(place)
    val nearestTag: Boolean get() = isNearby(candidates.firstOrNull(), place)

    /** A new catch at [where]; its photo follows with [finish]. */
    fun begin(where: GeoPoint?): Shot {
        place = where
        return Shot(where).also { shot = it }
    }

    fun finish(shot: Shot, photo: ByteArray?) {
        shot.photo.complete(photo)
    }

    suspend fun decode(photo: ByteArray?): ImageBitmap? = photo?.let { bytes ->
        withContext(Dispatchers.Default) { runCatching { bytes.decodeToImageBitmap() }.getOrNull() }
    }

    /** Runs [save] with this catch's photo once it is ready, after any earlier save of the same screen. */
    private fun afterPhoto(save: (Shot, ByteArray?) -> Unit) {
        val current = shot
        val previous = saving
        saving = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            previous?.join()
            save(current, current.photo.await())
        }
    }

    fun met(cat: CampusCat) {
        analytics.click(Interaction.CATS_MEET)
        afterPhoto { s, png -> CatJournal.recordMeet(cat, s.place, png) }
    }

    fun unmet(cat: CampusCat) {
        analytics.click(Interaction.CATS_UNMEET)
        afterPhoto { _, _ -> CatJournal.undoMeet(cat.id) }
    }

    fun discovered(name: String, coat: CoatType?) {
        analytics.click(Interaction.CATS_DISCOVER)
        afterPhoto { s, png -> CatJournal.recordDiscovery(name, coat, s.place, png) }
    }
}

@Composable
internal fun rememberJournalCatch(analytics: AnalyticsTracker = NoOpAnalyticsTracker): JournalCatch {
    val entries = CatJournal.entries.collectAsStateWithLifecycle()
    val cloud = CampusCatsCloud.atlas.collectAsStateWithLifecycle()
    // Not the screen's scope: a meeting chosen just before leaving must still be saved.
    return remember(analytics) { JournalCatch(entries, cloud, CatJournalScope, analytics) }
}

/** Saves catches on the main thread, outliving the catch screen. */
private val CatJournalScope: CoroutineScope = MainScope()
