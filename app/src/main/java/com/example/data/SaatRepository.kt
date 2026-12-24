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

    /**
     * Direct-Boot safe loader: when locked, reads solely from Device-Protected SyncPrefs
     * and never touches CE DataStore. When unlocked, reconciles pending DE changes first.
     */
    suspend fun loadSnapshot(): AppSnapshot {
        val defaultAlarmSound = resolveDefaultAlarmSound(appContext)
        val defaultTimerSound = resolveDefaultTimerSound(appContext)
        val today = currentDateKey()

        if (!SyncPrefs.isUserUnlocked(appContext)) {
            val alarms = SyncPrefs.getMirroredAlarms(appContext)
            val p = SyncPrefs.getMirroredPomodoro(appContext) ?: PomodoroState(todayDateKey = today)
            val t = SyncPrefs.getMirroredTimer(appContext) ?: TimerState()
            return AppSnapshot(
                worldCities = defaultWorldCities(),
                alarms = alarms,
                pomodoro = p.copy(focusBlockActive = SyncPrefs.getFocusBlockActive(appContext)),
                timer = t,
                stopwatch = StopwatchState(),
                activeRings = SyncPrefs.getActiveRings(appContext),
            )
        }

        // Flush any mutations that happened while device was locked before reading CE DataStore.
        flushPendingDeChangesIfAny()

        val prefs = appContext.saatDataStore.data.first()
        val worldCities = prefs[Keys.WORLD_CITIES]?.let(::decodeWorldCities) ?: defaultWorldCities()
        val alarms = prefs[Keys.ALARMS]?.let(SyncPrefs::decodeAlarmsJson) ?: emptyList()

        val rawPomodoro = prefs[Keys.POMODORO]?.let {
            SyncPrefs.decodePomodoroJson(it, defaultAlarmSound.uri, defaultAlarmSound.title)
        } ?: PomodoroState(
            todayDateKey = today,
            soundUri = defaultAlarmSound.uri,
            soundTitle = defaultAlarmSound.title,
            focusBlockActive = SyncPrefs.getFocusBlockActive(appContext),
        )
        val pomodoro = if (rawPomodoro.todayDateKey.isNotEmpty() && rawPomodoro.todayDateKey != today) {
            rawPomodoro.copy(
                todayDateKey = today,
                todaySessions = 0,
                todayFocusMinutes = 0,
                focusBlockActive = SyncPrefs.getFocusBlockActive(appContext),
            )
        } else {
            rawPomodoro.copy(
                todayDateKey = rawPomodoro.todayDateKey.ifEmpty { today },
                focusBlockActive = SyncPrefs.getFocusBlockActive(appContext),
            )
        }

        val timer = prefs[Keys.TIMER]?.let {
            SyncPrefs.decodeTimerJson(it, defaultTimerSound.uri, defaultTimerSound.title)
        } ?: TimerState(
            soundUri = defaultTimerSound.uri,
            soundTitle = defaultTimerSound.title,
        )

        val stopwatch = prefs[Keys.STOPWATCH]?.let(::decodeStopwatch) ?: StopwatchState()

        // Keep DE mirrors warm for next locked boot.
        SyncPrefs.mirrorAlarms(appContext, alarms)
        SyncPrefs.mirrorPomodoro(appContext, pomodoro)
        SyncPrefs.mirrorTimer(appContext, timer)

        return AppSnapshot(
            worldCities = worldCities,
            alarms = alarms,
            pomodoro = pomodoro,
            timer = timer,
            stopwatch = stopwatch,
            activeRings = SyncPrefs.getActiveRings(appContext),
        )
    }

    suspend fun flushPendingDeChangesIfAny() {
        if (!SyncPrefs.isUserUnlocked(appContext) || !SyncPrefs.isPendingDeSync(appContext)) return
        val mirroredAlarms = SyncPrefs.getMirroredAlarms(appContext)
        val mirroredPomodoro = SyncPrefs.getMirroredPomodoro(appContext)
        val mirroredTimer = SyncPrefs.getMirroredTimer(appContext)

        appContext.saatDataStore.edit { prefs ->
            prefs[Keys.ALARMS] = SyncPrefs.encodeAlarmsJson(mirroredAlarms)
            if (mirroredPomodoro != null) {
                prefs[Keys.POMODORO] = SyncPrefs.encodePomodoroJson(mirroredPomodoro)
            }
            if (mirroredTimer != null) {
                prefs[Keys.TIMER] = SyncPrefs.encodeTimerJson(mirroredTimer)
            }
        }
        SyncPrefs.setPendingDeSync(appContext, false)
    }

    suspend fun saveWorldCities(cities: List<WorldCity>) {
        if (!SyncPrefs.isUserUnlocked(appContext)) return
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
        SyncPrefs.mirrorAlarms(appContext, alarms)
        if (!SyncPrefs.isUserUnlocked(appContext)) {
            SyncPrefs.setPendingDeSync(appContext, true)
            return
        }
        val encoded = SyncPrefs.encodeAlarmsJson(alarms)
        appContext.saatDataStore.edit { it[Keys.ALARMS] = encoded }
    }

    suspend fun savePomodoro(state: PomodoroState) {
        SyncPrefs.mirrorPomodoro(appContext, state)
        if (!SyncPrefs.isUserUnlocked(appContext)) {
            SyncPrefs.setPendingDeSync(appContext, true)
            return
        }
        val encoded = SyncPrefs.encodePomodoroJson(state)
        appContext.saatDataStore.edit { it[Keys.POMODORO] = encoded }
    }

    suspend fun saveTimer(state: TimerState) {
        SyncPrefs.mirrorTimer(appContext, state)
        if (!SyncPrefs.isUserUnlocked(appContext)) {
            SyncPrefs.setPendingDeSync(appContext, true)
            return
        }
        val encoded = SyncPrefs.encodeTimerJson(state)
        appContext.saatDataStore.edit { it[Keys.TIMER] = encoded }
    }

    suspend fun saveStopwatch(state: StopwatchState) {
        if (!SyncPrefs.isUserUnlocked(appContext)) return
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
