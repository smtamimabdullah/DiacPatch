package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.OptiPulseApplication

class EmergencyActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CALL_NOW = "com.example.diacpatch.ACTION_EMERGENCY_CALL_NOW"
        const val ACTION_CANCEL = "com.example.diacpatch.ACTION_EMERGENCY_CANCEL"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? OptiPulseApplication ?: return
        when (intent?.action) {
            ACTION_CALL_NOW -> {
                app.emergencyManager.userConfirmCallNow()
            }
            ACTION_CANCEL -> {
                app.emergencyManager.cancelEmergency()
                if (app.demoSimulator.demoState.value.isActive) {
                    app.demoSimulator.stopDemo()
                }
            }
        }
    }
}
