package dev.tasks

import android.os.Build
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Refresh
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.InputChip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = TaskStore(this)
        val haptics = Haptics(this)
        Reminders.ensureChannel(this)
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        Reminders.sync(this, store.tasks)
        setContent { TasksTheme { TasksScreen(store, haptics) } }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TasksTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(), content = content)
}

@Composable
fun TasksScreen(store: TaskStore, haptics: Haptics) {
    val open = store.tasks.filter { !it.done }
    val groups = groupOpen(open)
    val done = store.tasks.filter { it.done }
    var draft by remember { mutableStateOf("") }

    var picked by remember { mutableStateOf<LocalDate?>(null) }
    var pickedRepeat by remember { mutableStateOf<Repeat?>(null) }
    val repeatMatch = if (pickedRepeat == null) RepeatParser.find(draft) else null
    // A date phrase inside a repeat phrase ("every monday") belongs to the repeat.
    val match = if (picked == null) DateParser.find(draft)?.takeIf { d -> repeatMatch == null || d.range.last < repeatMatch.range.first || d.range.first > repeatMatch.range.last } else null
    var pickedTime by remember { mutableStateOf<java.time.LocalTime?>(null) }
    val timeMatch = if (pickedTime == null) TimeParser.find(draft) else null
    var editing by remember { mutableStateOf<Task?>(null) }
    val scope = rememberCoroutineScope()
    val completing = remember { mutableStateListOf<String>() }
    var askDelete by remember { mutableStateOf<Task?>(null) }

    fun acceptDate() {
        val m = match ?: return
        picked = m.date; draft = DateParser.strip(draft, m.range); haptics.add()
    }

    fun acceptTime() {
        val m = timeMatch ?: return
        pickedTime = m.time; draft = DateParser.strip(draft, m.range); haptics.add()
    }

    fun acceptRepeat() {
        val m = repeatMatch ?: return
        pickedRepeat = m.repeat
        if (picked == null && match == null) m.firstDate?.let { picked = it }
        draft = DateParser.strip(draft, m.range); haptics.add()
    }

    fun submit() {
        var title = draft
        val ranges = listOfNotNull(match?.range, repeatMatch?.range, timeMatch?.range)
        if (ranges.isNotEmpty()) title = DateParser.strip(draft, *ranges.toTypedArray())
        val due = picked ?: match?.date ?: repeatMatch?.firstDate
        val repeat = pickedRepeat ?: repeatMatch?.repeat
        if (title.isBlank()) return
        store.add(title, due, repeat, pickedTime ?: timeMatch?.time); draft = ""; picked = null; pickedRepeat = null; pickedTime = null; haptics.add()
    }

    fun toggle(t: Task) {
        if (t.repeat != null && !t.done) {
            if (t.id in completing) return
            completing += t.id
            haptics.complete()
            scope.launch { delay(450); store.advance(t.id); completing -= t.id }
            return
        }
        store.toggle(t.id)
        when {
            t.done -> haptics.undo()
            open.size == 1 -> haptics.allDone()
            else -> haptics.complete()
        }
    }

    editing?.let { t -> EditTaskDialog(t, { store.update(it); haptics.add(); editing = null }, { editing = null }) }

    askDelete?.let { t ->
        RepeatDeleteDialog(
            t,
            onThis = { store.advance(t.id); haptics.delete(); askDelete = null },
            onAll = { store.remove(t.id); haptics.delete(); askDelete = null },
            onDismiss = { askDelete = null },
        )
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp)) {
                Text("Tasks", style = MaterialTheme.typography.displaySmall)
                Text(
                    when {
                        store.tasks.isEmpty() -> "Nothing to do"
                        open.isEmpty() -> "All done"
                        else -> "${open.size} left"
                    },
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((bucket, list) in groups) {
                    item(key = "bucket-${bucket.name}") {
                        Text(
                            bucket.label, Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp, bottom = 4.dp).animateItem(),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (bucket == Bucket.Overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(list, key = { it.id }) { t ->
                        TaskRow(t, Modifier.animateItem(), t.id in completing, { toggle(t) }, { store.remove(t.id); haptics.delete() }, { askDelete = t }, { store.advance(t.id); haptics.undo() }, { editing = t }, showDue = bucket != Bucket.Today && bucket != Bucket.Tomorrow)
                    }
                }
                if (done.isNotEmpty()) {
                    item(key = "done-header") {
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp).animateItem(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Done · ${done.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton({ store.clearDone(); haptics.delete() }) { Text("Clear") }
                        }
                    }
                    items(done, key = { it.id }) { t -> TaskRow(t, Modifier.animateItem(), false, { toggle(t) }, { store.remove(t.id); haptics.delete() }, {}, {}, { editing = t }) }
                }
            }
            AnimatedVisibility(match != null || picked != null || timeMatch != null || pickedTime != null || repeatMatch != null || pickedRepeat != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (match != null) {
                        AssistChip({ acceptDate() }, { Text("Due Date: ${match.date}") }, shape = CircleShape)
                    } else if (picked != null) {
                        InputChip(true, { picked = null }, { Text("Due Date: $picked") }, shape = CircleShape, trailingIcon = { Icon(Icons.Default.Close, "Remove due date", Modifier.size(18.dp)) })
                    }
                    if (timeMatch != null) {
                        AssistChip({ acceptTime() }, { Text("Time: ${Reminders.timeLabel(timeMatch.time)}") }, shape = CircleShape)
                    } else if (pickedTime != null) {
                        InputChip(true, { pickedTime = null }, { Text("Time: ${Reminders.timeLabel(pickedTime!!)}") }, shape = CircleShape, trailingIcon = { Icon(Icons.Default.Close, "Remove time", Modifier.size(18.dp)) })
                    }
                    if (repeatMatch != null) {
                        AssistChip({ acceptRepeat() }, { Text("Repeats: ${repeatMatch.repeat.label()}") }, shape = CircleShape)
                    } else if (pickedRepeat != null) {
                        InputChip(true, { pickedRepeat = null }, { Text("Repeats: ${pickedRepeat!!.label()}") }, shape = CircleShape, trailingIcon = { Icon(Icons.Default.Close, "Remove repeat", Modifier.size(18.dp)) })
                    }
                }
            }
            val highlight = MaterialTheme.colorScheme.onTertiaryContainer
            val highlightBg = MaterialTheme.colorScheme.tertiaryContainer
            val transform = remember(match, repeatMatch, timeMatch, highlight, highlightBg) {
                VisualTransformation { text ->
                    val styled = buildAnnotatedString {
                        append(text)
                        for (r in listOfNotNull(match?.range, repeatMatch?.range, timeMatch?.range)) addStyle(SpanStyle(color = highlight, fontWeight = FontWeight.SemiBold, background = highlightBg), r.first, r.last + 1)
                    }
                    TransformedText(styled, OffsetMapping.Identity)
                }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(
                    draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("Add a task") }, singleLine = true,
                    shape = CircleShape, visualTransformation = transform,
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                FilledIconButton({ submit() }, Modifier.size(56.dp), enabled = draft.isNotBlank()) { Icon(Icons.Default.Add, "Add") }
            }
        }
    }
}

