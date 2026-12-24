package com.example.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Synchronous SharedPreferences used for latency-critical cross-process reads:
 * - focusBlockActive: read immediately by SaatCallScreeningService within 5s deadline.
 * - savedAlarmVolume: persists original STREAM_ALARM volume across process death.
 * - savedInterruptionFilter / zenRuleId: safe DND restoration on API 26-34 & API 35+.
 * - activeRingsJson: preserves queued rings across process restarts.
 */
object SyncPrefs {
    private const val PREFS_NAME = "saat_sync_prefs"
    private const val KEY_FOCUS_BLOCK_ACTIVE = "focus_block_active"
    private const val KEY_SAVED_ALARM_VOLUME = "saved_alarm_volume"
    private const val KEY_SAVED_INTERRUPTION_FILTER = "saved_interruption_filter"
    private const val KEY_ZEN_RULE_ID = "zen_rule_id"
    private const val KEY_ACTIVE_RINGS = "active_rings_json"

    const val UNSET_INT = -1

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun setFocusBlockActiveSync(context: Context, active: Boolean) {
        prefs(context).edit().putBoolean(KEY_FOCUS_BLOCK_ACTIVE, active).commit()
    }

    fun getFocusBlockActive(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FOCUS_BLOCK_ACTIVE, false)

    fun getSavedAlarmVolume(context: Context): Int =
        prefs(context).getInt(KEY_SAVED_ALARM_VOLUME, UNSET_INT)

    fun setSavedAlarmVolume(context: Context, volume: Int) {
        prefs(context).edit().putInt(KEY_SAVED_ALARM_VOLUME, volume).commit()
    }

    fun clearSavedAlarmVolume(context: Context) {
        prefs(context).edit().remove(KEY_SAVED_ALARM_VOLUME).commit()
    }

    fun getSavedInterruptionFilter(context: Context): Int =
        prefs(context).getInt(KEY_SAVED_INTERRUPTION_FILTER, UNSET_INT)

    fun setSavedInterruptionFilter(context: Context, filter: Int) {
        prefs(context).edit().putInt(KEY_SAVED_INTERRUPTION_FILTER, filter).commit()
    }

    fun clearSavedInterruptionFilter(context: Context) {
        prefs(context).edit().remove(KEY_SAVED_INTERRUPTION_FILTER).commit()
    }

    fun getZenRuleId(context: Context): String? =
        prefs(context).getString(KEY_ZEN_RULE_ID, null)

    fun setZenRuleId(context: Context, ruleId: String?) {
        prefs(context).edit().apply {
            if (ruleId == null) remove(KEY_ZEN_RULE_ID) else putString(KEY_ZEN_RULE_ID, ruleId)
        }.commit()
    }

    fun getActiveRings(context: Context): List<RingQueueEntry> {
        val raw = prefs(context).getString(KEY_ACTIVE_RINGS, null) ?: return emptyList()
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
        prefs(context).edit().putString(KEY_ACTIVE_RINGS, arr.toString()).commit()
    }
}
