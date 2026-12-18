package com.unlit.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Refreshes widgets when the screen turns on or off, instead of a polling timer.
 * Android only delivers these to a running app, so this works while Unlit's process is
 * alive (always, with Precise battery on, whose service forwards the same events);
 * otherwise the 15-minute background job keeps widgets at most 15 minutes behind.
 */
object ScreenWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = onScreen(c)
    }

    fun register(context: Context) {
        if (registered) return
        registered = true
        runCatching {
            ContextCompat.registerReceiver(context.applicationContext, receiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    fun onScreen(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { Widgets.refreshOnScreenChange(app) } }
    }
}
