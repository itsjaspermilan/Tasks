package dev.tasks

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object Reminders {
    const val CHANNEL = "reminders"
    const val ACTION_FIRE = "dev.tasks.REMIND"
    const val ACTION_DONE = "dev.tasks.DONE"
    const val ACTION_SNOOZE = "dev.tasks.SNOOZE"
    const val EXTRA_ID = "id"
    private const val SNOOZE_MINUTES = 10L

    /** Used for tasks that have a due date but no time. */
    val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

    fun triggerAt(t: Task): Long? {
        if (t.done || !t.remind) return null
        val due = t.due ?: return null
        val at = due.atTime(t.time ?: DEFAULT_TIME).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return at.takeIf { it > System.currentTimeMillis() }
    }

    fun timeLabel(t: LocalTime): String = t.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    private fun pending(context: Context, id: String, action: String, path: String = ""): PendingIntent =
        PendingIntent.getBroadcast(
            context, (action + path + id).hashCode(),
            Intent(context, ReminderReceiver::class.java).setAction(action).setData(Uri.parse("task://$id$path")).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun set(context: Context, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        // Exact alarms need a user-granted permission; without it the reminder can drift by a few minutes.
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Makes the scheduled alarms match [tasks]: one per open task with a future reminder, none for anything else. */
    fun sync(context: Context, tasks: List<Task>) {
        val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val before = prefs.getStringSet("scheduled", emptySet()).orEmpty()
        val am = context.getSystemService(AlarmManager::class.java)
        val now = HashSet<String>()
        for (t in tasks) {
            val at = triggerAt(t)
            if (at != null) { set(context, at, pending(context, t.id, ACTION_FIRE)); now += t.id }
        }
        for (id in before - now) am.cancel(pending(context, id, ACTION_FIRE))
        prefs.edit().putStringSet("scheduled", now).apply()
    }

    fun snooze(context: Context, id: String) {
        set(context, System.currentTimeMillis() + SNOOZE_MINUTES * 60_000, pending(context, id, ACTION_FIRE, "/snooze"))
    }

    fun show(context: Context, t: Task) {
        ensureChannel(context)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = listOfNotNull(t.time?.let(::timeLabel), t.repeat?.label()).joinToString(" · ").ifEmpty { "Due today" }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(t.title).setContentText(text)
            .setContentIntent(open).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Done", pending(context, t.id, ACTION_DONE))
            .addAction(0, "Snooze", pending(context, t.id, ACTION_SNOOZE))
            .build()
        context.getSystemService(NotificationManager::class.java).notify(t.id.hashCode(), n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(Reminders.EXTRA_ID)
        when (intent.action) {
            Reminders.ACTION_FIRE -> TaskStore(context).tasks.firstOrNull { it.id == id && !it.done }?.let { Reminders.show(context, it) }
            Reminders.ACTION_DONE -> {
                val store = TaskStore(context)
                val t = store.tasks.firstOrNull { it.id == id } ?: return
                if (t.repeat != null) store.advance(t.id) else store.toggle(t.id)
                context.getSystemService(NotificationManager::class.java).cancel(t.id.hashCode())
            }
            Reminders.ACTION_SNOOZE -> {
                if (id != null) {
                    Reminders.snooze(context, id)
                    context.getSystemService(NotificationManager::class.java).cancel(id.hashCode())
                }
            }
            // Boot, app update, or the exact-alarm permission changing all wipe or change the schedule.
            else -> Reminders.sync(context, TaskStore(context).tasks)
        }
    }
}
