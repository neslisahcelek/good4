package com.good4.student.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.good4.community.DarkPageSystemBars
import com.good4.community.GateConfirm
import com.good4.community.GateType
import com.good4.community.GlassCircle
import com.good4.community.ProvideGateType
import com.good4.core.presentation.GatePalette
import com.good4.student.home.HomeLayout
import com.good4.student.home.HomeLayoutViewModel
import com.good4.student.home.HomeShortcut
import good4.composeapp.generated.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val VISIBLE_HEADER = "section-visible"
private const val HIDDEN_HEADER = "section-hidden"
private const val EMPTY_HIDDEN = "empty-hidden"

private class ShortcutDragState {
    var id by mutableStateOf<String?>(null)
    var centerY by mutableFloatStateOf(0f)
    var rejected by mutableStateOf(false)
    var viewport: LayoutCoordinates? = null
}

private class ShortcutHandleCoordinates {
    var value: LayoutCoordinates? = null
}

@Composable
fun EditHomeScreen(
    onBack: () -> Unit,
    communityManager: Boolean = false,
    viewModel: HomeLayoutViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    EditHomePage(
        shortcuts = state.shortcuts, layout = state.layout, accountKey = state.uid, communityManager = communityManager,
        currentLayout = { viewModel.state.value.layout }, onMove = viewModel::move, onReset = viewModel::reset, onBack = onBack,
    )
}

/**
 * Home shortcut editor in the event pages' language. Pure UI: [currentLayout] reads the latest
 * layout synchronously, because several drag events can land before the next recomposition.
 */
