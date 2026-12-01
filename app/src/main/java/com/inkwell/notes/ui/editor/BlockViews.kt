package com.inkwell.notes.ui.editor

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.inkwell.notes.editor.DividerBlock
import com.inkwell.notes.editor.ImageBlock
import com.inkwell.notes.editor.RawBlock
import com.inkwell.notes.editor.Ops
import com.inkwell.notes.editor.TableBlock
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Tap a non-text block to reveal its delete button (and optional [actions], e.g. image sizes). */
@Composable
fun BlockFrame(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    readOnly: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val c = Ink.colors
    if (readOnly) {
        Box(modifier.fillMaxWidth()) { content() }
        return
    }
    var armed by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth().pressScale { armed = !armed }) {
        content()
        if (selected) Box(Modifier.matchParentSize().background(c.accent.copy(alpha = 0.28f)))
        AnimatedVisibility(
            visible = armed,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut(),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                actions?.invoke(this)
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
                        .pressScale { armed = false; onDelete() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Delete, "Delete block", tint = c.text, modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

/** Small round S / M / L button shown on an image when it is tapped. */
@Composable
fun SizeChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(if (active) c.inverse else c.surface)
            .border(1.dp, if (active) c.inverse else c.border, CircleShape).pressScale(onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (active) c.onInverse else c.text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun DividerView(@Suppress("UNUSED_PARAMETER") block: DividerBlock) {
    Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(Ink.colors.border))
    }
}

private fun decodeDataUrl(src: String): ImageBitmap? {
    val i = src.indexOf("base64,")
    if (i < 0) return null
    return try {
        val bytes = Base64.decode(src.substring(i + 7), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

@Composable
fun ImageView(b: ImageBlock) {
    val c = Ink.colors
    val shape = RoundedCornerShape(14.dp)
    val bitmap by produceState<ImageBitmap?>(null, b.src) {
        value = if (b.src.startsWith("data:")) withContext(Dispatchers.Default) { decodeDataUrl(b.src) } else null
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        val w = minOf(b.width.dp.coerceAtLeast(90.dp), maxWidth)
        val bmp = bitmap
        when {
            bmp != null -> Image(bmp, b.alt, Modifier.width(w).clip(shape), contentScale = ContentScale.FillWidth)
            b.src.startsWith("http") -> AsyncImage(
                model = b.src, contentDescription = b.alt,
                modifier = Modifier.width(w).clip(shape), contentScale = ContentScale.FillWidth,
            )
            else -> Row(
                Modifier.clip(shape).background(c.surface).border(1.dp, c.border, shape).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Image, null, tint = c.subText)
                Text(b.alt, color = c.subText, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/**
 * Table. When [editable], every cell is a text field and a small bar under the table adds / removes rows and
 * columns (it appears once a cell has been tapped). Wide tables scroll sideways.
 */
@Composable
fun TableView(
    b: TableBlock,
    editable: Boolean = false,
    onCell: (row: Int, col: Int, value: String) -> Unit = { _, _, _ -> },
    onStructure: ((TableBlock) -> TableBlock) -> Unit = {},
) {
    val c = Ink.colors
    val shape = RoundedCornerShape(14.dp)
    val cols = Ops.tableCols(b)
    var active by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val act = active?.let { (r, k) -> r.coerceIn(0, (b.rows.size - 1).coerceAtLeast(0)) to k.coerceIn(0, cols - 1) }

    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val colW = maxOf(110.dp, maxWidth / cols)
            Column(
                Modifier.horizontalScroll(rememberScrollState()).width(colW * cols).clip(shape).border(1.dp, c.border, shape),
            ) {
                b.rows.forEachIndexed { r, row ->
                    val head = b.header && r == 0
                    Row(Modifier.height(IntrinsicSize.Min).background(if (head) c.surface else c.bg)) {
                        for (k in 0 until cols) {
                            val cell = row.getOrNull(k).orEmpty()
                            val style = MaterialTheme.typography.bodyMedium.copy(
                                color = c.text,
                                fontWeight = if (head) FontWeight.Bold else FontWeight.Normal,
                            )
                            Box(Modifier.width(colW).fillMaxHeight().border(0.5.dp, c.border).padding(10.dp)) {
                                if (editable) {
                                    BasicTextField(
                                        value = cell,
                                        onValueChange = { onCell(r, k, it.replace("\n", " ")) },
                                        textStyle = style,
                                        cursorBrush = SolidColor(c.accent),
                                        modifier = Modifier.fillMaxWidth().onFocusChanged { f -> if (f.isFocused) active = r to k },
                                    )
                                } else {
                                    Text(cell, style = style)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (editable && act != null) {
            Row(
                Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TableAction(Icons.Rounded.Add, "Row") { onStructure { Ops.tableAddRow(it, act.first) } }
                TableAction(Icons.Rounded.Add, "Column") { onStructure { Ops.tableAddCol(it, act.second) } }
                TableAction(Icons.Rounded.Remove, "Row", enabled = b.rows.size > 1) { onStructure { Ops.tableDeleteRow(it, act.first) } }
                TableAction(Icons.Rounded.Remove, "Column", enabled = cols > 1) { onStructure { Ops.tableDeleteCol(it, act.second) } }
            }
        }
    }
}

@Composable
private fun TableAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Ink.colors
    Row(
        Modifier
            .then(if (enabled) Modifier.pressScale(onClick) else Modifier)
            .clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
            .padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = if (enabled) c.text else c.subText, modifier = Modifier.size(16.dp))
        Text(label, color = if (enabled) c.text else c.subText, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun RawView(b: RawBlock) {
    val c = Ink.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(shape).background(c.surface).border(1.dp, c.border, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Block kept as-is", color = c.text, style = MaterialTheme.typography.labelLarge)
        Text(
            b.html.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(120),
            color = c.subText,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
