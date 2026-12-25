package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.AlarmItem
import com.example.data.SoundOption
import com.example.data.WorldCity
import com.example.system.FocusGuard
import com.example.system.FocusPermissionStatus
import com.example.system.WORLD_CITY_CATALOG
import com.example.system.dayShortTr
import com.example.system.formatClockDiff
import com.example.system.formatTimeHHmm
import com.example.ui.theme.SaatBackground
import com.example.ui.theme.SaatBorder
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatDanger
import com.example.ui.theme.SaatGold
import com.example.ui.theme.SaatMuted
import com.example.ui.theme.SaatOnGold
import com.example.ui.theme.SaatSurface
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldCityPickerSheet(
    context: Context,
    onSelect: (WorldCity) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val now = remember { ZonedDateTime.now() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SaatSurface,
        contentColor = SaatCream,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SaatBorder),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.clock_pick_city),
                style = MaterialTheme.typography.titleMedium,
                color = SaatCream,
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(WORLD_CITY_CATALOG, key = { it.zoneId }) { city ->
                    val zoned = now.withZoneSameInstant(ZoneId.of(city.zoneId))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelect(city)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(city.cityName, color = SaatCream, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text(
                                formatClockDiff(context, city.zoneId, now),
                                color = SaatMuted,
                                fontSize = 13.sp,
                            )
                        }
                        Text(
                            formatTimeHHmm(zoned),
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
                            color = SaatCream,
                        )
                    }
                    HorizontalDivider(color = SaatBorder.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorSheet(
    editing: AlarmItem?,
    defaultSound: SoundOption,
    onPickSoundClick: () -> Unit,
    selectedSound: SoundOption,
    onSave: (hour: Int, minute: Int, label: String, daysOfWeek: Set<Int>) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val now = remember { ZonedDateTime.now() }
    var hour by remember { mutableIntStateOf(editing?.hour ?: now.hour) }
    var minute by remember { mutableIntStateOf(editing?.minute ?: now.minute) }
    var label by remember { mutableStateOf(editing?.label.orEmpty()) }
    var days by remember { mutableStateOf(editing?.daysOfWeek ?: emptySet()) }

    var keyboardMode by remember { mutableStateOf(false) }
    var compactInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val invalidTimeMsg = stringResource(R.string.picker_invalid_time)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SaatSurface,
        contentColor = SaatCream,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SaatBorder),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(if (editing == null) R.string.alarm_new_title else R.string.alarm_edit_title),
                style = MaterialTheme.typography.titleMedium,
                color = SaatCream,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(14.dp))

            // Fast cyclic wheel + one-tap keyboard entry (ZERO +/- buttons!)
            AlarmQuickTimePicker(
                hour = hour,
                minute = minute,
                onHourChange = { hour = it },
                onMinuteChange = { minute = it },
                errorText = errorText,
                onClearError = { errorText = null },
                keyboardMode = keyboardMode,
                onKeyboardModeChange = { keyboardMode = it },
                compactInput = compactInput,
                onCompactInputChange = { compactInput = it },
            )

            Spacer(modifier = Modifier.height(18.dp))

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                placeholder = { Text(stringResource(R.string.alarm_label_hint), color = SaatMuted) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alarm_label_input"),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SaatGold,
                    unfocusedBorderColor = SaatBorder,
                    focusedTextColor = SaatCream,
                    unfocusedTextColor = SaatCream,
                    cursorColor = SaatGold,
                    focusedContainerColor = SaatBackground,
                    unfocusedContainerColor = SaatBackground,
                ),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.alarm_repeat),
                color = SaatMuted,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (1..7).forEach { isoDay ->
                    val selected = isoDay in days
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                days = if (selected) days - isoDay else days + isoDay
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) SaatGold else SaatBackground,
                        border = BorderStroke(1.dp, if (selected) SaatGold else SaatBorder),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = dayShortTr(isoDay),
                                color = if (selected) SaatOnGold else SaatMuted,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onPickSoundClick),
                shape = RoundedCornerShape(16.dp),
                color = SaatBackground,
                border = BorderStroke(1.dp, SaatBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.alarm_sound), color = SaatMuted, fontSize = 14.sp)
                    Text(
                        text = selectedSound.title.ifBlank { defaultSound.title },
                        color = SaatCream,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (onDelete != null) {
                    SaatActionPill(
                        label = stringResource(R.string.alarm_delete),
                        primary = false,
                        onClick = onDelete,
                        modifier = Modifier.weight(1f),
                        testTag = "alarm_delete_button",
                    )
                } else {
                    SaatActionPill(
                        label = stringResource(R.string.alarm_cancel),
                        primary = false,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
                SaatActionPill(
                    label = stringResource(R.string.alarm_save),
                    primary = true,
                    onClick = {
                        if (keyboardMode) {
                            val parsed = parseCompactTimeOrNull(compactInput)
                            if (parsed == null) {
                                errorText = invalidTimeMsg
                                return@SaatActionPill
                            }
                            onSave(parsed.first, parsed.second, label, days)
                        } else {
                            onSave(hour, minute, label, days)
                        }
                    },
                    modifier = Modifier.weight(1.3f),
                    testTag = "alarm_save_button",
                )
            }
        }
    }
}

