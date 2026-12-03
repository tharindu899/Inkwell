package com.inkwell.notes.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.inkwell.notes.editor.Align
import com.inkwell.notes.editor.Block
import com.inkwell.notes.editor.DividerBlock
import com.inkwell.notes.editor.Fmt
import com.inkwell.notes.editor.ImageBlock
import com.inkwell.notes.editor.Kind
import com.inkwell.notes.editor.Mark
import com.inkwell.notes.editor.Marks
import com.inkwell.notes.editor.Ops
import com.inkwell.notes.editor.RawBlock
import com.inkwell.notes.editor.TableBlock
import com.inkwell.notes.editor.TextBlock
import com.inkwell.notes.editor.isList
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.theme.BodyFont
import com.inkwell.notes.ui.theme.DisplayFont
import com.inkwell.notes.ui.theme.Ink

/** Zero-width marker at the start of every text field. Deleting it = Backspace at the start of the block. */
private const val Z = "\u200B"

data class EditorStyle(val body: TextStyle, val spellcheck: Boolean)

/** Called with the address of a link tapped in reading mode (web address or "#heading" anchor). */
val LocalLinkHandler = staticCompositionLocalOf<(String) -> Unit> { {} }

/** The link under [pos] inside this text field, or null. Index 0 of the field is the hidden zero-width marker. */
private fun linkAtPosition(layout: TextLayoutResult?, pos: Offset, b: TextBlock): String? {
    val l = layout ?: return null
    val len = l.layoutInput.text.length
    if (len <= 1 || b.marks.none { it.fmt and Fmt.LINK != 0 }) return null
    val off = l.getOffsetForPosition(pos)
    for (idx in intArrayOf(off, off - 1)) {
        if (idx < 1 || idx >= len) continue
        if (l.getBoundingBox(idx).inflate(6f).contains(pos)) return Marks.linkAt(b.marks, idx - 1)
    }
    return null
}

/** Adds all blocks of the document to a LazyColumn. */
fun LazyListScope.editorBlocks(ctrl: EditorController, style: EditorStyle) {
    val blocks = ctrl.doc.blocks
    val numbers = Ops.numbering(blocks)
    val onlyEmpty = blocks.size == 1 && (blocks[0] as? TextBlock)?.text?.isEmpty() == true
    // Neighbouring badges share one row (so they flow side by side like on GitHub).
    val groups = ArrayList<List<Block>>()
    for (blk in blocks) {
        val last = groups.lastOrNull()
        val lastFirst = last?.firstOrNull()
        if (blk is ImageBlock && blk.badge && last != null && lastFirst is ImageBlock && lastFirst.badge) groups[groups.lastIndex] = last + blk
        else groups.add(listOf(blk))
    }
    items(groups, key = { it.first().id }) { group ->
        val b = group.first()
        when (b) {
            is TextBlock -> TextBlockRow(ctrl, b, numbers[b.id], style, placeholder = onlyEmpty)
            is DividerBlock -> BlockFrame({ ctrl.deleteBlock(b.id) }, selected = ctrl.isBlockSelected(b.id), readOnly = ctrl.readOnly) { DividerView(b) }
            is ImageBlock -> if (b.badge) {
                val onLink = LocalLinkHandler.current
                BadgeRow(
                    group.filterIsInstance<ImageBlock>(), readOnly = ctrl.readOnly, selected = ctrl.isBlockSelected(b.id),
                    onOpen = onLink, onDelete = { ctrl.deleteBlock(it) },
                )
            } else BlockFrame(
                { ctrl.deleteBlock(b.id) }, selected = ctrl.isBlockSelected(b.id), readOnly = ctrl.readOnly,
                actions = {
                    SizeChip("S", b.width <= 200) { ctrl.replaceBlock(b.id, b.copy(width = 150)) }
                    SizeChip("M", b.width in 201..500) { ctrl.replaceBlock(b.id, b.copy(width = 300)) }
                    SizeChip("L", b.width > 500) { ctrl.replaceBlock(b.id, b.copy(width = 900)) }
                },
            ) { ImageView(b) }
            is TableBlock -> BlockFrame({ ctrl.deleteBlock(b.id) }, selected = ctrl.isBlockSelected(b.id), readOnly = ctrl.readOnly) {
                TableView(
                    b,
                    editable = !ctrl.readOnly,
                    onCell = { r, k, v -> ctrl.editTable(b.id, typing = true) { Ops.tableSetCell(it, r, k, v) } },
                    onStructure = { f -> ctrl.editTable(b.id) { f(it) } },
                )
            }
            is RawBlock -> BlockFrame({ ctrl.deleteBlock(b.id) }, selected = ctrl.isBlockSelected(b.id), readOnly = ctrl.readOnly) { RawView(b) }
        }
    }
}

