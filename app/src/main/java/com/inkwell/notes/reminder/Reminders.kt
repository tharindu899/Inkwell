package com.inkwell.notes.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.inkwell.notes.MainActivity
import com.inkwell.notes.R
import com.inkwell.notes.data.InkRepository
import com.inkwell.notes.model.Note
import com.inkwell.notes.util.stripHtml

/** Note reminders: one alarm per note that has `reminderAt`, shown as a notification that opens the note. */
object Reminders {
    private const val CHANNEL = "note_reminders"
    private const val ACTION = "com.inkwell.notes.REMINDER"
    const val EXTRA_NOTE = "noteId"
    private const val EXTRA_AT = "at"
    const val EXTRA_OPEN = "openNote"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Note reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders you set on your notes"
            },
        )
    }

    /** True when alarms fire exactly on time (always before Android 12; later it needs "Alarms & reminders"). */
    fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun notificationsAllowed(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun pending(ctx: Context, noteId: String, at: Long, create: Boolean): PendingIntent? {
        val intent = Intent(ctx, ReminderReceiver::class.java)
            .setAction(ACTION)
            .setData(Uri.parse("inkwell://reminder/$noteId"))
            .putExtra(EXTRA_NOTE, noteId)
            .putExtra(EXTRA_AT, at)
        val flags = PendingIntent.FLAG_IMMUTABLE or (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE)
        return PendingIntent.getBroadcast(ctx, noteId.hashCode(), intent, flags)
    }

    fun schedule(ctx: Context, noteId: String, at: Long) {
        if (at <= System.currentTimeMillis()) return
        ensureChannel(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx, noteId, at, create = true) ?: return
        try {
            if (canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancel(ctx: Context, noteId: String) {
        val pi = pending(ctx, noteId, 0L, create = false) ?: return
        ctx.getSystemService(AlarmManager::class.java).cancel(pi)
        pi.cancel()
    }

    /** After a reboot, an app update or a restore: every future reminder gets its alarm again. */
    fun rescheduleAll(ctx: Context, notes: List<Note>) {
        val now = System.currentTimeMillis()
        for (n in notes) {
            val at = n.reminderAt ?: continue
            if (at > now) schedule(ctx, n.id, at)
        }
    }

    internal fun show(ctx: Context, noteId: String, at: Long) {
        // Read the saved note now, so the text is current and a deleted / changed reminder does not fire.
        val note = InkRepository(ctx).loadNotes().firstOrNull { it.id == noteId } ?: return
        val target = note.reminderAt ?: return
        if (kotlin.math.abs(target - at) > 60_000) return
        ensureChannel(ctx)
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return
        val open = Intent(ctx, MainActivity::class.java)
            .putExtra(EXTRA_OPEN, noteId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val content = PendingIntent.getActivity(ctx, noteId.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = note.content.stripHtml().trim().take(140).ifBlank { "Tap to open your note" }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(note.title.ifBlank { "Untitled" })
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSubText("Reminder")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(content)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(noteId.hashCode(), n)
        } catch (e: SecurityException) { }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(Reminders.EXTRA_NOTE) ?: return
        val at = intent.getLongExtra("at", 0L)
        Reminders.show(context, id, at)
    }
}

/** Re-creates the alarms after a reboot or an app update (alarms do not survive either). */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Reminders.rescheduleAll(context, InkRepository(context).loadNotes())
            }
        }
    }
}
