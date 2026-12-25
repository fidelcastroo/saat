package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.data.AlarmItem
import com.example.data.SoundOption
import com.example.system.formatAlarmCardSubtitle
import com.example.system.formatAlarmTime
import com.example.system.formatNextAlarmBanner
import com.example.system.resolveDefaultAlarmSound
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import com.example.ui.components.AggressiveModeBanner
import com.example.ui.components.AlarmEditorSheet
import com.example.ui.components.SaatCard
import com.example.ui.components.SaatConfirmDialog
import com.example.ui.components.SaatHeader
import com.example.ui.components.SaatToggleSwitch
import com.example.ui.components.SoundPickerSheet
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatGold
import com.example.ui.theme.SaatMuted
import com.example.ui.theme.SaatSurface

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlarmScreen(
    alarms: List<AlarmItem>,
    deviceSounds: List<SoundOption>,
    onLoadSounds: () -> Unit,
    onSaveAlarm: (existingId: String?, hour: Int, minute: Int, label: String, daysOfWeek: Set<Int>, sound: SoundOption) -> Unit,
    onToggleAlarm: (alarmId: String, enabled: Boolean) -> Unit,
    onDeleteAlarm: (alarmId: String) -> Unit,
    showBatteryBanner: Boolean = false,
    onRequestBatteryExemption: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val defaultSound = remember { resolveDefaultAlarmSound(context) }

    var showEditor by remember { mutableStateOf(false) }
    var editorSessionId by remember { mutableIntStateOf(0) }
    var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }
    var selectedSound by remember { mutableStateOf(defaultSound) }
    var showSoundPicker by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<AlarmItem?>(null) }

    var nowWallMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = System.currentTimeMillis()
                nowWallMillis = now
                val delayMs = (60_000L - (now % 60_000L) + 50L).coerceIn(250L, 60_050L)
                delay(delayMs)
            }
        }
    }

    val minuteBucket = nowWallMillis / 60_000L
    val nowZoned = remember(minuteBucket) {
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowWallMillis), ZoneId.systemDefault())
    }
    val nextBanner = remember(alarms, minuteBucket) {
        formatNextAlarmBanner(context, alarms, nowZoned)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(top = 18.dp, bottom = 114.dp),
    ) {
        SaatHeader(
            eyebrow = nextBanner,
            title = stringResource(R.string.alarm_title),
        )

        if (showBatteryBanner) {
            Spacer(modifier = Modifier.height(14.dp))
            AggressiveModeBanner(onOpenClick = onRequestBatteryExemption)
        }

        Spacer(modifier = Modifier.height(22.dp))

        if (alarms.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.alarm_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = SaatMuted,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                alarms.forEach { alarm ->
                    SaatCard(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .combinedClickable(
                                onClick = {
                                    editingAlarm = alarm
                                    selectedSound = SoundOption(
                                        uri = alarm.soundUri.ifBlank { defaultSound.uri },
                                        title = alarm.soundTitle.ifBlank { defaultSound.title },
                                        category = "Alarm",
                                    )
                                    editorSessionId++
                                    showEditor = true
                                },
                                onLongClick = { pendingDelete = alarm },
                            )
                            .testTag("alarm_card_${alarm.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 22.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = alarm.label.ifBlank { stringResource(R.string.alarm_default_label) },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (alarm.enabled) SaatCream else SaatMuted,
                                    maxLines = 1,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = formatAlarmCardSubtitle(context, alarm, nowZoned),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SaatMuted,
                                    maxLines = 1,
                                )
                            }

                            Text(
                                text = formatAlarmTime(alarm.hour, alarm.minute),
                                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 34.sp),
                                color = if (alarm.enabled) SaatCream else SaatMuted,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            SaatToggleSwitch(
                                checked = alarm.enabled,
                                onCheckedChange = { onToggleAlarm(alarm.id, it) },
                                testTag = "alarm_toggle_${alarm.id}",
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Full-width gold-bordered "+ Yeni alarm" pill button
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(30.dp))
                .combinedClickable(
                    onClick = {
                        editingAlarm = null
                        selectedSound = defaultSound
                        editorSessionId++
                        showEditor = true
                    },
                )
                .testTag("alarm_add_button"),
            shape = RoundedCornerShape(30.dp),
            color = SaatSurface.copy(alpha = 0.25f),
            border = BorderStroke(1.dp, SaatGold),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.alarm_add_button),
                    color = SaatGold,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    if (showEditor) {
        key(editorSessionId) {
            AlarmEditorSheet(
                editing = editingAlarm,
                defaultSound = defaultSound,
                selectedSound = selectedSound,
                onPickSoundClick = {
                    onLoadSounds()
                    showSoundPicker = true
                },
                onSave = { hour, minute, label, days ->
                    onSaveAlarm(editingAlarm?.id, hour, minute, label, days, selectedSound)
                    showEditor = false
                },
                onDelete = editingAlarm?.let { existing ->
                    {
                        onDeleteAlarm(existing.id)
                        showEditor = false
                    }
                },
                onDismiss = { showEditor = false },
            )
        }
    }

    if (showSoundPicker) {
        SoundPickerSheet(
            sounds = deviceSounds.ifEmpty { listOf(defaultSound) },
            selectedUri = selectedSound.uri,
            onSelect = { selectedSound = it },
            onDismiss = { showSoundPicker = false },
        )
    }

    pendingDelete?.let { alarm ->
        SaatConfirmDialog(
            title = stringResource(R.string.alarm_delete_confirm_title),
            message = stringResource(R.string.alarm_delete_confirm_msg),
            confirmLabel = stringResource(R.string.alarm_delete),
            dismissLabel = stringResource(R.string.alarm_cancel),
            destructive = true,
            onConfirm = {
                onDeleteAlarm(alarm.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}
