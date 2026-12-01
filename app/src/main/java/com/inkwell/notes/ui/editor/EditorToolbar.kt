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
            Tool(Icons.Rounded.SelectAll, "Select all", active = ctrl.allSelected) { ctrl.toggleSelectAll() }
            if (ctrl.allSelected) {
                Tool(Icons.Rounded.ContentCopy, "Copy all") { clipboard.setText(AnnotatedString(ctrl.plainText())) }
                Tool(Icons.Rounded.ContentCut, "Cut all") {
                    clipboard.setText(AnnotatedString(ctrl.plainText()))
                    ctrl.deleteAll()
                }
            }
            Sep()
            Tool(Icons.Rounded.Undo, "Undo", enabled = ctrl.canUndo) { ctrl.undo() }
            Tool(Icons.Rounded.Redo, "Redo", enabled = ctrl.canRedo) { ctrl.redo() }
            Sep()
            TextTool("MD", "Markdown shortcuts", active = markdownOn) { onToggleMarkdown() }
            Sep()
            Tool(Icons.Rounded.FormatBold, "Bold", fmt and Fmt.BOLD != 0, !inCode) { ctrl.toggleFmt(Fmt.BOLD) }
            Tool(Icons.Rounded.FormatItalic, "Italic", fmt and Fmt.ITALIC != 0, !inCode) { ctrl.toggleFmt(Fmt.ITALIC) }
            Tool(Icons.Rounded.FormatUnderlined, "Underline", fmt and Fmt.UNDERLINE != 0, !inCode) { ctrl.toggleFmt(Fmt.UNDERLINE) }
            Tool(Icons.Rounded.StrikethroughS, "Strikethrough", fmt and Fmt.STRIKE != 0, !inCode) { ctrl.toggleFmt(Fmt.STRIKE) }
            Sep()
            TextTool("H1", "Heading 1", active = kind == Kind.H1) { ctrl.toggleKind(Kind.H1) }
            TextTool("H2", "Heading 2", active = kind == Kind.H2) { ctrl.toggleKind(Kind.H2) }
            TextTool("H3", "Heading 3", active = kind == Kind.H3) { ctrl.toggleKind(Kind.H3) }
            TextTool("¶", "Paragraph", active = kind == Kind.Paragraph) {
                if (kind != Kind.Paragraph && kind != null) ctrl.toggleKind(kind)
            }
            Sep()
            Tool(Icons.Rounded.FormatListBulleted, "Bullet list", kind == Kind.Bullet) { ctrl.toggleKind(Kind.Bullet) }
            Tool(Icons.Rounded.FormatListNumbered, "Numbered list", kind == Kind.Numbered) { ctrl.toggleKind(Kind.Numbered) }
            Tool(Icons.Rounded.Checklist, "Checklist", kind == Kind.Check) { ctrl.toggleKind(Kind.Check) }
            Tool(Icons.Rounded.FormatQuote, "Quote", kind == Kind.Quote) { ctrl.toggleKind(Kind.Quote) }
            Sep()
            Tool(Icons.Rounded.FormatAlignLeft, "Align left", cur?.align == Align.Left && !inCode, !inCode && kind?.isList != true) { ctrl.setAlign(Align.Left) }
            Tool(Icons.Rounded.FormatAlignCenter, "Align center", cur?.align == Align.Center, !inCode && kind?.isList != true) { ctrl.setAlign(Align.Center) }
            Tool(Icons.Rounded.FormatAlignRight, "Align right", cur?.align == Align.Right, !inCode && kind?.isList != true) { ctrl.setAlign(Align.Right) }
            Tool(Icons.Rounded.FormatIndentIncrease, "Indent", enabled = kind?.isList == true) { ctrl.indent(1) }
            Tool(Icons.Rounded.FormatIndentDecrease, "Outdent", enabled = kind?.isList == true) { ctrl.indent(-1) }
            Sep()
            Tool(Icons.Rounded.Highlight, "Highlight", fmt and Fmt.MARK != 0, !inCode) { ctrl.toggleFmt(Fmt.MARK) }
            Tool(Icons.Rounded.Schedule, "Insert date and time", enabled = !inCode) {
                ctrl.insertText(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date()))
            }
            Tool(Icons.Rounded.Superscript, "Superscript", fmt and Fmt.SUP != 0, !inCode) { ctrl.toggleFmt(Fmt.SUP) }
            Tool(Icons.Rounded.Subscript, "Subscript", fmt and Fmt.SUB != 0, !inCode) { ctrl.toggleFmt(Fmt.SUB) }
            Sep()
            Tool(Icons.Rounded.Link, "Link", Ops.linkAtSelection(doc) != null, !inCode) { linkDialog = true }
            Tool(Icons.Rounded.HorizontalRule, "Divider") { ctrl.insertBlock(DividerBlock()) }
            Tool(Icons.Rounded.TableChart, "Insert table") { tableDialog = true }
            Tool(Icons.Rounded.Image, "Insert image") {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            Tool(Icons.Rounded.Brush, "Drawing") { drawingDialog = true }
            Tool(Icons.Rounded.Code, "Inline code", fmt and Fmt.CODE != 0, !inCode) { ctrl.toggleFmt(Fmt.CODE) }
            Tool(Icons.Rounded.Terminal, "Code block", inCode) { ctrl.toggleKind(Kind.Code) }
            Tool(Icons.Rounded.FormatClear, "Clear formatting", enabled = !inCode) { ctrl.clearFormat() }
        }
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