@Composable
internal fun EditHomePage(
    shortcuts: List<HomeShortcut>,
    layout: HomeLayout,
    accountKey: String,
    communityManager: Boolean,
    currentLayout: () -> HomeLayout,
    onMove: (id: String, toVisible: Boolean, index: Int) -> Boolean,
    onReset: () -> Unit,
    onBack: () -> Unit,
) {
    val listState = rememberLazyListState()
    val drag = remember { ShortcutDragState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val edge = with(density) { 72.dp.toPx() }
    val maxScroll = with(density) { 12.dp.toPx() }
    var confirmReset by remember { mutableStateOf(false) }
    // Bumped on every refusal so the toast restarts its timer.
    var warning by remember { mutableIntStateOf(0) }
    var warningVisible by remember { mutableStateOf(false) }
    LaunchedEffect(warning) {
        if (warning == 0) return@LaunchedEffect
        warningVisible = true
        delay(2600)
        warningVisible = false
    }

    fun move(id: String, shown: Boolean, index: Int): Boolean {
        val allowed = onMove(id, shown, index)
        if (!allowed) warning++
        return allowed
    }

    fun updateDragTarget() {
        val id = drag.id ?: return
        val latest = currentLayout()
        val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            drag.centerY >= it.offset && drag.centerY < it.offset + it.size
        } ?: return
        val key = target.key as? String ?: return
        val shown: Boolean
        val index: Int
        when (key) {
            VISIBLE_HEADER -> { shown = true; index = 0 }
            HIDDEN_HEADER, EMPTY_HIDDEN -> { shown = false; index = 0 }
            else -> {
                if (key == id) return
                shown = key in latest.visible
                val section = (if (shown) latest.visible else latest.hidden).filterNot { it == id }
                val targetIndex = section.indexOf(key)
                if (targetIndex == -1) return
                index = targetIndex + if (drag.centerY > target.offset + target.size / 2f) 1 else 0
            }
        }
        if (!onMove(id, shown, index)) drag.rejected = true
    }

    // The pointer stays in viewport coordinates while the list scrolls under it.
    LaunchedEffect(drag.id) {
        while (drag.id != null) {
            val info = listState.layoutInfo
            val top = info.viewportStartOffset + edge
            val bottom = info.viewportEndOffset - edge
            val scroll = when {
                drag.centerY < top -> -maxScroll * ((top - drag.centerY) / edge).coerceIn(0f, 1f)
                drag.centerY > bottom -> maxScroll * ((drag.centerY - bottom) / edge).coerceIn(0f, 1f)
                else -> 0f
            }
            if (scroll != 0f) {
                listState.scrollBy(scroll)
                updateDragTarget()
            }
            delay(16)
        }
    }

    LaunchedEffect(accountKey) { drag.id = null }

    if (GatePalette.isDark) DarkPageSystemBars()
    ProvideGateType {
        Box(Modifier.fillMaxSize().background(GatePalette.background)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp)
                    .onGloballyPositioned { drag.viewport = it },
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // One keyed item interval keeps the row's pointer recognizer alive when it
                // crosses the section divider. Separate visible/hidden items blocks cancel it.
                val keys = listOf(VISIBLE_HEADER) + layout.visible + HIDDEN_HEADER +
                    layout.hidden.ifEmpty { listOf(EMPTY_HIDDEN) }
                items(keys, key = { it }) { key ->
                    when (key) {
                        VISIBLE_HEADER -> ShortcutSectionHeader(
                            stringResource(Res.string.edit_home_visible_title), stringResource(Res.string.edit_home_visible_sub), layout.visible.size, first = true,
                        )
                        HIDDEN_HEADER -> ShortcutSectionHeader(
                            stringResource(Res.string.edit_home_hidden_title), stringResource(Res.string.edit_home_hidden_sub), layout.hidden.size, first = false,
                        )
                        EMPTY_HIDDEN -> Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, GatePalette.stroke, RoundedCornerShape(18.dp))
                                .padding(horizontal = 18.dp, vertical = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(Res.string.edit_home_hidden_empty), color = GatePalette.textSecondary, style = GateType.meta)
                        }
                        else -> {
                            val shortcut = shortcuts.firstOrNull { it.id == key } ?: return@items
                            ShortcutEditorRow(
                                shortcut, communityManager, key in layout.visible, layout, listState, drag,
                                onMove = ::move,
                                onDragStart = { pointerY ->
                                    drag.centerY = pointerY
                                    drag.rejected = false
                                    drag.id = key
                                },
                                onDrag = { pointerY -> drag.centerY = pointerY; updateDragTarget() },
                                onDrop = {
                                    drag.id = null
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (drag.rejected) warning++
                                }
                            )
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(GatePalette.background).statusBarsPadding().height(56.dp).padding(horizontal = 20.dp)) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.event_gate_back), onBack, Modifier.align(Alignment.CenterStart), size = 40.dp)
                Text(stringResource(Res.string.edit_home_title), color = GatePalette.textPrimary, style = GateType.headline, modifier = Modifier.align(Alignment.Center))
                GlassCircle(
                    Icons.Rounded.RestartAlt, stringResource(Res.string.edit_home_reset),
                    { if (shortcuts.isNotEmpty()) confirmReset = true }, Modifier.align(Alignment.CenterEnd), size = 40.dp,
                )
            }
            AnimatedVisibility(
                warningVisible, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp),
                enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                Text(
                    stringResource(Res.string.edit_home_last_shortcut), color = GatePalette.textPrimary, style = GateType.meta,
                    modifier = Modifier.padding(horizontal = 24.dp).clip(RoundedCornerShape(18.dp)).background(GatePalette.toast)
                        .border(0.5.dp, GatePalette.stroke, RoundedCornerShape(18.dp)).clickable { warningVisible = false }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }

    GateConfirm(
        visible = confirmReset,
        title = stringResource(Res.string.edit_home_reset_title),
        message = stringResource(Res.string.edit_home_reset_message),
        confirmLabel = stringResource(Res.string.edit_home_reset),
        cancelLabel = stringResource(Res.string.edit_home_cancel),
        destructive = false,
        onConfirm = { onReset(); confirmReset = false },
        onDismiss = { confirmReset = false },
    )
}

