package com.inkwell.notes.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.runtime.CompositionLocalProvider
import com.inkwell.notes.editor.Kind
import com.inkwell.notes.editor.isHeading
import com.inkwell.notes.ui.editor.LocalLinkHandler
import com.inkwell.notes.ui.editor.rememberRangeSelect
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.AutoStories
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.inkwell.notes.data.InkStore
import com.inkwell.notes.editor.Ops
import com.inkwell.notes.editor.TextBlock
import com.inkwell.notes.model.Note
import com.inkwell.notes.ui.components.ConfirmDialog
import com.inkwell.notes.ui.components.InkButton
import com.inkwell.notes.ui.components.InkIconButton
import com.inkwell.notes.ui.components.InkSheet
import com.inkwell.notes.ui.components.InkTextField
import com.inkwell.notes.ui.components.TagAddButton
import com.inkwell.notes.ui.components.TagPickerDialog
import com.inkwell.notes.ui.components.TagPill
import com.inkwell.notes.ui.components.SheetItem
import com.inkwell.notes.ui.components.notebookIcon
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.editor.EditorController
import com.inkwell.notes.ui.editor.EditorStyle
import com.inkwell.notes.ui.editor.EditorToolbar
import com.inkwell.notes.ui.editor.ProvideEditorTextToolbar
import com.inkwell.notes.ui.editor.editorBlocks
import com.inkwell.notes.ui.theme.BodyFont
import com.inkwell.notes.ui.theme.DisplayFont
import com.inkwell.notes.ui.theme.Ink
import com.inkwell.notes.util.countWords
import com.inkwell.notes.util.formatRelative
import com.inkwell.notes.reminder.Reminders
import com.inkwell.notes.ui.components.ReminderDialog
import com.inkwell.notes.ui.components.formatReminder
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import kotlinx.coroutines.delay

