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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.AlarmItem
import com.example.data.SoundOption
import com.example.data.WorldCity
import com.example.system.FocusGuard
import com.example.system.FocusPermissionStatus
import com.example.system.TR_LOCALE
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
            Spacer(modifier = Modifier.height(18.dp))

            // Clean numeric hour : minute stepper matching app aesthetic
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                TimeStepperColumn(
                    value = hour,
                    max = 23,
                    onValueChange = { hour = it },
                    tagPrefix = "alarm_hour",
                )
                Text(
                    text = ":",
                    style = MaterialTheme.typography.displayMedium,
                    color = SaatCream,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                TimeStepperColumn(
                    value = minute,
                    max = 59,
                    onValueChange = { minute = it },
                    tagPrefix = "alarm_minute",
                )
            }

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

            Spacer(modifier = Modifier.height(22.dp))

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
                    onClick = { onSave(hour, minute, label, days) },
                    modifier = Modifier.weight(1.3f),
                    testTag = "alarm_save_button",
                )
            }
        }
    }
}

@Composable
private fun TimeStepperColumn(
    value: Int,
    max: Int,
    onValueChange: (Int) -> Unit,
    tagPrefix: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier
                .width(78.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onValueChange(if (value >= max) 0 else value + 1) }
                .testTag("${tagPrefix}_inc"),
            shape = RoundedCornerShape(14.dp),
            color = SaatBackground,
            border = BorderStroke(1.dp, SaatBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("+", color = SaatGold, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = String.format(TR_LOCALE, "%02d", value),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 54.sp),
            color = SaatCream,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            modifier = Modifier
                .width(78.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onValueChange(if (value <= 0) max else value - 1) }
                .testTag("${tagPrefix}_dec"),
            shape = RoundedCornerShape(14.dp),
            color = SaatBackground,
            border = BorderStroke(1.dp, SaatBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("−", color = SaatGold, fontSize = 20.sp, fontWeight = FontWeight.Medium)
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
) {
    var value by remember { mutableStateOf(initialValue) }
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
                    modifier = Modifier.fillMaxWidth(),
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
                    )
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
    var hoursText by remember { mutableStateOf((totalSec / 3600).takeIf { it > 0 }?.toString().orEmpty()) }
    var minutesText by remember { mutableStateOf(((totalSec % 3600) / 60).takeIf { it > 0 }?.toString().orEmpty()) }
    var secondsText by remember { mutableStateOf((totalSec % 60).takeIf { it > 0 }?.toString().orEmpty()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SaatSurface,
            border = BorderStroke(1.dp, SaatBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    stringResource(R.string.timer_custom_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaatCream,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DurationField(
                        label = stringResource(R.string.timer_hours_label),
                        value = hoursText,
                        onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) hoursText = it },
                        modifier = Modifier.weight(1f),
                    )
                    DurationField(
                        label = stringResource(R.string.timer_minutes_label),
                        value = minutesText,
                        onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) minutesText = it },
                        modifier = Modifier.weight(1f),
                    )
                    DurationField(
                        label = stringResource(R.string.timer_seconds_label),
                        value = secondsText,
                        onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) secondsText = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            val h = hoursText.toLongOrNull() ?: 0L
                            val m = minutesText.toLongOrNull() ?: 0L
                            val s = secondsText.toLongOrNull() ?: 0L
                            onConfirm((h * 3600L + m * 60L + s) * 1000L)
                        },
                        modifier = Modifier.weight(1f),
                        height = 50.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun DurationField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            placeholder = {
                Text("00", color = SaatMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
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
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, color = SaatMuted, fontSize = 12.sp)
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
                Spacer(modifier = Modifier.height(14.dp))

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
                    onClick = { onLaunchSettings(FocusGuard.batteryOptimizationIntent()) },
                )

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
            .padding(horizontal = 4.dp, vertical = 6.dp),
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
