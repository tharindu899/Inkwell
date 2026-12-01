package com.inkwell.notes.ui.editor

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.onSizeChanged
import com.inkwell.notes.ui.components.InkButton
import com.inkwell.notes.ui.components.InkIconButton
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private class Line(val points: List<Offset>, val color: Color, val width: Float)

private val PEN_COLORS = listOf(
    Color(0xFF111111), Color(0xFFE5484D), Color(0xFF2F6FED), Color(0xFF2E9E5B), Color(0xFFF59E0B), Color(0xFF8E4EC6),
)

private fun pathOf(pts: List<Offset>): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    moveTo(pts[0].x, pts[0].y)
    if (pts.size == 1) {
        lineTo(pts[0].x + 0.01f, pts[0].y)
        return@apply
    }
    for (i in 1 until pts.size) {
        val a = pts[i - 1]
        val b = pts[i]
        quadraticBezierTo(a.x, a.y, (a.x + b.x) / 2f, (a.y + b.y) / 2f)
    }
    lineTo(pts.last().x, pts.last().y)
}

/** Full-screen sketch pad. [onDone] gets the picture as a data URL plus a good display width (dp). */
@Composable
fun DrawingDialog(onDismiss: () -> Unit, onDone: (src: String, widthDp: Int) -> Unit) {
    val c = Ink.colors
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val lines = remember { mutableStateListOf<Line>() }
    val undone = remember { mutableStateListOf<Line>() }
    val live = remember { mutableStateListOf<Offset>() }
    var color by remember { mutableStateOf(PEN_COLORS[0]) }
    var sizeIdx by remember { mutableIntStateOf(1) }
    var eraser by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val penPx = listOf(2.5f, 5f, 10f).map { it * density }
    val lineWidth = penPx[sizeIdx] * (if (eraser) 3f else 1f)
    val lineColor = if (eraser) Color.White else color

    fun finish(points: List<Offset>) {
        if (points.isNotEmpty()) {
            lines.add(Line(points.toList(), lineColor, lineWidth))
            undone.clear()
        }
        live.clear()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Column(Modifier.fillMaxSize().background(c.bg).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkIconButton(Icons.Rounded.Close, "Close", onDismiss)
                Box(Modifier.weight(1f))
                Box(Modifier.alpha(if (lines.isNotEmpty()) 1f else 0.35f)) {
                    InkIconButton(Icons.Rounded.Undo, "Undo stroke", { if (lines.isNotEmpty()) undone.add(lines.removeAt(lines.lastIndex)) })
                }
                Box(Modifier.alpha(if (undone.isNotEmpty()) 1f else 0.35f)) {
                    InkIconButton(Icons.Rounded.Redo, "Redo stroke", { if (undone.isNotEmpty()) lines.add(undone.removeAt(undone.lastIndex)) })
                }
                Box(Modifier.alpha(if (lines.isNotEmpty()) 1f else 0.35f)) {
                    InkIconButton(Icons.Rounded.Delete, "Clear drawing", { if (lines.isNotEmpty()) { lines.clear(); undone.clear() } })
                }
                InkButton(if (busy) "…" else "Done", {
                    if (busy) return@InkButton
                    if (lines.isEmpty()) { onDismiss(); return@InkButton }
                    busy = true
                    val snapshot = lines.toList()
                    scope.launch {
                        val result = withContext(Dispatchers.Default) { render(snapshot, density) }
                        onDone(result.first, result.second)
                    }
                })
            }

            var size by remember { mutableStateOf(IntSize.Zero) }
            val paper = RoundedCornerShape(20.dp)
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp)
                    .clip(paper).background(Color.White).border(1.dp, c.border, paper)
                    .onSizeChanged { size = it }
                    .pointerInput(lineColor, lineWidth) {
                        detectTapGestures { o -> finish(listOf(o)) }
                    }
                    .pointerInput(lineColor, lineWidth) {
                        detectDragGestures(
                            onDragStart = { o -> live.clear(); live.add(o) },
                            onDrag = { change, _ -> change.consume(); live.add(change.position) },
                            onDragEnd = { finish(live.toList()) },
                            onDragCancel = { finish(live.toList()) },
                        )
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    for (l in lines) {
                        drawPath(pathOf(l.points), l.color, style = Stroke(l.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    if (live.isNotEmpty()) {
                        drawPath(pathOf(live.toList()), lineColor, style = Stroke(lineWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PEN_COLORS.forEach { col ->
                    val on = !eraser && color == col
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(col)
                            .border(if (on) 3.dp else 1.dp, if (on) c.accent else c.border, CircleShape)
                            .pressScale { color = col; eraser = false },
                    )
                }
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(if (eraser) c.inverse else c.surface)
                        .border(1.dp, c.border, CircleShape).pressScale { eraser = !eraser },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.AutoFixNormal, "Eraser", tint = if (eraser) c.onInverse else c.text, modifier = Modifier.size(20.dp)) }
                Box(Modifier.size(1.dp, 24.dp).background(c.border))
                listOf(6.dp, 10.dp, 16.dp).forEachIndexed { i, d ->
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(if (sizeIdx == i) c.inverse else c.surface)
                            .border(1.dp, c.border, CircleShape).pressScale { sizeIdx = i },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(d).clip(CircleShape).background(if (sizeIdx == i) c.onInverse else c.text)) }
                }
            }
        }
    }
}

/** Draws the strokes on a white bitmap, cropped to what was drawn. Returns (data URL, display width in dp). */
private fun render(lines: List<Line>, density: Float): Pair<String, Int> {
    var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
    for (l in lines) for (p in l.points) {
        val r = l.width / 2f
        minX = minOf(minX, p.x - r); minY = minOf(minY, p.y - r)
        maxX = maxOf(maxX, p.x + r); maxY = maxOf(maxY, p.y + r)
    }
    val pad = 20f * density
    val left = minX - pad
    val top = minY - pad
    val bw = (maxX - minX + 2 * pad).coerceAtLeast(40f)
    val bh = (maxY - minY + 2 * pad).coerceAtLeast(40f)
    val scale = (1400f / maxOf(bw, bh)).coerceAtMost(1f)
    val bmp = Bitmap.createBitmap((bw * scale).roundToInt().coerceAtLeast(1), (bh * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    cv.drawColor(android.graphics.Color.WHITE)
    cv.scale(scale, scale)
    cv.translate(-left, -top)
    for (l in lines) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = l.width
            this.color = l.color.toArgb()
        }
        cv.drawPath(pathOf(l.points).asAndroidPath(), paint)
    }
    val src = ImageCodec.toDataUrl(bmp, png = true)
    return src to (bw / density).roundToInt().coerceIn(120, 360)
}
