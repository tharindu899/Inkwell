package com.inkwell.notes.ui.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.inkwell.notes.editor.Align
import com.inkwell.notes.editor.Block
import com.inkwell.notes.editor.Doc
import com.inkwell.notes.editor.Kind
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.TextLayoutResult
import com.inkwell.notes.editor.Ops
import com.inkwell.notes.editor.TableBlock

/**
 * Holds the document being edited. All logic lives in [Ops]; this class only adds
 * Compose state, undo / redo history and "please focus this block" requests.
 */
@Stable
class EditorController(
    initial: Doc,
    /** Reading mode: nothing can be edited. */
    val readOnly: Boolean = false,
    /** false = show [initial] exactly as given (reading mode already converted it). */
    convert: Boolean = true,
    private val markdownOn: () -> Boolean,
) {
    // The note is shown as formatted Markdown when the MD switch is on, and as plain text (symbols visible) when it is off.
    var doc by mutableStateOf(if (!convert) initial else if (markdownOn()) Ops.markdownAll(initial, html = false) else Ops.toSource(initial))
        private set

    /** Increases on every content change (not on caret moves). The screen saves when it changes. */
    var version by mutableStateOf(0)
        private set

    /** Block that should take focus (and restore its caret from doc.sel) as soon as it is on screen. */
    var pendingFocus by mutableStateOf<Long?>(null)
        private set

    /** True after "select all": every block counts as selected (highlighted); tools, typing, paste and delete act on the whole note. */
    var allSelected by mutableStateOf(false)
        private set

    /** Text selected by dragging from one line into another (null = none). Copy / Cut / Delete act on it. */
    var range by mutableStateOf<Ops.BlockRange?>(null)
        private set

    /** On-screen position and text layout of every visible text field, used to find the text under a finger. */
    class FieldInfo {
        var coords: LayoutCoordinates? = null
        var layout: TextLayoutResult? = null
    }
    val fields = HashMap<Long, FieldInfo>()
    fun fieldInfo(id: Long): FieldInfo = fields.getOrPut(id) { FieldInfo() }
    fun dropField(id: Long) { fields.remove(id) }

    private var historyTick by mutableStateOf(0)
    private val undoStack = ArrayDeque<Doc>()
    private val redoStack = ArrayDeque<Doc>()
    private var lastTypeAt = 0L
    private var lastTypeBlock = -1L

    val canUndo: Boolean get() { historyTick; return undoStack.isNotEmpty() }
    val canRedo: Boolean get() { historyTick; return redoStack.isNotEmpty() }

    fun toHtml(): String = Ops.save(doc)

    private fun commit(next: Doc, typing: Boolean = false) {
        if (next.blocks != doc.blocks) {
            range = null
            val now = System.currentTimeMillis()
            val grouped = typing && lastTypeBlock == doc.sel.id && now - lastTypeAt < 900
            if (!grouped) {
                undoStack.addLast(doc)
                if (undoStack.size > 200) undoStack.removeFirst()
            }
            lastTypeAt = now
            lastTypeBlock = if (typing) doc.sel.id else -1L
            redoStack.clear()
            historyTick++
            version++
        }
        doc = next
    }

    // ── from the text fields ──
    fun onTextChange(id: Long, text: String, caret: Int) {
        if (allSelected) {
            // Anything typed / pasted / deleted replaces the whole selection.
            val old = doc.text(id)?.text.orEmpty()
            allSelected = false
            val next = Ops.replaceAllWith(doc, insertedText(old, text), markdownOn())
            commit(next)
            pendingFocus = next.sel.id
            return
        }
        val before = doc
        val next = Ops.applyEdit(before, id, text, caret, markdownOn())
        val structural = next.sel.id != id || next.blocks.size != before.blocks.size || next.text(id)?.text != text
        commit(next, typing = !structural)
        if (structural) pendingFocus = next.sel.id
    }

    fun onSelection(id: Long, start: Int, end: Int) {
        val s = doc.sel
        // Moving the caret / tapping elsewhere ends "select all".
        if (allSelected && (s.id != id || s.start != start || s.end != end)) allSelected = false
        if (range != null) range = null
        doc = Ops.setSelection(doc, id, start, end)
    }

    private fun insertedText(old: String, new: String): String {
        var p = 0
        val maxP = minOf(old.length, new.length)
        while (p < maxP && old[p] == new[p]) p++
        var s = 0
        while (s < old.length - p && s < new.length - p && old[old.length - 1 - s] == new[new.length - 1 - s]) s++
        return new.substring(p, new.length - s)
    }

    // ── select all ──
    fun selectAll() { range = null; allSelected = true }
    fun toggleSelectAll() { range = null; allSelected = !allSelected }

    // ── selecting across lines ──
    fun setRange(aId: Long, aOff: Int, bId: Long, bOff: Int) {
        allSelected = false
        range = Ops.normalizeRange(doc, aId, aOff, bId, bOff)
    }
    fun clearRange() { if (range != null) range = null }
    /** (from, to) of the selection inside block [id], or null when the block is not part of it. */
    fun rangeSpanFor(id: Long): Pair<Int, Int>? = range?.let { Ops.rangeSpan(doc, it, id) }
    /** Images, tables ... that lie fully inside the dragged selection (or everything after Select all). */
    fun isBlockSelected(id: Long): Boolean = allSelected || range?.let { Ops.inRangeMiddle(doc, it, id) } == true
    val hasSelection: Boolean get() = allSelected || range != null
    /** What Copy / Cut put on the clipboard: the dragged selection, or the whole note after Select all. */
    fun selectionText(): String = range?.let { Ops.rangeText(doc, it) } ?: plainText()
    /** Cut / Delete for the dragged selection or the whole note. */
    fun deleteSelection() {
        val r = range
        if (r == null) { deleteAll(); return }
        if (readOnly) return
        range = null
        commit(Ops.deleteRange(doc, r))
        pendingFocus = doc.sel.id
    }
    /** Text that Copy / Cut put on the clipboard while everything is selected (whole note, nothing dropped). */
    fun plainText(): String = Ops.copyText(doc)

    /** Cut / Delete while everything is selected. */
    fun deleteAll() {
        allSelected = false
        commit(Ops.replaceAllWith(doc, "", false))
        pendingFocus = doc.sel.id
    }

    /** Turning Markdown on: converts Markdown already written in the note. Returns true when something changed. */
    fun applyMarkdownToAll(): Boolean {
        val next = Ops.markdownAll(doc)
        if (next.blocks == doc.blocks) return false
        commit(next)
        pendingFocus = doc.sel.id
        return true
    }

    /** Turning Markdown off: shows the note as plain text with its Markdown symbols. Returns true when something changed. */
    fun showAsPlainText(): Boolean {
        val next = Ops.toSource(doc)
        if (next.blocks == doc.blocks) return false
        allSelected = false
        commit(next)
        pendingFocus = doc.sel.id
        return true
    }

    fun backspaceAtStart(id: Long) {
        if (allSelected) { deleteAll(); return }
        commit(Ops.backspaceAtStart(doc, id))
        pendingFocus = doc.sel.id
    }

    fun toggleCheck(id: Long) = commit(Ops.toggleCheck(doc, id))

    // ── toolbar ──
    fun toggleFmt(bit: Int) = commit(if (allSelected) Ops.toggleFmtAll(doc, bit) else Ops.toggleFmt(doc, bit))
    fun toggleKind(kind: Kind) = commit(if (allSelected) Ops.toggleKindAll(doc, kind) else Ops.toggleKind(doc, kind))
    fun setAlign(a: Align) = commit(if (allSelected) Ops.setAlignAll(doc, a) else Ops.setAlign(doc, a))
    fun indent(delta: Int) = commit(Ops.indent(doc, delta))
    fun clearFormat() = commit(if (allSelected) Ops.clearFormatAll(doc) else Ops.clearFormat(doc))
    fun setLink(url: String) = commit(Ops.setLink(doc, url))
    fun insertText(text: String) {
        commit(Ops.insertText(doc, text))
        pendingFocus = doc.sel.id
    }

    fun insertBlock(block: Block) {
        commit(Ops.insertBlock(doc, block))
        pendingFocus = doc.sel.id
    }

    fun deleteBlock(id: Long) {
        commit(Ops.deleteBlock(doc, id))
        pendingFocus = doc.sel.id
    }

    fun replaceBlock(id: Long, block: Block) = commit(Ops.replaceBlock(doc, id, block))

    /** Table tool: real table when Markdown is on, Markdown text lines when it is off. */
    fun insertTable(rows: Int, cols: Int) {
        commit(Ops.insertTable(doc, rows, cols, markdownOn()))
        pendingFocus = doc.sel.id
    }

    /** Edits one table (cell text, add / delete row or column). [typing] groups quick keystrokes into one undo step. */
    fun editTable(id: Long, typing: Boolean = false, f: (TableBlock) -> TableBlock) {
        if (readOnly) return
        commit(Ops.tableEdit(doc, id, f), typing)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(doc)
        doc = undoStack.removeLast()
        historyTick++
        version++
        pendingFocus = doc.sel.id
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(doc)
        doc = redoStack.removeLast()
        historyTick++
        version++
        pendingFocus = doc.sel.id
    }

    fun focus(id: Long) { pendingFocus = id }
    fun consumeFocus() { pendingFocus = null }
}
