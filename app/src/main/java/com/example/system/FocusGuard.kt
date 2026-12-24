package com.example.system

import android.Manifest
import android.app.AlarmManager
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.SyncPrefs

data class FocusPermissionStatus(
    val notificationsGranted: Boolean,
    val dndPolicyGranted: Boolean,
    val callScreeningRoleHeld: Boolean,
    val contactsGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val batteryUnrestricted: Boolean,
) {
    val allRequiredGranted: Boolean
        get() = notificationsGranted &&
            dndPolicyGranted &&
            callScreeningRoleHeld &&
            contactsGranted &&
            fullScreenIntentGranted &&
            exactAlarmGranted
}

object FocusGuard {
    private const val ZEN_CONDITION_PATH = "saat_focus_mode"

    fun checkPermissions(context: Context): FocusPermissionStatus {
        val nm = context.getSystemService(NotificationManager::class.java)
        val am = context.getSystemService(AlarmManager::class.java)
        val pm = context.getSystemService(PowerManager::class.java)

        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val dndGranted = nm?.isNotificationPolicyAccessGranted == true

        val callScreeningHeld = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        } else {
            true
        }

        val contactsGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED

        // Uses NotificationManager.canUseFullScreenIntent(), NOT checkSelfPermission().
        val fullScreenGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm?.canUseFullScreenIntent() == true
        } else {
            true
        }

        val exactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am?.canScheduleExactAlarms() != false
        } else {
            true
        }

        val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

        return FocusPermissionStatus(
            notificationsGranted = notificationsGranted,
            dndPolicyGranted = dndGranted,
            callScreeningRoleHeld = callScreeningHeld,
            contactsGranted = contactsGranted,
            fullScreenIntentGranted = fullScreenGranted,
            exactAlarmGranted = exactAlarmGranted,
            batteryUnrestricted = batteryUnrestricted,
        )
    }

    fun isFocusBlockActive(context: Context): Boolean = SyncPrefs.getFocusBlockActive(context)

    fun enableFocusSilence(context: Context) {
        SyncPrefs.setFocusBlockActiveSync(context, true)
        applySilenceFilter(context, allowAlarms = false)
    }

    /**
     * Called right before any ringtone plays (Alarm, Timer, or Pomodoro end).
     * Keeps focusBlockActive untouched so incoming calls remain blocked during ringing.
     */
    fun allowAlarmsTemporarily(context: Context) {
        applySilenceFilter(context, allowAlarms = true)
    }

    /**
     * Called when an alarm/timer finishes ringing while focusBlockActive is still true.
     */
    fun restoreFocusSilenceIfNeeded(context: Context) {
        if (SyncPrefs.getFocusBlockActive(context)) {
            applySilenceFilter(context, allowAlarms = false)
        }
    }

    /**
     * Completely turns off Pomodoro blocking and restores prior DND state safely.
     */
    fun disableFocusSilence(context: Context) {
        SyncPrefs.setFocusBlockActiveSync(context, false)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!nm.isNotificationPolicyAccessGranted) {
            SyncPrefs.clearSavedInterruptionFilter(context)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                val ruleId = SyncPrefs.getZenRuleId(context)
                if (ruleId != null && nm.getAutomaticZenRule(ruleId) != null) {
                    val condition = Condition(
                        conditionUri(context),
                        context.getString(R.string.notif_zen_rule_name),
                        Condition.STATE_FALSE,
                    )
                    nm.setAutomaticZenRuleState(ruleId, condition)
                }
            }
        } else {
            runCatching {
                val saved = SyncPrefs.getSavedInterruptionFilter(context)
                val target = if (saved != SyncPrefs.UNSET_INT) saved else NotificationManager.INTERRUPTION_FILTER_ALL
                nm.setInterruptionFilter(target)
                SyncPrefs.clearSavedInterruptionFilter(context)
            }
        }
    }

    /**
     * Restores DND/call state only when app was NOT actively ringing or paused with keep-blocking.
     */
    fun reconcileOnAppStart(context: Context, shouldStayBlocked: Boolean) {
        if (!shouldStayBlocked && (SyncPrefs.getFocusBlockActive(context) || SyncPrefs.getSavedInterruptionFilter(context) != SyncPrefs.UNSET_INT)) {
            disableFocusSilence(context)
        }
    }

    private fun applySilenceFilter(context: Context, allowAlarms: Boolean) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!nm.isNotificationPolicyAccessGranted) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                val ruleId = ensureZenRule(context, nm, allowAlarms) ?: return@runCatching
                val condition = Condition(
                    conditionUri(context),
                    context.getString(R.string.notif_zen_rule_name),
                    Condition.STATE_TRUE,
                )
                nm.setAutomaticZenRuleState(ruleId, condition)
            }
        } else {
            runCatching {
                if (SyncPrefs.getSavedInterruptionFilter(context) == SyncPrefs.UNSET_INT) {
                    SyncPrefs.setSavedInterruptionFilter(context, nm.currentInterruptionFilter)
                }
                val filter = if (allowAlarms) {
                    NotificationManager.INTERRUPTION_FILTER_ALARMS
                } else {
                    NotificationManager.INTERRUPTION_FILTER_NONE
                }
                nm.setInterruptionFilter(filter)
            }
        }
    }

    private fun conditionUri(context: Context): Uri =
        Uri.parse("condition://${context.packageName}/$ZEN_CONDITION_PATH")

    private fun ensureZenRule(
        context: Context,
        nm: NotificationManager,
        allowAlarms: Boolean,
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null

        val policyBuilder = ZenPolicy.Builder()
            .disallowAllSounds()
            .hideAllVisualEffects()
        if (allowAlarms) {
            policyBuilder.allowAlarms(true)
        } else {
            policyBuilder.allowAlarms(false)
        }
        val policy = policyBuilder.build()

        val owner = ComponentName(context.packageName, MainActivity::class.java.name)
        val existingId = SyncPrefs.getZenRuleId(context)
        // Always check existence in case user deleted the Zen rule in system settings.
        val existingRule = existingId?.let { runCatching { nm.getAutomaticZenRule(it) }.getOrNull() }

        return if (existingRule != null && existingId != null) {
            val updated = AutomaticZenRule.Builder(existingRule)
                .setZenPolicy(policy)
                .setInterruptionFilter(
                    if (allowAlarms) NotificationManager.INTERRUPTION_FILTER_ALARMS
                    else NotificationManager.INTERRUPTION_FILTER_NONE
                )
                .setEnabled(true)
                .build()
            nm.updateAutomaticZenRule(existingId, updated)
            existingId
        } else {
            val newRule = AutomaticZenRule.Builder(
                context.getString(R.string.notif_zen_rule_name),
                conditionUri(context),
            )
                .setOwner(owner)
                .setConfigurationActivity(owner)
                .setInterruptionFilter(
                    if (allowAlarms) NotificationManager.INTERRUPTION_FILTER_ALARMS
                    else NotificationManager.INTERRUPTION_FILTER_NONE
                )
                .setZenPolicy(policy)
                .setEnabled(true)
                .build()
            val createdId = nm.addAutomaticZenRule(newRule)
            SyncPrefs.setZenRuleId(context, createdId)
            createdId
        }
    }

    fun dndSettingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun callScreeningRoleIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)
                ?.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        } else null

    fun fullScreenIntentSettings(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        }

    fun exactAlarmSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }

    fun batteryOptimizationIntent(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    fun requestIgnoreBatteryOptimizationsIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
}
