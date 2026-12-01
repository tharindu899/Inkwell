package com.inkwell.notes.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.inkwell.notes.model.Note
import com.inkwell.notes.ui.theme.Ink
import com.inkwell.notes.ui.theme.InkDanger

/**
 * Which notes are selected in a list. Long-press a note to start selecting; while something is selected a tap
 * selects / unselects instead of opening the note. Unselecting the last note ends selection.
 */
@Stable
class NoteSelection {
    var ids by mutableStateOf<Set<String>>(emptySet())
        private set
    internal var onStart: () -> Unit = {}

    val active: Boolean get() = ids.isNotEmpty()
    operator fun contains(id: String): Boolean = id in ids

    fun toggle(id: String) { ids = if (id in ids) ids - id else ids + id }
    fun selectAll(all: Collection<String>) { ids = all.toSet() }
    fun clear() { ids = emptySet() }
    fun retainOnly(all: Collection<String>) {
        val keep = ids.filter { it in all }.toSet()
        if (keep != ids) ids = keep
    }

    /** Tap on a note row: select it while selecting, otherwise open it. */
    fun click(id: String, open: () -> Unit) { if (active) toggle(id) else open() }

    /** Long-press on a note row: start selecting (or toggle while already selecting). */
    fun longPress(id: String) {
        if (active) { toggle(id); return }
        ids = setOf(id)
        onStart()
    }
}

@Composable
fun rememberNoteSelection(): NoteSelection {
    val haptic = LocalHapticFeedback.current
    val sel = remember { NoteSelection() }
    sel.onStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    return sel
}

/** Round tick shown on a selected note. */
@Composable
fun SelectCheck(modifier: Modifier = Modifier, size: Int = 22) {
    val c = Ink.colors
    Box(modifier.size(size.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Check, "Selected", tint = c.onAccent, modifier = Modifier.size((size * 0.68f).dp))
    }
}

/**
 * Top bar that slides in while notes are selected: close, "N selected", select all, pin / unpin, delete (asks first).
 * Also makes the Back button end selection. Put it inside the screen's Box with `Modifier.align(Alignment.TopCenter)`.
 */
@Composable
fun SelectionOverlay(
    sel: NoteSelection,
    notes: List<Note>,
    onDelete: (Set<String>) -> Unit,
    onPin: (Set<String>, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Ink.colors
    val allIds = notes.map { it.id }
    val chosen = notes.filter { it.id in sel.ids }
    val allPinned = chosen.isNotEmpty() && chosen.all { it.pinned }
    // Notes that vanished (filter changed, deleted elsewhere) drop out of the selection.
    LaunchedEffect(allIds) { sel.retainOnly(allIds) }
    BackHandler(enabled = sel.active) { sel.clear() }
    var confirm by remember { mutableStateOf(false) }
    val count = sel.ids.size
    val lastCount = remember { intArrayOf(0) }
    if (count > 0) lastCount[0] = count
    val shape = RoundedCornerShape(28.dp)

    AnimatedVisibility(
        visible = sel.active,
        modifier = modifier.statusBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
        enter = slideInVertically(tween(220)) { -it } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(180)),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.22f))
                .clip(shape).background(c.surface).border(1.dp, c.border, shape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BarButton(Icons.Rounded.Close, "Cancel selection", c.text, c.bg) { sel.clear() }
            Text(
                "${lastCount[0]} selected", color = c.text, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
            BarButton(Icons.Rounded.SelectAll, "Select all", c.text, c.bg) {
                if (allIds.isNotEmpty() && sel.ids.size >= allIds.size) sel.clear() else sel.selectAll(allIds)
            }
            BarButton(Icons.Rounded.PushPin, if (allPinned) "Unpin selected" else "Pin selected", if (allPinned) c.bg else c.text, if (allPinned) c.text else c.bg) {
                val ids = sel.ids
                sel.clear()
                onPin(ids, !allPinned)
            }
            BarButton(Icons.Rounded.Delete, "Delete selected", Color.White, InkDanger) { confirm = true }
        }
    }

    if (confirm) {
        val n = sel.ids.size
        ConfirmDialog(
            title = if (n == 1) "Delete this note?" else "Delete $n notes?",
            text = if (n == 1) "This note will be permanently removed." else "These $n notes will be permanently removed.",
            confirmLabel = "Delete",
            onConfirm = {
                val ids = sel.ids
                confirm = false
                sel.clear()
                onDelete(ids)
            },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, tint: Color, bg: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(bg).pressScale(onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(21.dp)) }
}
