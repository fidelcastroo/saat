package com.example.system

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import com.example.R
import com.example.data.AlarmItem
import com.example.data.SoundOption
import com.example.data.WorldCity
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val TR_LOCALE: Locale = Locale.forLanguageTag("tr-TR")

private val TIME_HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", TR_LOCALE)

private val ZONE_TURKISH_LABELS: Map<String, String> = mapOf(
    "Europe/Istanbul" to "İstanbul",
    "Asia/Istanbul" to "İstanbul",
    "Europe/London" to "Londra",
    "America/New_York" to "New York",
    "Asia/Tokyo" to "Tokyo",
    "Europe/Paris" to "Paris",
    "Europe/Berlin" to "Berlin",
    "Europe/Amsterdam" to "Amsterdam",
    "Europe/Rome" to "Roma",
    "Europe/Madrid" to "Madrid",
    "Europe/Athens" to "Atina",
    "Europe/Vienna" to "Viyana",
    "Europe/Zurich" to "Zürih",
    "Europe/Warsaw" to "Varşova",
    "Europe/Moscow" to "Moskova",
    "Europe/Baku" to "Bakü",
    "Asia/Baku" to "Bakü",
    "Asia/Dubai" to "Dubai",
    "Asia/Riyadh" to "Riyad",
    "Asia/Seoul" to "Seul",
    "Asia/Shanghai" to "Şanghay",
    "Asia/Singapore" to "Singapur",
    "Asia/Bangkok" to "Bangkok",
    "Asia/Kolkata" to "Yeni Delhi",
    "Asia/Hong_Kong" to "Hong Kong",
    "Australia/Sydney" to "Sidney",
    "America/Chicago" to "Chicago",
    "America/Denver" to "Denver",
    "America/Los_Angeles" to "Los Angeles",
    "America/Toronto" to "Toronto",
    "America/Sao_Paulo" to "São Paulo",
    "America/Mexico_City" to "Meksiko City",
    "Africa/Cairo" to "Kahire",
    "Africa/Johannesburg" to "Johannesburg",
    "UTC" to "UTC",
    "Etc/UTC" to "UTC",
)

val WORLD_CITY_CATALOG: List<WorldCity> = listOf(
    WorldCity("london", "Londra", "Europe/London"),
    WorldCity("new_york", "New York", "America/New_York"),
    WorldCity("tokyo", "Tokyo", "Asia/Tokyo"),
    WorldCity("istanbul", "İstanbul", "Europe/Istanbul"),
    WorldCity("paris", "Paris", "Europe/Paris"),
    WorldCity("berlin", "Berlin", "Europe/Berlin"),
    WorldCity("amsterdam", "Amsterdam", "Europe/Amsterdam"),
    WorldCity("rome", "Roma", "Europe/Rome"),
    WorldCity("madrid", "Madrid", "Europe/Madrid"),
    WorldCity("athens", "Atina", "Europe/Athens"),
    WorldCity("vienna", "Viyana", "Europe/Vienna"),
    WorldCity("zurich", "Zürih", "Europe/Zurich"),
    WorldCity("moscow", "Moskova", "Europe/Moscow"),
    WorldCity("baku", "Bakü", "Asia/Baku"),
    WorldCity("dubai", "Dubai", "Asia/Dubai"),
    WorldCity("seoul", "Seul", "Asia/Seoul"),
    WorldCity("shanghai", "Şanghay", "Asia/Shanghai"),
    WorldCity("singapore", "Singapur", "Asia/Singapore"),
    WorldCity("bangkok", "Bangkok", "Asia/Bangkok"),
    WorldCity("hong_kong", "Hong Kong", "Asia/Hong_Kong"),
    WorldCity("delhi", "Yeni Delhi", "Asia/Kolkata"),
    WorldCity("sydney", "Sidney", "Australia/Sydney"),
    WorldCity("cairo", "Kahire", "Africa/Cairo"),
    WorldCity("toronto", "Toronto", "America/Toronto"),
    WorldCity("chicago", "Chicago", "America/Chicago"),
    WorldCity("los_angeles", "Los Angeles", "America/Los_Angeles"),
    WorldCity("sao_paulo", "São Paulo", "America/Sao_Paulo"),
)

