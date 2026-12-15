package com.good4.campuscats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.analytics.AnalyticsTracker
import com.good4.analytics.Interaction
import com.good4.analytics.NoOpAnalyticsTracker
import com.good4.core.presentation.DeepGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import coil3.compose.AsyncImage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.good4.community.GateType
import com.good4.core.presentation.GatePalette
import com.good4.core.presentation.PistachioGreen
import good4.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlinx.datetime.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What people say a cat is like. Players who met the cat tick the ones that fit. */
internal enum class CatTrait(val label: StringResource, val vote: StringResource, val tint: Color) {
    SWEET(Res.string.cat_trait_sweet, Res.string.cat_vote_sweet, DeepGreen),
    NAUGHTY(Res.string.cat_trait_naughty, Res.string.cat_vote_naughty, Color(0xFFFFC21A)),
    FRIENDLY(Res.string.cat_trait_friendly, Res.string.cat_vote_friendly, Color(0xFF3DDC97)),
    SHY(Res.string.cat_trait_shy, Res.string.cat_vote_shy, Color(0xFF9EA3A8))
}

/** Ready-made bits of advice a note can start with; each can be picked once. */
private enum class NoteTag(val text: StringResource) {
    SCRATCH(Res.string.cat_note_tag_scratch),
    PET(Res.string.cat_note_tag_pet),
    FOOD(Res.string.cat_note_tag_food),
    RUNS(Res.string.cat_note_tag_runs),
    LAP(Res.string.cat_note_tag_lap)
}

/** Picking one side of a pair that cannot both be true drops the other. */
private val ContradictingTraits = mapOf(
    CatTrait.FRIENDLY to setOf(CatTrait.SHY),
    CatTrait.SHY to setOf(CatTrait.FRIENDLY)
)
private val ContradictingTags = mapOf(
    NoteTag.RUNS to setOf(NoteTag.LAP, NoteTag.PET),
    NoteTag.LAP to setOf(NoteTag.RUNS),
    NoteTag.PET to setOf(NoteTag.RUNS)
)

private fun <T> Set<T>.toggle(item: T, contradicting: Map<T, Set<T>>): Set<T> =
    if (item in this) this - item else this - contradicting[item].orEmpty() + item

private const val NOTE_MAX = 140

/** Below this many impressions the card says so instead of showing a firm character. */
private const val MIN_VOTERS = 3

internal data class CatNote(val author: String?, val text: String, val daysAgo: Int, val id: String? = null, val isMine: Boolean = false)

/** How many people ticked each trait, out of how many shared an impression at all. */
internal data class TraitVotes(val voters: Int, val counts: Map<CatTrait, Int>)

@Serializable
private data class SavedNote(val text: String, val atMs: Long)

@Serializable
private data class SavedTalk(
    val traits: Map<String, List<CatTrait>> = emptyMap(),
    val notes: Map<String, List<SavedNote>> = emptyMap()
)

private const val DAY_MS = 24L * 60 * 60 * 1000

/**
 * The guides' notes and impressions for the sample cats, plus what the player adds, which is kept
 * on this device (like the album) until there are shared records.
 */
