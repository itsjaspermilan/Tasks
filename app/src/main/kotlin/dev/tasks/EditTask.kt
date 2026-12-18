package dev.tasks

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EditTaskDialog(task: Task, onSave: (Task) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(task.title) }
    var due by remember { mutableStateOf(task.due ?: LocalDate.now()) }
    var time by remember { mutableStateOf(task.time) }
    var remind by remember { mutableStateOf(task.remind) }
    var unit by remember { mutableStateOf(task.repeat?.unit) }
    var interval by remember { mutableStateOf(task.repeat?.interval ?: 1) }
    var days by remember { mutableStateOf(task.repeat?.weekdays?.takeIf { it.isNotEmpty() } ?: setOf(due.dayOfWeek)) }

    val repeat = when (unit) {
        null -> null
        Repeat.Unit.Weekdays -> Repeat(Repeat.Unit.Weekdays, 1, days)
        else -> Repeat(unit!!, interval)
    }
    val valid = title.isNotBlank() && (unit != Repeat.Unit.Weekdays || days.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit task") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({
                        DatePickerDialog(context, { _, y, m, d -> due = LocalDate.of(y, m + 1, d) }, due.year, due.monthValue - 1, due.dayOfMonth).show()
                    }) { Text(due.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy"))) }
                    OutlinedButton({
                        val t = time ?: Reminders.DEFAULT_TIME
                        TimePickerDialog(context, { _, h, m -> time = LocalTime.of(h, m) }, t.hour, t.minute, android.text.format.DateFormat.is24HourFormat(context)).show()
                    }) { Text(time?.let(Reminders::timeLabel) ?: "Add time") }
                    if (time != null) TextButton({ time = null }) { Text("Clear") }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Remind me" + if (time == null) " (9:00 AM)" else "", Modifier.weight(1f),
                    )
                    Switch(remind, { remind = it })
                }
                Text("Repeat")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(unit == null, { unit = null }, { Text("Never") })
                    for (u in Repeat.Unit.entries) {
                        val label = if (u == Repeat.Unit.Weekdays) "Weekdays" else u.name
                        FilterChip(unit == u, { unit = u }, { Text(label) })
                    }
                }
                if (unit != null && unit != Repeat.Unit.Weekdays) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ interval = (interval - 1).coerceAtLeast(1) }) { Text("−") }
                        Text("Every $interval ${unit!!.name.lowercase()}${if (interval == 1) "" else "s"}")
                        TextButton({ interval = (interval + 1).coerceAtMost(365) }) { Text("+") }
                    }
                }
                if (unit == Repeat.Unit.Weekdays) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (d in DayOfWeek.entries) FilterChip(d in days, { days = if (d in days) days - d else days + d }, { Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault())) })
                    }
                }
            }
        },
        confirmButton = { TextButton({ onSave(task.copy(title = title, due = due, time = time, remind = remind, repeat = repeat)) }, enabled = valid) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