fun String.upperTr(): String = uppercase(TR_LOCALE)

fun localCityLabel(zoneId: ZoneId = ZoneId.systemDefault()): String {
    val mapped = ZONE_TURKISH_LABELS[zoneId.id]
    if (mapped != null) return mapped.upperTr()
    val raw = zoneId.id.substringAfterLast('/').replace('_', ' ')
    return raw.ifBlank { zoneId.id }.upperTr()
}

fun formatTimeHHmm(time: ZonedDateTime): String = time.format(TIME_HH_MM)

fun formatClockDiff(context: Context, targetZoneId: String, now: ZonedDateTime = ZonedDateTime.now()): String {
    val targetZone = runCatching { ZoneId.of(targetZoneId) }.getOrDefault(now.zone)
    val localOffsetSec = now.offset.totalSeconds
    val targetOffsetSec = now.withZoneSameInstant(targetZone).offset.totalSeconds
    val diffHours = (targetOffsetSec - localOffsetSec) / 3600
    val diffMinutesRemainder = ((targetOffsetSec - localOffsetSec) % 3600) / 60
    return when {
        diffHours == 0 && diffMinutesRemainder == 0 -> context.getString(R.string.clock_same_time)
        diffMinutesRemainder != 0 -> {
            val sign = if (targetOffsetSec > localOffsetSec) "ileri" else "geri"
            "${kotlin.math.abs(diffHours)} sa ${kotlin.math.abs(diffMinutesRemainder)} dk $sign"
        }
        diffHours > 0 -> context.getString(R.string.clock_hours_ahead, diffHours)
        else -> context.getString(R.string.clock_hours_behind, -diffHours)
    }
}

