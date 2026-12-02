package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material3.AlertDialog
import com.wa.beastclient.ui.icons.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.wa.beastclient.R
import com.wa.beastclient.domain.appearance.HomeAppearanceManager
import com.wa.beastclient.domain.appearance.mergeNavTabSubset
import com.wa.beastclient.domain.appearance.sanitizeNavTabOrder
import com.wa.beastclient.ui.theme.LocalWaColors

/** Icon shown for a bottom bar tab, shared by the bar and its editor. */
internal fun navTabIcon(tabId: Int): ImageVector = when (tabId) {
    4 -> Icons.Rounded.Groups
    1 -> Icons.Rounded.DataUsage
    6 -> Icons.Rounded.Campaign
    2 -> Icons.Rounded.Hub
    5 -> Icons.Rounded.Call
    3 -> Icons.Rounded.AccountCircle
    else -> Icons.Rounded.ChatBubble
}

@Composable
internal fun navTabLabel(tabId: Int): String = when (tabId) {
    4 -> stringResource(R.string.nav_groups)
    1 -> stringResource(R.string.nav_updates)
    6 -> stringResource(R.string.nav_channels)
    2 -> stringResource(R.string.nav_communities)
    5 -> stringResource(R.string.nav_calls)
    3 -> stringResource(R.string.nav_you)
    else -> stringResource(R.string.nav_chats)
}

/**
 * Shows or hides one bottom bar tab. The Groups tab only exists while chats and groups are
 * split, so showing or hiding it also flips that setting through [onSetSeparateGroups].
 */
fun setNavTabVisible(tabId: Int, visible: Boolean, onSetSeparateGroups: (Boolean) -> Unit) {
    if (tabId == 4) onSetSeparateGroups(visible)
    HomeAppearanceManager.update { cfg ->
        cfg.copy(hiddenNavTabs = if (visible) cfg.hiddenNavTabs - tabId else cfg.hiddenNavTabs + tabId)
    }
}

private val EditorRowHeight = 52.dp
private val EditorRowGap = 4.dp

/**
 * Editor for the bottom navigation bar: drag the handle on the left of a row to reorder
 * tabs, and use the switch to show or hide a tab. Changes apply to the bar right away.
 */
@Composable
fun NavBarEditorDialog(
    separateGroupsAndChats: Boolean,
    channelsAvailable: Boolean,
    onSetSeparateGroups: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val appearance by HomeAppearanceManager.config.collectAsState()

    val savedRows = sanitizeNavTabOrder(appearance.navTabOrder).filter { it != 6 || channelsAvailable }
    var rows by remember { mutableStateOf(savedRows) }
    var draggingId by remember { mutableStateOf<Int?>(null) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(savedRows) {
        if (draggingId == null) rows = savedRows
    }
    val rowStepPx = with(density) { (EditorRowHeight + EditorRowGap).toPx() }

    fun isVisible(tabId: Int): Boolean =
        if (tabId == 4) separateGroupsAndChats && 4 !in appearance.hiddenNavTabs else tabId !in appearance.hiddenNavTabs

    val visibleCount = rows.count { isVisible(it) }

    fun commitRows() {
        val finalRows = rows
        HomeAppearanceManager.update { cfg -> cfg.copy(navTabOrder = mergeNavTabSubset(cfg.navTabOrder, finalRows)) }
    }

    fun moveRow(tabId: Int, step: Int): Boolean {
        val from = rows.indexOf(tabId)
        val to = from + step
        if (from < 0 || to !in rows.indices) return false
        rows = rows.toMutableList().also { it[from] = it[to]; it[to] = tabId }
        return true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        title = {
            Text(stringResource(R.string.nav_edit_title), color = colors.textPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.nav_edit_hint),
                    color = colors.textSecondary,
                    fontSize = 12.5.sp
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(EditorRowGap)) {
                    rows.forEach { tabId ->
                        // Keyed by tab so a row (and its drag gesture) moves with the tab when rows
                        // swap, instead of the gesture jumping to whichever tab now sits in that slot (#389).
                        key(tabId) {
                        val label = navTabLabel(tabId)
                        val visible = isVisible(tabId)
                        val isDragging = draggingId == tabId
                        val moveUpLabel = stringResource(R.string.nav_edit_move_up)
                        val moveDownLabel = stringResource(R.string.nav_edit_move_down)
                        val handleLabel = stringResource(R.string.nav_edit_reorder_handle, label)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(EditorRowHeight)
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragging) dragOffsetPx else 0f
                                    shadowElevation = if (isDragging) 8.dp.toPx() else 0f
                                    shape = RoundedCornerShape(14.dp)
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isDragging) colors.appSurface else colors.appSurface.copy(alpha = 0.55f)
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .fillMaxHeight()
                                    .semantics {
                                        contentDescription = handleLabel
                                        customActions = listOf(
                                            CustomAccessibilityAction(moveUpLabel) {
                                                moveRow(tabId, -1).also { if (it) commitRows() }
                                            },
                                            CustomAccessibilityAction(moveDownLabel) {
                                                moveRow(tabId, 1).also { if (it) commitRows() }
                                            }
                                        )
                                    }
                                    .pointerInput(tabId) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingId = tabId
                                                dragOffsetPx = 0f
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragOffsetPx += amount.y
                                                if (dragOffsetPx > rowStepPx / 2 && moveRow(tabId, 1)) {
                                                    dragOffsetPx -= rowStepPx
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } else if (dragOffsetPx < -rowStepPx / 2 && moveRow(tabId, -1)) {
                                                    dragOffsetPx += rowStepPx
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            },
                                            onDragEnd = {
                                                commitRows()
                                                draggingId = null
                                                dragOffsetPx = 0f
                                            },
                                            onDragCancel = {
                                                commitRows()
                                                draggingId = null
                                                dragOffsetPx = 0f
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = null,
                                    tint = if (isDragging) colors.accentGreen else colors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .toggleable(
                                        value = visible,
                                        enabled = !(visible && visibleCount <= 1),
                                        role = Role.Switch,
                                        onValueChange = { checked ->
                                            setNavTabVisible(tabId, checked, onSetSeparateGroups)
                                        }
                                    )
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = navTabIcon(tabId),
                                    contentDescription = null,
                                    tint = if (visible) colors.textPrimary else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = label,
                                    color = if (visible) colors.textPrimary else colors.textSecondary,
                                    fontSize = 14.5.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = visible,
                                    enabled = !(visible && visibleCount <= 1),
                                    onCheckedChange = null,
                                    colors = SwitchDefaults.colors(
                                        checkedTrackColor = colors.accentGreen,
                                        checkedThumbColor = Color.White
                                    )
                                )
                            }
                        }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    HomeAppearanceManager.update { cfg ->
                        cfg.copy(hiddenNavTabs = emptySet(), navTabOrder = sanitizeNavTabOrder(emptyList()))
                    }
                }
            ) {
                Text(stringResource(R.string.nav_edit_restore), color = colors.textSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.nav_edit_done), color = colors.accentGreen)
            }
        }
    )
}
