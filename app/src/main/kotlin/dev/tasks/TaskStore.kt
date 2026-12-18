package dev.tasks

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** [time] is optional; [remind] schedules a notification at the due date and time (9:00 AM when no time is set). */
data class Task(
    val id: String = UUID.randomUUID().toString(), val title: String, val done: Boolean = false,
    val due: LocalDate? = null, val repeat: Repeat? = null, val time: LocalTime? = null, val remind: Boolean = true,
)

class TaskStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("tasks", Context.MODE_PRIVATE)
    val tasks = mutableStateListOf<Task>().apply { addAll(load()) }

    // Notification actions can complete tasks from outside the UI; pick those changes up.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "tasks") {
            val fresh = load()
            if (fresh != tasks.toList()) { tasks.clear(); tasks.addAll(fresh) }
        }
    }.also { prefs.registerOnSharedPreferenceChangeListener(it) }

    private fun load(): List<Task> {
        val arr = JSONArray(prefs.getString("tasks", "[]"))
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Task(
                o.getString("id"), o.getString("title"), o.getBoolean("done"),
                o.optString("due").takeIf { it.isNotEmpty() }?.let(LocalDate::parse) ?: LocalDate.now(),
                o.optString("repeat").takeIf { it.isNotEmpty() }?.let(Repeat::decode),
                o.optString("time").takeIf { it.isNotEmpty() }?.let(LocalTime::parse),
                o.optBoolean("remind", true),
            )
        }
    }

    private fun save() {
        val arr = JSONArray()
        tasks.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("title", it.title).put("done", it.done).put("due", it.due?.toString() ?: "")
                    .put("repeat", it.repeat?.encode() ?: "").put("time", it.time?.toString() ?: "").put("remind", it.remind),
            )
        }
        prefs.edit().putString("tasks", arr.toString()).commit()
        Reminders.sync(app, tasks)
    }

    fun add(title: String, due: LocalDate? = null, repeat: Repeat? = null, time: LocalTime? = null) {
        tasks.add(0, Task(title = title.trim(), due = due ?: LocalDate.now(), repeat = repeat, time = time)); save()
    }

    fun update(task: Task) {
        val i = tasks.indexOfFirst { it.id == task.id }
        if (i >= 0) { tasks[i] = task.copy(title = task.title.trim()); save() }
    }

    fun toggle(id: String) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i >= 0) { tasks[i] = tasks[i].copy(done = !tasks[i].done); save() }
    }

    /** Moves a repeating task to its next occurrence instead of completing it. */
    fun advance(id: String) {
        val i = tasks.indexOfFirst { it.id == id }
        val t = tasks.getOrNull(i) ?: return
        val r = t.repeat ?: return
        tasks[i] = t.copy(due = r.next(t.due ?: LocalDate.now())); save()
    }

    fun remove(id: String) { tasks.removeAll { it.id == id }; save() }

    fun clearDone() { tasks.removeAll { it.done }; save() }
}
