package com.orin.app.notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
class ChargingEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.d("ChargingEventReceiver", "Received: ${intent.action}")
    }
}