fun formatMmSs(millis: Long): String {
    val safe = millis.coerceAtLeast(0L)
    val totalSeconds = (safe + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(TR_LOCALE, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(TR_LOCALE, "%02d:%02d", minutes, seconds)
    }
}

fun formatStopwatchParts(millis: Long): Pair<String, String> {
    val safe = millis.coerceAtLeast(0L)
    val centiseconds = ((safe / 10L) % 100L).toInt()
    val totalSeconds = safe / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val main = if (hours > 0) {
        String.format(TR_LOCALE, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(TR_LOCALE, "%02d:%02d", minutes, seconds)
    }
    val sub = String.format(TR_LOCALE, ",%02d", centiseconds)
    return main to sub
}

fun formatStopwatchFull(millis: Long): String {
    val (main, sub) = formatStopwatchParts(millis)
    return "$main$sub"
}

fun formatAlarmTime(hour: Int, minute: Int): String =
    String.format(TR_LOCALE, "%02d:%02d", hour, minute)

fun dayShortTr(isoDay: Int): String = when (isoDay) {
    DayOfWeek.MONDAY.value -> "Pzt"
    DayOfWeek.TUESDAY.value -> "Sal"
    DayOfWeek.WEDNESDAY.value -> "Çar"
    DayOfWeek.THURSDAY.value -> "Per"
    DayOfWeek.FRIDAY.value -> "Cum"
    DayOfWeek.SATURDAY.value -> "Cmt"
    DayOfWeek.SUNDAY.value -> "Paz"
    else -> ""
}

fun formatRepeatDays(context: Context, daysOfWeek: Set<Int>): String {
    val sorted = daysOfWeek.sorted()
    val weekdays = listOf(1, 2, 3, 4, 5)
    val weekends = listOf(6, 7)
    val all = listOf(1, 2, 3, 4, 5, 6, 7)
    return when {
        sorted.isEmpty() -> context.getString(R.string.alarm_once)
        sorted == all -> context.getString(R.string.alarm_everyday)
        sorted == weekdays -> context.getString(R.string.alarm_weekdays)
        sorted == weekends -> context.getString(R.string.alarm_weekends)
        else -> sorted.joinToString(", ") { dayShortTr(it) }
    }
}

fun computeNextAlarmTrigger(alarm: AlarmItem, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
    val targetTime = LocalTime.of(alarm.hour.coerceIn(0, 23), alarm.minute.coerceIn(0, 59))
    var candidate = now.toLocalDate().atTime(targetTime).atZone(now.zone)
    if (alarm.daysOfWeek.isEmpty()) {
        if (!candidate.isAfter(now)) {
            candidate = candidate.plusDays(1)
        }
        return candidate
    }
    for (offset in 0..7) {
        val dayCandidate = now.toLocalDate().plusDays(offset.toLong()).atTime(targetTime).atZone(now.zone)
        if (dayCandidate.dayOfWeek.value in alarm.daysOfWeek && dayCandidate.isAfter(now)) {
            return dayCandidate
        }
    }
    return candidate.plusDays(1)
}

data class RemainingUntilText(
    val longText: String,
    val shortText: String,
)

/**
 * Formats the remaining wall-clock duration until an alarm triggers.
 * - < 60_000 ms -> "< 1 dk" / "1 dakikadan az süre sonra çalacak"
 * - >= 60_000 ms -> rounded UP (ceil) to the next full minute
 * - >= 24h -> includes days ("2 gün 3 saat 14 dakika sonra çalacak" / "2 gün 3 sa 14 dk")
 */
fun formatRemainingUntil(
    triggerAtWallMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
): RemainingUntilText {
    val diff = triggerAtWallMillis - nowMillis
    if (diff < 60_000L) {
        return RemainingUntilText(
            longText = "1 dakikadan az süre sonra çalacak",
            shortText = "< 1 dk",
        )
    }
    val totalMinutes = (diff + 59_999L) / 60_000L
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L

    val longParts = buildList {
        if (days > 0L) add("$days gün")
        if (hours > 0L) add("$hours saat")
        if (minutes > 0L) add("$minutes dakika")
    }
    val shortParts = buildList {
        if (days > 0L) add("$days gün")
        if (hours > 0L) add("$hours sa")
        if (minutes > 0L) add("$minutes dk")
    }
    return RemainingUntilText(
        longText = "${longParts.joinToString(" ")} sonra çalacak",
        shortText = shortParts.joinToString(" "),
    )
}

fun formatAlarmCardSubtitle(
    context: Context,
    alarm: AlarmItem,
    now: ZonedDateTime = ZonedDateTime.now(),
): String {
    val repeat = formatRepeatDays(context, alarm.daysOfWeek)
    if (!alarm.enabled) return repeat
    val triggerMs = computeNextAlarmTrigger(alarm, now).toInstant().toEpochMilli()
    val remShort = formatRemainingUntil(triggerMs, now.toInstant().toEpochMilli()).shortText
    return if (alarm.daysOfWeek.isEmpty()) {
        "$remShort sonra"
    } else {
        "$repeat • $remShort sonra"
    }
}

fun formatNextAlarmBanner(
    context: Context,
    alarms: List<AlarmItem>,
    now: ZonedDateTime = ZonedDateTime.now(),
): String {
    val next = alarms
        .filter { it.enabled }
        .map { computeNextAlarmTrigger(it, now) }
        .minByOrNull { it.toInstant() }
        ?: return context.getString(R.string.alarm_next_none)

    val timeText = formatTimeHHmm(next)
    val nowMs = now.toInstant().toEpochMilli()
    val triggerMs = next.toInstant().toEpochMilli()
    val diffMs = triggerMs - nowMs
    val today = now.toLocalDate()
    val nextDate = next.toLocalDate()
    val dayText = when {
        diffMs >= 24L * 3600_000L -> dayShortTr(next.dayOfWeek.value).upperTr()
        nextDate == today -> "BUGÜN"
        nextDate == today.plusDays(1) -> "YARIN"
        else -> dayShortTr(next.dayOfWeek.value).upperTr()
    }
    val remShortUpper = formatRemainingUntil(triggerMs, nowMs).shortText.upperTr()
    return context.getString(R.string.alarm_next_prefix, "$dayText $timeText", remShortUpper)
}

fun currentDateKey(): String = LocalDate.now().toString()

fun currentBootCount(context: Context): Int = runCatching {
    Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}.getOrDefault(0)

fun resolveRemainingMillis(
    remainingWhenPaused: Long,
    targetEndElapsedMillis: Long,
    targetEndWallMillis: Long,
    savedBootCount: Int,
    nowElapsedMillis: Long,
    nowWallMillis: Long,
    currentBootCount: Int,
): Long {
    val useElapsed = savedBootCount == currentBootCount && targetEndElapsedMillis > 0L
    val raw = if (useElapsed) {
        targetEndElapsedMillis - nowElapsedMillis
    } else if (targetEndWallMillis > 0L) {
        targetEndWallMillis - nowWallMillis
    } else {
        remainingWhenPaused
    }
    return raw.coerceAtLeast(0L)
}

fun resolveDefaultAlarmSound(context: Context): SoundOption {
    val uri: Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    if (uri != null) {
        val title = runCatching {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: context.getString(R.string.sound_default_alarm)
        return SoundOption(uri = uri.toString(), title = title, category = "Alarm")
    }
    return SoundOption(
        uri = "",
        title = context.getString(R.string.sound_builtin_fallback),
        category = "Yerleşik",
    )
}

fun resolveDefaultTimerSound(context: Context): SoundOption {
    val uri: Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    if (uri != null) {
        val title = runCatching {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: context.getString(R.string.sound_default_alarm)
        return SoundOption(uri = uri.toString(), title = title, category = "Alarm")
    }
    return SoundOption(
        uri = "",
        title = context.getString(R.string.sound_builtin_fallback),
        category = "Yerleşik",
    )
}

fun listDeviceSounds(context: Context, includeNotifications: Boolean): List<SoundOption> {
    val results = mutableListOf<SoundOption>()
    val seen = mutableSetOf<String>()

    fun query(type: Int, categoryLabel: String) {
        runCatching {
            val manager = RingtoneManager(context).apply { setType(type) }
            val cursor = manager.cursor ?: return
            cursor.use { c ->
                while (c.moveToNext()) {
                    val pos = c.position
                    val uri = manager.getRingtoneUri(pos)?.toString() ?: continue
                    if (!seen.add(uri)) continue
                    val title = c.getString(RingtoneManager.TITLE_COLUMN_INDEX)?.trim().orEmpty()
                    if (title.isNotEmpty()) {
                        results.add(SoundOption(uri = uri, title = title, category = categoryLabel))
                    }
                }
            }
        }
    }

    query(RingtoneManager.TYPE_ALARM, "Alarm")
    if (includeNotifications) {
        query(RingtoneManager.TYPE_NOTIFICATION, "Bildirim")
    }
    query(RingtoneManager.TYPE_RINGTONE, "Zil sesi")

    if (results.isEmpty()) {
        results.add(
            SoundOption(
                uri = "",
                title = context.getString(R.string.sound_builtin_fallback),
                category = "Yerleşik",
            )
        )
    }
    return results
}

fun calculateStableAlarmRequestCode(alarmId: String): Int {
    val hash = alarmId.hashCode() and 0x7FFFFFFF
    return 10_000 + (hash % 80_000)
}

fun remainingDurationUntilMidnight(): Long {
    val now = ZonedDateTime.now()
    val tomorrow = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    return Duration.between(now, tomorrow).toMillis().coerceAtLeast(1_000L)
}
