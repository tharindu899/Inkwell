package com.inkwell.notes.ui.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import com.inkwell.notes.ui.theme.Pastel
import kotlin.math.abs
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.inkwell.notes.ui.theme.Ink

/** Every tag name always gets the same soft pastel, so a tag looks the same on every screen. */
@Composable
fun tagPastel(name: String): Pastel {
    val ps = Ink.colors.pastels
    return ps[abs(name.lowercase().hashCode()) % ps.size]
}

/** Small coloured "#tag" pill (note rows, the editor). Pass [onRemove] to show a round remove button. */
@Composable
fun TagPill(name: String, modifier: Modifier = Modifier, small: Boolean = false, onRemove: (() -> Unit)? = null) {
    val p = tagPastel(name)
    Row(
        modifier
            .clip(CircleShape)
            .background(p.container)
            .padding(start = if (small) 10.dp else 12.dp, end = if (onRemove != null) 5.dp else if (small) 10.dp else 12.dp, top = if (small) 4.dp else 5.dp, bottom = if (small) 4.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text("#", color = p.body, style = (if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge).copy(fontWeight = FontWeight.Bold))
        Text(
            name, color = p.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
        )
        if (onRemove != null) {
            Spacer(Modifier.width(2.dp))
            Box(
                Modifier.size(22.dp).clip(CircleShape).background(p.title.copy(alpha = 0.14f)).pressScale(onRemove),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, "Remove tag $name", tint = p.title, modifier = Modifier.size(12.dp)) }
        }
    }
}

/** Tags page card: tall pastel tile with a big "#" (or a check when active), the tag name and its note count. */
@Composable
fun TagCard(name: String, count: Int, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = tagPastel(name)
    val shape = RoundedCornerShape(22.dp)
    val ring by animateColorAsState(if (active) p.title else Color.Transparent, tween(200), label = "tagCardRing")
    Column(
        modifier.height(96.dp).pressScale(onClick).clip(shape).background(p.container).border(2.dp, ring, shape).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (active) Icon(Icons.Rounded.Check, null, tint = p.title, modifier = Modifier.size(22.dp))
        else Text("#", color = p.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        Column {
            Text(name, color = p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (count == 1) "1 note" else "$count notes", color = p.body, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** "# add a tag" pill input with a round add button (shown once something is typed). */
@Composable
fun TagInput(value: String, onValueChange: (String) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ink.colors
    Row(
        modifier.fillMaxWidth().clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("#", color = c.subText, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(Modifier.padding(vertical = 6.dp)) {
                    if (value.isEmpty()) Text("Add a tag", color = c.subText, style = MaterialTheme.typography.bodyLarge)
                    inner()
                }
            },
        )
        val ready = value.isNotBlank()
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (ready) c.accent else c.bg)
                .then(if (ready) Modifier.pressScale(onAdd) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Add, "Add tag", tint = if (ready) c.onAccent else c.subText, modifier = Modifier.size(18.dp)) }
    }
}

/** Tag pill with a count badge. Turns accent-coloured when selected. */
@Composable
fun TagChip(name: String, count: Int, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ink.colors
    val bg by animateColorAsState(if (active) c.accent else c.surface, tween(220), label = "tagBg")
    val fg by animateColorAsState(if (active) c.onAccent else c.text, tween(220), label = "tagFg")
    val badge by animateColorAsState(if (active) c.onAccent.copy(alpha = 0.15f) else c.bg, tween(220), label = "tagBadge")
    Row(
        modifier
            .pressScale(onClick)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (active) bg else c.border, CircleShape)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.Sell, null, tint = fg, modifier = Modifier.size(14.dp))
        Text(name, color = fg, style = MaterialTheme.typography.labelLarge)
        Text(
            count.toString(),
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(CircleShape).background(badge).padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    val c = Ink.colors
    Text(
        count.toString(),
        color = c.subText,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier.clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** "Title [3]" row used for section headings on Tags. */
@Composable
fun SectionHeader(title: String, count: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Ink.colors.text, style = MaterialTheme.typography.titleMedium)
        CountBadge(count)
    }
}

private fun buildHighlighted(text: String, query: String, span: SpanStyle): AnnotatedString = buildAnnotatedString {
    val q = query.trim()
    if (q.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    var i = 0
    while (i < text.length) {
        if (i <= text.length - q.length && text.regionMatches(i, q, 0, q.length, ignoreCase = true)) {
            withStyle(span) { append(text.substring(i, i + q.length)) }
            i += q.length
        } else {
            append(text[i])
            i++
        }
    }
}

/** Text with every match of [query] highlighted (same idea as the web highlight()). */
@Composable
fun HighlightedText(
    text: String,
    query: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val accent = Ink.colors.accent
    val annotated = remember(text, query, accent) {
        buildHighlighted(text, query, SpanStyle(background = accent.copy(alpha = 0.45f), fontWeight = FontWeight.Bold))
    }
    Text(annotated, color = color, style = style, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** Round "+" that sits right after the note's tags. Opens the tag dialog. */
@Composable
fun TagAddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ink.colors
    Box(
        modifier.size(32.dp).pressScale(onClick).clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Add, "Add tag", tint = c.text, modifier = Modifier.size(18.dp)) }
}

/**
 * Tag dialog of the editor: type a new tag at the top, and below it every tag that already exists.
 * Tap an existing tag to add it to (or take it off) this note.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPickerDialog(
    selected: List<String>,
    all: List<Pair<String, Int>>,
    onToggle: (String) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Ink.colors
    var text by remember { mutableStateOf("") }
    InkDialog(onDismiss) {
        Text("Tags", color = c.text, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text("Create a new tag, or tap one you already use.", color = c.subText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))
        TagInput(text, { if (it.length <= 30) text = it }, onAdd = { onCreate(text); text = "" })
        Spacer(Modifier.height(18.dp))
        if (all.isEmpty()) {
            Text("No tags yet. Type one above.", color = c.subText, style = MaterialTheme.typography.bodyMedium)
        } else {
            Text("Your tags", color = c.subText, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                all.forEach { (name, count) ->
                    TagChip(name, count, active = selected.any { it.equals(name, ignoreCase = true) }, onClick = { onToggle(name) })
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        InkButton("Done", onDismiss, Modifier.fillMaxWidth())
    }
}