@Composable
private fun RepeatDeleteDialog(task: Task, onThis: () -> Unit, onAll: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete repeating task?") },
        text = { Text("\"${task.title}\" repeats ${task.repeat?.label()?.replaceFirstChar { it.lowercase() }}.") },
        confirmButton = { TextButton(onAll) { Text("All future") } },
        dismissButton = { Row { TextButton(onDismiss) { Text("Cancel") }; TextButton(onThis) { Text("Only this one") } } },
    )
}

@Composable
private fun TaskRow(
    task: Task, modifier: Modifier, completing: Boolean, onToggle: () -> Unit,
    onDelete: () -> Unit, onAskDelete: () -> Unit, onSkip: () -> Unit, onEdit: () -> Unit, showDue: Boolean = true,
) {
    val state = rememberSwipeToDismissBoxState()
    val repeating = task.repeat != null && !task.done
    LaunchedEffect(state.currentValue) {
        when (state.currentValue) {
            SwipeToDismissBoxValue.EndToStart -> if (repeating) { onAskDelete(); state.snapTo(SwipeToDismissBoxValue.Settled) } else onDelete()
            SwipeToDismissBoxValue.StartToEnd -> { onSkip(); state.snapTo(SwipeToDismissBoxValue.Settled) }
            else -> {}
        }
    }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = repeating,
        backgroundContent = {
            val skipping = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize().background(if (skipping) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.large).padding(horizontal = 24.dp),
                contentAlignment = if (skipping) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (skipping) Icon(Icons.Default.Refresh, "Skip", tint = MaterialTheme.colorScheme.onSecondaryContainer)
                else Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large).clickable(onClick = onEdit).padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable(onClick = onToggle).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)) { CheckCircle(task.done || completing) }
            Column(Modifier.padding(start = 4.dp, top = 14.dp, bottom = 14.dp).alpha(if (task.done) 0.5f else 1f)) {
                Text(
                    task.title, style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (task.done || completing) TextDecoration.LineThrough else null,
                )
                val due = task.due?.takeIf { showDue }
                val overdue = due != null && !task.done && due.isBefore(LocalDate.now())
                val parts = listOfNotNull(due?.let { "Due ${dueLabel(it)}" + (task.time?.let { t -> " at " + Reminders.timeLabel(t) } ?: "") } ?: task.time?.let { "At " + Reminders.timeLabel(it) }, task.repeat?.label())
                if (parts.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    val color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    if (task.repeat != null) Icon(Icons.Default.Refresh, null, Modifier.size(14.dp).padding(end = 2.dp), tint = color)
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = color)
                }
            }
        }
    }
}

@Composable
private fun CheckCircle(done: Boolean) {
    val fill by animateColorAsState(if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
    val ring by animateColorAsState(if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
    val pop by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    Box(
        Modifier.size(28.dp).scale(0.9f + 0.1f * pop).background(ring, CircleShape).padding(2.dp).background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Check, null, Modifier.size(18.dp).scale(pop), tint = MaterialTheme.colorScheme.onPrimary)
    }
}

private fun dueLabel(d: LocalDate): String {
    val today = LocalDate.now()
    return when {
        d == today -> "today"
        d == today.plusDays(1) -> "tomorrow"
        d == today.minusDays(1) -> "yesterday"
        d.isAfter(today) && d.isBefore(today.plusDays(7)) -> d.format(DateTimeFormatter.ofPattern("EEEE"))
        d.year == today.year -> d.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
        else -> d.toString()
    }
}
