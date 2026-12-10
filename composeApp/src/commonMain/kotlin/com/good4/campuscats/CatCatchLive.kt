package com.good4.campuscats

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * The catch screen on the phone's real camera: point it at a campus cat, walk to about a metre and
 * play the catch game. Without a camera (the simulator) it falls back to the drawn showcase scene.
 */
@Composable
fun CatCatchLive(onBack: () -> Unit = {}, onOpenAlbum: () -> Unit = {}) {
    val controller = remember { CatCameraController() }
    var detection by remember { mutableStateOf<CatDetection?>(null) }
    var unavailable by remember { mutableStateOf(false) }

    if (unavailable) {
        CatCatchShowcase("far", onBack = onBack, onOpenAlbum = onOpenAlbum, keepInJournal = true)
        return
    }
    val catch = rememberJournalCatch()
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
        captureCatPhoto = { catch.capture(controller.currentLocation(), controller.takeCatPhotoPng()) },
        // Prototype: show the measured distance and screen score so the thresholds can be tuned on campus.
        showMeasurements = true,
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

/** One catch as the journal sees it: where it happened, its photo, and which cats to offer. */
internal class JournalCatch(private val entries: State<List<JournalEntry>>, private val cloud: State<CloudAtlas?>) {
    var place by mutableStateOf<GeoPoint?>(null)
    var png by mutableStateOf<ByteArray?>(null)

    val candidates: List<CampusCat> get() = candidatesNear(atlasCats(entries.value, cloud.value), place)
    val zone: String get() = zoneFor(place)
    val nearestTag: Boolean get() = isNearby(candidates.firstOrNull(), place)

    fun capture(where: GeoPoint?, photo: ByteArray?): ImageBitmap? {
        place = where
        png = photo
        return photo?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
    }

    fun met(cat: CampusCat) = CatJournal.recordMeet(cat, place, png)
    fun unmet(cat: CampusCat) = CatJournal.undoMeet(cat.id)
    fun discovered(name: String, coat: CoatType?) {
        CatJournal.recordDiscovery(name, coat, place, png)
    }
}

@Composable
internal fun rememberJournalCatch(): JournalCatch {
    val entries = CatJournal.entries.collectAsState()
    val cloud = CampusCatsCloud.atlas.collectAsState()
    return remember { JournalCatch(entries, cloud) }
}