internal object CatTalk {
    private val json = Json { ignoreUnknownKeys = true }
    private val sampleVotes = mapOf(
        "duman" to TraitVotes(28, mapOf(CatTrait.SWEET to 24, CatTrait.NAUGHTY to 6, CatTrait.FRIENDLY to 21, CatTrait.SHY to 3)),
        "frak" to TraitVotes(17, mapOf(CatTrait.SWEET to 9, CatTrait.NAUGHTY to 14, CatTrait.FRIENDLY to 7, CatTrait.SHY to 2)),
        "gece" to TraitVotes(10, mapOf(CatTrait.SWEET to 6, CatTrait.NAUGHTY to 2, CatTrait.FRIENDLY to 2, CatTrait.SHY to 9)),
        "pamuk" to TraitVotes(35, mapOf(CatTrait.SWEET to 33, CatTrait.NAUGHTY to 4, CatTrait.FRIENDLY to 30, CatTrait.SHY to 1)),
        "tarcin" to TraitVotes(14, mapOf(CatTrait.SWEET to 10, CatTrait.NAUGHTY to 11, CatTrait.FRIENDLY to 9, CatTrait.SHY to 1)),
        "benekli" to TraitVotes(7, mapOf(CatTrait.SWEET to 5, CatTrait.NAUGHTY to 1, CatTrait.FRIENDLY to 1, CatTrait.SHY to 6))
    )
    private val sampleNotes = mapOf(
        "duman" to listOf(
            CatNote("Elif Y.", "Kütüphane merdivenlerinde güneşleniyor, sevilmeyi çok seviyor.", 1),
            CatNote("Burak S.", "Biraz yaramaz, ayakkabı bağcıklarına saldırıyor ama tırmalamıyor.", 4)
        ),
        "frak" to listOf(
            CatNote("Zeynep K.", "Tırmalayabilir, elini hızlı uzatma. Yavaş yaklaşınca sorun yok.", 2)
        ),
        "gece" to listOf(
            CatNote("Mert A.", "Çok utangaç, akşamları otoparkın oraya çıkıyor.", 6)
        ),
        "pamuk" to listOf(
            CatNote("Ayşe D.", "Yemekhane çıkışında bekliyor, kucağa bile geliyor.", 0),
            CatNote("Selin T.", "Kediler için tavuk vermeyin lütfen, midesi hassas.", 3)
        )
    )

    val myTraits = mutableStateMapOf<String, Set<CatTrait>>()
    private val myNotes = mutableStateMapOf<String, List<SavedNote>>()

    init { reload() }

    fun reload() {
        myTraits.clear()
        myNotes.clear()
        CatJournalStorage.loadTalkJson()
            ?.let { runCatching { json.decodeFromString(SavedTalk.serializer(), it) }.getOrNull() }
            ?.let { saved ->
                saved.traits.forEach { (id, list) -> myTraits[id] = list.toSet() }
                saved.notes.forEach { (id, list) -> myNotes[id] = list }
            }
    }

    private fun save() {
        val talk = SavedTalk(
            traits = myTraits.filterValues { it.isNotEmpty() }.mapValues { it.value.toList() },
            notes = myNotes.toMap()
        )
        CatJournalStorage.saveTalkJson(json.encodeToString(SavedTalk.serializer(), talk))
    }

    fun cloudVotes(page: CloudCatPage) = TraitVotes(
        voters = page.traits.voters,
        counts = CatTrait.entries.associateWith { page.traits.counts[it.name] ?: 0 }
    )

    fun cloudMine(page: CloudCatPage): Set<CatTrait> =
        page.traits.mine.mapNotNull { name -> CatTrait.entries.firstOrNull { it.name == name } }.toSet()

    /** Shared notes; the player's own show without a name, while keeping their stable id for LazyColumn. */
    fun cloudNotes(page: CloudCatPage): List<CatNote> {
        val now = Clock.System.now()
        return page.notes.map { note ->
            val days = note.createdAt?.let { runCatching { (now - kotlinx.datetime.Instant.parse(it)).inWholeDays.toInt() }.getOrNull() } ?: 0
            CatNote(if (note.isMine) null else note.authorName, note.text, days.coerceAtLeast(0), note.id, isMine = note.isMine)
        }
    }

    fun votes(catId: String): TraitVotes {
        val base = sampleVotes[catId] ?: TraitVotes(0, emptyMap())
        val mine = myTraits[catId].orEmpty()
        if (mine.isEmpty()) return base
        return TraitVotes(
            voters = base.voters + 1,
            counts = CatTrait.entries.associateWith { (base.counts[it] ?: 0) + if (it in mine) 1 else 0 }
        )
    }

    fun notes(catId: String): List<CatNote> {
        val now = Clock.System.now().toEpochMilliseconds()
        val mine = myNotes[catId].orEmpty().map { CatNote(null, it.text, ((now - it.atMs) / DAY_MS).toInt().coerceAtLeast(0)) }
        // Sample notes get ids so the drawn-scene preview can show reporting.
        return mine + sampleNotes[catId].orEmpty().mapIndexed { index, note -> note.copy(id = "sample-$catId-$index") }
    }

