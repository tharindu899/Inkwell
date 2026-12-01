package com.inkwell.notes.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.inkwell.notes.reminder.Reminders
import com.inkwell.notes.ui.theme.Ink
import com.inkwell.notes.ui.theme.InkDanger
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import java.util.Date

/** "dd MMM, h:mm a" in the phone's language and 12 / 24 hour setting. */
fun formatReminder(ctx: android.content.Context, ms: Long): String {
    val day = DateFormat.getMediumDateFormat(ctx).format(Date(ms))
    val time = DateFormat.getTimeFormat(ctx).format(Date(ms))
    return "$day · $time"
}

private fun at(date: LocalDate, hour: Int, minute: Int = 0): Long =
    LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/**
 * Pick when to be reminded about a note: quick choices, or an exact date and time.
 * [onSet] gets the time in epoch millis; [onClear] removes an existing reminder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDialog(current: Long?, onSet: (Long) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) {
    val c = Ink.colors
    val ctx = LocalContext.current
    val now = System.currentTimeMillis()
    val today = LocalDate.now()
    // 0 = quick choices, 1 = date picker, 2 = time picker
    var step by remember { mutableIntStateOf(0) }
    var pickedDay by remember { mutableLongStateOf(0L) }

    if (step == 0) {
        InkDialog(onDismiss) {
            Text("Remind me", color = c.text, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                if (current != null && current > now) "Set for ${formatReminder(ctx, current)}" else "Pick when you want a notification about this note.",
                color = c.subText, style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(10.dp))

            val choices = buildList {
                add(Triple(Icons.Rounded.Schedule, "In 1 hour", now + 3_600_000L))
                val evening = at(today, 18)
                if (evening > now + 600_000L) add(Triple(Icons.Rounded.NightsStay, "This evening", evening))
                add(Triple(Icons.Rounded.WbSunny, "Tomorrow morning", at(today.plusDays(1), 9)))
                add(Triple(Icons.Rounded.DateRange, "Next Monday", at(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), 9)))
            }
            choices.forEach { (icon, label, ms) -> Choice(icon, label, formatReminder(ctx, ms)) { onSet(ms) } }
            Choice(Icons.Rounded.CalendarMonth, "Pick date and time…", null) { step = 1 }
            if (current != null) {
                Row(
                    Modifier.fillMaxWidth().pressScale(onClear).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Rounded.NotificationsOff, null, tint = InkDanger, modifier = Modifier.size(22.dp))
                    Text("Remove reminder", color = InkDanger, style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (Build.VERSION.SDK_INT >= 31 && !Reminders.canScheduleExact(ctx)) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "To get reminders exactly on time, allow “Alarms & reminders” for Inkwell.",
                    color = c.subText, style = MaterialTheme.typography.labelMedium,
                )
                Spacer(Modifier.height(8.dp))
                InkButton("Allow exact alarms", {
                    try {
                        ctx.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (e: Exception) { }
                }, Modifier.fillMaxWidth(), InkButtonStyle.Ghost)
            }
            Spacer(Modifier.height(14.dp))
            InkButton("Cancel", onDismiss, Modifier.fillMaxWidth(), InkButtonStyle.Ghost)
        }
    }

    if (step == 1) {
        val todayUtc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val initialDay = current?.takeIf { it > now }?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } ?: today
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initialDay.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayUtc
            },
        )
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { state.selectedDateMillis?.let { pickedDay = it; step = 2 } }, enabled = state.selectedDateMillis != null) { Text("Next") }
            },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text("Back") } },
        ) { DatePicker(state) }
    }

    if (step == 2) {
        val date = Instant.ofEpochMilli(pickedDay).atZone(ZoneOffset.UTC).toLocalDate()
        val base = current?.takeIf { it > now }?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime() } ?: LocalTime.of(9, 0)
        val time = androidx.compose.material3.rememberTimePickerState(base.hour, base.minute, DateFormat.is24HourFormat(ctx))
        val chosen = at(date, time.hour, time.minute)
        InkDialog(onDismiss) {
            Text("Time", color = c.text, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(date.toString(), color = c.subText, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { TimeInput(time) }
            if (chosen <= now) {
                Spacer(Modifier.height(8.dp))
                Text("Pick a time in the future.", color = InkDanger, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InkButton("Back", { step = 1 }, Modifier.weight(1f), InkButtonStyle.Ghost)
                InkButton("Set reminder", { if (chosen > now) onSet(chosen) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, label: String, detail: String?, onClick: () -> Unit) {
    val c = Ink.colors
    Row(
        Modifier.fillMaxWidth().pressScale(onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = c.text, modifier = Modifier.size(22.dp))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(label, color = c.text, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, color = c.subText, style = MaterialTheme.typography.labelMedium)
        }
    }
}
