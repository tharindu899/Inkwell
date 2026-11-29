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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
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
import com.inkwell.notes.editor.TableBlock
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Tap a non-text block to reveal its delete button (the same idea as the web figure / code actions). */
@Composable
fun BlockFrame(onDelete: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false, readOnly: Boolean = false, content: @Composable () -> Unit) {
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
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
                    .pressScale { armed = false; onDelete() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Delete, "Delete block", tint = c.text, modifier = Modifier.size(18.dp)) }
        }
    }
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

/** Read-only table preview. Editing cells comes in the next part. */
@Composable
fun TableView(b: TableBlock) {
    val c = Ink.colors
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(shape).border(1.dp, c.border, shape)) {
        b.rows.forEachIndexed { r, row ->
            val head = b.header && r == 0
            Row(Modifier.fillMaxWidth().background(if (head) c.surface else c.bg)) {
                row.forEach { cell ->
                    Text(
                        cell,
                        color = c.text,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (head) FontWeight.Bold else FontWeight.Normal),
                        modifier = Modifier.weight(1f).border(0.5.dp, c.border).padding(10.dp),
                    )
                }
            }
        }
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
