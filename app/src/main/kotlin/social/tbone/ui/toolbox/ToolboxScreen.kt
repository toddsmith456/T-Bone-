package social.tbone.ui.toolbox

import dev.meadowmark.material.birchIvyToolroom
import dev.meadowmark.material.ivyFrame
import social.tbone.ui.theme.appBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import social.tbone.ui.theme.BonyColors
import social.tbone.ui.theme.BonyType
import social.tbone.updates.LocalUpdateAvailable

/** Uniform tool row height in dp — used for drag math. */
private val TOOL_ROW_HEIGHT = 78.dp

/**
 * The Toolbox tab. Tools can be reordered by LONG-PRESSING a tool and
 * dragging it up or down; the order is persisted. If a toolbox PIN is enabled
 * it is asked once per visit to the toolbox from the main menu (rememberSaveable
 * keeps it unlocked while moving between toolbox sub-screens); the duress PIN
 * wipes the toolbox. Screenshot blocking is handled app-wide by MainActivity.
 */
@Composable
fun ToolboxScreen(
    onBack: () -> Unit,
    onNotes: () -> Unit,
    onBookmarks: () -> Unit,
    onAudioPlayer: () -> Unit,
    onVoiceRecorder: () -> Unit,
    onGeohashChannels: () -> Unit,
    onCalendar: () -> Unit,
    onWallet: () -> Unit,
    onUpdateCenter: () -> Unit,
    onFollowLists: () -> Unit,
    onFeedViewer: () -> Unit,
    onSteakLeaderboard: () -> Unit,
    onToolboxSettings: () -> Unit,
    viewModel: ToolboxViewModel = hiltViewModel(),
    lockViewModel: ToolboxLockViewModel = hiltViewModel(),
) {
    val savedOrder by viewModel.toolOrder.collectAsStateWithLifecycle()
    val isLocked by lockViewModel.isLocked.collectAsStateWithLifecycle()
    val hasPendingSteaks by viewModel.hasPendingSteaks.collectAsStateWithLifecycle()

    val hasUpdate = LocalUpdateAvailable.current

    // One short request instead of a session-long live subscription (see
    // SteakRepository.refreshPendingBadge).
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.refreshPendingSteaks() }

    if (isLocked) {
        ToolboxLockScreen(onUnlocked = { lockViewModel.unlock() })
        return
    }

    // Tools keyed by id, built here so the click handlers are in scope.
    val toolsById: Map<String, ToolEntry> = buildMap {
        // Short descriptions fit the available row width in both themes.
        put("notes", ToolEntry(Icons.Outlined.EditNote, "encrypted notes",
            "notes, lists & attachments", onNotes))
        put("bookmarks", ToolEntry(Icons.Outlined.BookmarkBorder, "bookmarks",
            "encrypted saves & quotes", onBookmarks))
        put("audio", ToolEntry(Icons.Outlined.Audiotrack, "audio player",
            "playlists & #TboneMusic", onAudioPlayer))
        put("voice", ToolEntry(Icons.Outlined.Mic, "voice recorder",
            "record & share voice notes", onVoiceRecorder))
        put("geohash", ToolEntry(Icons.Outlined.Place, "geohash channels",
            "anonymous local channels", onGeohashChannels))
        put("calendar", ToolEntry(Icons.Outlined.CalendarMonth, "calendar",
            "private local calendar", onCalendar))
        put("wallet", ToolEntry(Icons.Outlined.Bolt, "wallet tool",
            "Lightning zaps & Monero xaps", onWallet))
        put("updates", ToolEntry(Icons.Outlined.Update, "update center",
            "check & install updates", onUpdateCenter, hasBadge = hasUpdate))
        put("followlists", ToolEntry(Icons.Outlined.Groups, "follow lists",
            "following, followers & mutes", onFollowLists))
        put("feedviewer", ToolEntry(Icons.AutoMirrored.Outlined.Article, "feed viewer",
            "read any feed without saving it", onFeedViewer))
        put("steaks", ToolEntry(
            icon = Icons.Outlined.Bolt,
            title = "steak leaderboard",
            subtitle = "daily steaks & verified rankings",
            onClick = onSteakLeaderboard,
            hasBadge = hasPendingSteaks,
            customIcon = { social.tbone.ui.components.SteakIcon(size = 24.dp, contentDescription = null) },
        ))

    }

    // Ordered tool list (persisted; falls back to the default until set).
    val order = remember(savedOrder, toolsById.keys) {
        val o = savedOrder.filter { it in toolsById }
            .let { if (it.isEmpty()) viewModel.defaultToolOrder.filter { id -> id in toolsById } else it }
        // Include any tools not yet in the saved order (e.g. added later).
        (o + toolsById.keys.filter { it !in o }).toMutableList()
    }
    var currentOrder by remember(savedOrder, toolsById.keys) { mutableStateOf(order.toList()) }

    // Drag state.
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var containerTopPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val rowHeight = TOOL_ROW_HEIGHT * density.fontScale.coerceAtLeast(1f)
    val rowHeightPx = with(density) { rowHeight.toPx() }

    val tools = currentOrder.mapNotNull { id -> toolsById[id]?.let { id to it } }


    fun persist(order: List<String>) {
        viewModel.setToolOrder(order)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.birchIvyToolroom(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.Bg))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .onGloballyPositioned { containerTopPx = it.positionInWindow().y.roundToInt() },
    ) {
        // ── Top bar with gear (toolbox settings) ──────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "←",
                style = BonyType.body.copy(color = BonyColors.TextMute),
                modifier = Modifier.clickable { onBack() },
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "toolbox",
                style = BonyType.body.copy(color = BonyColors.Text),
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .appBorder(1.dp, BonyColors.Rule)
                    .clickable(onClick = onToolboxSettings)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Toolbox settings",
                    tint = BonyColors.TextMute,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BonyColors.Rule))

        Text(
            text = "long-press a tool to reorder",
            style = BonyType.caption.copy(color = BonyColors.TextMute),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )

        // ── Reorderable tool rows ─────────────────────────────────────────────
        tools.forEachIndexed { index, (toolId, tool) ->
            val isDragging = index == draggingIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.ivyFrame(dev.meadowmark.theme.Meadowmark.colors) else Modifier)
                    .zIndex(if (isDragging) 1f else 0f)
                    .offset { IntOffset(0, if (isDragging) dragOffsetPx.roundToInt() else 0) }
                    .pointerInput(toolId, index) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingIndex = index
                                dragOffsetPx = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffsetPx += amount.y
                            },
                            onDragEnd = {
                                if (draggingIndex >= 0) {
                                    val target = (draggingIndex + (dragOffsetPx / rowHeightPx).roundToInt())
                                        .coerceIn(0, currentOrder.lastIndex)
                                    if (target != draggingIndex) {
                                        val reordered = currentOrder.toMutableList()
                                        val item = reordered.removeAt(draggingIndex)
                                        reordered.add(target, item)
                                        currentOrder = reordered
                                        persist(reordered)
                                    }
                                    draggingIndex = -1
                                    dragOffsetPx = 0f
                                }
                            },
                            onDragCancel = {
                                draggingIndex = -1
                                dragOffsetPx = 0f
                            },
                        )
                    },
            ) {
                ToolRow(
                    icon = tool.icon,
                    title = tool.title,
                    subtitle = tool.subtitle,
                    onClick = tool.onClick,
                    hasBadge = tool.hasBadge,
                    customIcon = tool.customIcon,
                    jewelIcon = if (tool.customIcon == null && dev.meadowmark.theme.Meadowmark.active) jewelForTool(toolId) else null,
                )
            }
            // Drop indicator while dragging.
            if (isDragging && dragOffsetPx != 0f) {
                val target = (draggingIndex + (dragOffsetPx / rowHeightPx).roundToInt())
                    .coerceIn(0, currentOrder.lastIndex)
                if (target != draggingIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(BonyColors.Accent)
                            .offset { IntOffset(0, (target * rowHeightPx).roundToInt()) },
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "more tools coming soon",
            style = BonyType.caption.copy(color = BonyColors.TextMute),
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        // Meadowmark dock floats over this screen; keep the last row clear.
        if (dev.meadowmark.theme.Meadowmark.active) Spacer(Modifier.height(96.dp))
    }
}

