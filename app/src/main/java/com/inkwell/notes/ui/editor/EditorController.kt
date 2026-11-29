package com.inkwell.notes.ui.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.inkwell.notes.editor.Align
import com.inkwell.notes.editor.Block
import com.inkwell.notes.editor.Doc
import com.inkwell.notes.editor.Kind
import com.inkwell.notes.editor.Ops

/**
 * Holds the document being edited. All logic lives in [Ops]; this class only adds
 * Compose state, undo / redo history and "please focus this block" requests.
 */
@Stable
class EditorController(initial: Doc, private val markdownOn: () -> Boolean) {
    var doc by mutableStateOf(initial)
        private set

    /** Increases on every content change (not on caret moves). The screen saves when it changes. */
    var version by mutableStateOf(0)
        private set

    /** Block that should take focus (and restore its caret from doc.sel) as soon as it is on screen. */
    var pendingFocus by mutableStateOf<Long?>(null)
        private set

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
        val before = doc
        val next = Ops.applyEdit(before, id, text, caret, markdownOn())
        val structural = next.sel.id != id || next.blocks.size != before.blocks.size || next.text(id)?.text != text
        commit(next, typing = !structural)
        if (structural) pendingFocus = next.sel.id
    }

    fun onSelection(id: Long, start: Int, end: Int) {
        doc = Ops.setSelection(doc, id, start, end)
    }

    fun backspaceAtStart(id: Long) {
        commit(Ops.backspaceAtStart(doc, id))
        pendingFocus = doc.sel.id
    }

    fun toggleCheck(id: Long) = commit(Ops.toggleCheck(doc, id))

    // ── toolbar ──
    fun toggleFmt(bit: Int) = commit(Ops.toggleFmt(doc, bit))
    fun toggleKind(kind: Kind) = commit(Ops.toggleKind(doc, kind))
    fun setAlign(a: Align) = commit(Ops.setAlign(doc, a))
    fun indent(delta: Int) = commit(Ops.indent(doc, delta))
    fun clearFormat() = commit(Ops.clearFormat(doc))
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