/**
 * Note editor: title, notebook, tags and the rich block editor (see ui/editor).
 * The body is saved as the same HTML the web editor uses.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(store: InkStore, noteId: String, notebookId: String?, onBack: () -> Unit) {
    val c = Ink.colors
    val isNew = remember(noteId) { store.noteById(noteId) == null }
    var note by remember(noteId) {
        mutableStateOf(store.noteById(noteId) ?: store.newNote(notebookId, store.pendingNewTag).also { store.pendingNewTag = null })
    }
    val ctrl = remember(noteId) { EditorController(Ops.load(note.content)) { store.markdownMode } }
    val titleFocus = remember { FocusRequester() }
    var dirty by remember { mutableStateOf(false) }
    var syncedVersion by remember(noteId) { mutableStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var notebookSheet by remember { mutableStateOf(false) }
    var tagDialog by remember { mutableStateOf(false) }
    var reminderDialog by remember { mutableStateOf(false) }
    val editList = rememberLazyListState()
    val editRange = rememberRangeSelect(ctrl, editList)
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    var reading by rememberSaveable(noteId) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val view = LocalView.current

    fun commit() {
        val blank = note.title.isBlank() && note.content.isBlank()
        if (blank && store.noteById(note.id) == null) return
        store.saveNote(note)
        dirty = false
    }

    fun change(transform: (Note) -> Note) {
        note = transform(note).copy(updatedAt = System.currentTimeMillis())
        dirty = true
        if (store.autosave) commit()
    }

    /** Copies the editor document into the note (HTML) when it changed. */
    fun flush() {
        if (ctrl.version != syncedVersion) {
            syncedVersion = ctrl.version
            val html = ctrl.toHtml()
            change { it.copy(content = html, markdown = "") }
        }
    }

    /** Adds a tag by name. A name that already exists (any capitals) reuses the existing spelling. */
    fun addTag(raw: String) {
        val t = raw.trim().trimStart('#').trim()
        if (t.isEmpty()) return
        val known = store.tagCounts().firstOrNull { it.first.equals(t, ignoreCase = true) }?.first ?: t
        if (note.tags.none { it.equals(known, ignoreCase = true) }) change { it.copy(tags = it.tags + known) }
    }

    fun toggleTag(name: String) {
        change { n ->
            if (n.tags.any { it.equals(name, ignoreCase = true) }) n.copy(tags = n.tags.filterNot { it.equals(name, ignoreCase = true) })
            else n.copy(tags = n.tags + name)
        }
    }

    fun focusBody(atEnd: Boolean) {
        val target = (if (atEnd) ctrl.doc.blocks.lastOrNull { it is TextBlock } else ctrl.doc.blocks.firstOrNull { it is TextBlock }) as? TextBlock ?: return
        val pos = if (atEnd) target.text.length else 0
        ctrl.onSelection(target.id, pos, pos)
        ctrl.focus(target.id)
    }

    // Save shortly after the last change, and always when leaving.
    LaunchedEffect(ctrl.version) {
        if (ctrl.version != syncedVersion) {
            delay(700)
            flush()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { flush() }
    LaunchedEffect(noteId) {
        if (isNew) {
            delay(250)
            try { titleFocus.requestFocus() } catch (e: IllegalStateException) { }
        }
    }

    val goBack: () -> Unit = {
        flush()
        if (dirty && !store.autosave) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = !reading) { goBack() }
    BackHandler(enabled = reading) { reading = false }

    // Reading mode: hide the phone's status / navigation bars (swipe from the edge shows them briefly).
    DisposableEffect(reading) {
        var ctx = view.context
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
        val window = (ctx as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (reading) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    val bodyStyle = TextStyle(
        fontFamily = if (store.serifBody) DisplayFont else BodyFont,
        fontSize = store.fontSize.sp.sp,
        lineHeight = (store.fontSize.sp * 1.45f).sp,
        // Centre the glyphs inside the line box so the checkbox (centred on the line) lines up with the text.
        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
        ),
        color = c.text,
    )
    val notebook = store.notebook(note.notebookId)
    val words = remember(ctrl.version) { countWords(ctrl.toHtml()) }

    if (reading) {
        // The same note, shown as formatted Markdown. Built fresh each time, so nothing in the saved note changes.
        val readCtrl = remember { EditorController(Ops.markdownAll(ctrl.doc), readOnly = true, convert = false) { true } }
        val uriHandler = LocalUriHandler.current
        val readScope = rememberCoroutineScope()
        val readList = rememberLazyListState()
        val readRange = rememberRangeSelect(readCtrl, readList)
        val hasTitle = note.title.isNotBlank()
        // "#heading" links (a README's table of contents) scroll to that heading; other links open in the browser / mail app.
        val openLink: (String) -> Unit = { url ->
            if (url.startsWith("#")) {
                val target = try { java.net.URLDecoder.decode(url.removePrefix("#"), "UTF-8") } catch (e: Exception) { url.removePrefix("#") }.lowercase()
                val at = readCtrl.doc.blocks.indexOfFirst { it is TextBlock && it.kind.isHeading && headingSlug(it.text) == target }
                if (at >= 0) readScope.launch { readList.animateScrollToItem(at + if (hasTitle) 1 else 0) }
            } else {
                val u = if (url.startsWith("www.")) "https://$url" else url
                try { uriHandler.openUri(u) } catch (e: Exception) { }
            }
        }
        CompositionLocalProvider(LocalLinkHandler provides openLink) {
            ProvideEditorTextToolbar(readCtrl) {
                LazyColumn(
                    Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.displayCutout).then(readRange),
                    state = readList,
                    contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 40.dp, bottom = 80.dp),
                ) {
                    if (hasTitle) {
                        item(key = "readTitle") {
                            Text(note.title, color = c.text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 14.dp))
                        }
                    }
                    editorBlocks(readCtrl, EditorStyle(bodyStyle, false))
                }
            }
        }
        return
    }

    ProvideEditorTextToolbar(ctrl) {
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InkIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", goBack)
            Box(Modifier.weight(1f))
            if (!store.autosave) InkButton("Save", { flush(); commit() })
            InkIconButton(
                if (note.reminderAt != null) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                "Reminder", { reminderDialog = true },
            )
            InkIconButton(Icons.Rounded.AutoStories, "Reading mode", { flush(); focusManager.clearFocus(); reading = true })
            PinButton(note.pinned) {
                val next = (store.notes.filter { it.pinned && it.pinOrder != null }.maxOfOrNull { it.pinOrder ?: 0 } ?: -1) + 1
                change { it.copy(pinned = !it.pinned, pinOrder = if (!it.pinned) (it.pinOrder ?: next) else null) }
            }
            InkIconButton(Icons.Rounded.Delete, "Delete note", { confirmDelete = true })
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().then(editRange),
            state = editList,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
        ) {
            item(key = "meta") {
                Row(
                    Modifier.padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        Modifier.pressScale { notebookSheet = true }.clip(CircleShape).background(c.surface)
                            .border(1.dp, c.border, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(notebookIcon(notebook?.icon ?: "book"), null, tint = c.subText, modifier = Modifier.size(15.dp))
                        Text(notebook?.name ?: "No notebook", color = c.text, style = MaterialTheme.typography.labelLarge)
                    }
                    Text(formatRelative(note.updatedAt), color = c.subText, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (note.reminderAt != null) {
                item(key = "reminder") {
                    val at = note.reminderAt ?: 0L
                    val past = at <= System.currentTimeMillis()
                    Row(
                        Modifier.padding(bottom = 10.dp).pressScale { reminderDialog = true }.clip(CircleShape)
                            .background(c.surface).border(1.dp, c.border, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, null, tint = if (past) c.subText else c.accent, modifier = Modifier.size(15.dp))
                        Text(
                            (if (past) "Reminded " else "Reminder ") + formatReminder(appCtx, at),
                            color = if (past) c.subText else c.text, style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            item(key = "title") {
                BasicTextField(
                    value = note.title,
                    onValueChange = { v -> change { it.copy(title = v) } },
                    textStyle = MaterialTheme.typography.headlineMedium.copy(color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusBody(atEnd = false) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
                    decorationBox = { inner ->
                        Box {
                            if (note.title.isEmpty()) Text("Title", color = c.subText, style = MaterialTheme.typography.headlineMedium)
                            inner()
                        }
                    },
                )
            }
            item(key = "tags") {
                FlowRow(
                    Modifier.padding(top = 10.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    note.tags.forEach { tag ->
                        TagPill(tag, onRemove = { change { it.copy(tags = it.tags - tag) } })
                    }
                    TagAddButton({ tagDialog = true })
                }
            }
            editorBlocks(ctrl, EditorStyle(bodyStyle, store.spellcheck))
            item(key = "tail") {
                // Tapping the empty area under the note puts the caret at the end.
                Box(
                    Modifier.fillMaxWidth().height(180.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { focusBody(atEnd = true) },
                )
            }
        }

        Text(
            "$words words · ${if (dirty || ctrl.version != syncedVersion) "Unsaved changes" else "Saved"}",
            color = c.subText,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
        )
        EditorToolbar(ctrl, store.markdownMode, onToggleMarkdown = {
            val on = !store.markdownMode
            store.setPref("markdownMode", on)
            if (on) ctrl.applyMarkdownToAll() else ctrl.showAsPlainText()
        }, hiddenTools = store.hiddenTools, onToolHidden = { id, h -> store.setToolHidden(id, h) }, onShowAllTools = { store.showAllTools() })
    }
    }

    if (tagDialog) {
        val counts = store.tagCounts().toMutableList()
        note.tags.filter { t -> counts.none { it.first.equals(t, ignoreCase = true) } }.forEach { counts.add(it to 1) }
        TagPickerDialog(
            selected = note.tags,
            all = counts.sortedBy { it.first.lowercase() },
            onToggle = { toggleTag(it) },
            onCreate = { addTag(it) },
            onDismiss = { tagDialog = false },
        )
    }
    if (notebookSheet) {
        InkSheet("Notebook", onDismiss = { notebookSheet = false }) { closeThen ->
            SheetItem(Icons.Rounded.Close, "No notebook", { closeThen { change { it.copy(notebookId = null) } } })
            store.notebooks.forEach { nb ->
                SheetItem(notebookIcon(nb.icon), nb.name, { closeThen { change { it.copy(notebookId = nb.id) } } })
            }
        }
    }
    if (reminderDialog) {
        ReminderDialog(
            current = note.reminderAt,
            onSet = { ms ->
                reminderDialog = false
                change { it.copy(reminderAt = ms) }
                Reminders.schedule(appCtx, note.id, ms)
                if (!Reminders.notificationsAllowed(appCtx) && android.os.Build.VERSION.SDK_INT >= 33) {
                    askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                store.toast.show("Reminder set")
            },
            onClear = {
                reminderDialog = false
                change { it.copy(reminderAt = null) }
                Reminders.cancel(appCtx, note.id)
                store.toast.show("Reminder removed")
            },
            onDismiss = { reminderDialog = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this note?",
            text = "This note will be permanently removed.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                Reminders.cancel(appCtx, note.id)
                if (store.noteById(note.id) != null) store.deleteNote(note.id)
                onBack()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard changes?",
            text = "Your unsaved changes will be lost.",
            confirmLabel = "Discard",
            onConfirm = { confirmDiscard = false; onBack() },
            onDismiss = { confirmDiscard = false },
        )
    }
}

/** GitHub-style anchor of a heading: lower case, spaces become "-", emoji and punctuation are dropped ("✨ Highlights" -> "-highlights"). */
private fun headingSlug(text: String): String = buildString {
    for (ch in text.trim().lowercase()) {
        when {
            ch.isLetterOrDigit() || ch == '-' || ch == '_' -> append(ch)
            ch == ' ' -> append('-')
        }
    }
}

@Composable
private fun PinButton(pinned: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    Box(
        Modifier.pressScale(onClick).size(44.dp).clip(CircleShape)
            .background(if (pinned) c.accent else c.surface)
            .border(1.dp, if (pinned) c.accent else c.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.PushPin, if (pinned) "Unpin" else "Pin", tint = if (pinned) c.onAccent else c.text, modifier = Modifier.size(20.dp))
    }
}
