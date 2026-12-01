package com.inkwell.notes.ui.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatClear
import androidx.compose.material.icons.rounded.FormatIndentDecrease
import androidx.compose.material.icons.rounded.FormatIndentIncrease
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.StrikethroughS
import androidx.compose.material.icons.rounded.Subscript
import androidx.compose.material.icons.rounded.Superscript
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.inkwell.notes.editor.Align
import com.inkwell.notes.editor.DividerBlock
import com.inkwell.notes.editor.Fmt
import com.inkwell.notes.editor.ImageBlock
import com.inkwell.notes.editor.Kind
import com.inkwell.notes.editor.Ops
import com.inkwell.notes.editor.isList
import com.inkwell.notes.ui.components.InkButton
import com.inkwell.notes.ui.components.InkButtonStyle
import com.inkwell.notes.ui.components.InkDialog
import com.inkwell.notes.ui.components.InkTextField
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.theme.Ink
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The formatting bar above the keyboard. Same tools and order as the web editor, including table, photo and drawing. */
@Composable
fun EditorToolbar(
    ctrl: EditorController,
    markdownOn: Boolean,
    onToggleMarkdown: () -> Unit,
    hiddenTools: List<String> = emptyList(),
    onToolHidden: (id: String, hidden: Boolean) -> Unit = { _, _ -> },
    onShowAllTools: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = Ink.colors
    val doc = ctrl.doc
    val cur = doc.current
    val fmt = Ops.activeFmt(doc)
    val kind = cur?.kind
    val inCode = kind == Kind.Code
    var linkDialog by remember { mutableStateOf(false) }
    var tableDialog by remember { mutableStateOf(false) }
    var drawingDialog by remember { mutableStateOf(false) }
    var customizeDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val src = withContext(Dispatchers.IO) { ImageCodec.fromUri(context, uri) }
                if (src != null) ctrl.insertBlock(ImageBlock(src = src, alt = "image", width = 260))
                else cur?.let { ctrl.focus(it.id) }
            }
        } else cur?.let { ctrl.focus(it.id) }
    }

    // Every tool in groups. Tools the user switched off (customise button) are skipped; a divider only shows between groups that still have tools.
    val groups: List<List<ToolItem>> = listOf(
        buildList {
            add(ToolItem("selectall", "Select all", Icons.Rounded.SelectAll, active = ctrl.allSelected) { ctrl.toggleSelectAll() })
            if (ctrl.hasSelection) {
                // After Select all this is the whole note; after dragging across lines it is just the dragged text.
                add(ToolItem("copyall", "Copy", Icons.Rounded.ContentCopy, hideable = false) { clipboard.setText(AnnotatedString(ctrl.selectionText())) })
                add(ToolItem("cutall", "Cut", Icons.Rounded.ContentCut, hideable = false) {
                    clipboard.setText(AnnotatedString(ctrl.selectionText()))
                    ctrl.deleteSelection()
                })
            }
        },
        listOf(
            ToolItem("undo", "Undo", Icons.Rounded.Undo, enabled = ctrl.canUndo) { ctrl.undo() },
            ToolItem("redo", "Redo", Icons.Rounded.Redo, enabled = ctrl.canRedo) { ctrl.redo() },
        ),
        listOf(ToolItem("md", "Markdown shortcuts", text = "MD", active = markdownOn) { onToggleMarkdown() }),
        listOf(
            ToolItem("bold", "Bold", Icons.Rounded.FormatBold, active = fmt and Fmt.BOLD != 0, enabled = !inCode) { ctrl.toggleFmt(Fmt.BOLD) },
            ToolItem("italic", "Italic", Icons.Rounded.FormatItalic, active = fmt and Fmt.ITALIC != 0, enabled = !inCode) { ctrl.toggleFmt(Fmt.ITALIC) },
            ToolItem("underline", "Underline", Icons.Rounded.FormatUnderlined, active = fmt and Fmt.UNDERLINE != 0, enabled = !inCode) { ctrl.toggleFmt(Fmt.UNDERLINE) },
            ToolItem("strike", "Strikethrough", Icons.Rounded.StrikethroughS, active = fmt and Fmt.STRIKE != 0, enabled = !inCode) { ctrl.toggleFmt(Fmt.STRIKE) },
        ),
        listOf(
            ToolItem("h1", "Heading 1", text = "H1", active = kind == Kind.H1) { ctrl.toggleKind(Kind.H1) },
            ToolItem("h2", "Heading 2", text = "H2", active = kind == Kind.H2) { ctrl.toggleKind(Kind.H2) },
            ToolItem("h3", "Heading 3", text = "H3", active = kind == Kind.H3) { ctrl.toggleKind(Kind.H3) },
            ToolItem("paragraph", "Paragraph", text = "¶", active = kind == Kind.Paragraph) {
                if (kind != Kind.Paragraph && kind != null) ctrl.toggleKind(kind)
            },
        ),
        listOf(
            ToolItem("bullet", "Bullet list", Icons.Rounded.FormatListBulleted, active = kind == Kind.Bullet) { ctrl.toggleKind(Kind.Bullet) },
            ToolItem("numbered", "Numbered list", Icons.Rounded.FormatListNumbered, active = kind == Kind.Numbered) { ctrl.toggleKind(Kind.Numbered) },
            ToolItem("checklist", "Checklist", Icons.Rounded.Checklist, active = kind == Kind.Check) { ctrl.toggleKind(Kind.Check) },
            ToolItem("quote", "Quote", Icons.Rounded.FormatQuote, active = kind == Kind.Quote) { ctrl.toggleKind(Kind.Quote) },
        ),
        listOf(
            ToolItem("alignleft", "Align left", Icons.Rounded.FormatAlignLeft, active = cur?.align == Align.Left && !inCode, enabled = !inCode && kind?.isList != true) { ctrl.setAlign(Align.Left) },
            ToolItem("aligncenter", "Align center", Icons.Rounded.FormatAlignCenter, active = cur?.align == Align.Center, enabled = !inCode && kind?.isList != true) { ctrl.setAlign(Align.Center) },
            ToolItem("alignright", "Align right", Icons.Rounded.FormatAlignRight, active = cur?.align == Align.Right, enabled = !inCode && kind?.isList != true) { ctrl.setAlign(Align.Right) },
            ToolItem("indent", "Indent", Icons.Rounded.FormatIndentIncrease, enabled = kind?.isList == true) { ctrl.indent(1) },
            ToolItem("outdent", "Outdent", Icons.Rounded.FormatIndentDecrease, enabled = kind?.isList == true) { ctrl.indent(-1) },
        ),
        listOf(
            ToolItem("highlight", "Highlight", Icons.Rounded.Highlight, active = fmt and Fmt.MARK != 0, enabled = !inCode) { ctrl.toggleFmt(Fmt.MARK) },
            ToolItem("datetime", "Insert date and time", Icons.Rounded.Schedule, enabled = !inCode) {
                ctrl.insertText(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date()))
            },
            ToolItem("superscript", "Superscript", Icons.Rounded.Superscript, active = fmt and Fmt.SUP != 0, enabled = !inCode) { ctrl.toggleFmt(Fmt.SUP) },
            ToolItem("subscript", "Subscript", Icons.Rounded.Subscript, active = fmt and Fmt.SUB != 0, enabled = !inCode) { ctrl.toggleFmt(Fmt.SUB) },
        ),
        listOf(
            ToolItem("link", "Link", Icons.Rounded.Link, active = Ops.linkAtSelection(doc) != null, enabled = !inCode) { linkDialog = true },
            ToolItem("divider", "Divider", Icons.Rounded.HorizontalRule) { ctrl.insertBlock(DividerBlock()) },
            ToolItem("table", "Table", Icons.Rounded.TableChart) { tableDialog = true },
            ToolItem("image", "Image", Icons.Rounded.Image) {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            ToolItem("drawing", "Drawing", Icons.Rounded.Brush) { drawingDialog = true },
            ToolItem("code", "Inline code", Icons.Rounded.Code, active = fmt and Fmt.CODE != 0, enabled = !inCode) { ctrl.toggleFmt(Fmt.CODE) },
            ToolItem("codeblock", "Code block", Icons.Rounded.Terminal, active = inCode) { ctrl.toggleKind(Kind.Code) },
            ToolItem("clear", "Clear formatting", Icons.Rounded.FormatClear, enabled = !inCode) { ctrl.clearFormat() },
        ),
    )
    val visibleGroups = groups.map { g -> g.filter { !it.hideable || it.id !in hiddenTools } }.filter { it.isNotEmpty() }

    // Floating dock: a rounded pill with a soft shadow that hovers above the keyboard / nav bar,
    // matching the bottom navigation pill used on the other screens.
    val dockShape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(10.dp, dockShape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.22f))
                .clip(dockShape)
                .background(c.surface)
                .border(1.dp, c.border, dockShape)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            visibleGroups.forEachIndexed { gi, g ->
                if (gi > 0) Sep()
                g.forEach { t ->
                    if (t.text != null) TextTool(t.text, t.label, t.active, t.onClick)
                    else Tool(t.icon!!, t.label, t.active, t.enabled, t.onClick)
                }
            }
            if (visibleGroups.isNotEmpty()) Sep()
            Tool(Icons.Rounded.Tune, "Customize toolbar") { customizeDialog = true }
        }
    }

    if (customizeDialog) {
        ToolbarCustomizeDialog(
            groups = groups.map { g -> g.filter { it.hideable } }.filter { it.isNotEmpty() },
            hidden = hiddenTools,
            onToggle = onToolHidden,
            onShowAll = onShowAllTools,
            onDismiss = { customizeDialog = false; cur?.let { ctrl.focus(it.id) } },
        )
    }
    if (tableDialog) {
        InsertTableDialog(
            onInsert = { r, k -> tableDialog = false; ctrl.insertTable(r, k) },
            onDismiss = { tableDialog = false; cur?.let { ctrl.focus(it.id) } },
        )
    }
    if (drawingDialog) {
        DrawingDialog(
            onDismiss = { drawingDialog = false; cur?.let { ctrl.focus(it.id) } },
            onDone = { src, w ->
                drawingDialog = false
                ctrl.insertBlock(ImageBlock(src = src, alt = "drawing", width = w, drawing = true))
            },
        )
    }
    if (linkDialog) {
        LinkDialog(
            initial = Ops.linkAtSelection(doc) ?: "",
            onApply = { url ->
                linkDialog = false
                ctrl.setLink(url)
                cur?.let { ctrl.focus(it.id) }
            },
            onDismiss = { linkDialog = false; cur?.let { ctrl.focus(it.id) } },
        )
    }
}

