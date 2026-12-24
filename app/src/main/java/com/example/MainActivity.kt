package com.example

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.SaatTab
import com.example.system.FocusGuard
import com.example.ui.ClockViewModel
import com.example.ui.components.FocusPermissionsDialog
import com.example.ui.components.PomodoroPauseBlockingDialog
import com.example.ui.components.SaatFloatingBottomBar
import com.example.ui.screens.AlarmScreen
import com.example.ui.screens.ClockScreen
import com.example.ui.screens.PomodoroScreen
import com.example.ui.screens.StopwatchScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.theme.SaatBackground
import com.example.ui.theme.SaatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 35) {
            window.decorView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
        }

        setContent {
            SaatTheme {
                val vm: ClockViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current

                val runtimePermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    vm.refreshPermissions()
                }

                val settingsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult(),
                ) {
                    vm.refreshPermissions()
                }

                val onRequestBatteryExemption: () -> Unit = {
                    runCatching {
                        settingsLauncher.launch(FocusGuard.requestIgnoreBatteryOptimizationsIntent(context))
                    }.onFailure {
                        runCatching {
                            settingsLauncher.launch(FocusGuard.batteryOptimizationIntent())
                        }
                    }
                }
                val showBatteryBanner = !uiState.permissionStatus.batteryUnrestricted

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            vm.refreshPermissions()
                            vm.checkMidnightRollover()
                            vm.reloadFromStorage(reconcileFocus = false)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SaatBackground),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                            .statusBarsPadding(),
                    ) {
                        AnimatedContent(
                            targetState = uiState.selectedTab,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(130)) togetherWith
                                    fadeOut(animationSpec = tween(100))
                            },
                            label = "saat_tab_transition",
                        ) { activeTab ->
                            when (activeTab) {
                                SaatTab.CLOCK -> ClockScreen(
                                    worldCities = uiState.snapshot.worldCities,
                                    onReplaceCity = vm::replaceWorldCity,
                                    showBatteryBanner = showBatteryBanner,
                                    onRequestBatteryExemption = onRequestBatteryExemption,
                                )

                                SaatTab.ALARM -> AlarmScreen(
                                    alarms = uiState.snapshot.alarms,
                                    deviceSounds = uiState.deviceSounds,
                                    onLoadSounds = { vm.loadSounds(includeNotifications = false) },
                                    onSaveAlarm = vm::saveAlarm,
                                    onToggleAlarm = vm::toggleAlarm,
                                    onDeleteAlarm = vm::deleteAlarm,
                                    showBatteryBanner = showBatteryBanner,
                                    onRequestBatteryExemption = onRequestBatteryExemption,
                                )

                                SaatTab.POMODORO -> PomodoroScreen(
                                    state = uiState.snapshot.pomodoro,
                                    onSelectMode = vm::selectPomodoroMode,
                                    onUpdateModeDuration = vm::updatePomodoroModeDuration,
                                    onPrimaryClick = vm::onPomodoroPrimaryClick,
                                    onReset = vm::resetPomodoro,
                                    onSkip = vm::skipPomodoro,
                                    onUpdateTask = vm::updatePomodoroTask,
                                    onMidnightCheck = vm::checkMidnightRollover,
                                    showBatteryBanner = showBatteryBanner,
                                    onRequestBatteryExemption = onRequestBatteryExemption,
                                )

                                SaatTab.TIMER -> TimerScreen(
                                    state = uiState.snapshot.timer,
                                    deviceSounds = uiState.deviceSounds,
                                    onLoadSounds = { vm.loadSounds(includeNotifications = true) },
                                    onSelectDuration = vm::selectTimerDuration,
                                    onPrimaryClick = vm::onTimerPrimaryClick,
                                    onCancel = vm::cancelTimer,
                                    onSelectSound = vm::selectTimerSound,
                                    showBatteryBanner = showBatteryBanner,
                                    onRequestBatteryExemption = onRequestBatteryExemption,
                                )

                                SaatTab.STOPWATCH -> StopwatchScreen(
                                    state = uiState.snapshot.stopwatch,
                                    elapsedProvider = vm::currentStopwatchElapsedMillis,
                                    onPrimaryClick = vm::onStopwatchPrimaryClick,
                                    onSecondaryClick = vm::onStopwatchSecondaryClick,
                                )
                            }
                        }

                        SaatFloatingBottomBar(
                            selectedTab = uiState.selectedTab,
                            onSelectTab = vm::selectTab,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }

                if (uiState.showPauseBlockingDialog) {
                    PomodoroPauseBlockingDialog(
                        onAllowTemporarily = { vm.pausePomodoro(keepBlocking = false) },
                        onKeepBlocking = { vm.pausePomodoro(keepBlocking = true) },
                        onDismiss = vm::dismissPauseDialog,
                    )
                }

                if (uiState.showPermissionsDialog) {
                    FocusPermissionsDialog(
                        context = context,
                        status = uiState.permissionStatus,
                        onRequestRuntimePermission = { perm ->
                            runtimePermissionLauncher.launch(perm)
                        },
                        onLaunchSettings = { intent ->
                            runCatching { settingsLauncher.launch(intent) }
                        },
                        onContinue = vm::continuePomodoroAfterPermissions,
                        onDismiss = vm::dismissPermissionsDialog,
                    )
                }
            }
        }
    }
}
