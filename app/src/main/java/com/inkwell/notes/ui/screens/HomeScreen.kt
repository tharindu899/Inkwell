package com.inkwell.notes.ui.screens

import com.inkwell.notes.util.activityLevels
import com.inkwell.notes.ui.components.ActivityGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkwell.notes.model.Note
import com.inkwell.notes.model.SortOrder
import com.inkwell.notes.ui.components.EmptyState
import com.inkwell.notes.ui.components.InkChip
import com.inkwell.notes.ui.components.InkFab
import com.inkwell.notes.ui.components.InkIconButton
import com.inkwell.notes.ui.components.PastelCard
import com.inkwell.notes.ui.components.SelectionOverlay
import com.inkwell.notes.ui.components.rememberNoteSelection
import com.inkwell.notes.ui.components.SectionLabel
import com.inkwell.notes.ui.components.StatCard
import com.inkwell.notes.ui.components.pastelFor
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.components.staggeredEntrance
import com.inkwell.notes.ui.theme.Ink
import com.inkwell.notes.ui.theme.Pastel
import com.inkwell.notes.util.formatRelative
import com.inkwell.notes.util.greetingText
import com.inkwell.notes.util.stripHtml

@Composable
fun HomeScreen(
    userName: String,
    notes: List<Note>,
    notebookCount: Int,
    sort: SortOrder,
    onSort: (SortOrder) -> Unit,
    onOpenNote: (String) -> Unit,
    onDeleteNotes: (Set<String>) -> Unit,
    onPinNotes: (Set<String>, Boolean) -> Unit,
    onProfile: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onNewNote: () -> Unit,
    onNewNotebook: () -> Unit,
    onCreateTag: (String) -> Unit,
) {
    val c = Ink.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pinned = notes.filter { it.pinned }.sortedBy { it.pinOrder ?: Int.MAX_VALUE }
    val others = notes.filter { !it.pinned }
    val words = notes.sumOf { it.wordCount }
    val full = StaggeredGridItemSpan.FullLine
    val sel = rememberNoteSelection()

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = top + 8.dp, bottom = bottom + 170.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "top", span = full) { HomeTopBar(userName, onProfile, onSearch, onSettings) }
            item(key = "activity", span = full) {
                ActivityCard(activityLevels(notes), Modifier.staggeredEntrance(1))
            }
            item(key = "sort", span = full) {
                Row(Modifier.fillMaxWidth().staggeredEntrance(2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SortOrder.entries.forEach { s -> InkChip(s.label, selected = s == sort, onClick = { onSort(s) }) }
                }
            }
            if (notes.isEmpty()) {
                item(key = "empty", span = full) {
                    EmptyState("No notes yet", "Tap + to write your first note.", Modifier.fillMaxWidth())
                }
            }
            if (pinned.isNotEmpty()) {
                item(key = "pinnedLabel", span = full) { SectionLabel("Pinned", Modifier.padding(top = 6.dp)) }
                pinned.firstOrNull()?.let { first ->
                    item(key = "wide-${first.id}", span = full) {
                        WideNoteCard(
                            first, pastelFor(first), { sel.click(first.id) { onOpenNote(first.id) } }, Modifier.staggeredEntrance(3),
                            selected = first.id in sel, onLongClick = { sel.longPress(first.id) },
                        )
                    }
                }
                itemsIndexed(pinned.drop(1), key = { _, n -> n.id }) { i, n ->
                    NoteCard(
                        n, pastelFor(n), 3 + (i % 2) * 2, { sel.click(n.id) { onOpenNote(n.id) } }, Modifier.staggeredEntrance(4 + i),
                        selected = n.id in sel, onLongClick = { sel.longPress(n.id) },
                    )
                }
            }
            if (others.isNotEmpty()) {
                item(key = "recentLabel", span = full) { SectionLabel("Recent", Modifier.padding(top = 6.dp)) }
                itemsIndexed(others, key = { _, n -> n.id }) { i, n ->
                    NoteCard(
                        n, pastelFor(n), 2 + (i % 3) * 2, { sel.click(n.id) { onOpenNote(n.id) } }, Modifier.staggeredEntrance(5 + i),
                        selected = n.id in sel, onLongClick = { sel.longPress(n.id) },
                    )
                }
            }
        }
        if (!sel.active) {
            InkFab(
                onNewNote = onNewNote,
                onNewNotebook = onNewNotebook,
                onCreateTag = onCreateTag,
                onSearch = onSearch,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = bottom + 106.dp),
            )
        }
        SelectionOverlay(sel, notes, onDeleteNotes, onPinNotes, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun ActivityCard(levels: List<Int>, modifier: Modifier = Modifier) {
    val c = Ink.colors
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Activity", color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("90 days", color = c.subText, style = MaterialTheme.typography.labelMedium)
        }
        ActivityGrid(levels)
    }
}

@Composable
private fun HomeTopBar(name: String, onProfile: () -> Unit, onSearch: () -> Unit, onSettings: () -> Unit) {
    val c = Ink.colors
    Row(Modifier.fillMaxWidth().staggeredEntrance(0), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.pressScale(onProfile).size(44.dp).clip(CircleShape).background(c.inverse),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.take(1).uppercase(), color = c.onInverse, style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("${greetingText()}, $name", color = c.subText, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("My Notes", color = c.text, style = MaterialTheme.typography.headlineMedium)
        }
        InkIconButton(Icons.Rounded.Search, "Search", onSearch)
        Box(Modifier.size(8.dp))
        InkIconButton(Icons.Rounded.Settings, "Settings", onSettings)
    }
}

@Composable
private fun WideNoteCard(
    note: Note, pastel: Pastel, onClick: () -> Unit, modifier: Modifier,
    selected: Boolean = false, onLongClick: (() -> Unit)? = null,
) {
    PastelCard(pastel, modifier.fillMaxWidth(), onClick, onLongClick, selected) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.PushPin, null, tint = pastel.body, modifier = Modifier.size(14.dp))
            Text("PINNED", color = pastel.body, style = MaterialTheme.typography.labelSmall)
        }
        Text(note.title.ifBlank { "Untitled" }, color = pastel.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(note.content.stripHtml(), color = pastel.body, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(formatRelative(note.updatedAt), color = pastel.body, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun NoteCard(
    note: Note, pastel: Pastel, lines: Int, onClick: () -> Unit, modifier: Modifier,
    selected: Boolean = false, onLongClick: (() -> Unit)? = null,
) {
    PastelCard(pastel, modifier.fillMaxWidth(), onClick, onLongClick, selected) {
        Text(note.title.ifBlank { "Untitled" }, color = pastel.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(note.content.stripHtml(), color = pastel.body, style = MaterialTheme.typography.bodyMedium, maxLines = lines, overflow = TextOverflow.Ellipsis)
        Text(formatRelative(note.updatedAt), color = pastel.body, style = MaterialTheme.typography.labelMedium)
    }
}
