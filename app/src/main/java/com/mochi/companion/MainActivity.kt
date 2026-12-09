package com.mochi.companion

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var statusView: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            statusView.text = "Status: " + MochiListener.status
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        root.addView(TextView(this).apply {
            text = "Mochi companion\n\nShows the song playing on this phone on your Mochi.\nDo steps 1 and 2 once, then leave the app alone."
            textSize = 16f
        })
        root.addView(Button(this).apply {
            text = "1. Allow Bluetooth"
            setOnClickListener { requestPermissions(btPermissions(), 1) }
        })
        root.addView(Button(this).apply {
            text = "2. Allow notification access"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        })
        root.addView(Button(this).apply {
            text = "Reconnect"
            setOnClickListener {
                val inst = MochiListener.instance
                if (inst != null) inst.reconnect()
                else NotificationListenerService.requestRebind(ComponentName(this@MainActivity, MochiListener::class.java))
            }
        })
        statusView = TextView(this).apply { textSize = 16f; setPadding(0, pad, 0, 0) }
        root.addView(statusView)
        setContentView(root)
    }

    private fun btPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    override fun onResume() { super.onResume(); handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }
}
