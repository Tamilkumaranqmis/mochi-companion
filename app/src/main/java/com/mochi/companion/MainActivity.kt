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
import android.view.View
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
    private lateinit var petHeaderTitle: TextView
    private lateinit var moodBadge: TextView
    private lateinit var countersText: TextView

    private lateinit var barHungerFill: View
    private lateinit var barHungerPct: TextView
    private lateinit var barPlayFill: View
    private lateinit var barPlayPct: TextView
    private lateinit var barLoveFill: View
    private lateinit var barLovePct: TextView
    private lateinit var barAngerFill: View
    private lateinit var barAngerPct: TextView

    private val petButtons = mutableListOf<Button>()

    private lateinit var btnBluetooth: Button
    private lateinit var btnNotifAccess: Button
    private lateinit var btnAlertsPerm: Button

    private val colBg = Color.parseColor("#0B0F1A")
    private val colCard = Color.parseColor("#141B2D")
    private val colCardBorder = Color.parseColor("#24304D")
    private val colTextPrimary = Color.parseColor("#F8FAFC")
    private val colTextSecondary = Color.parseColor("#94A3B8")
    private val colBlue = Color.parseColor("#2563EB")
    private val colPink = Color.parseColor("#DB2777")
    private val colEmerald = Color.parseColor("#059669")
    private val colAmber = Color.parseColor("#D97706")
    private val colRed = Color.parseColor("#DC2626")
    private val colPurple = Color.parseColor("#7C3AED")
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
            cornerRadius = dp(12).toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1), strokeColor)
            }
        }
        return RippleDrawable(ColorStateList.valueOf(Color.parseColor("#40FFFFFF")), shape, null)
    }

    private fun actionChip(label: String, fillColor: Int, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(colTextPrimary)
            background = buttonBg(fillColor)
            setPadding(dp(8), dp(11), dp(8), dp(11))
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun fullButton(label: String, fillColor: Int, strokeColor: Int = Color.TRANSPARENT): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(colTextPrimary)
            background = buttonBg(fillColor, strokeColor)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
    }

    private fun createStatBar(parent: LinearLayout, label: String, barColor: Int): Pair<View, TextView> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }

        val lbl = TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(colTextPrimary)
            layoutParams = LinearLayout.LayoutParams(dp(68), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val track = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0B0F1A"))
                cornerRadius = dp(6).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(10), 1f)
        }

        val fill = View(this).apply {
            background = GradientDrawable().apply {
                setColor(barColor)
                cornerRadius = dp(6).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.5f)
        }
        val empty = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.5f)
        }
        track.addView(fill)
        track.addView(empty)

        val pctTv = TextView(this).apply {
            text = "50%"
            textSize = 12f
            gravity = Gravity.END
            setTextColor(colTextSecondary)
            layoutParams = LinearLayout.LayoutParams(dp(42), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        row.addView(lbl)
        row.addView(track)
        row.addView(pctTv)
        parent.addView(row)
        return Pair(fill, pctTv)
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
            setPadding(dp(18), dp(20), dp(18), dp(24))
        }

        // ================= 1. PET STATUS & LIVE MOOD CARD =================
        val headerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val iconView = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply {
                rightMargin = dp(12)
            }
        }

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        petHeaderTitle = TextView(this).apply {
            text = "Mochi"
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(colTextPrimary)
        }

        moodBadge = TextView(this).apply {
            text = "Mood: Idle ✨"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#38BDF8"))
        }

        infoCol.addView(petHeaderTitle)
        infoCol.addView(moodBadge)
        topRow.addView(iconView)
        topRow.addView(infoCol)
        headerCard.addView(topRow)

        statusPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }
        statusDot = TextView(this).apply { text = "●  "; textSize = 11f }
        statusText = TextView(this).apply { text = "Starting…"; textSize = 13f }
        statusPill.addView(statusDot)
        statusPill.addView(statusText)
        headerCard.addView(statusPill)
        root.addView(headerCard)

        // ================= 2. LIVE TAMAGOTCHI STAT BARS =================
        val statsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(18), dp(16), dp(18), dp(18))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
            }
        }

        val statsHeadRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val statsTitle = TextView(this).apply {
            text = "LIVE PET STATS"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        countersText = TextView(this).apply {
            text = "Fed: 0  •  Smiles: 0"
            textSize = 12f
            setTextColor(colTextSecondary)
        }
        statsHeadRow.addView(statsTitle)
        statsHeadRow.addView(countersText)
        statsCard.addView(statsHeadRow)

        val hPair = createStatBar(statsCard, "Hunger", colAmber)
        barHungerFill = hPair.first; barHungerPct = hPair.second

        val pPair = createStatBar(statsCard, "Playtime", colBlue)
        barPlayFill = pPair.first; barPlayPct = pPair.second

        val lPair = createStatBar(statsCard, "In Love", colPink)
        barLoveFill = lPair.first; barLovePct = lPair.second

        val aPair = createStatBar(statsCard, "Anger", colRed)
        barAngerFill = aPair.first; barAngerPct = aPair.second

        // Quick Care Buttons
        val careRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
            }
        }
        careRow.addView(actionChip("🍙 Feed", colAmber) { MochiListener.instance?.sendCommand("CMD\tFEED") })
        careRow.addView(actionChip("💕 Blush", colPink) { MochiListener.instance?.sendCommand("CMD\tPET") })
        careRow.addView(actionChip("⚽ Play", colBlue) { MochiListener.instance?.sendCommand("CMD\tPLAY") })
        careRow.addView(actionChip("💤 Sleep", colPurple) { MochiListener.instance?.sendCommand("CMD\tSLEEP") })
        statsCard.addView(careRow)
        root.addView(statsCard)

        // ================= 3. CHOOSE PET SPECIES =================
        val petSelectCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(18), dp(16), dp(18), dp(18))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
            }
        }
        val petSelectTitle = TextView(this).apply {
            text = "CHOOSE YOUR PET"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
        }
        petSelectCard.addView(petSelectTitle)

        val petRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        val speciesLabels = listOf("🫧 Mochi", "🐱 Neko", "🐰 Bunny", "🤖 Robo")
        petButtons.clear()
        speciesLabels.forEachIndexed { idx, label ->
            val btn = actionChip(label, colSlateBtn) {
                MochiListener.petSpecies = idx
                MochiListener.instance?.sendCommand("CMD\tPET_TYPE\t$idx")
                refreshUi()
            }
            petButtons.add(btn)
            petRow.addView(btn)
        }
        petSelectCard.addView(petRow)
        root.addView(petSelectCard)

        // ================= 4. EMOTIONS DECK =================
        val emoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(18), dp(16), dp(18), dp(18))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
            }
        }
        val emoTitle = TextView(this).apply {
            text = "TRIGGER EMOTIONS"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#FF6B9D"))
        }
        emoCard.addView(emoTitle)

        val emoRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        emoRow1.addView(actionChip("😊 Happy", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t0") })
        emoRow1.addView(actionChip("😍 Love", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t1") })
        emoRow1.addView(actionChip("😂 Laugh", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t9") })
        emoRow1.addView(actionChip("😳 Shy", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t8") })
        emoCard.addView(emoRow1)

        val emoRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        emoRow2.addView(actionChip("😢 Sad", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t2") })
        emoRow2.addView(actionChip("💢 Angry", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t3") })
        emoRow2.addView(actionChip("😭 Cry", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t4") })
        emoRow2.addView(actionChip("🙄 SideEye", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t5") })
        emoCard.addView(emoRow2)
        root.addView(emoCard)

        // ================= 5. PERMISSIONS & CONNECTION =================
        val setupCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(18), dp(16), dp(18), dp(18))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
            }
        }
        val setupTitle = TextView(this).apply {
            text = "PERMISSIONS & CONNECTION"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(colTextSecondary)
        }
        setupCard.addView(setupTitle)

        btnBluetooth = fullButton("1. Allow Bluetooth", colBlue)
        btnBluetooth.setOnClickListener { requestBtPerms() }

        btnNotifAccess = fullButton("2. Allow Music Sync Access", colPink)
        btnNotifAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        btnAlertsPerm = fullButton("3. Allow Pet Reminder Alerts", colPurple)
        btnAlertsPerm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 102)
            }
        }

        val btnReconnect = fullButton("Reconnect to Pet", colSlateBtn, colCardBorder)
        btnReconnect.setOnClickListener {
            MochiListener.instance?.reconnect()
            refreshUi()
        }

        setupCard.addView(btnBluetooth)
        setupCard.addView(btnNotifAccess)
        setupCard.addView(btnAlertsPerm)
        setupCard.addView(btnReconnect)
        root.addView(setupCard)

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun updateBar(fillView: View, pctView: TextView, pct: Int) {
        val clamped = pct.coerceIn(0, 100)
        pctView.text = "$clamped%"
        val parent = fillView.parent as? LinearLayout ?: return
        val emptyView = parent.getChildAt(1) ?: return
        val fillWeight = (clamped / 100f).coerceAtLeast(0.01f)
        val emptyWeight = (1f - fillWeight).coerceAtLeast(0.01f)
        (fillView.layoutParams as LinearLayout.LayoutParams).weight = fillWeight
        (emptyView.layoutParams as LinearLayout.LayoutParams).weight = emptyWeight
        fillView.requestLayout()
    }

    private fun hasBtPerms(): Boolean {
        return if (Build.VERSION.SDK_INT >= 31) {
            checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasNotifListenerPerm(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(packageName)
    }

    private fun hasAlertPerm(): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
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
        val speciesIdx = MochiListener.petSpecies.coerceIn(0, 3)
        val petNames = listOf("Mochi (Blob)", "Neko (Cat)", "Bunny", "Robo")
        petHeaderTitle.text = petNames[speciesIdx]

        petButtons.forEachIndexed { idx, btn ->
            btn.background = buttonBg(
                if (idx == speciesIdx) colBlue else colSlateBtn,
                if (idx == speciesIdx) Color.parseColor("#60A5FA") else colCardBorder
            )
        }

        val (moodLabel, moodCol) = when (MochiListener.currentMood) {
            "ANGRY" -> Pair("Mood: Angry 💢 (Blush 3x to calm!)", Color.parseColor("#FB7185"))
            "CRYING" -> Pair("Mood: Crying 😭 (Needs comfort!)", Color.parseColor("#60A5FA"))
            "SAD" -> Pair("Mood: Sad & Lonely 😢", Color.parseColor("#93C5FD"))
            "HUNGRY" -> Pair("Mood: Hungry 🍙 (Tap Feed!)", Color.parseColor("#FBBF24"))
            "LOVE" -> Pair("Mood: In Love 💖", Color.parseColor("#F472B6"))
            "BLUSH" -> Pair("Mood: Blushing 😳", Color.parseColor("#F472B6"))
            "SIDE_EYE" -> Pair("Mood: Pissed Side-Eye 🙄", Color.parseColor("#FBBF24"))
            "PLAYING" -> Pair("Mood: Playtime! ⚽", Color.parseColor("#34D399"))
            "SLEEPING" -> Pair("Mood: Sleeping zzzzz 💤", Color.parseColor("#A78BFA"))
            "HAPPY" -> Pair("Mood: Happy 😊", Color.parseColor("#34D399"))
            else -> Pair("Mood: Chilling ✨", Color.parseColor("#38BDF8"))
        }
        moodBadge.text = moodLabel
        moodBadge.setTextColor(moodCol)

        updateBar(barHungerFill, barHungerPct, MochiListener.hungerPct)
        updateBar(barPlayFill, barPlayPct, MochiListener.playPct)
        updateBar(barLoveFill, barLovePct, MochiListener.lovePct)
        updateBar(barAngerFill, barAngerPct, MochiListener.angerPct)
        countersText.text = "Fed: ${MochiListener.fedCount}  •  Smiles: ${MochiListener.smileCount}"

        val btOk = hasBtPerms()
        btnBluetooth.text = if (btOk) "✓  Bluetooth Allowed" else "1. Allow Bluetooth"
        btnBluetooth.background = buttonBg(if (btOk) colEmerald else colBlue)

        val notifOk = hasNotifListenerPerm()
        btnNotifAccess.text = if (notifOk) "✓  Music Sync Allowed" else "2. Allow Music Sync Access"
        btnNotifAccess.background = buttonBg(if (notifOk) colEmerald else colPink)

        val alertOk = hasAlertPerm()
        btnAlertsPerm.text = if (alertOk) "✓  Pet Reminder Alerts Allowed" else "3. Allow Pet Reminder Alerts"
        btnAlertsPerm.background = buttonBg(if (alertOk) colEmerald else colPurple)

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
            handler.postDelayed(this, 800)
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