@Composable
private fun ShortcutSectionHeader(title: String, subtitle: String, count: Int, first: Boolean) {
    Column(Modifier.padding(top = if (first) 8.dp else 22.dp, bottom = 4.dp, start = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = GatePalette.textPrimary, style = GateType.title)
            Spacer(Modifier.width(8.dp))
            Text(count.toString(), color = GatePalette.textSecondary, style = GateType.title)
        }
        Text(subtitle, color = GatePalette.textSecondary, style = GateType.meta, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ShortcutEditorRow(
    shortcut: HomeShortcut,
    communityManager: Boolean,
    shown: Boolean,
    layout: HomeLayout,
    listState: LazyListState,
    drag: ShortcutDragState,
    onMove: (String, Boolean, Int) -> Boolean,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDrop: () -> Unit
) {
    val appearance = shortcut.appearance(communityManager)
    val section = if (shown) layout.visible else layout.hidden
    val index = section.indexOf(shortcut.id)
    val active = drag.id == shortcut.id
    val handle = remember { ShortcutHandleCoordinates() }
    // Keep the recognizer alive across reorder recompositions and section changes.
    val start by rememberUpdatedState(onDragStart)
    val move by rememberUpdatedState(onDrag)
    val drop by rememberUpdatedState(onDrop)

    val shape = RoundedCornerShape(18.dp)
    val moveUp = stringResource(Res.string.edit_home_move_up)
    val moveDown = stringResource(Res.string.edit_home_move_down)
    val hideLabel = stringResource(Res.string.edit_home_hide, appearance.title)
    val addLabel = stringResource(Res.string.edit_home_add, appearance.title)
    val handleLabel = stringResource(Res.string.edit_home_handle, appearance.title)
    Row(
        modifier = Modifier.fillMaxWidth().zIndex(if (active) 1f else 0f)
            .graphicsLayer {
                if (active) {
                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == shortcut.id }
                    translationY = info?.let { drag.centerY - (it.offset + it.size / 2f) } ?: 0f
                    scaleX = 1.02f
                    scaleY = 1.02f
                }
            }
            .semantics {
                contentDescription = appearance.title
                customActions = buildList {
                    if (index > 0) add(CustomAccessibilityAction(moveUp) { onMove(shortcut.id, shown, index - 1) })
                    if (index < section.lastIndex) add(CustomAccessibilityAction(moveDown) { onMove(shortcut.id, shown, index + 1) })
                    add(CustomAccessibilityAction(if (shown) hideLabel else addLabel) {
                        onMove(shortcut.id, !shown, if (shown) layout.hidden.size else layout.visible.size)
                    })
                }
            }
            .shadow(if (active) 14.dp else 0.dp, shape, clip = false)
            .clip(shape).background(GatePalette.dock).border(0.5.dp, GatePalette.stroke, shape)
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(appearance.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(appearance.icon, null, tint = appearance.accent, modifier = Modifier.size(22.dp))
            }
            Text(appearance.title, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                style = GateType.body.copy(fontSize = 16.sp), color = GatePalette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box(
                Modifier.size(32.dp).clip(CircleShape)
                    .background(if (shown) GatePalette.glassStrong else GatePalette.success.copy(alpha = 0.18f))
                    .clickable { onMove(shortcut.id, !shown, if (shown) layout.hidden.size else layout.visible.size) }
                    .semantics { contentDescription = if (shown) hideLabel else addLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (shown) Icons.Rounded.Remove else Icons.Rounded.Add, null,
                    tint = if (shown) GatePalette.textSecondary else GatePalette.success, modifier = Modifier.size(18.dp))
            }
            Box(
                Modifier.size(48.dp).onGloballyPositioned { handle.value = it }.pointerInput(shortcut.id) {
                    fun pointerInViewport(position: Offset): Float? {
                        val viewport = drag.viewport?.takeIf { it.isAttached } ?: return null
                        val coordinates = handle.value?.takeIf { it.isAttached } ?: return null
                        return viewport.localPositionOf(coordinates, position).y
                    }
                    detectDragGestures(
                        onDragStart = { position -> pointerInViewport(position)?.let { start(it) } },
                        onDragCancel = { drag.id = null },
                        onDragEnd = { drop() },
                        // Absolute coordinates include touch slop and moving graphics layers.
                        // Summing drag deltas loses the initial slop and shifts the drop by a row.
                        onDrag = { change, _ ->
                            change.consume()
                            pointerInViewport(change.position)?.let { move(it) }
                        }
                    )
                }, contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.DragIndicator, handleLabel, tint = GatePalette.textSecondary)
            }
    }
}
