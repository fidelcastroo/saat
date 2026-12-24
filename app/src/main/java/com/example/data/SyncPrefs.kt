package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single Device-Protected (DE) SharedPreferences store safe to read/write BEFORE user unlock
 * (Direct Boot / LOCKED_BOOT_COMPLETED). Holds:
 * - focusBlockActive (synchronous read by SaatCallScreeningService within 5s deadline)
 * - savedAlarmVolume (survives process death)
 * - savedInterruptionFilter / zenRuleId (DND restoration)
 * - activeRingsJson (queued alarm/timer/pomodoro rings)
 * - alarms/pomodoro/timer DE mirrors (so Direct Boot never touches CE DataStore)
 * - pendingDeSync (flushed into CE DataStore on ACTION_USER_UNLOCKED / app resume)
 */
object SyncPrefs {
    private const val PREFS_NAME = "saat_de_prefs"
    private const val KEY_FOCUS_BLOCK_ACTIVE = "focus_block_active"
    private const val KEY_SAVED_ALARM_VOLUME = "saved_alarm_volume"
    private const val KEY_SAVED_INTERRUPTION_FILTER = "saved_interruption_filter"
    private const val KEY_ZEN_RULE_ID = "zen_rule_id"
    private const val KEY_ACTIVE_RINGS = "active_rings_json"
    private const val KEY_ALARMS_MIRROR = "alarms_mirror_json"
    private const val KEY_POMODORO_MIRROR = "pomodoro_mirror_json"
    private const val KEY_TIMER_MIRROR = "timer_mirror_json"
    private const val KEY_PENDING_DE_SYNC = "pending_de_sync"

    const val UNSET_INT = -1

    fun isUserUnlocked(context: Context): Boolean {
        val um = context.getSystemService(UserManager::class.java) ?: return true
        return um.isUserUnlocked
    }