    fun toggleTrait(catId: String, trait: CatTrait) {
        val now = myTraits[catId].orEmpty()
        myTraits[catId] = now.toggle(trait, ContradictingTraits)
        save()
    }

    fun addNote(catId: String, text: String) {
        if (text.isBlank()) return
        val note = SavedNote(text.take(NOTE_MAX), Clock.System.now().toEpochMilliseconds())
        myNotes[catId] = listOf(note) + myNotes[catId].orEmpty()
        save()
    }
}

/**
 * A cat's page: who it is, what people say it is like and the notes they left. Only players who met
 * the cat can add an impression or a note; notes are written in a sheet that sits on the keyboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatProfileScreen(
    cat: CampusCat,
    onClose: () -> Unit,
    previewMet: Boolean = false,
    analytics: AnalyticsTracker = NoOpAnalyticsTracker,
    active: Boolean = true
) {
    val met = previewMet || cat.mySightings > 0
    val pages by CampusCatsCloud.pages.collectAsStateWithLifecycle()
    val pageLoadingIds by CampusCatsCloud.pageLoadingIds.collectAsStateWithLifecycle()
    val pageErrors by CampusCatsCloud.pageErrors.collectAsStateWithLifecycle()
    // A cat this player just discovered has no shared page until the server registers it.
    val shared = CampusCatsCloud.enabled && !cat.id.startsWith("mine-")
    LaunchedEffect(cat.id, shared) { if (shared) CampusCatsCloud.refreshPage(cat.id) }
    val page = if (shared) pages[cat.id] else null
    val pageLoading = shared && page == null && cat.id in pageLoadingIds
    val pageFailed = shared && page == null && cat.id in pageErrors
    val canAct = met && (!shared || (page != null && page.canPlay))
    val votes = when {
        page != null -> CatTalk.cloudVotes(page)
        shared -> TraitVotes(0, emptyMap())
        else -> CatTalk.votes(cat.id)
    }
    val notes = when {
        page != null -> CatTalk.cloudNotes(page)
        shared -> emptyList()
        else -> CatTalk.notes(cat.id)
    }
    val mine = when {
        page != null -> CatTalk.cloudMine(page)
        shared -> emptySet()
        else -> CatTalk.myTraits[cat.id].orEmpty()
    }
    var composing by remember(cat.id) { mutableStateOf(false) }
    var submittingNote by remember(cat.id) { mutableStateOf(false) }
    var localPhotos by remember(cat.id) { mutableStateOf<List<Pair<CatPhoto, ImageBitmap>>>(emptyList()) }
    LaunchedEffect(cat.id, cat.mySightings) {
        localPhotos = withContext(Dispatchers.Default) {
            CatJournal.gallery(cat.id).mapNotNull { p -> runCatching { p.png.decodeToImageBitmap() }.getOrNull()?.let { p to it } }
        }
    }
    // The player's own photos from the album; if none are local (e.g. another device), keep their cloud photos.
    val cloudPhotos = if (localPhotos.isNotEmpty()) page?.photos.orEmpty().filterNot { it.isMine } else page?.photos.orEmpty()
    val photos = localPhotos.map { (p, img) -> StripPhoto("local-${p.atMs}", img, null, null, null, p.atMs, null) } +
        cloudPhotos.map { photo ->
            val atMs = photo.createdAt?.let { runCatching { kotlinx.datetime.Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
            StripPhoto(
                key = "cloud-${photo.id}",
                image = null,
                url = photo.url,
                thumbUrl = photo.thumbUrl,
                author = if (photo.isMine) null else photo.authorName,
                atMs = atMs,
                remoteId = if (photo.isMine) null else photo.id
            )
        }
    var reporting by remember(cat.id) { mutableStateOf<Pair<CatReportTarget, String>?>(null) }
    var viewing by remember(cat.id) { mutableStateOf<Int?>(null) }
    var draft by remember(cat.id) { mutableStateOf("") }
    var tags by remember(cat.id) { mutableStateOf(emptySet<NoteTag>()) }
    val tagText = NoteTag.entries.associateWith { stringResource(it.text) }
    // Picked tags come first as short sentences, then whatever the player wrote.
    fun compose(picked: Set<NoteTag>, text: String) =
        (NoteTag.entries.filter { it in picked }.map { "${tagText.getValue(it)}." } + listOfNotNull(text.trim().takeIf { it.isNotEmpty() }))
            .joinToString(" ")
    val note = compose(tags, draft)

    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun closeComposer() {
        focus.clearFocus()
        keyboard?.hide()
        composing = false
    }
    if (active) {
        com.good4.community.CommunityBackHandler(onBack = {
            when {
                reporting != null -> reporting = null
                composing -> closeComposer()
                viewing != null -> viewing = null
                else -> onClose()
            }
        })
    }
    val listState = rememberLazyListState()
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focus.clearFocus()
    }

    Box(Modifier.fillMaxSize().background(GatePalette.background)) {
        Column(Modifier.fillMaxSize()) {
            // Fixed top bar, so the page never slides under the close button.
            Row(
                Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIcon(Icons.Rounded.Close, stringResource(Res.string.back), onClose)
                Text(
                    cat.name,
                    color = GatePalette.textPrimary,
                    style = GateType.headline.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(40.dp))
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item(key = "hero") { Hero(cat) }
                if (pageLoading) {
                    item(key = "page-loading") {
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(color = GatePalette.textPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(Res.string.cats_loading), color = GatePalette.textSecondary, style = GateType.meta)
                        }
                    }
                } else if (pageFailed) {
                    item(key = "page-error") {
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(Res.string.cats_load_error), color = GatePalette.textSecondary, style = GateType.meta, textAlign = TextAlign.Center)
                            PillButton(stringResource(Res.string.cats_retry), primary = false, onClick = { CampusCatsCloud.refreshPage(cat.id) }, modifier = Modifier.width(160.dp))
                        }
                    }
                }
                item(key = "photos") { PhotoStrip(photos) { viewing = it } }
                item(key = "traits") {
                    TraitsCard(votes, canAct, mine) { trait ->
                        if (!canAct) return@TraitsCard
                        analytics.click(Interaction.CATS_VOTE)
                        if (shared) CampusCatsCloud.vote(cat.id, mine.toggle(trait, ContradictingTraits)) else CatTalk.toggleTrait(cat.id, trait)
                    }
                }
                item(key = "notes-head") {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (notes.isEmpty()) stringResource(Res.string.cat_profile_notes_title_empty)
                            else stringResource(Res.string.cat_profile_notes_title, notes.size),
                            color = GatePalette.textPrimary,
                            style = GateType.title,
                            modifier = Modifier.weight(1f)
                        )
                        if (canAct) {
                            SmallPill(stringResource(Res.string.cat_profile_note_add), Icons.Rounded.Add) { composing = true }
                        }
                    }
                }
                if (notes.isEmpty() && !pageLoading) {
                    item(key = "notes-empty") {
                        Text(
                            stringResource(if (canAct) Res.string.cat_profile_notes_empty else Res.string.cat_profile_locked),
                            color = GatePalette.textSecondary,
                            style = GateType.meta
                        )
                    }
                }
                items(notes.withIndex().toList(), key = { (i, n) -> n.id ?: "$i-${n.author}-${n.text.hashCode()}" }) { (_, n) ->
                    NoteRow(n, onReport = if (!n.isMine && n.id != null) ({ reporting = CatReportTarget.NOTE to n.id }) else null)
                }
                if (!canAct && notes.isNotEmpty()) item(key = "locked") { Locked() }
            }
        }

        val shown = viewing?.let { photos.getOrNull(it) }
        AnimatedVisibility(shown != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            var last by remember { mutableStateOf(shown) }
            if (shown != null) last = shown
            last?.let { photo ->
                PhotoViewer(
                    photo,
                    onReport = photo.remoteId?.let { id -> { viewing = null; reporting = CatReportTarget.PHOTO to id } },
                    onClose = { viewing = null }
                )
            }
        }
        AnimatedVisibility(composing, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { closeComposer() }
            )
        }
        AnimatedVisibility(
            composing,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            NoteSheet(
                catName = cat.name,
                tags = tags,
                onTag = { tag ->
                    val next = tags.toggle(tag, ContradictingTags)
                    // A tag that would push the note past the limit is not added.
                    if (compose(next, draft).length <= NOTE_MAX) tags = next
                },
                draft = draft,
                onDraft = {
                    // Room left for typing after the picked tags (and the space before the text).
                    val prefix = compose(tags, "").length
                    draft = it.take((NOTE_MAX - prefix - if (prefix > 0) 1 else 0).coerceAtLeast(0))
                },
                length = note.length,
                canSend = note.isNotBlank() && !submittingNote,
                onSend = {
                    if (submittingNote) return@NoteSheet
                    analytics.click(Interaction.CATS_NOTE)
                    if (shared) {
                        submittingNote = true
                        val payload = note.take(NOTE_MAX)
                        scope.launch {
                            val ok = CampusCatsCloud.addNoteResult(cat.id, payload)
                            submittingNote = false
                            if (ok) {
                                draft = ""
                                tags = emptySet()
                                closeComposer()
                            }
                        }
                    } else {
                        CatTalk.addNote(cat.id, note)
                        draft = ""
                        tags = emptySet()
                        closeComposer()
                    }
                },
                onClose = ::closeComposer
            )
        }
        ReportSheet(
            target = reporting?.first,
            onPick = { reason ->
                reporting?.let { (type, id) ->
                    analytics.click(Interaction.CATS_REPORT)
                    CampusCatsCloud.report(type, id, reason, cat.id)
                }
                reporting = null
            },
            onDismiss = { reporting = null }
        )
    }
}

/** A photo on the cat page: the player's own from the album ([image]) or another player's ([url]). */
private data class StripPhoto(
    val key: String,
    val image: ImageBitmap?,
    val url: String?,
    val thumbUrl: String?,
    val author: String?,
    val atMs: Long?,
    val remoteId: String?
)

