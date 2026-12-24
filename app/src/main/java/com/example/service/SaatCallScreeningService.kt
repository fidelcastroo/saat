package com.example.service

import android.telecom.Call
import android.telecom.CallScreeningService
import com.example.data.SyncPrefs

/**
 * Intercepts incoming calls when Pomodoro focus blocking is active.
 * Reads focusBlockActive synchronously from SharedPreferences to stay well under
 * Android's 5-second respondToCall() deadline even on cold process start.
 */
class SaatCallScreeningService : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        val isIncoming = callDetails.callDirection == Call.Details.DIRECTION_INCOMING
        val shouldBlock = isIncoming && SyncPrefs.getFocusBlockActive(this)

        val response = if (shouldBlock) {
            CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSilenceCall(true)
                .setSkipNotification(true)
                .setSkipCallLog(false) // Keep missed calls logged so users can see who called.
                .build()
        } else {
            CallResponse.Builder()
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSilenceCall(false)
                .setSkipNotification(false)
                .setSkipCallLog(false)
                .build()
        }
        respondToCall(callDetails, response)
    }
}