    private fun dePrefs(context: Context): SharedPreferences {
        val app = context.applicationContext
        val deContext = app.createDeviceProtectedStorageContext() ?: app
        return deContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun setFocusBlockActiveSync(context: Context, active: Boolean) {
        dePrefs(context).edit().putBoolean(KEY_FOCUS_BLOCK_ACTIVE, active).commit()
    }

    fun getFocusBlockActive(context: Context): Boolean =
        dePrefs(context).getBoolean(KEY_FOCUS_BLOCK_ACTIVE, false)

    fun getSavedAlarmVolume(context: Context): Int =
        dePrefs(context).getInt(KEY_SAVED_ALARM_VOLUME, UNSET_INT)

    fun setSavedAlarmVolume(context: Context, volume: Int) {
        dePrefs(context).edit().putInt(KEY_SAVED_ALARM_VOLUME, volume).commit()
    }

    fun clearSavedAlarmVolume(context: Context) {
        dePrefs(context).edit().remove(KEY_SAVED_ALARM_VOLUME).commit()
    }

    fun getSavedInterruptionFilter(context: Context): Int =
        dePrefs(context).getInt(KEY_SAVED_INTERRUPTION_FILTER, UNSET_INT)

    fun setSavedInterruptionFilter(context: Context, filter: Int) {
        dePrefs(context).edit().putInt(KEY_SAVED_INTERRUPTION_FILTER, filter).commit()
    }

    fun clearSavedInterruptionFilter(context: Context) {
        dePrefs(context).edit().remove(KEY_SAVED_INTERRUPTION_FILTER).commit()
    }

    fun getZenRuleId(context: Context): String? =
        dePrefs(context).getString(KEY_ZEN_RULE_ID, null)

    fun setZenRuleId(context: Context, ruleId: String?) {
        dePrefs(context).edit().apply {
            if (ruleId == null) remove(KEY_ZEN_RULE_ID) else putString(KEY_ZEN_RULE_ID, ruleId)
        }.commit()
    }

    fun setPendingDeSync(context: Context, pending: Boolean) {
        dePrefs(context).edit().putBoolean(KEY_PENDING_DE_SYNC, pending).commit()
    }

    fun isPendingDeSync(context: Context): Boolean =
        dePrefs(context).getBoolean(KEY_PENDING_DE_SYNC, false)

    fun getActiveRings(context: Context): List<RingQueueEntry> {
        val raw = dePrefs(context).getString(KEY_ACTIVE_RINGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val kind = runCatching { RingKind.valueOf(obj.getString("kind")) }
                        .getOrDefault(RingKind.ALARM)
                    add(
                        RingQueueEntry(
                            ringId = obj.getString("ringId"),
                            kind = kind,
                            title = obj.optString("title", ""),
                            subtitle = obj.optString("subtitle", ""),
                            soundUri = obj.optString("soundUri", ""),
                            alarmId = obj.optString("alarmId").ifEmpty { null },
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun setActiveRings(context: Context, rings: List<RingQueueEntry>) {
        val arr = JSONArray()
        rings.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("ringId", entry.ringId)
                    put("kind", entry.kind.name)
                    put("title", entry.title)
                    put("subtitle", entry.subtitle)
                    put("soundUri", entry.soundUri)
                    put("alarmId", entry.alarmId ?: "")
                }
            )
        }
        dePrefs(context).edit().putString(KEY_ACTIVE_RINGS, arr.toString()).commit()
    }

    // --- Direct Boot mirrors ---
    fun mirrorAlarms(context: Context, alarms: List<AlarmItem>) {
        dePrefs(context).edit().putString(KEY_ALARMS_MIRROR, encodeAlarmsJson(alarms)).apply()
    }

    fun getMirroredAlarms(context: Context): List<AlarmItem> {
        val raw = dePrefs(context).getString(KEY_ALARMS_MIRROR, null) ?: return emptyList()
        return decodeAlarmsJson(raw)
    }

    fun mirrorPomodoro(context: Context, state: PomodoroState) {
        dePrefs(context).edit().putString(KEY_POMODORO_MIRROR, encodePomodoroJson(state)).apply()
    }

    fun getMirroredPomodoro(context: Context): PomodoroState? {
        val raw = dePrefs(context).getString(KEY_POMODORO_MIRROR, null) ?: return null
        return decodePomodoroJson(raw, "", "")
    }

    fun mirrorTimer(context: Context, state: TimerState) {
        dePrefs(context).edit().putString(KEY_TIMER_MIRROR, encodeTimerJson(state)).apply()
    }

    fun getMirroredTimer(context: Context): TimerState? {
        val raw = dePrefs(context).getString(KEY_TIMER_MIRROR, null) ?: return null
        return decodeTimerJson(raw, "", "")
    }

    // Shared JSON codecs so CE DataStore and DE mirror stay 100% consistent and v1.0-compatible.
    fun encodeAlarmsJson(alarms: List<AlarmItem>): String {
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
        return arr.toString()
    }

    fun decodeAlarmsJson(raw: String): List<AlarmItem> = runCatching {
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

    fun encodePomodoroJson(state: PomodoroState): String = JSONObject().apply {
        put("mode", state.mode.name)
        put("status", state.status.name)
        put("sessionIndex", state.sessionIndex)
        put("focusMinutes", state.focusMinutes.coerceIn(1, 180))
        put("shortBreakMinutes", state.shortBreakMinutes.coerceIn(1, 60))
        put("longBreakMinutes", state.longBreakMinutes.coerceIn(1, 90))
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
    }.toString()

    fun decodePomodoroJson(
        raw: String,
        defaultSoundUri: String,
        defaultSoundTitle: String,
    ): PomodoroState = runCatching {
        val obj = JSONObject(raw)
        val mode = runCatching { PomodoroMode.valueOf(obj.getString("mode")) }.getOrDefault(PomodoroMode.FOCUS)
        val status = runCatching { RunStatus.valueOf(obj.getString("status")) }.getOrDefault(RunStatus.IDLE)
        val focusMin = obj.optInt("focusMinutes", 25).coerceIn(1, 180)
        val shortMin = obj.optInt("shortBreakMinutes", 5).coerceIn(1, 60)
        val longMin = obj.optInt("longBreakMinutes", 15).coerceIn(1, 90)
        val modeDefaultMs = when (mode) {
            PomodoroMode.FOCUS -> focusMin * 60_000L
            PomodoroMode.SHORT_BREAK -> shortMin * 60_000L
            PomodoroMode.LONG_BREAK -> longMin * 60_000L
        }
        PomodoroState(
            mode = mode,
            status = status,
            sessionIndex = obj.optInt("sessionIndex", 1).coerceIn(1, 4),
            focusMinutes = focusMin,
            shortBreakMinutes = shortMin,
            longBreakMinutes = longMin,
            durationMillis = obj.optLong("durationMillis", modeDefaultMs).coerceAtLeast(60_000L),
            remainingMillis = obj.optLong("remainingMillis", modeDefaultMs).coerceAtLeast(0L),
            targetEndElapsedMillis = obj.optLong("targetEndElapsedMillis", 0L),
            targetEndWallMillis = obj.optLong("targetEndWallMillis", 0L),
            bootCount = obj.optInt("bootCount", 0),
            taskName = obj.optString("taskName", ""),
            todayDateKey = obj.optString("todayDateKey", ""),
            todaySessions = obj.optInt("todaySessions", 0),
            todayFocusMinutes = obj.optInt("todayFocusMinutes", 0),
            soundUri = obj.optString("soundUri", defaultSoundUri).ifBlank { defaultSoundUri },
            soundTitle = obj.optString("soundTitle", defaultSoundTitle).ifBlank { defaultSoundTitle },
            keepBlockingWhenPaused = obj.optBoolean("keepBlockingWhenPaused", false),
            focusBlockActive = obj.optBoolean("focusBlockActive", false),
        )
    }.getOrDefault(
        PomodoroState(soundUri = defaultSoundUri, soundTitle = defaultSoundTitle)
    )

    fun encodeTimerJson(state: TimerState): String = JSONObject().apply {
        put("selectedDurationMillis", state.selectedDurationMillis)
        put("status", state.status.name)
        put("remainingMillis", state.remainingMillis)
        put("targetEndElapsedMillis", state.targetEndElapsedMillis)
        put("targetEndWallMillis", state.targetEndWallMillis)
        put("bootCount", state.bootCount)
        put("soundUri", state.soundUri)
        put("soundTitle", state.soundTitle)
    }.toString()

    fun decodeTimerJson(
        raw: String,
        defaultSoundUri: String,
        defaultSoundTitle: String,
    ): TimerState = runCatching {
        val obj = JSONObject(raw)
        val status = runCatching { RunStatus.valueOf(obj.getString("status")) }.getOrDefault(RunStatus.IDLE)
        TimerState(
            selectedDurationMillis = obj.optLong("selectedDurationMillis", 10 * 60_000L).coerceAtLeast(0L),
            status = status,
            remainingMillis = obj.optLong("remainingMillis", 10 * 60_000L).coerceAtLeast(0L),
            targetEndElapsedMillis = obj.optLong("targetEndElapsedMillis", 0L),
            targetEndWallMillis = obj.optLong("targetEndWallMillis", 0L),
            bootCount = obj.optInt("bootCount", 0),
            soundUri = obj.optString("soundUri", defaultSoundUri).ifBlank { defaultSoundUri },
            soundTitle = obj.optString("soundTitle", defaultSoundTitle).ifBlank { defaultSoundTitle },
        )
    }.getOrDefault(TimerState(soundUri = defaultSoundUri, soundTitle = defaultSoundTitle))
}
