package com.inkwell.notes.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkwell.notes.model.Note
import com.inkwell.notes.model.SortOrder
import com.inkwell.notes.model.ViewMode
import com.inkwell.notes.ui.theme.Ink
import com.inkwell.notes.ui.theme.Pastel
import com.inkwell.notes.util.formatRelative
import com.inkwell.notes.util.stripHtml

private fun modeIcon(m: ViewMode): ImageVector = when (m) {
    ViewMode.Cards -> Icons.Rounded.ViewAgenda
    ViewMode.Compact -> Icons.AutoMirrored.Rounded.ViewList
    ViewMode.Grid -> Icons.Rounded.GridView
}

private fun sortIcon(s: SortOrder): ImageVector = when (s) {
    SortOrder.Modified, SortOrder.Created -> Icons.Rounded.ArrowDownward
    SortOrder.Title -> Icons.Rounded.SortByAlpha
    SortOrder.Tags -> Icons.Rounded.Sell
}

/** Layout switcher + note sort menu (Home, Notebook, Tags pages). */
@Composable
fun ViewModeBar(
    mode: ViewMode,
    onMode: (ViewMode) -> Unit,
    sort: SortOrder,
    onSort: (SortOrder) -> Unit,
    modifier: Modifier = Modifier,
) = SortViewBar(mode, onMode, sort, SortOrder.entries, { it.label }, ::sortIcon, onSort, modifier)

/**
 * Layout switcher (cards / list / grid) on the left and the sort button on the right, as one row.
 * The sort button opens a small menu with the sort choices ([options], shown with [label] and [icon]).
 */
@Composable
fun <T> SortViewBar(
    mode: ViewMode,
    onMode: (ViewMode) -> Unit,
    sort: T,
    options: List<T>,
    label: (T) -> String,
    icon: (T) -> ImageVector,
    onSort: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Ink.colors
    var menu by remember { mutableStateOf(false) }
    val pill = RoundedCornerShape(26.dp)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(pill).background(c.surface).border(1.dp, c.border, pill).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ViewMode.entries.forEach { m ->
                val on = m == mode
                val bg by animateColorAsState(if (on) c.inverse else Color.Transparent, tween(220), label = "modeBg")
                Box(
                    Modifier.width(48.dp).height(38.dp).clip(RoundedCornerShape(22.dp)).background(bg).pressScale { onMode(m) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(modeIcon(m), m.label, tint = if (on) c.onInverse else c.subText, modifier = Modifier.size(22.dp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Box {
            Row(
                Modifier.clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
                    .pressScale { menu = true }.padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon(sort), null, tint = c.subText, modifier = Modifier.size(18.dp))
                Text(label(sort), color = c.subText, style = MaterialTheme.typography.labelLarge)
            }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                containerColor = c.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, c.border),
            ) {
                options.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(label(s), color = c.text, style = MaterialTheme.typography.bodyLarge) },
                        leadingIcon = { Icon(icon(s), null, tint = c.subText, modifier = Modifier.size(20.dp)) },
                        trailingIcon = { if (s == sort) Icon(Icons.Rounded.Check, null, tint = c.accent, modifier = Modifier.size(18.dp)) },
                        onClick = { menu = false; onSort(s) },
                    )
                }
            }
        }
    }
}

/** Big pastel card (title, two lines of text, time). Shows a PINNED label when the note is pinned. */
@Composable
fun WideNoteCard(
    note: Note, pastel: Pastel, onClick: () -> Unit, modifier: Modifier = Modifier,
    selected: Boolean = false, onLongClick: (() -> Unit)? = null,
) {
    PastelCard(pastel, modifier.fillMaxWidth(), onClick, onLongClick, selected) {
        if (note.pinned) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.PushPin, null, tint = pastel.body, modifier = Modifier.size(14.dp))
                Text("PINNED", color = pastel.body, style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(note.title.ifBlank { "Untitled" }, color = pastel.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(note.content.stripHtml(), color = pastel.body, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(formatRelative(note.updatedAt), color = pastel.body, style = MaterialTheme.typography.labelMedium)
    }
}

/** Smaller pastel card for the 2-column grid. */
@Composable
fun NoteCard(
    note: Note, pastel: Pastel, lines: Int, onClick: () -> Unit, modifier: Modifier = Modifier,
    selected: Boolean = false, onLongClick: (() -> Unit)? = null,
) {
    PastelCard(pastel, modifier.fillMaxWidth(), onClick, onLongClick, selected) {
        Text(note.title.ifBlank { "Untitled" }, color = pastel.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(note.content.stripHtml(), color = pastel.body, style = MaterialTheme.typography.bodyMedium, maxLines = lines, overflow = TextOverflow.Ellipsis)
        Text(formatRelative(note.updatedAt), color = pastel.body, style = MaterialTheme.typography.labelMedium)
    }
}

/** One full-width note in the Cards or List layout (tap opens, long-press selects). */
@Composable
fun NoteEntry(mode: ViewMode, note: Note, sel: NoteSelection, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val click = { sel.click(note.id) { onOpen(note.id) } }
    val long = { sel.longPress(note.id) }
    if (mode == ViewMode.Cards) {
        WideNoteCard(note, pastelFor(note), click, modifier, selected = note.id in sel, onLongClick = long)
    } else {
        NoteListItem(note, click, modifier, selected = note.id in sel, onLongClick = long)
    }
}

/** Notes in the chosen layout, for pages built on a LazyColumn. The grid is drawn as rows of two cards. */
fun LazyListScope.noteItems(
    notes: List<Note>,
    mode: ViewMode,
    sel: NoteSelection,
    onOpen: (String) -> Unit,
    firstIndex: Int = 2,
) {
    if (mode == ViewMode.Grid) {
        itemsIndexed(notes.chunked(2), key = { _, row -> row.first().id }) { i, row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).animateItem().staggeredEntrance(i + firstIndex),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { n ->
                    NoteCard(
                        n, pastelFor(n), 4, { sel.click(n.id) { onOpen(n.id) } },
                        Modifier.weight(1f).fillMaxHeight(),
                        selected = n.id in sel, onLongClick = { sel.longPress(n.id) },
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        itemsIndexed(notes, key = { _, n -> n.id }) { i, n ->
            NoteEntry(mode, n, sel, onOpen, Modifier.animateItem().staggeredEntrance(i + firstIndex))
        }
    }
}
