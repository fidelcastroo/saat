package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.system.currentDateKey
import com.example.system.resolveDefaultAlarmSound
import com.example.system.resolveDefaultTimerSound
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.saatDataStore: DataStore<Preferences> by preferencesDataStore(name = "saat_store")

class SaatRepository(private val context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val WORLD_CITIES = stringPreferencesKey("world_cities_json")
        val ALARMS = stringPreferencesKey("alarms_json")
        val POMODORO = stringPreferencesKey("pomodoro_json")
        val TIMER = stringPreferencesKey("timer_json")
        val STOPWATCH = stringPreferencesKey("stopwatch_json")
    }

    suspend fun loadSnapshot(): AppSnapshot {
        val prefs = appContext.saatDataStore.data.first()
        val defaultAlarmSound = resolveDefaultAlarmSound(appContext)
        val defaultTimerSound = resolveDefaultTimerSound(appContext)

        val worldCities = prefs[Keys.WORLD_CITIES]?.let(::decodeWorldCities) ?: defaultWorldCities()
        val alarms = prefs[Keys.ALARMS]?.let(::decodeAlarms) ?: emptyList()
        val rawPomodoro = prefs[Keys.POMODORO]?.let { decodePomodoro(it, defaultAlarmSound.uri, defaultAlarmSound.title) }
            ?: PomodoroState(
                todayDateKey = currentDateKey(),
                soundUri = defaultAlarmSound.uri,
                soundTitle = defaultAlarmSound.title,
                focusBlockActive = SyncPrefs.getFocusBlockActive(appContext),
            )
        val today = currentDateKey()
        val pomodoro = if (rawPomodoro.todayDateKey != today) {
            rawPomodoro.copy(
                todayDateKey = today,
                todaySessions = 0,
                todayFocusMinutes = 0,
                focusBlockActive = SyncPrefs.getFocusBlockActive(appContext),
            )
        } else {
            rawPomodoro.copy(focusBlockActive = SyncPrefs.getFocusBlockActive(appContext))
        }

        val timer = prefs[Keys.TIMER]?.let { decodeTimer(it, defaultTimerSound.uri, defaultTimerSound.title) }
            ?: TimerState(
                soundUri = defaultTimerSound.uri,
                soundTitle = defaultTimerSound.title,
            )

        val stopwatch = prefs[Keys.STOPWATCH]?.let(::decodeStopwatch) ?: StopwatchState()
        val activeRings = SyncPrefs.getActiveRings(appContext)

        return AppSnapshot(
            worldCities = worldCities,
            alarms = alarms,
            pomodoro = pomodoro,
            timer = timer,
            stopwatch = stopwatch,
            activeRings = activeRings,
        )
    }

    suspend fun saveWorldCities(cities: List<WorldCity>) {
        val arr = JSONArray()
        cities.forEach {
            arr.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("cityName", it.cityName)
                    put("zoneId", it.zoneId)
                }
            )
        }
        appContext.saatDataStore.edit { it[Keys.WORLD_CITIES] = arr.toString() }
    }

    suspend fun saveAlarms(alarms: List<AlarmItem>) {
        val arr = JSONArray()
        alarms.forEach { alarm ->
            val daysArr = JSONArray()
            alarm.daysOfWeek.sorted().forEach { daysArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", alarm.id)
                    put("requestCode", alarm.requestCode)
                    put("hour", alarm.hour)
                    put("minute", alarm.minute)
                    put("label", alarm.label)
                    put("daysOfWeek", daysArr)
                    put("enabled", alarm.enabled)
                    put("soundUri", alarm.soundUri)
                    put("soundTitle", alarm.soundTitle)
                }
            )
        }
        appContext.saatDataStore.edit { it[Keys.ALARMS] = arr.toString() }
    }

    suspend fun savePomodoro(state: PomodoroState) {
        val obj = JSONObject().apply {
            put("mode", state.mode.name)
            put("status", state.status.name)
            put("sessionIndex", state.sessionIndex)
            put("durationMillis", state.durationMillis)
            put("remainingMillis", state.remainingMillis)
            put("targetEndElapsedMillis", state.targetEndElapsedMillis)
            put("targetEndWallMillis", state.targetEndWallMillis)
            put("bootCount", state.bootCount)
            put("taskName", state.taskName)
            put("todayDateKey", state.todayDateKey)
            put("todaySessions", state.todaySessions)
            put("todayFocusMinutes", state.todayFocusMinutes)
            put("soundUri", state.soundUri)
            put("soundTitle", state.soundTitle)
            put("keepBlockingWhenPaused", state.keepBlockingWhenPaused)
            put("focusBlockActive", state.focusBlockActive)
        }
        appContext.saatDataStore.edit { it[Keys.POMODORO] = obj.toString() }
    }

    suspend fun saveTimer(state: TimerState) {
        val obj = JSONObject().apply {
            put("selectedDurationMillis", state.selectedDurationMillis)
            put("status", state.status.name)
            put("remainingMillis", state.remainingMillis)
            put("targetEndElapsedMillis", state.targetEndElapsedMillis)
            put("targetEndWallMillis", state.targetEndWallMillis)
            put("bootCount", state.bootCount)
            put("soundUri", state.soundUri)
            put("soundTitle", state.soundTitle)
        }
        appContext.saatDataStore.edit { it[Keys.TIMER] = obj.toString() }
    }

    suspend fun saveStopwatch(state: StopwatchState) {
        val lapsArr = JSONArray()
        state.laps.forEach { lap ->
            lapsArr.put(
                JSONObject().apply {
                    put("lapNumber", lap.lapNumber)
                    put("splitMillis", lap.splitMillis)
                    put("totalMillis", lap.totalMillis)
                }
            )
        }
        val obj = JSONObject().apply {
            put("status", state.status.name)
            put("accumulatedMillis", state.accumulatedMillis)
            put("runStartElapsedMillis", state.runStartElapsedMillis)
            put("runStartWallMillis", state.runStartWallMillis)
            put("bootCount", state.bootCount)
            put("laps", lapsArr)
        }
        appContext.saatDataStore.edit { it[Keys.STOPWATCH] = obj.toString() }
    }

    private fun decodeWorldCities(raw: String): List<WorldCity> = runCatching {
        val arr = JSONArray(raw)
        val items = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    WorldCity(
                        id = obj.getString("id"),
                        cityName = obj.getString("cityName"),
                        zoneId = obj.getString("zoneId"),
                    )
                )
            }
        }
        if (items.size == 3) items else defaultWorldCities()
    }.getOrDefault(defaultWorldCities())

    private fun decodeAlarms(raw: String): List<AlarmItem> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val daysArr = obj.optJSONArray("daysOfWeek") ?: JSONArray()
                val days = buildSet {
                    for (j in 0 until daysArr.length()) {
                        add(daysArr.getInt(j))
                    }
                }
                add(
                    AlarmItem(
                        id = obj.getString("id"),
                        requestCode = obj.getInt("requestCode"),
                        hour = obj.getInt("hour"),
                        minute = obj.getInt("minute"),
                        label = obj.optString("label", ""),
                        daysOfWeek = days,
                        enabled = obj.optBoolean("enabled", true),
                        soundUri = obj.optString("soundUri", ""),
                        soundTitle = obj.optString("soundTitle", ""),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun decodePomodoro(
        raw: String,
        defaultSoundUri: String,
        defaultSoundTitle: String,
    ): PomodoroState = runCatching {
        val obj = JSONObject(raw)
        val mode = runCatching { PomodoroMode.valueOf(obj.getString("mode")) }.getOrDefault(PomodoroMode.FOCUS)
        val status = runCatching { RunStatus.valueOf(obj.getString("status")) }.getOrDefault(RunStatus.IDLE)
        PomodoroState(
            mode = mode,
            status = status,
            sessionIndex = obj.optInt("sessionIndex", 1).coerceIn(1, 4),
            durationMillis = obj.optLong("durationMillis", mode.durationMillis),
            remainingMillis = obj.optLong("remainingMillis", mode.durationMillis),
            targetEndElapsedMillis = obj.optLong("targetEndElapsedMillis", 0L),
            targetEndWallMillis = obj.optLong("targetEndWallMillis", 0L),
            bootCount = obj.optInt("bootCount", 0),
            taskName = obj.optString("taskName", ""),
            todayDateKey = obj.optString("todayDateKey", currentDateKey()),
            todaySessions = obj.optInt("todaySessions", 0),
            todayFocusMinutes = obj.optInt("todayFocusMinutes", 0),
            soundUri = obj.optString("soundUri", defaultSoundUri).ifBlank { defaultSoundUri },
            soundTitle = obj.optString("soundTitle", defaultSoundTitle).ifBlank { defaultSoundTitle },
            keepBlockingWhenPaused = obj.optBoolean("keepBlockingWhenPaused", false),
            focusBlockActive = obj.optBoolean("focusBlockActive", false),
        )
    }.getOrDefault(
        PomodoroState(
            todayDateKey = currentDateKey(),
            soundUri = defaultSoundUri,
            soundTitle = defaultSoundTitle,
        )
    )

    private fun decodeTimer(
        raw: String,
        defaultSoundUri: String,
        defaultSoundTitle: String,
    ): TimerState = runCatching {
        val obj = JSONObject(raw)
        val status = runCatching { RunStatus.valueOf(obj.getString("status")) }.getOrDefault(RunStatus.IDLE)
        TimerState(
            selectedDurationMillis = obj.optLong("selectedDurationMillis", 10 * 60_000L),
            status = status,
            remainingMillis = obj.optLong("remainingMillis", 10 * 60_000L),
            targetEndElapsedMillis = obj.optLong("targetEndElapsedMillis", 0L),
            targetEndWallMillis = obj.optLong("targetEndWallMillis", 0L),
            bootCount = obj.optInt("bootCount", 0),
            soundUri = obj.optString("soundUri", defaultSoundUri).ifBlank { defaultSoundUri },
            soundTitle = obj.optString("soundTitle", defaultSoundTitle).ifBlank { defaultSoundTitle },
        )
    }.getOrDefault(TimerState(soundUri = defaultSoundUri, soundTitle = defaultSoundTitle))

    private fun decodeStopwatch(raw: String): StopwatchState = runCatching {
        val obj = JSONObject(raw)
        val status = runCatching { RunStatus.valueOf(obj.getString("status")) }.getOrDefault(RunStatus.IDLE)
        val lapsArr = obj.optJSONArray("laps") ?: JSONArray()
        val laps = buildList {
            for (i in 0 until lapsArr.length()) {
                val item = lapsArr.getJSONObject(i)
                add(
                    LapEntry(
                        lapNumber = item.getInt("lapNumber"),
                        splitMillis = item.getLong("splitMillis"),
                        totalMillis = item.getLong("totalMillis"),
                    )
                )
            }
        }
        StopwatchState(
            status = status,
            accumulatedMillis = obj.optLong("accumulatedMillis", 0L),
            runStartElapsedMillis = obj.optLong("runStartElapsedMillis", 0L),
            runStartWallMillis = obj.optLong("runStartWallMillis", 0L),
            bootCount = obj.optInt("bootCount", 0),
            laps = laps,
        )
    }.getOrDefault(StopwatchState())
}