private class MarksTransformation(
    private val marks: List<Mark>,
    private val codeBg: Color,
    private val markBg: Color,
    private val linkColor: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val out = AnnotatedString.Builder(s)
        val cuts = sortedSetOf(0, s.length)
        for (m in marks) {
            cuts.add((m.start + 1).coerceIn(0, s.length))
            cuts.add((m.end + 1).coerceIn(0, s.length))
        }
        val pts = cuts.toList()
        for (k in 0 until pts.size - 1) {
            val a = pts[k]
            val z = pts[k + 1]
            if (z <= a) continue
            var bits = 0
            for (m in marks) if (a >= m.start + 1 && a < m.end + 1) bits = bits or m.fmt
            if (bits != 0) out.addStyle(styleFor(bits), a, z)
        }
        return TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
    }

    private fun styleFor(bits: Int): SpanStyle {
        val deco = ArrayList<TextDecoration>()
        if (bits and Fmt.UNDERLINE != 0 || bits and Fmt.LINK != 0) deco.add(TextDecoration.Underline)
        if (bits and Fmt.STRIKE != 0) deco.add(TextDecoration.LineThrough)
        return SpanStyle(
            fontWeight = if (bits and Fmt.BOLD != 0) FontWeight.Bold else null,
            fontStyle = if (bits and Fmt.ITALIC != 0) FontStyle.Italic else null,
            textDecoration = if (deco.isEmpty()) null else TextDecoration.combine(deco),
            background = when {
                bits and Fmt.MARK != 0 -> markBg
                bits and Fmt.CODE != 0 -> codeBg
                else -> Color.Unspecified
            },
            fontFamily = if (bits and Fmt.CODE != 0) FontFamily.Monospace else null,
            color = if (bits and Fmt.LINK != 0) linkColor else Color.Unspecified,
            baselineShift = when {
                bits and Fmt.SUP != 0 -> BaselineShift.Superscript
                bits and Fmt.SUB != 0 -> BaselineShift.Subscript
                else -> null
            },
            fontSize = if (bits and (Fmt.SUP or Fmt.SUB) != 0) 0.75f.em else androidx.compose.ui.unit.TextUnit.Unspecified,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TextBlockRow(ctrl: EditorController, b: TextBlock, number: Int?, st: EditorStyle, placeholder: Boolean) {
    val c = Ink.colors
    val focus = remember(b.id) { FocusRequester() }
    var tfv by remember(b.id) { mutableStateOf(TextFieldValue(Z + b.text, TextRange(1))) }

    // Text changed by the controller (split, merge, markdown shortcut, undo ...): show it in the field.
    LaunchedEffect(b.text) {
        if (tfv.text != Z + b.text) {
            val end = 1 + b.text.length
            tfv = TextFieldValue(Z + b.text, TextRange(minOf(maxOf(1, tfv.selection.start), end), minOf(maxOf(1, tfv.selection.end), end)))
        }
    }
    // The controller asked this block to take focus and restore its caret.
    LaunchedEffect(ctrl.pendingFocus) {
        if (ctrl.pendingFocus == b.id) {
            val s = ctrl.doc.sel
            val t = ctrl.doc.text(b.id)?.text ?: b.text
            tfv = TextFieldValue(Z + t, TextRange(1 + s.start.coerceIn(0, t.length), 1 + s.end.coerceIn(0, t.length)))
            try { focus.requestFocus() } catch (e: IllegalStateException) { }
            ctrl.consumeFocus()
        }
    }

    // Keep the caret on screen while typing: whenever the text / caret moves in the focused block,
    // ask the surrounding LazyColumn to scroll so the caret line (plus a little breathing room) is visible.
    val bringIntoView = remember { BringIntoViewRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var focused by remember { mutableStateOf(false) }
    val breathing = with(LocalDensity.current) { 36.dp.toPx() }
    LaunchedEffect(tfv.text, tfv.selection, layout, focused) {
        if (!focused) return@LaunchedEffect
        val l = layout ?: return@LaunchedEffect
        val len = l.layoutInput.text.length
        val r = l.getCursorRect(tfv.selection.end.coerceIn(0, len))
        bringIntoView.bringIntoView(Rect(r.left, r.top - breathing, r.right, r.bottom + breathing))
    }

    val style = remember(b.kind, b.align, b.checked, st.body, c) { textStyleFor(b, st.body, c.text, c.subText) }
    val transformation = remember(b.marks, c.surface, c.accent) {
        MarksTransformation(b.marks, c.border, c.accent.copy(alpha = 0.38f), c.accent)
    }

    fun handle(new: TextFieldValue) {
        val old = tfv
        if (!new.text.startsWith(Z)) {
            val rest = new.text.replace(Z, "")
            val sentinelOnlyRemoved = old.selection.collapsed && old.selection.start <= 1 && rest == old.text.removePrefix(Z)
            if (sentinelOnlyRemoved) {
                ctrl.backspaceAtStart(b.id)
                return
            }
            val caret = (new.selection.end).coerceIn(0, rest.length)
            tfv = TextFieldValue(Z + rest, TextRange(1 + caret))
            ctrl.onTextChange(b.id, rest, caret)
            return
        }
        val logical = new.text.substring(1).replace(Z, "")
        val selStart = maxOf(1, new.selection.start)
        val selEnd = maxOf(1, new.selection.end)
        tfv = new.copy(selection = TextRange(selStart, selEnd))
        val current = ctrl.doc.text(b.id)?.text ?: b.text
        if (logical != current) {
            ctrl.onTextChange(b.id, logical, (selEnd - 1).coerceIn(0, logical.length))
            // Enter at the end of a line: the controller moved the "\n" into a new block, so this block's text did not
            // change and LaunchedEffect(b.text) will not run. Re-sync here, or the stale "\n" shows as an empty extra line.
            val after = ctrl.doc.text(b.id)?.text ?: b.text
            if (after != logical) {
                val end = 1 + after.length
                tfv = TextFieldValue(Z + after, TextRange(minOf(selStart, end), minOf(selEnd, end)))
            }
        } else ctrl.onSelection(b.id, selStart - 1, selEnd - 1)
    }

    val isCode = b.kind == Kind.Code
    // "Select all" highlights the whole note, so the old selection inside this one paragraph (and its handles) must not show.
    val selColors = if (ctrl.allSelected) TextSelectionColors(handleColor = Color.Transparent, backgroundColor = Color.Transparent) else LocalTextSelectionColors.current
    // Reading mode: a quick tap on a link opens it. Watches the tap first without consuming it, so selecting text still works.
    val onLink = LocalLinkHandler.current
    val linkTap = if (!ctrl.readOnly) Modifier else Modifier.pointerInput(b.marks, b.text) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val up = waitForUpOrCancellation(PointerEventPass.Initial)
            if (up != null && up.uptimeMillis - down.uptimeMillis < 300 && (up.position - down.position).getDistance() < 30f) {
                linkAtPosition(layout, up.position, b)?.let(onLink)
            }
        }
    }
    // Centre the checkbox on the first text line (it used to sit a little too high).
    val checkTop = with(LocalDensity.current) {
        val lh = if (st.body.lineHeight.isSpecified) st.body.lineHeight.toDp() else (st.body.fontSize.value * 1.5f).sp.toDp()
        ((lh - 22.dp) / 2).coerceAtLeast(0.dp)
    }
    // Selected by dragging across lines: whole lines get the same highlight as "select all", the first / last line only the picked words.
    val span = ctrl.rangeSpanFor(b.id)
    // Dragged selection is drawn behind the text itself (like a normal text selection), not as a full-width bar per line.
    val rowFull = ctrl.allSelected
    val partial = if (span != null && !rowFull && span.second > span.first) span else null
    val emptyPicked = span != null && !rowFull && b.text.isEmpty()
    val info = remember(b.id) { ctrl.fieldInfo(b.id) }
    DisposableEffect(b.id) { onDispose { ctrl.dropField(b.id) } }
    val accent = c.accent
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(if (rowFull) Modifier.background(c.accent.copy(alpha = 0.28f)) else Modifier)
        .padding(start = (if (b.kind.isList) b.indent * 22 else 0).dp, top = rowTopPadding(b.kind), bottom = rowBottomPadding(b.kind))

    Row(rowModifier.then(if (b.kind == Kind.Quote) Modifier.height(IntrinsicSize.Min) else Modifier)) {
        when (b.kind) {
            Kind.Bullet -> Text(
                listOf("•", "◦", "▪")[b.indent % 3], color = c.subText, style = st.body,
                modifier = Modifier.width(24.dp),
            )
            Kind.Numbered -> Text("${number ?: 1}.", color = c.subText, style = st.body, modifier = Modifier.width(30.dp))
            Kind.Check -> {
                CheckBox(b.checked, checkTop) { if (!ctrl.readOnly) ctrl.toggleCheck(b.id) }
                Box(Modifier.width(10.dp))
            }
            Kind.Quote -> {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(c.accent))
                Box(Modifier.width(12.dp))
            }
            else -> {}
        }
        val fieldModifier = Modifier
            .weight(1f)
            .then(
                if (isCode) Modifier.clip(RoundedCornerShape(14.dp)).background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(14.dp))
                    .drawWithContent { drawContent(); if (rowFull) drawRect(accent.copy(alpha = 0.28f)) }
                    .padding(12.dp)
                else Modifier,
            )
        CompositionLocalProvider(LocalTextSelectionColors provides selColors) {
        Box(fieldModifier) {
            BasicTextField(
                value = tfv,
                onValueChange = ::handle,
                readOnly = ctrl.readOnly,
                textStyle = style,
                cursorBrush = SolidColor(c.accent),
                visualTransformation = transformation,
                onTextLayout = { layout = it; info.layout = it },
                keyboardOptions = KeyboardOptions(
                    capitalization = if (isCode) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
                    autoCorrectEnabled = st.spellcheck && !isCode,
                    imeAction = ImeAction.Default,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(linkTap)
                    .onGloballyPositioned { info.coords = it }
                    .drawBehind {
                        val p = partial
                        val l = layout
                        if (p != null && l != null) {
                            val n = l.layoutInput.text.length
                            drawPath(l.getPathForRange((p.first + 1).coerceIn(0, n), (p.second + 1).coerceIn(0, n)), accent.copy(alpha = 0.35f))
                        } else if (emptyPicked) {
                            // A blank line inside the selection: a small bar, like the line break being selected.
                            drawRect(accent.copy(alpha = 0.35f), size = androidx.compose.ui.geometry.Size(10.dp.toPx(), size.height))
                        }
                    }
                    .focusRequester(focus)
                    .bringIntoViewRequester(bringIntoView)
                    .onFocusChanged { f ->
                        focused = f.isFocused
                        // Lost focus (e.g. a dragged selection took over): drop the old in-field selection so no stale highlight stays.
                        if (!f.isFocused && !tfv.selection.collapsed) tfv = tfv.copy(selection = TextRange(tfv.selection.end))
                        if (f.isFocused) ctrl.onSelection(b.id, maxOf(0, tfv.selection.start - 1), maxOf(0, tfv.selection.end - 1))
                    },
                decorationBox = { inner ->
                    Box {
                        if (placeholder && b.text.isEmpty()) {
                            Text("Start writing…", color = c.subText, style = style)
                        }
                        inner()
                    }
                },
            )
        }
        }
    }
}

