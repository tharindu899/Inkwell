package com.inkwell.notes.ui.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private class Hit(val id: Long, val offset: Int)

/** The text under a finger: the nearest text field and the character position inside it. */
private fun hitTest(ctrl: EditorController, root: Offset): Hit? {
    var best: Hit? = null
    var bestDist = Float.MAX_VALUE
    for ((id, info) in ctrl.fields) {
        val coords = info.coords ?: continue
        val layout = info.layout ?: continue
        if (!coords.isAttached) continue
        val origin = coords.positionInRoot()
        val top = origin.y
        val bottom = top + coords.size.height
        val dist = when {
            root.y < top -> top - root.y
            root.y > bottom -> root.y - bottom
            else -> 0f
        }
        if (dist < bestDist) {
            bestDist = dist
            val off = layout.getOffsetForPosition(root - origin)
            val len = ctrl.doc.text(id)?.text?.length ?: 0
            best = Hit(id, (off - 1).coerceIn(0, len))   // index 0 of every field is a hidden marker character
        }
    }
    return best
}

/**
 * Select across lines: press and hold on a line, then drag up or down. The text between the finger's start and the
 * finger's position is selected, over any number of lines (the list scrolls when the finger reaches the top / bottom).
 * A short tap clears it. Every line is its own text field, so the system selection cannot do this by itself.
 * Use the result as a modifier on the editor's LazyColumn.
 */
@Composable
fun rememberRangeSelect(ctrl: EditorController, listState: LazyListState): Modifier {
    val toolbar = LocalTextToolbar.current
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val container = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var menuShown by remember { mutableStateOf(false) }

    // The floating Copy menu (reading mode) goes away together with the selection.
    LaunchedEffect(ctrl.range) {
        if (ctrl.range == null && menuShown) { menuShown = false; toolbar.hide() }
    }

    return Modifier
        .onGloballyPositioned { container[0] = it }
        .pointerInput(ctrl, listState) {
            val slop = viewConfiguration.touchSlop
            val longPress = viewConfiguration.longPressTimeoutMillis
            val edge = 80.dp.toPx()
            awaitEachGesture {
                // Watch the touch before the text fields see it; nothing is consumed until a selection really starts.
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var tapped = false
                val early = withTimeoutOrNull(longPress) {
                    var done = false
                    while (!done) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed) { tapped = true; done = true }
                        else if ((ch.position - down.position).getDistance() > slop) done = true
                    }
                    true
                }
                if (early != null) {
                    if (tapped && ctrl.range != null) ctrl.clearRange()
                    return@awaitEachGesture
                }

                // Held long enough: this is the start of a selection.
                val startRoot = container[0]?.localToRoot(down.position) ?: return@awaitEachGesture
                val anchor = hitTest(ctrl, startRoot) ?: return@awaitEachGesture
                var active = false
                var last = down.position
                // The word the system selected on long-press (if any): keep it inside the dragged range, so nothing
                // jumps or gets dropped when the finger leaves the first line.
                var aStart = anchor.offset
                var aEnd = anchor.offset

                fun extend(pos: Offset) {
                    val root = container[0]?.localToRoot(pos) ?: return
                    val t = hitTest(ctrl, root) ?: return
                    if (!active && t.id != anchor.id) {
                        active = true            // the finger left the first line: switch from the system selection to ours
                        val sel = ctrl.doc.sel
                        if (sel.id == anchor.id && sel.start != sel.end) {
                            aStart = minOf(sel.start, sel.end); aEnd = maxOf(sel.start, sel.end)
                        }
                        focus.clearFocus()
                    }
                    if (active) {
                        val ai = ctrl.doc.indexOf(anchor.id)
                        val ti = ctrl.doc.indexOf(t.id)
                        val forward = ti > ai || (ti == ai && t.offset >= aEnd)
                        ctrl.setRange(anchor.id, if (forward) aStart else aEnd, t.id, t.offset)
                    }
                }

                var scroller: Job? = null
                try {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        last = ch.position
                        val wasActive = active
                        extend(ch.position)
                        if (active) ch.consume()
                        if (active && !wasActive) {
                            scroller = scope.launch {
                                while (isActive) {
                                    val h = container[0]?.size?.height ?: 0
                                    val y = last.y
                                    val dy = when {
                                        y < edge -> -((edge - y) / edge) * 30f
                                        h > 0 && y > h - edge -> ((y - (h - edge)) / edge) * 30f
                                        else -> 0f
                                    }
                                    if (dy != 0f) { listState.scrollBy(dy); extend(last) }
                                    delay(16)
                                }
                            }
                        }
                    }
                } finally {
                    scroller?.cancel()
                }

                // Offer Copy (and Cut while editing) right where the finger was lifted.
                if (active) {
                    val p = container[0]?.localToRoot(last) ?: return@awaitEachGesture
                    menuShown = true
                    toolbar.hide()   // the text field's own long-press menu may still be up: never show two menus
                    toolbar.showMenu(
                        rect = Rect(p.x - 2f, p.y - 90f, p.x + 2f, p.y - 30f),
                        onCopyRequested = {
                            clipboard.setText(AnnotatedString(ctrl.selectionText()))
                            toolbar.hide(); menuShown = false
                        },
                        onPasteRequested = null,
                        onCutRequested = if (ctrl.readOnly) null else ({
                            clipboard.setText(AnnotatedString(ctrl.selectionText()))
                            ctrl.deleteSelection()
                            toolbar.hide(); menuShown = false
                        }),
                        onSelectAllRequested = if (ctrl.readOnly) null else ({ ctrl.selectAll() }),
                    )
                }
            }
        }
}
