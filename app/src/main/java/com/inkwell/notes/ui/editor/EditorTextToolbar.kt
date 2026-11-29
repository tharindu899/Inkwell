package com.inkwell.notes.ui.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.AnnotatedString

/**
 * Every paragraph is its own text field, so the system "Select all" would only select one paragraph.
 * This wraps the system text toolbar: "Select all" selects the whole note, and Copy / Cut then use the whole note.
 */
@Composable
fun ProvideEditorTextToolbar(ctrl: EditorController, content: @Composable () -> Unit) {
    val base = LocalTextToolbar.current
    val clipboard = LocalClipboardManager.current
    val wrapper = remember(base, ctrl, clipboard) { EditorTextToolbar(base, ctrl, clipboard) }
    CompositionLocalProvider(LocalTextToolbar provides wrapper, content = content)
}

private class EditorTextToolbar(
    private val base: TextToolbar,
    private val ctrl: EditorController,
    private val clipboard: ClipboardManager,
) : TextToolbar {
    private var lastRect = Rect.Zero

    override val status: TextToolbarStatus get() = base.status

    override fun hide() = base.hide()

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        lastRect = rect
        if (ctrl.allSelected) {
            showWholeNoteMenu(onPasteRequested)
            return
        }
        base.showMenu(
            rect,
            onCopyRequested,
            onPasteRequested,
            onCutRequested,
            if (onSelectAllRequested != null) ({ ctrl.selectAll(); showWholeNoteMenu(onPasteRequested) }) else null,
        )
    }

    private fun showWholeNoteMenu(onPaste: (() -> Unit)?) {
        base.showMenu(
            lastRect,
            onCopyRequested = { clipboard.setText(AnnotatedString(ctrl.plainText())); base.hide() },
            onPasteRequested = if (ctrl.readOnly) null else onPaste,
            onCutRequested = if (ctrl.readOnly) null else ({ clipboard.setText(AnnotatedString(ctrl.plainText())); ctrl.deleteAll(); base.hide() }),
            onSelectAllRequested = null,
        )
    }
}
