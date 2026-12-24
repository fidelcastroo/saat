package com.example.data

enum class SaatTab {
    CLOCK,
    ALARM,
    POMODORO,
    TIMER,
    STOPWATCH,
}

enum class PomodoroMode(val durationMillis: Long) {
    FOCUS(25 * 60_000L),
    SHORT_BREAK(5 * 60_000L),
    LONG_BREAK(15 * 60_000L),
}

enum class RunStatus {
    IDLE,
    RUNNING,
    PAUSED,
    RINGING,
}

enum class RingKind {
    ALARM,
    TIMER,
    POMODORO_FOCUS,
    POMODORO_BREAK,
}

data class WorldCity(
    val id: String,
    val cityName: String,
    val zoneId: String,
)

data class AlarmItem(
    val id: String,
    val requestCode: Int,
    val hour: Int,
    val minute: Int,
    val label: String,
    // 1 = Monday .. 7 = Sunday (java.time.DayOfWeek.value). Empty = one-shot.
    val daysOfWeek: Set<Int> = emptySet(),
    val enabled: Boolean = true,
    val soundUri: String = "",
    val soundTitle: String = "",
)

data class PomodoroState(
    val mode: PomodoroMode = PomodoroMode.FOCUS,
    val status: RunStatus = RunStatus.IDLE,
    val sessionIndex: Int = 1,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val durationMillis: Long = PomodoroMode.FOCUS.durationMillis,
    val remainingMillis: Long = PomodoroMode.FOCUS.durationMillis,
    val targetEndElapsedMillis: Long = 0L,
    val targetEndWallMillis: Long = 0L,
    val bootCount: Int = 0,
    val taskName: String = "",
    val todayDateKey: String = "",
    val todaySessions: Int = 0,
    val todayFocusMinutes: Int = 0,
    val soundUri: String = "",
    val soundTitle: String = "",
    val keepBlockingWhenPaused: Boolean = false,
    val focusBlockActive: Boolean = false,
) {
    fun minutesFor(targetMode: PomodoroMode): Int = when (targetMode) {
        PomodoroMode.FOCUS -> focusMinutes.coerceIn(1, 180)
        PomodoroMode.SHORT_BREAK -> shortBreakMinutes.coerceIn(1, 60)
        PomodoroMode.LONG_BREAK -> longBreakMinutes.coerceIn(1, 90)
    }

    fun durationMillisFor(targetMode: PomodoroMode): Long = minutesFor(targetMode) * 60_000L
}

data class TimerState(
    val selectedDurationMillis: Long = 10 * 60_000L,
    val status: RunStatus = RunStatus.IDLE,
    val remainingMillis: Long = 10 * 60_000L,
    val targetEndElapsedMillis: Long = 0L,
    val targetEndWallMillis: Long = 0L,
    val bootCount: Int = 0,
    val soundUri: String = "",
    val soundTitle: String = "",
)

data class LapEntry(
    val lapNumber: Int,
    val splitMillis: Long,
    val totalMillis: Long,
)

data class StopwatchState(
    val status: RunStatus = RunStatus.IDLE,
    val accumulatedMillis: Long = 0L,
    val runStartElapsedMillis: Long = 0L,
    val runStartWallMillis: Long = 0L,
    val bootCount: Int = 0,
    val laps: List<LapEntry> = emptyList(),
)

data class RingQueueEntry(
    val ringId: String,
    val kind: RingKind,
    val title: String,
    val subtitle: String,
    val soundUri: String,
    val alarmId: String? = null,
)

data class SoundOption(
    val uri: String,
    val title: String,
    val category: String,
)

data class AppSnapshot(
    val worldCities: List<WorldCity> = defaultWorldCities(),
    val alarms: List<AlarmItem> = emptyList(),
    val pomodoro: PomodoroState = PomodoroState(),
    val timer: TimerState = TimerState(),
    val stopwatch: StopwatchState = StopwatchState(),
    val activeRings: List<RingQueueEntry> = emptyList(),
)

fun defaultWorldCities(): List<WorldCity> = listOf(
    WorldCity(id = "london", cityName = "Londra", zoneId = "Europe/London"),
    WorldCity(id = "new_york", cityName = "New York", zoneId = "America/New_York"),
    WorldCity(id = "tokyo", cityName = "Tokyo", zoneId = "Asia/Tokyo"),
)