/** Photo on a pistachio circle, the name, and pills for coat, place and how often the player saw it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(cat: CampusCat) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(184.dp).clip(CircleShape).background(PistachioGreen), contentAlignment = Alignment.Center) {
            CatAvatar(cat, 168.dp)
        }
        Spacer(Modifier.height(14.dp))
        Text(cat.name, color = GatePalette.textPrimary, style = GateType.display)
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            cat.coatType?.let { InfoPill(stringResource(coatLabel(it))) }
            InfoPill(cat.zone.ifBlank { stringResource(Res.string.cats_zone_off_campus) })
            if (cat.mySightings > 0) {
                InfoPill(stringResource(Res.string.cats_map_card_met, cat.mySightings), highlighted = true)
            } else {
                InfoPill(stringResource(Res.string.cats_map_card_not_met))
            }
        }
    }
}

/** The player's photos of the cat, then other players'; tap one to see it large. */
@Composable
private fun PhotoStrip(photos: List<StripPhoto>, onOpen: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (photos.isEmpty()) stringResource(Res.string.cat_profile_photos_title_empty)
            else stringResource(Res.string.cat_profile_photos_title, photos.size),
            color = GatePalette.textPrimary,
            style = GateType.headline.copy(fontWeight = FontWeight.SemiBold)
        )
        if (photos.isEmpty()) {
            Text(stringResource(Res.string.cat_profile_photos_empty), color = GatePalette.textSecondary, style = GateType.meta)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(photos, key = { _, p -> p.key }) { index, photo ->
                    Column(Modifier.width(120.dp)) {
                        Box(
                            Modifier.size(120.dp).clip(RoundedCornerShape(20.dp)).background(PistachioGreen)
                                .clickable { onOpen(index) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (photo.image != null) {
                                Image(photo.image, null, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
                            } else {
                                AsyncImage(photo.thumbUrl ?: photo.url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            photoCaption(photo),
                            color = GatePalette.textSecondary,
                            style = GateType.caption,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun photoCaption(photo: StripPhoto): String {
    val who = photo.author ?: stringResource(Res.string.cat_profile_you)
    return photo.atMs?.let { "$who · ${daysLabel(it)}" } ?: who
}

@Composable
private fun daysLabel(atMs: Long): String {
    val days = ((Clock.System.now().toEpochMilliseconds() - atMs) / DAY_MS).toInt().coerceAtLeast(0)
    return if (days == 0) stringResource(Res.string.cat_profile_today) else stringResource(Res.string.cat_profile_days_ago, days)
}

/** One photo large on a dark page; tap anywhere to close. Other players' photos can be reported. */
@Composable
private fun PhotoViewer(photo: StripPhoto, onReport: (() -> Unit)?, onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xF20D0E0D))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center
    ) {
        if (photo.image != null) {
            Image(
                photo.image, null,
                Modifier.padding(24.dp).fillMaxWidth().aspectRatio(photo.image.width.coerceAtLeast(1).toFloat() / photo.image.height.coerceAtLeast(1)),
                contentScale = ContentScale.Fit
            )
        } else {
            AsyncImage(photo.url, null, Modifier.padding(24.dp).fillMaxWidth(), contentScale = ContentScale.Fit)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(photoCaption(photo), color = Color(0xCCF7F6F2), style = GateType.label)
            if (onReport != null) {
                Spacer(Modifier.width(12.dp))
                Row(
                    Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onReport)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Flag, null, tint = Color(0xCCF7F6F2), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(Res.string.cats_report), color = Color(0xCCF7F6F2), style = GateType.label)
                }
            }
        }
    }
}

/** The character card: four trait tiles from everyone's impressions, then the player's own pick. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TraitsCard(votes: TraitVotes, met: Boolean, mine: Set<CatTrait>, onToggle: (CatTrait) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(Res.string.cat_profile_traits_title),
                color = GatePalette.textPrimary,
                style = GateType.headline.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f)
            )
            Text(
                if (votes.voters == 0) stringResource(Res.string.cat_profile_card_empty)
                else stringResource(Res.string.cat_profile_card_votes, votes.voters),
                color = GatePalette.textSecondary,
                style = GateType.caption
            )
        }
        val settled = votes.voters >= MIN_VOTERS
        CatTrait.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { trait ->
                    val share = if (votes.voters == 0) 0f else (votes.counts[trait] ?: 0).toFloat() / votes.voters
                    TraitTile(trait, share, empty = votes.voters == 0, settled = settled, Modifier.weight(1f))
                }
            }
        }
        if (!settled) {
            Text(
                stringResource(Res.string.cat_profile_card_unsettled, MIN_VOTERS),
                color = GatePalette.textSecondary,
                style = GateType.caption
            )
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(GatePalette.stroke))
        Text(
            stringResource(Res.string.cat_profile_vote_title),
            color = GatePalette.textSecondary,
            style = GateType.label.copy(fontWeight = FontWeight.SemiBold)
        )
        if (met) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CatTrait.entries.forEach { trait ->
                    ToggleChip(stringResource(trait.vote), trait in mine) { onToggle(trait) }
                }
            }
        } else {
            Locked()
        }
    }
}

/** One trait: a softly tinted tile with its name and five pips. */
@Composable
private fun TraitTile(trait: CatTrait, share: Float, empty: Boolean, settled: Boolean, modifier: Modifier) {
    val filled = if (empty) 0 else (share * 5f).roundToInt().coerceIn(0, 5)
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(trait.tint.copy(alpha = 0.14f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            stringResource(trait.label),
            color = GatePalette.textPrimary,
            style = GateType.label.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0 until 5) {
                Box(
                    Modifier.weight(1f).height(8.dp).clip(CircleShape)
                        .background(if (i < filled) trait.tint.copy(alpha = if (settled) 1f else 0.4f) else GatePalette.glassStrong)
                )
            }
        }
    }
}

/** The note sheet: ready-made tags, a text box and the send button, resting on the keyboard. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteSheet(
    catName: String,
    tags: Set<NoteTag>,
    onTag: (NoteTag) -> Unit,
    draft: String,
    onDraft: (String) -> Unit,
    length: Int,
    canSend: Boolean,
    onSend: () -> Unit,
    onClose: () -> Unit
) {
    val focus = LocalFocusManager.current
    val fieldFocus = remember { FocusRequester() }
    // The sheet opens ready to type.
    LaunchedEffect(Unit) { fieldFocus.requestFocus() }
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(GatePalette.background).border(0.5.dp, GatePalette.stroke, shape)
            // Taps on the sheet's empty parts put the keyboard away without closing the sheet.
            .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
            .navigationBarsPadding().imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(width = 36.dp, height = 5.dp).clip(CircleShape).background(GatePalette.glassStrong))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.cat_profile_note_sheet_title, catName),
                color = GatePalette.textPrimary,
                style = GateType.title,
                modifier = Modifier.weight(1f)
            )
            RoundIcon(Icons.Rounded.Close, stringResource(Res.string.back), onClose, size = 34.dp)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NoteTag.entries.forEach { tag ->
                ToggleChip(stringResource(tag.text), selected = tag in tags, small = true) { onTag(tag) }
            }
        }
        val fieldShape = RoundedCornerShape(18.dp)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(fieldShape).background(GatePalette.glass)
                .border(0.5.dp, GatePalette.stroke, fieldShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { fieldFocus.requestFocus() }
                .padding(14.dp)
        ) {
            if (draft.isEmpty()) {
                Text(stringResource(Res.string.cat_profile_note_hint), color = GatePalette.textSecondary, style = GateType.body)
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraft,
                textStyle = GateType.body.copy(color = GatePalette.textPrimary),
                cursorBrush = SolidColor(GatePalette.textPrimary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.cat_profile_note_count, length, NOTE_MAX),
                color = GatePalette.textSecondary,
                style = GateType.caption,
                modifier = Modifier.weight(1f)
            )
            PillButton(
                stringResource(Res.string.cat_profile_note_send),
                primary = true,
                onClick = onSend,
                enabled = canSend,
                modifier = Modifier.width(120.dp)
            )
        }
    }
}

@Composable
private fun NoteRow(note: CatNote, onReport: (() -> Unit)? = null) {
    val author = note.author ?: stringResource(Res.string.cat_profile_you)
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (note.author == null) GatePalette.textPrimary else PistachioGreen),
            contentAlignment = Alignment.Center
        ) {
            Text(
                author.take(1).uppercase(),
                color = if (note.author == null) GatePalette.background else GatePalette.success,
                style = GateType.label.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(author, color = GatePalette.textPrimary, style = GateType.label.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    " · " + if (note.daysAgo == 0) stringResource(Res.string.cat_profile_today)
                    else stringResource(Res.string.cat_profile_days_ago, note.daysAgo),
                    color = GatePalette.textSecondary,
                    style = GateType.caption,
                    modifier = Modifier.weight(1f)
                )
                if (onReport != null) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).clickable(onClickLabel = stringResource(Res.string.cats_report), onClick = onReport),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Flag, stringResource(Res.string.cats_report), tint = GatePalette.textSecondary, modifier = Modifier.size(15.dp))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            val shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp)
            Text(
                note.text,
                color = GatePalette.textPrimary,
                style = GateType.body,
                modifier = Modifier.clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun InfoPill(text: String, highlighted: Boolean = false) {
    Text(
        text,
        color = if (highlighted) GatePalette.success else GatePalette.textPrimary,
        style = GateType.label,
        modifier = Modifier.clip(CircleShape)
            .background(if (highlighted) PistachioGreen else GatePalette.glass)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun SmallPill(text: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.height(38.dp).clip(CircleShape).background(GatePalette.textPrimary).clickable(onClick = onClick)
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = GatePalette.background, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = GatePalette.background, style = GateType.label.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(GatePalette.glass)
            .border(0.5.dp, GatePalette.stroke, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, tint = GatePalette.textPrimary, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
private fun Locked() {
    Text(stringResource(Res.string.cat_profile_locked), color = GatePalette.textSecondary, style = GateType.meta)
}

@Composable
private fun ToggleChip(text: String, selected: Boolean, small: Boolean = false, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) GatePalette.background else GatePalette.textPrimary,
        style = if (small) GateType.label else GateType.label.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.clip(CircleShape)
            .background(if (selected) GatePalette.textPrimary else GatePalette.glass)
            .border(0.5.dp, GatePalette.stroke, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = if (small) 7.dp else 9.dp)
    )
}
