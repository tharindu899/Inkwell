package com.inkwell.notes.ui.screens

import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.inkwell.notes.model.Notebook
import com.inkwell.notes.model.NotebookSort
import com.inkwell.notes.ui.components.ConfirmDialog
import com.inkwell.notes.ui.components.EmptyState
import com.inkwell.notes.ui.components.InkButton
import com.inkwell.notes.ui.components.InkChip
import com.inkwell.notes.ui.components.InkFabButton
import com.inkwell.notes.ui.components.InkIconButton
import com.inkwell.notes.ui.components.InkSheet
import com.inkwell.notes.ui.components.InkTopBar
import com.inkwell.notes.ui.components.NotebookFormDialog
import com.inkwell.notes.ui.components.SheetItem
import com.inkwell.notes.ui.components.notebookIcon
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.components.staggeredEntrance
import com.inkwell.notes.ui.theme.Ink
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import com.inkwell.notes.ui.theme.Pastel
import com.inkwell.notes.ui.components.pastelFor
import com.inkwell.notes.ui.components.PastelCard
import com.inkwell.notes.ui.components.SortViewBar
import com.inkwell.notes.model.ViewMode
import com.inkwell.notes.util.parseHex

@Composable
fun NotebooksScreen(
    notebooks: List<Notebook>,
    totalCount: Int,
    noteCount: (String) -> Int,
    sort: NotebookSort,
    onSort: (NotebookSort) -> Unit,
    viewMode: ViewMode,
    onViewMode: (ViewMode) -> Unit,
    onOpen: (String) -> Unit,
    onSave: (id: String?, name: String, color: String, icon: String) -> Unit,
    onDelete: (String) -> Unit,
    openFormRequest: Boolean,
    onFormRequestHandled: () -> Unit,
) {
    val c = Ink.colors
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var query by remember { mutableStateOf("") }
    val shown = remember(notebooks, query) { if (query.isBlank()) notebooks else notebooks.filter { it.name.contains(query.trim(), ignoreCase = true) } }

    var formOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Notebook?>(null) }
    var menuFor by remember { mutableStateOf<Notebook?>(null) }
    var deleting by remember { mutableStateOf<Notebook?>(null) }

    // Home's FAB "New notebook" lands here and asks us to open the form.
    LaunchedEffect(openFormRequest) {
        if (openFormRequest) {
            editing = null
            formOpen = true
            onFormRequestHandled()
        }
    }

    fun newNotebook() {
        editing = null
        formOpen = true
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = top + 8.dp, bottom = bottom + 170.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
                InkTopBar("Notebooks", Modifier.staggeredEntrance(0))
            }
            item(key = "total", span = { GridItemSpan(maxLineSpan) }) {
                TotalBar(totalCount, Modifier.staggeredEntrance(1))
            }
            item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                SearchField(query, { query = it }, Modifier.staggeredEntrance(2))
            }
            item(key = "sort", span = { GridItemSpan(maxLineSpan) }) {
                SortViewBar(
                    viewMode, onViewMode, sort, NotebookSort.entries, { it.label }, ::notebookSortIcon, onSort,
                    Modifier.staggeredEntrance(2),
                )
            }
            if (shown.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (query.isBlank()) {
                            EmptyState("No notebooks yet", "Create one to keep related notes together.")
                            InkButton("New notebook", ::newNotebook)
                        } else {
                            EmptyState("No matches", "No notebook is named \"${query.trim()}\".")
                        }
                    }
                }
            }
            itemsIndexed(
                shown, key = { _, nb -> nb.id },
                span = { _, _ -> if (viewMode == ViewMode.Grid) GridItemSpan(1) else GridItemSpan(maxLineSpan) },
            ) { i, nb ->
                NotebookCard(
                    nb = nb,
                    count = noteCount(nb.id),
                    mode = viewMode,
                    onClick = { onOpen(nb.id) },
                    onMenu = { menuFor = nb },
                    modifier = Modifier.animateItem().staggeredEntrance(i + 2),
                )
            }
        }

        InkFabButton(
            Icons.Rounded.Add, "New notebook", ::newNotebook,
            Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = bottom + 106.dp),
        )
    }

    if (formOpen) {
        NotebookFormDialog(
            initial = editing,
            onSave = { name, color, icon ->
                onSave(editing?.id, name, color, icon)
                formOpen = false
            },
            onDismiss = { formOpen = false },
        )
    }

    menuFor?.let { nb ->
        InkSheet(nb.name, onDismiss = { menuFor = null }) { closeThen ->
            SheetItem(Icons.Rounded.Edit, "Edit notebook", { closeThen { editing = nb; formOpen = true } })
            SheetItem(Icons.Rounded.FolderOpen, "View notes", { closeThen { onOpen(nb.id) } })
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = c.border)
            SheetItem(Icons.Rounded.Delete, "Delete notebook", { closeThen { deleting = nb } }, danger = true)
        }
    }

    deleting?.let { nb ->
        ConfirmDialog(
            title = "Delete notebook?",
            text = "Notes in this notebook will not be deleted — they'll just become unorganised.",
            confirmLabel = "Delete",
            onConfirm = { onDelete(nb.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun TotalBar(count: Int, modifier: Modifier = Modifier) {
    val c = Ink.colors
    val shown by animateIntAsState(count, tween(700), label = "nbTotal")
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Total notebooks", color = c.subText, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text(shown.toString(), color = c.text, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Ink.colors
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(shape).background(c.surface).border(1.dp, c.border, shape).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = c.subText, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Search notebooks", color = c.subText, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun notebookSortIcon(s: NotebookSort): ImageVector = when (s) {
    NotebookSort.Name -> Icons.Rounded.SortByAlpha
    NotebookSort.Notes -> Icons.Rounded.Description
    NotebookSort.Created -> Icons.Rounded.ArrowDownward
}

/** Small pill with the number of notes in the notebook. */
@Composable
private fun CountPill(count: Int, pastel: Pastel) {
    Row(
        Modifier.clip(CircleShape).background(pastel.body.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(Icons.Rounded.Description, null, tint = pastel.body, modifier = Modifier.size(14.dp))
        Text(count.toString(), color = pastel.title, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * A notebook in the same pastel colours as the Home cards. The icon tile keeps the notebook's own colour, and the
 * number of notes sits at the top right next to the options button.
 */
@Composable
private fun NotebookCard(
    nb: Notebook, count: Int, mode: ViewMode, onClick: () -> Unit, onMenu: () -> Unit, modifier: Modifier = Modifier,
) {
    val tint = parseHex(nb.color)
    val pastel = pastelFor(nb.id)   // the same pastel palette and picking as the Home note cards
    val tile: @Composable (Int) -> Unit = { size ->
        Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(notebookIcon(nb.icon), null, tint = Color(0xFF1F1B16), modifier = Modifier.size((size / 2).dp))
        }
    }
    val more: @Composable () -> Unit = {
        Box(Modifier.size(36.dp).pressScale(onMenu), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MoreVert, "Notebook options", tint = pastel.body)
        }
    }
    if (mode == ViewMode.Compact) {
        val shape = RoundedCornerShape(22.dp)
        Row(
            modifier.fillMaxWidth().pressScale(onClick).clip(shape).background(pastel.container).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            tile(40)
            Text(nb.name, color = pastel.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            CountPill(count, pastel)
            more()
        }
    } else {
        PastelCard(pastel, modifier.fillMaxWidth(), onClick) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                tile(if (mode == ViewMode.Cards) 54 else 46)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    CountPill(count, pastel)
                    more()
                }
            }
            Spacer(Modifier.height(if (mode == ViewMode.Cards) 14.dp else 8.dp))
            Text(
                nb.name, color = pastel.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = if (mode == ViewMode.Cards) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            )
        }
    }
}
