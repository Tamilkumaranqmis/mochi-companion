package com.mochi.companion

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())

    private lateinit var statusPill: LinearLayout
    private lateinit var statusDot: TextView
    private lateinit var statusText: TextView
    private lateinit var btnBluetooth: Button
    private lateinit var btnNotifications: Button
    private lateinit var btnReconnect: Button
    private lateinit var btnBtSettings: Button

    // Color Palette
    private val colBg = Color.parseColor("#0B0F1A")
    private val colCard = Color.parseColor("#141B2D")
    private val colCardBorder = Color.parseColor("#24304D")
    private val colTextPrimary = Color.parseColor("#F8FAFC")
    private val colTextSecondary = Color.parseColor("#94A3B8")
    private val colBlue = Color.parseColor("#2563EB")
    private val colPink = Color.parseColor("#DB2777")
    private val colEmerald = Color.parseColor("#059669")
    private val colSlateBtn = Color.parseColor("#1E293B")

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun cardBg(): GradientDrawable = GradientDrawable().apply {
        setColor(colCard)
        cornerRadius = dp(18).toFloat()
        setStroke(dp(1), colCardBorder)
    }

    private fun buttonBg(fillColor: Int, strokeColor: Int = Color.TRANSPARENT): RippleDrawable {
        val shape = GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dp(14).toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1), strokeColor)
            }
        }
        return RippleDrawable(ColorStateList.valueOf(Color.parseColor("#40FFFFFF")), shape, null)
    }

    private fun styledButton(label: String, fillColor: Int, strokeColor: Int = Color.TRANSPARENT): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(colTextPrimary)
            background = buttonBg(fillColor, strokeColor)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = colBg
        window.navigationBarColor = colBg

        val scroll = ScrollView(this).apply {
            setBackgroundColor(colBg)
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }

        // --- Header Card ---
        val headerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val iconView = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply {
                rightMargin = dp(14)
            }
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val titleView = TextView(this).apply {
            text = "Mochi Companion"
            textSize = 21f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(colTextPrimary)
        }

        val subtitleView = TextView(this).apply {
            text = "Streams live Now Playing tracks to your ESP32-C3 Mochi"
            textSize = 13f
            setTextColor(colTextSecondary)
        }

        titleCol.addView(titleView)
        titleCol.addView(subtitleView)
        titleRow.addView(iconView)
        titleRow.addView(titleCol)
        headerCard.addView(titleRow)

        // Status Pill inside Header Card
        statusPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(16)
            }
        }

        statusDot = TextView(this).apply {
            text = "●  "
            textSize = 12f
        }

        statusText = TextView(this).apply {
            text = "Starting…"
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

        statusPill.addView(statusDot)
        statusPill.addView(statusText)
        headerCard.addView(statusPill)
        root.addView(headerCard)

        // --- Setup Permissions Card ---
        val permCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(20), dp(18), dp(20), dp(20))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(16)
            }
        }

        val permHeading = TextView(this).apply {
            text = "ONE-TIME SETUP"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
        }

        val permSub = TextView(this).apply {
            text = "Grant both permissions once, then leave the app running in the background."
            textSize = 13f
            setTextColor(colTextSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
        }

        btnBluetooth = styledButton("1. Allow Bluetooth", colBlue)
        btnBluetooth.setOnClickListener { requestBtPerms() }

        btnNotifications = styledButton("2. Allow Notification Access", colPink)
        btnNotifications.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        permCard.addView(permHeading)
        permCard.addView(permSub)
        permCard.addView(btnBluetooth)
        permCard.addView(btnNotifications)
        root.addView(permCard)

        // --- Connection Controls Card ---
        val ctrlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(20), dp(18), dp(20), dp(20))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(16)
            }
        }

        val ctrlHeading = TextView(this).apply {
            text = "CONNECTION"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#FF6B9D"))
        }

        btnReconnect = styledButton("Reconnect to Mochi", colBlue)
        btnReconnect.setOnClickListener {
            MochiListener.instance?.reconnect()
            refreshUi()
        }

        btnBtSettings = styledButton("Open Bluetooth Settings", colSlateBtn, colCardBorder)
        btnBtSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }

        ctrlCard.addView(ctrlHeading)
        ctrlCard.addView(btnReconnect)
        ctrlCard.addView(btnBtSettings)
        root.addView(ctrlCard)

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun hasBtPerms(): Boolean {
        return if (Build.VERSION.SDK_INT >= 31) {
            checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasNotifPerm(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(packageName)
    }

    private fun requestBtPerms() {
        val perms = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        requestPermissions(perms, 101)
    }

    private fun refreshUi() {
        val btOk = hasBtPerms()
        btnBluetooth.text = if (btOk) "✓  Bluetooth Allowed" else "1. Allow Bluetooth"
        btnBluetooth.background = buttonBg(if (btOk) colEmerald else colBlue)

        val notifOk = hasNotifPerm()
        btnNotifications.text = if (notifOk) "✓  Notification Access Allowed" else "2. Allow Notification Access"
        btnNotifications.background = buttonBg(if (notifOk) colEmerald else colPink)

        val st = MochiListener.status
        statusText.text = st

        val (pillFill, accentCol) = when {
            st.contains("Connected to Mochi", ignoreCase = true) ->
                Pair(Color.parseColor("#064E3B"), Color.parseColor("#34D399"))
            st.contains("Looking", ignoreCase = true) || st.contains("Found", ignoreCase = true) || st.contains("setting up", ignoreCase = true) ->
                Pair(Color.parseColor("#172554"), Color.parseColor("#60A5FA"))
            else ->
                Pair(Color.parseColor("#4C0519"), Color.parseColor("#FB7185"))
        }

        statusPill.background = GradientDrawable().apply {
            setColor(pillFill)
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), accentCol)
        }
        statusDot.setTextColor(accentCol)
        statusText.setTextColor(accentCol)
    }

    private val ticker = object : Runnable {
        override fun run() {
            refreshUi()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }
}