@Composable
private fun Sep() {
    Box(Modifier.padding(horizontal = 5.dp).width(1.dp).height(20.dp).clip(CircleShape).background(Ink.colors.border))
}

@Composable
private fun Tool(icon: ImageVector, desc: String, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Ink.colors
    val bg by animateColorAsState(if (active) c.inverse else androidx.compose.ui.graphics.Color.Transparent, tween(160), label = "toolBg")
    val fg by animateColorAsState(if (active) c.onInverse else c.text, tween(160), label = "toolFg")
    Box(
        Modifier
            .alpha(if (enabled) 1f else 0.35f)
            .then(if (enabled) Modifier.pressScale(onClick) else Modifier)
            .size(40.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = fg, modifier = Modifier.size(21.dp)) }
}

@Composable
private fun TextTool(label: String, desc: String, active: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    val bg by animateColorAsState(if (active) c.inverse else androidx.compose.ui.graphics.Color.Transparent, tween(160), label = "textToolBg")
    val fg by animateColorAsState(if (active) c.onInverse else c.text, tween(160), label = "textToolFg")
    Box(
        Modifier.pressScale(onClick).size(40.dp).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = fg, style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun LinkDialog(initial: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Ink.colors
    var url by remember { mutableStateOf(initial) }
    InkDialog(onDismiss) {
        Text(if (initial.isEmpty()) "Insert link" else "Edit link", color = c.text, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text("Select some text first, or the link text will be the address.", color = c.subText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))
        InkTextField(url, { url = it }, "https://example.com", onDone = { onApply(url) })
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (initial.isNotEmpty()) InkButton("Remove", { onApply("") }, Modifier.weight(1f), InkButtonStyle.Ghost)
            else InkButton("Cancel", onDismiss, Modifier.weight(1f), InkButtonStyle.Ghost)
            InkButton("Apply", { onApply(url) }, Modifier.weight(1f))
        }
    }
}

/** One tool of the bar. [id] is what the customise dialog stores; [text] (instead of [icon]) draws a label such as "H1". */
private class ToolItem(
    val id: String,
    val label: String,
    val icon: ImageVector? = null,
    val text: String? = null,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val hideable: Boolean = true,
    val onClick: () -> Unit,
)

/** Lets the user switch off the tools they never use. Switched-off tools disappear from the bar; "Show all" brings them back. */
@Composable
private fun ToolbarCustomizeDialog(
    groups: List<List<ToolItem>>,
    hidden: List<String>,
    onToggle: (String, Boolean) -> Unit,
    onShowAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Ink.colors
    InkDialog(onDismiss) {
        Text("Customize toolbar", color = c.text, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text("Switch off the tools you do not use. They can be switched back on here any time.", color = c.subText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(10.dp))
        groups.forEachIndexed { gi, g ->
            if (gi > 0) Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp).background(c.border))
            g.forEach { t ->
                val on = t.id !in hidden
                Row(
                    Modifier.fillMaxWidth().pressScale { onToggle(t.id, on) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(c.bg), contentAlignment = Alignment.Center) {
                        if (t.text != null) Text(t.text, color = c.text, style = MaterialTheme.typography.labelLarge)
                        else Icon(t.icon!!, null, tint = c.text, modifier = Modifier.size(20.dp))
                    }
                    Text(t.label, color = c.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = on,
                        onCheckedChange = { onToggle(t.id, on) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = c.onAccent, checkedTrackColor = c.accent,
                            uncheckedThumbColor = c.subText, uncheckedTrackColor = c.bg, uncheckedBorderColor = c.border,
                        ),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkButton("Show all", onShowAll, Modifier.weight(1f), InkButtonStyle.Ghost)
            InkButton("Done", onDismiss, Modifier.weight(1f))
        }
    }
}
