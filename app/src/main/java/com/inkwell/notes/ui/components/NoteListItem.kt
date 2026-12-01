package com.inkwell.notes.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inkwell.notes.model.Note
import com.inkwell.notes.ui.theme.Ink
import com.inkwell.notes.util.formatRelative
import com.inkwell.notes.util.stripHtml

/** Full-width note row used in Notebook detail (and later Tags / Search results). */
@Composable
fun NoteListItem(
    note: Note,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val c = Ink.colors
    val p = pastelFor(note)
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onLongClick != null) Modifier.pressScaleLong(onClick, onLongClick) else Modifier.pressScale(onClick))
            .clip(shape)
            .background(if (selected) c.accent.copy(alpha = 0.16f) else c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.border, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selected) SelectCheck(size = 20) else Box(Modifier.size(10.dp).clip(CircleShape).background(p.body))
            Text(
                note.title.ifBlank { "Untitled" },
                color = c.text,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (note.reminderAt != null) Icon(Icons.Rounded.NotificationsActive, "Reminder", tint = c.subText, modifier = Modifier.size(14.dp))
            if (note.pinned) Icon(Icons.Rounded.PushPin, "Pinned", tint = c.subText, modifier = Modifier.size(14.dp))
        }
        Text(
            note.content.stripHtml(),
            color = c.subText,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            note.tags.take(2).forEach { tag ->
                TagPill(tag, small = true)
            }
            Spacer(Modifier.weight(1f))
            Text(formatRelative(note.updatedAt), color = c.subText, style = MaterialTheme.typography.labelMedium)
        }
    }
}
