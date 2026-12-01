package com.inkwell.notes.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.inkwell.notes.ui.components.InkButton
import com.inkwell.notes.ui.components.InkButtonStyle
import com.inkwell.notes.ui.components.InkDialog
import com.inkwell.notes.ui.components.pressScale
import com.inkwell.notes.ui.theme.Ink

/** "Insert table": pick rows and columns, see a small preview, then insert. */
@Composable
fun InsertTableDialog(onInsert: (rows: Int, cols: Int) -> Unit, onDismiss: () -> Unit) {
    val c = Ink.colors
    var rows by remember { mutableIntStateOf(3) }
    var cols by remember { mutableIntStateOf(3) }
    InkDialog(onDismiss) {
        Text("Insert table", color = c.text, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text("The first row is the header. Tap any cell afterwards to type.", color = c.subText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        Stepper("Rows", rows, 1, 12) { rows = it }
        Spacer(Modifier.height(10.dp))
        Stepper("Columns", cols, 1, 6) { cols = it }
        Spacer(Modifier.height(16.dp))

        val shape = RoundedCornerShape(10.dp)
        Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, c.border, shape)) {
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth().background(if (r == 0) c.border.copy(alpha = 0.45f) else c.bg)) {
                    for (k in 0 until cols) {
                        Box(Modifier.weight(1f).height(if (rows > 7) 16.dp else 22.dp).border(0.5.dp, c.border))
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkButton("Cancel", onDismiss, Modifier.weight(1f), InkButtonStyle.Ghost)
            InkButton("Insert", { onInsert(rows, cols) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    val c = Ink.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        StepButton(Icons.Rounded.Remove, "Fewer $label", value > min) { onChange(value - 1) }
        Text(value.toString(), color = c.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.width(44.dp))
        StepButton(Icons.Rounded.Add, "More $label", value < max) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    Box(
        Modifier.alpha(if (enabled) 1f else 0.35f).size(38.dp).clip(CircleShape).background(c.bg).border(1.dp, c.border, CircleShape)
            .then(if (enabled) Modifier.pressScale(onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = c.text, modifier = Modifier.size(18.dp)) }
}
