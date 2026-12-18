# Tasks

A small Android to-do app that understands plain-English dates, times, and repeats as you type.

## Features

- Natural-language due dates, times, and repeat rules, detected live while typing
- Repeating tasks that roll forward to their next occurrence instead of completing
- Open tasks grouped by due date: Overdue, Today, Tomorrow, This week, Next week, This month, Next month, Later
- Reminder notifications with Done and Snooze actions
- Swipe gestures to delete or skip, tap to edit
- Haptic feedback for adding, completing, undoing, deleting, and finishing everything
- Material 3 Expressive UI with dynamic color and automatic light/dark theme
- Tasks stored locally on the device (SharedPreferences); backup is disabled

## How to use

### Adding tasks

Type in the "Add a task" field. As you type, chips appear for a detected date, time, and repeat. Tap a chip to accept it (the phrase is removed from the title and the chip becomes a removable one). Detected phrases are also applied automatically when you submit, and stripped from the title. A task with no date is due today.

### Date phrases

Matching is case-insensitive. Most phrases can be prefixed with `on`, `by`, `due`, `before`, or `for`.

| Kind | Examples |
|---|---|
| Relative | `today`, `tonight`, `tomorrow`, `tmrw`, `tmr`, `day after tomorrow` |
| In N units | `in 3 days`, `in two weeks`, `in a month`, `in a couple of years` |
| From now | `2 weeks from now`, `3 days from today` |
| Next unit | `next week`, `next month`, `next year` |
| Weekday | `friday`, `this friday`, `coming monday`, `next friday` |
| Month and day | `dec 25`, `december 25th`, `sept 3, 2027`, `25 dec`, `25th of december 2027` |
| ISO | `2026-12-08` |

Units are days, weeks, months, years. A month/day without a year means its next occurrence. `next <weekday>` skips to the following week if that day is still in the current week.

### Times

`5pm`, `at 5:30 pm`, `5 p.m.`, `17:00`, `at 17:00`, `noon`, `midnight`.

### Repeats

| Phrase | Result |
|---|---|
| `daily`, `weekly`, `monthly`, `yearly`, `annually` | Every day/week/month/year |
| `biweekly`, `fortnightly` | Every 2 weeks |
| `every day`, `every week`, `every month`, `every year` | Same as above |
| `every other day/week/month/year` | Every 2 units |
| `every 3 days`, `every two weeks` | Every N units (plural unit required) |
| `weekdays`, `every weekday` | Monday to Friday |
| `weekends`, `every weekend` | Saturday and Sunday |
| `every monday`, `every mondays`, `every monday, wednesday and friday` | Chosen weekdays (full day names; separators `,`, `and`, `&`) |

A weekday repeat with no explicit date starts on the next matching day (today included). When you complete a repeating task it moves to its next future occurrence; missed occurrences are skipped, not piled up.

The edit dialog offers Never, Day, Week, Month, Year, or Weekdays, with an interval stepper (1 to 365) or per-day toggles.

### Reminders

- Each task has a "Remind me" switch, on by default.
- The reminder fires at the due date and time; if the task has a date but no time, it fires at 9:00 AM.
- Past times and done tasks are not scheduled.
- Notification actions: Done (advances a repeating task, otherwise completes it) and Snooze (10 minutes).
- Alarms are re-synced after reboot, app update, and when the exact-alarm permission changes.

### Gestures

- Tap the circle: complete (or undo from the Done list). A repeating task advances to its next date after a short animation.
- Tap the row: edit title, date, time, reminder, and repeat.
- Swipe left: delete. For repeating tasks you are asked to delete "Only this one" (skip to next occurrence) or "All future".
- Swipe right (repeating tasks only): skip to the next occurrence.
- Done section: "Clear" removes all completed tasks.

## Permissions

| Permission | Why |
|---|---|
| `POST_NOTIFICATIONS` | Show reminder notifications. Requested at launch. |
| `SCHEDULE_EXACT_ALARM` | Fire reminders at the exact time. Without it the app falls back to inexact alarms, which can drift by a few minutes. |
| `RECEIVE_BOOT_COMPLETED` | Reschedule reminders after the device restarts. |
| `VIBRATE` | Haptic feedback. |

## Build & install

Requirements: JDK 17+ and the Android SDK (minSdk 31, compileSdk 37; set `sdk.dir` in `local.properties`).

```sh
./gradlew assembleDebug   # APK: app/build/outputs/apk/debug/
./gradlew installDebug    # install on a connected device or emulator
```

## Project structure

```
app/src/main/
  AndroidManifest.xml
  kotlin/dev/tasks/
    MainActivity.kt   Compose UI: task list, input field, chips, swipe rows
    EditTask.kt       Edit dialog
    DateParser.kt     Date and time phrase parsing
    Repeat.kt         Repeat model and repeat phrase parsing
    Grouping.kt       Due-date buckets and sorting
    Reminders.kt      Alarms, notifications, boot/snooze/done receiver
    TaskStore.kt      Task model and local persistence
    Haptics.kt        Vibration patterns
  res/                Icons and theme
```