@Composable
fun PomodoroDurationDialog(
    title: String,
    range: IntRange,
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableIntStateOf(initialMinutes.coerceIn(range)) }
    var keyboardMode by remember { mutableStateOf(false) }
    var keyboardText by remember { mutableStateOf(initialMinutes.toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val invalidMsg = stringResource(R.string.picker_invalid_minutes, range.first, range.last)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = SaatSurface,
            border = BorderStroke(1.dp, SaatBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = SaatCream, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(14.dp))

                SingleMinutesPickerContent(
                    range = range,
                    initialMinutes = minutes,
                    onChange = { minutes = it },
                    keyboardMode = keyboardMode,
                    onKeyboardModeChange = { keyboardMode = it },
                    keyboardText = keyboardText,
                    onKeyboardTextChange = { keyboardText = it },
                    errorText = errorText,
                    onClearError = { errorText = null },
                )

                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SaatActionPill(
                        label = stringResource(R.string.alarm_cancel),
                        primary = false,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                    )
                    SaatActionPill(
                        label = stringResource(R.string.alarm_save),
                        primary = true,
                        onClick = {
                            if (keyboardMode) {
                                val parsed = keyboardText.toIntOrNull()
                                if (parsed == null || parsed !in range) {
                                    errorText = invalidMsg
                                    return@SaatActionPill
                                }
                                onConfirm(parsed)
                            } else {
                                onConfirm(minutes.coerceIn(range))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                        testTag = "pomodoro_duration_save_button",
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPickerSheet(
    sounds: List<SoundOption>,
    selectedUri: String,
    onSelect: (SoundOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SaatSurface,
        contentColor = SaatCream,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SaatBorder),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.sound_picker_title),
                style = MaterialTheme.typography.titleMedium,
                color = SaatCream,
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(sounds, key = { "${it.category}_${it.uri}" }) { option ->
                    val isSelected = option.uri == selectedUri
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelect(option)
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                color = if (isSelected) SaatGold else SaatCream,
                                fontSize = 16.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                            Text(
                                text = option.category,
                                color = SaatMuted,
                                fontSize = 12.sp,
                            )
                        }
                        if (isSelected) {
                            Text("Seçili", color = SaatGold, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    HorizontalDivider(color = SaatBorder.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@Composable
fun SaatTextInputDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    showClearButton: Boolean = false,
    deleteButtonLabel: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    var value by remember { mutableStateOf(initialValue) }
    val clearDesc = stringResource(R.string.pomodoro_task_clear_desc)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SaatSurface,
            border = BorderStroke(1.dp, SaatBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = SaatCream)
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    placeholder = { Text(placeholder, color = SaatMuted) },
                    singleLine = true,
                    trailingIcon = if (showClearButton && value.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { value = "" },
                                modifier = Modifier.testTag("task_clear_button"),
                            ) {
                                Icon(
                                    imageVector = SaatIcons.Close,
                                    contentDescription = clearDesc,
                                    tint = SaatMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_input_field"),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SaatGold,
                        unfocusedBorderColor = SaatBorder,
                        focusedTextColor = SaatCream,
                        unfocusedTextColor = SaatCream,
                        cursorColor = SaatGold,
                        focusedContainerColor = SaatBackground,
                        unfocusedContainerColor = SaatBackground,
                    ),
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SaatActionPill(
                        label = stringResource(R.string.alarm_cancel),
                        primary = false,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                    )
                    SaatActionPill(
                        label = stringResource(R.string.alarm_save),
                        primary = true,
                        onClick = { onConfirm(value) },
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                        testTag = "task_save_button",
                    )
                }
                if (deleteButtonLabel != null && onDelete != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(onClick = onDelete)
                            .testTag("task_delete_button"),
                        shape = RoundedCornerShape(24.dp),
                        color = SaatBackground,
                        border = BorderStroke(1.dp, SaatDanger.copy(alpha = 0.45f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = deleteButtonLabel,
                                color = SaatDanger,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomTimerDialog(
    initialMillis: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val totalSec = (initialMillis / 1000L).toInt().coerceAtLeast(0)
    var hours by remember { mutableIntStateOf((totalSec / 3600).coerceIn(0, 23)) }
    var minutes by remember { mutableIntStateOf(((totalSec % 3600) / 60).coerceIn(0, 59)) }
    var seconds by remember { mutableIntStateOf((totalSec % 60).coerceIn(0, 59)) }

    var keyboardMode by remember { mutableStateOf(false) }
    var hText by remember { mutableStateOf(hours.toString()) }
    var mText by remember { mutableStateOf(minutes.toString()) }
    var sText by remember { mutableStateOf(seconds.toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val invalidTimerMsg = stringResource(R.string.picker_invalid_timer)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = SaatSurface,
            border = BorderStroke(1.dp, SaatBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.timer_custom_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaatCream,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(14.dp))

                HmsDurationPickerContent(
                    hours = hours,
                    minutes = minutes,
                    seconds = seconds,
                    onHoursChange = {
                        hours = it
                        errorText = null
                    },
                    onMinutesChange = {
                        minutes = it
                        errorText = null
                    },
                    onSecondsChange = {
                        seconds = it
                        errorText = null
                    },
                    keyboardMode = keyboardMode,
                    onKeyboardModeChange = { keyboardMode = it },
                    hText = hText,
                    mText = mText,
                    sText = sText,
                    onHText = { hText = it },
                    onMText = { mText = it },
                    onSText = { sText = it },
                    errorText = errorText,
                    onClearError = { errorText = null },
                )

                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SaatActionPill(
                        label = stringResource(R.string.alarm_cancel),
                        primary = false,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                    )
                    SaatActionPill(
                        label = stringResource(R.string.alarm_save),
                        primary = true,
                        onClick = {
                            if (keyboardMode) {
                                val h = hText.toIntOrNull() ?: 0
                                val m = mText.toIntOrNull() ?: 0
                                val s = sText.toIntOrNull() ?: 0
                                if (h !in 0..23 || m !in 0..59 || s !in 0..59) {
                                    errorText = invalidTimerMsg
                                    return@SaatActionPill
                                }
                                val ms = (h * 3600L + m * 60L + s) * 1000L
                                if (ms <= 0L) {
                                    errorText = invalidTimerMsg
                                    return@SaatActionPill
                                }
                                onConfirm(ms)
                            } else {
                                val ms = (hours * 3600L + minutes * 60L + seconds) * 1000L
                                onConfirm(ms)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                        testTag = "timer_custom_save_button",
                    )
                }
            }
        }
    }
}

@Composable
fun SaatConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SaatSurface,
            border = BorderStroke(1.dp, SaatBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = SaatCream)
                Spacer(modifier = Modifier.height(10.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium, color = SaatMuted)
                Spacer(modifier = Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SaatActionPill(
                        label = dismissLabel,
                        primary = false,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                    )
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .clickable(onClick = onConfirm),
                        shape = RoundedCornerShape(25.dp),
                        color = if (destructive) SaatDanger else SaatGold,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(confirmLabel, color = SaatOnGold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PomodoroPauseBlockingDialog(
    onAllowTemporarily: () -> Unit,
    onKeepBlocking: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = SaatSurface,
            border = BorderStroke(1.dp, SaatBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = stringResource(R.string.pomodoro_pause_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaatCream,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.pomodoro_pause_dialog_msg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaatMuted,
                )
                Spacer(modifier = Modifier.height(22.dp))
                SaatActionPill(
                    label = stringResource(R.string.pomodoro_pause_allow),
                    primary = true,
                    onClick = onAllowTemporarily,
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp,
                    testTag = "pomodoro_pause_allow_button",
                )
                Spacer(modifier = Modifier.height(10.dp))
                SaatActionPill(
                    label = stringResource(R.string.pomodoro_pause_keep),
                    primary = false,
                    onClick = onKeepBlocking,
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp,
                    testTag = "pomodoro_pause_keep_button",
                )
            }
        }
    }
}

@Composable
fun FocusPermissionsDialog(
    context: Context,
    status: FocusPermissionStatus,
    onRequestRuntimePermission: (String) -> Unit,
    onLaunchSettings: (Intent) -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = SaatSurface,
            border = BorderStroke(1.dp, SaatBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = stringResource(R.string.perms_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaatCream,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.perms_dialog_msg),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = SaatMuted,
                )
                Spacer(modifier = Modifier.height(12.dp))

                PermissionRow(
                    title = stringResource(R.string.perms_notifications),
                    granted = status.notificationsGranted,
                    onClick = {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            onRequestRuntimePermission(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                PermissionRow(
                    title = stringResource(R.string.perms_dnd),
                    granted = status.dndPolicyGranted,
                    onClick = { onLaunchSettings(FocusGuard.dndSettingsIntent()) },
                )
                PermissionRow(
                    title = stringResource(R.string.perms_call_screening),
                    granted = status.callScreeningRoleHeld,
                    onClick = {
                        FocusGuard.callScreeningRoleIntent(context)?.let(onLaunchSettings)
                    },
                )
                PermissionRow(
                    title = stringResource(R.string.perms_contacts),
                    granted = status.contactsGranted,
                    onClick = { onRequestRuntimePermission(Manifest.permission.READ_CONTACTS) },
                )
                PermissionRow(
                    title = stringResource(R.string.perms_full_screen),
                    granted = status.fullScreenIntentGranted,
                    onClick = { onLaunchSettings(FocusGuard.fullScreenIntentSettings(context)) },
                )
                PermissionRow(
                    title = stringResource(R.string.perms_exact_alarm),
                    granted = status.exactAlarmGranted,
                    onClick = { onLaunchSettings(FocusGuard.exactAlarmSettingsIntent(context)) },
                )
                PermissionRow(
                    title = stringResource(R.string.perms_battery),
                    granted = status.batteryUnrestricted,
                    onClick = {
                        runCatching {
                            onLaunchSettings(FocusGuard.requestIgnoreBatteryOptimizationsIntent(context))
                        }.onFailure {
                            onLaunchSettings(FocusGuard.batteryOptimizationIntent())
                        }
                    },
                )
                if (!status.batteryUnrestricted) {
                    Text(
                        text = stringResource(R.string.perms_battery_hint),
                        color = SaatMuted.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.perms_note_limits),
                    color = SaatMuted.copy(alpha = 0.8f),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SaatActionPill(
                        label = stringResource(R.string.perms_close),
                        primary = false,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                    )
                    SaatActionPill(
                        label = stringResource(R.string.perms_continue),
                        primary = true,
                        onClick = onContinue,
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !granted, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = SaatCream,
            fontSize = 13.5.sp,
            modifier = Modifier.weight(1f),
        )
        if (granted) {
            Text(
                text = stringResource(R.string.perms_granted),
                color = SaatGold,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
        } else {
            TextButton(onClick = onClick) {
                Text(
                    text = stringResource(R.string.perms_grant),
                    color = SaatGold,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