private fun rowTopPadding(kind: Kind) = when (kind) {
    Kind.H1 -> 18.dp
    Kind.H2 -> 14.dp
    Kind.H3 -> 10.dp
    else -> 1.dp
}

private fun rowBottomPadding(kind: Kind) = when (kind) {
    Kind.H1, Kind.H2, Kind.H3 -> 4.dp
    else -> 1.dp
}

private fun textStyleFor(b: TextBlock, body: TextStyle, text: Color, sub: Color): TextStyle {
    val align = when (b.align) {
        Align.Left -> TextAlign.Start
        Align.Center -> TextAlign.Center
        Align.Right -> TextAlign.End
        Align.Justify -> TextAlign.Justify
    }
    val base = when (b.kind) {
        Kind.H1 -> body.copy(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp)
        Kind.H2 -> body.copy(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp)
        Kind.H3 -> body.copy(fontFamily = BodyFont, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 25.sp)
        Kind.Quote -> body.copy(fontStyle = FontStyle.Italic)
        Kind.Code -> body.copy(fontFamily = FontFamily.Monospace, fontSize = 13.5.sp, lineHeight = 20.sp)
        else -> body
    }
    val done = b.kind == Kind.Check && b.checked
    return base.copy(
        color = if (done || b.kind == Kind.Quote) sub else text,
        textAlign = align,
        textDecoration = if (done) TextDecoration.LineThrough else null,
    )
}

@Composable
private fun CheckBox(checked: Boolean, top: androidx.compose.ui.unit.Dp, onToggle: () -> Unit) {
    val c = Ink.colors
    val fill by animateColorAsState(if (checked) c.accent else Color.Transparent, tween(180), label = "checkFill")
    val line by animateColorAsState(if (checked) c.accent else c.subText, tween(180), label = "checkLine")
    val shape = RoundedCornerShape(7.dp)
    Box(
        Modifier.padding(top = top).size(22.dp).pressScale(onToggle).clip(shape).background(fill).border(2.dp, line, shape),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = checked,
            enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
        ) {
            Icon(Icons.Rounded.Check, null, tint = c.onAccent, modifier = Modifier.size(15.dp))
        }
    }
}
