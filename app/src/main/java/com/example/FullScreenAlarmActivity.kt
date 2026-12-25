package com.example

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RingKind
import com.example.data.SyncPrefs
import com.example.service.AlarmForegroundService
import com.example.system.upperTr
import com.example.ui.theme.SaatBackground
import com.example.ui.theme.SaatBorder
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatGold
import com.example.ui.theme.SaatMuted
import com.example.ui.theme.SaatOnGold
import com.example.ui.theme.SaatSurface
import com.example.ui.theme.SaatTheme

class FullScreenAlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()

        // User must press Complete/Dismiss button; back button cannot silence alarm.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        setContent {
            SaatTheme {
                val activeFlow by AlarmForegroundService.activeRingsFlow.collectAsState()
                val rings = activeFlow.ifEmpty { SyncPrefs.getActiveRings(this) }
                val current = rings.firstOrNull()

                LaunchedEffect(rings.isEmpty()) {
                    if (rings.isEmpty()) {
                        finish()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SaatBackground)
                        .safeDrawingPadding()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (current != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            val eyebrow = when (current.kind) {
                                RingKind.POMODORO_FOCUS, RingKind.POMODORO_BREAK ->
                                    getString(R.string.pomodoro_eyebrow)
                                RingKind.TIMER -> getString(R.string.timer_eyebrow)
                                RingKind.ALARM -> "ALARM"
                            }.upperTr()

                            Text(
                                text = eyebrow,
                                style = MaterialTheme.typography.labelMedium,
                                color = SaatGold,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            val resolvedTitle = current.title.ifBlank { getString(R.string.ring_alarm_default) }
                            val resolvedSubtitle = current.subtitle.takeIf { it.isNotBlank() && it != resolvedTitle }
                                ?: if (current.kind == RingKind.POMODORO_FOCUS && resolvedTitle != getString(R.string.ring_pomodoro_focus_done)) {
                                    getString(R.string.ring_pomodoro_focus_done)
                                } else {
                                    ""
                                }
                            Text(
                                text = resolvedTitle,
                                style = MaterialTheme.typography.headlineLarge,
                                color = SaatCream,
                                textAlign = TextAlign.Center,
                            )
                            if (resolvedSubtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = resolvedSubtitle,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                                    color = SaatMuted,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            Spacer(modifier = Modifier.height(56.dp))

                            val primaryLabel = if (current.kind == RingKind.ALARM) {
                                stringResource(R.string.ring_dismiss)
                            } else {
                                stringResource(R.string.ring_complete)
                            }

                            Button(
                                onClick = {
                                    AlarmForegroundService.sendDismiss(this@FullScreenAlarmActivity, current.ringId)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .testTag("alarm_fullscreen_complete_button"),
                                shape = RoundedCornerShape(32.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SaatGold,
                                    contentColor = SaatOnGold,
                                ),
                            ) {
                                Text(
                                    text = primaryLabel,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            if (current.kind == RingKind.ALARM && current.alarmId != null) {
                                Spacer(modifier = Modifier.height(16.dp))
                                OutlinedButton(
                                    onClick = {
                                        AlarmForegroundService.sendSnooze(this@FullScreenAlarmActivity, current.ringId)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(58.dp)
                                        .testTag("alarm_fullscreen_snooze_button"),
                                    shape = RoundedCornerShape(29.dp),
                                    border = BorderStroke(1.dp, SaatBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = SaatSurface,
                                        contentColor = SaatCream,
                                    ),
                                ) {
                                    Text(
                                        text = stringResource(R.string.ring_snooze_10),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun configureLockScreenWindow() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }
}
