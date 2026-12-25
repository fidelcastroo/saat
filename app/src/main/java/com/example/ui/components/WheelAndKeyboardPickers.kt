package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.system.TR_LOCALE
import com.example.ui.theme.SaatBackground
import com.example.ui.theme.SaatBorder
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatDanger
import com.example.ui.theme.SaatGold
import com.example.ui.theme.SaatMuted
import com.example.ui.theme.SaatSurface
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.math.abs

/**
 * 120 FPS cyclic snap-wheel picker column with centered champagne-gold guide lines,
 * haptic tick on selection change, and tap-center-to-type callback.
 * Zero +/- buttons anywhere.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WheelNumberColumn(
    values: IntRange,
    selectedValue: Int,
    onValueSelected: (Int) -> Unit,
    onCenterTap: () -> Unit,
    modifier: Modifier = Modifier,
    unitLabel: String? = null,
    padTwoDigits: Boolean = true,
    columnWidth: Dp = 92.dp,
) {
    val valueList = remember(values) { values.toList() }
    val count = valueList.size.coerceAtLeast(1)
    val virtualCount = remember(count) { count * 400 }
    val baseStart = remember(count) { (virtualCount / 2) - ((virtualCount / 2) % count) }
    val initialOffset = remember(values) {
        valueList.indexOf(selectedValue).coerceAtLeast(0)
    }

    val itemHeight = 56.dp
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = baseStart + initialOffset)
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState, snapPosition = SnapPosition.Center)
    val haptic = LocalHapticFeedback.current

    // Always invoke the latest parent callback and compare against the latest selectedValue
    // so long-lived LaunchedEffect collectors never capture stale closures.
    val currentOnValueSelected by rememberUpdatedState(onValueSelected)
    val currentSelectedValue by rememberUpdatedState(selectedValue)

    // Keep wheel centered when parent updates value programmatically (e.g. from keyboard mode),
    // waiting for initial layout and never interrupting an active user scroll/fling.
    LaunchedEffect(selectedValue, values) {
        if (listState.layoutInfo.visibleItemsInfo.isEmpty()) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
        }
        if (listState.isScrollInProgress) return@LaunchedEffect
        val info = listState.layoutInfo
        val currentIdx = centerItemIndexOrNull(info.visibleItemsInfo, info.viewportStartOffset, info.viewportEndOffset)
            ?: return@LaunchedEffect
        val currentVal = valueList[(currentIdx % count + count) % count]
        if (currentVal != selectedValue) {
            val targetIdx = baseStart + valueList.indexOf(selectedValue).coerceAtLeast(0)
            listState.scrollToItem(targetIdx)
        }
    }

    val centeredIndexOrNull by remember(listState, virtualCount) {
        derivedStateOf {
            val info = listState.layoutInfo
            centerItemIndexOrNull(info.visibleItemsInfo, info.viewportStartOffset, info.viewportEndOffset)
                ?.coerceIn(0, virtualCount - 1)
        }
    }
    val centeredIndex = centeredIndexOrNull ?: (baseStart + initialOffset)

    LaunchedEffect(listState, valueList) {
        snapshotFlow { centeredIndexOrNull }
            .filterNotNull()
            .map { idx -> valueList[(idx % count + count) % count] }
            .distinctUntilChanged()
            .collect { value ->
                if (value != currentSelectedValue) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnValueSelected(value)
                }
            }
    }

    Column(
        modifier = modifier.width(columnWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(columnWidth)
                .height(itemHeight * 3),
            contentAlignment = Alignment.Center,
        ) {
            // Subtle champagne-gold frame framing the snapped center row
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SaatGold.copy(alpha = 0.7f)),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SaatGold.copy(alpha = 0.7f)),
                )
            }

            LazyColumn(
                state = listState,
                flingBehavior = snapBehavior,
                contentPadding = PaddingValues(vertical = itemHeight),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight * 3)
                    .preferredFrameRate(FrameRateCategory.High),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                items(
                    count = virtualCount,
                    key = { it },
                ) { idx ->
                    val num = valueList[(idx % count + count) % count]
                    val isCenter = idx == centeredIndex
                    val text = if (padTwoDigits) {
                        String.format(TR_LOCALE, "%02d", num)
                    } else {
                        num.toString()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = isCenter, onClick = onCenterTap),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = text,
                            style = if (isCenter) {
                                MaterialTheme.typography.displayMedium.copy(
                                    fontSize = 44.sp,
                                    lineHeight = 48.sp,
                                    fontWeight = FontWeight.Light,
                                )
                            } else {
                                MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 26.sp,
                                    lineHeight = 30.sp,
                                )
                            },
                            color = if (isCenter) SaatCream else SaatMuted.copy(alpha = 0.55f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (!unitLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(unitLabel, color = SaatMuted, fontSize = 12.sp)
        }
    }
}

private fun centerItemIndexOrNull(
    visibleItems: List<androidx.compose.foundation.lazy.LazyListItemInfo>,
    viewportStart: Int,
    viewportEnd: Int,
): Int? {
    if (visibleItems.isEmpty()) return null
    val center = (viewportStart + viewportEnd) / 2
    return visibleItems.minByOrNull { abs((it.offset + it.size / 2) - center) }?.index
}

@Composable
fun PickerModeToggleChip(
    keyboardMode: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(18.dp),
        color = SaatBackground,
        border = BorderStroke(1.dp, SaatBorder),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(if (keyboardMode) R.string.picker_wheel_hint else R.string.picker_keyboard_hint),
                color = SaatGold,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
fun AlarmQuickTimePicker(
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
    errorText: String?,
    onClearError: () -> Unit,
    keyboardMode: Boolean,
    onKeyboardModeChange: (Boolean) -> Unit,
    compactInput: String,
    onCompactInputChange: (String) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (!keyboardMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                WheelNumberColumn(
                    values = 0..23,
                    selectedValue = hour,
                    onValueSelected = onHourChange,
                    onCenterTap = {
                        onCompactInputChange(String.format(TR_LOCALE, "%02d%02d", hour, minute))
                        onClearError()
                        onKeyboardModeChange(true)
                    },
                    unitLabel = stringResource(R.string.picker_hour_short),
                    columnWidth = 96.dp,
                )
                Text(
                    text = ":",
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp),
                    color = SaatGold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 0.dp),
                )
                WheelNumberColumn(
                    values = 0..59,
                    selectedValue = minute,
                    onValueSelected = onMinuteChange,
                    onCenterTap = {
                        onCompactInputChange(String.format(TR_LOCALE, "%02d%02d", hour, minute))
                        onClearError()
                        onKeyboardModeChange(true)
                    },
                    unitLabel = stringResource(R.string.picker_min_short),
                    columnWidth = 96.dp,
                )
            }
        } else {
            OutlinedTextField(
                value = compactInput,
                onValueChange = { raw ->
                    val digits = raw.filter(Char::isDigit).take(4)
                    onCompactInputChange(digits)
                    onClearError()
                    if (digits.length == 4) {
                        parseCompactTimeOrNull(digits)?.let { (parsedH, parsedM) ->
                            onHourChange(parsedH)
                            onMinuteChange(parsedM)
                        }
                    }
                },
                placeholder = {
                    Text("0730", color = SaatMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 36.sp,
                    textAlign = TextAlign.Center,
                    color = SaatCream,
                ),
                isError = errorText != null,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.width(190.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SaatGold,
                    unfocusedBorderColor = SaatBorder,
                    errorBorderColor = SaatDanger,
                    focusedTextColor = SaatCream,
                    unfocusedTextColor = SaatCream,
                    cursorColor = SaatGold,
                    focusedContainerColor = SaatBackground,
                    unfocusedContainerColor = SaatBackground,
                ),
            )
            if (errorText != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(errorText, color = SaatDanger, fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        PickerModeToggleChip(
            keyboardMode = keyboardMode,
            onToggle = {
                if (!keyboardMode) {
                    onCompactInputChange(String.format(TR_LOCALE, "%02d%02d", hour, minute))
                    onClearError()
                }
                onKeyboardModeChange(!keyboardMode)
            },
        )
    }
}

fun parseCompactTimeOrNull(digits: String): Pair<Int, Int>? {
    val clean = digits.filter(Char::isDigit)
    if (clean.isEmpty()) return null
    val padded = when (clean.length) {
        1, 2 -> clean.padStart(2, '0') + "00"
        3 -> "0$clean"
        4 -> clean
        else -> return null
    }
    val h = padded.substring(0, 2).toIntOrNull() ?: return null
    val m = padded.substring(2, 4).toIntOrNull() ?: return null
    return if (h in 0..23 && m in 0..59) h to m else null
}

@Composable
fun SingleMinutesPickerContent(
    range: IntRange,
    initialMinutes: Int,
    onChange: (Int) -> Unit,
    keyboardMode: Boolean,
    onKeyboardModeChange: (Boolean) -> Unit,
    keyboardText: String,
    onKeyboardTextChange: (String) -> Unit,
    errorText: String?,
    onClearError: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (!keyboardMode) {
            WheelNumberColumn(
                values = range,
                selectedValue = initialMinutes.coerceIn(range),
                onValueSelected = onChange,
                onCenterTap = {
                    onKeyboardTextChange(initialMinutes.toString())
                    onKeyboardModeChange(true)
                },
                unitLabel = stringResource(R.string.timer_minutes_label),
                padTwoDigits = false,
                columnWidth = 128.dp,
            )
        } else {
            OutlinedTextField(
                value = keyboardText,
                onValueChange = { raw ->
                    val digits = raw.filter(Char::isDigit).take(3)
                    onKeyboardTextChange(digits)
                    onClearError()
                    val parsed = digits.toIntOrNull()
                    if (parsed != null && parsed in range) {
                        onChange(parsed)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 36.sp,
                    textAlign = TextAlign.Center,
                    color = SaatCream,
                ),
                isError = errorText != null,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.width(150.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SaatGold,
                    unfocusedBorderColor = SaatBorder,
                    errorBorderColor = SaatDanger,
                    focusedTextColor = SaatCream,
                    unfocusedTextColor = SaatCream,
                    cursorColor = SaatGold,
                    focusedContainerColor = SaatBackground,
                    unfocusedContainerColor = SaatBackground,
                ),
            )
            if (errorText != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(errorText, color = SaatDanger, fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        PickerModeToggleChip(
            keyboardMode = keyboardMode,
            onToggle = {
                if (!keyboardMode) {
                    onKeyboardTextChange(initialMinutes.toString())
                    onClearError()
                }
                onKeyboardModeChange(!keyboardMode)
            },
        )
    }
}

@Composable
fun HmsDurationPickerContent(
    hours: Int,
    minutes: Int,
    seconds: Int,
    onHoursChange: (Int) -> Unit,
    onMinutesChange: (Int) -> Unit,
    onSecondsChange: (Int) -> Unit,
    keyboardMode: Boolean,
    onKeyboardModeChange: (Boolean) -> Unit,
    hText: String,
    mText: String,
    sText: String,
    onHText: (String) -> Unit,
    onMText: (String) -> Unit,
    onSText: (String) -> Unit,
    errorText: String?,
    onClearError: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (!keyboardMode) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                WheelNumberColumn(
                    values = 0..23,
                    selectedValue = hours,
                    onValueSelected = onHoursChange,
                    onCenterTap = {
                        onHText(hours.toString())
                        onMText(minutes.toString())
                        onSText(seconds.toString())
                        onClearError()
                        onKeyboardModeChange(true)
                    },
                    unitLabel = stringResource(R.string.picker_hour_short),
                    columnWidth = 76.dp,
                )
                Text(":", style = MaterialTheme.typography.headlineSmall, color = SaatGold, modifier = Modifier.padding(horizontal = 4.dp))
                WheelNumberColumn(
                    values = 0..59,
                    selectedValue = minutes,
                    onValueSelected = onMinutesChange,
                    onCenterTap = {
                        onHText(hours.toString())
                        onMText(minutes.toString())
                        onSText(seconds.toString())
                        onClearError()
                        onKeyboardModeChange(true)
                    },
                    unitLabel = stringResource(R.string.picker_min_short),
                    columnWidth = 76.dp,
                )
                Text(":", style = MaterialTheme.typography.headlineSmall, color = SaatGold, modifier = Modifier.padding(horizontal = 4.dp))
                WheelNumberColumn(
                    values = 0..59,
                    selectedValue = seconds,
                    onValueSelected = onSecondsChange,
                    onCenterTap = {
                        onHText(hours.toString())
                        onMText(minutes.toString())
                        onSText(seconds.toString())
                        onClearError()
                        onKeyboardModeChange(true)
                    },
                    unitLabel = stringResource(R.string.picker_sec_short),
                    columnWidth = 76.dp,
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumericBoxField(
                    label = stringResource(R.string.timer_hours_label),
                    value = hText,
                    onValueChange = {
                        val digits = it.filter(Char::isDigit).take(2)
                        onHText(digits)
                        onClearError()
                        digits.toIntOrNull()?.takeIf { v -> v in 0..23 }?.let(onHoursChange)
                    },
                    modifier = Modifier.weight(1f),
                )
                NumericBoxField(
                    label = stringResource(R.string.timer_minutes_label),
                    value = mText,
                    onValueChange = {
                        val digits = it.filter(Char::isDigit).take(2)
                        onMText(digits)
                        onClearError()
                        digits.toIntOrNull()?.takeIf { v -> v in 0..59 }?.let(onMinutesChange)
                    },
                    modifier = Modifier.weight(1f),
                )
                NumericBoxField(
                    label = stringResource(R.string.timer_seconds_label),
                    value = sText,
                    onValueChange = {
                        val digits = it.filter(Char::isDigit).take(2)
                        onSText(digits)
                        onClearError()
                        digits.toIntOrNull()?.takeIf { v -> v in 0..59 }?.let(onSecondsChange)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            if (errorText != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(errorText, color = SaatDanger, fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        PickerModeToggleChip(
            keyboardMode = keyboardMode,
            onToggle = {
                if (!keyboardMode) {
                    onHText(hours.toString())
                    onMText(minutes.toString())
                    onSText(seconds.toString())
                    onClearError()
                }
                onKeyboardModeChange(!keyboardMode)
            },
        )
    }
}

@Composable
private fun NumericBoxField(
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
            placeholder = { Text("00", color = SaatMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center, color = SaatCream),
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