private fun jewelForTool(id: String): ImageVector = when (id) {
    "notes" -> dev.meadowmark.icons.JewelGarden.forgetMeNot
    "bookmarks" -> dev.meadowmark.icons.JewelGarden.morningGlory
    "audio" -> dev.meadowmark.icons.JewelGarden.lilyOfTheValley
    "voice" -> dev.meadowmark.icons.JewelGarden.beeBalm
    "geohash" -> dev.meadowmark.icons.JewelGarden.pansy
    "calendar" -> dev.meadowmark.icons.JewelGarden.dandelion
    "wallet" -> dev.meadowmark.icons.JewelGarden.buttercup
    "updates" -> dev.meadowmark.icons.JewelGarden.sunflower
    "followlists" -> dev.meadowmark.icons.JewelGarden.clover
    "feedviewer" -> dev.meadowmark.icons.JewelGarden.daisy
    else -> dev.meadowmark.icons.JewelGarden.hop
}

private data class ToolEntry(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit,
    val hasBadge: Boolean = false,
    val customIcon: (@Composable () -> Unit)? = null,
)

@Composable
internal fun ToolRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    hasBadge: Boolean = false,
    customIcon: (@Composable () -> Unit)? = null,
    jewelIcon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .appBorder(1.dp, BonyColors.Rule)
                .then(if (dev.meadowmark.theme.Meadowmark.active) Modifier.ivyFrame(dev.meadowmark.theme.Meadowmark.colors) else Modifier.background(BonyColors.SurfaceAlt)),
            contentAlignment = Alignment.Center,
        ) {
            if (customIcon != null) {
                customIcon()
            } else if (jewelIcon != null) {
                dev.meadowmark.components.FlowerIcon(
                    imageVector = jewelIcon,
                    contentDescription = null,
                    active = true,
                    size = 24.dp,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = BonyColors.Accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            if (hasBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(8.dp)
                        .background(BonyColors.Accent, androidx.compose.foundation.shape.CircleShape)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = BonyType.body.copy(color = BonyColors.Text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            // Reserve enough vertical room for the Youniversal font's glyphs.
            Text(
                subtitle,
                style = BonyType.meta.copy(color = BonyColors.TextMute),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text("≡", style = BonyType.body.copy(color = BonyColors.TextMute))
    }
}
