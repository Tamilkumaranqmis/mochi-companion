package com.mochi.companion

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputFilter
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class MainActivity : Activity() {

    companion object {
        private const val REQ_PICK_PHOTO = 201
    }

    private val handler = Handler(Looper.getMainLooper())

    private lateinit var statusPill: LinearLayout
    private lateinit var statusDot: TextView
    private lateinit var statusText: TextView
    private lateinit var petHeaderTitle: TextView
    private lateinit var moodBadge: TextView
    private lateinit var countersText: TextView

    private lateinit var nameInput: EditText
    private lateinit var msgInput: EditText

    private lateinit var doodlePad: DoodleCanvasView
    private lateinit var uploadStatusText: TextView
    private lateinit var btnPenMode: Button
    private lateinit var btnBrushSize: Button
    private lateinit var btnDitherMode: Button
    private lateinit var photoControlsBox: LinearLayout
    private lateinit var btnFitMode: Button
    private lateinit var zoomLabelText: TextView
    private lateinit var zoomSeekBar: SeekBar
    private lateinit var panXSeekBar: SeekBar
    private lateinit var panYSeekBar: SeekBar
    private lateinit var brightnessSeekBar: SeekBar

    private var loadedFrames: List<Bitmap> = emptyList()
    private var useDither = true
    private var fitCover = false
    private var userZoom = 1.0f
    private var userPanX = 0.0f
    private var userPanY = 0.0f
    private var brightnessBias = 0
    private var photoReprocessRunnable: Runnable? = null

    private var previewMonoFrames: List<BooleanArray> = emptyList()
    private var previewAnimIndex = 0
    private val previewAnimRunnable = object : Runnable {
        override fun run() {
            if (previewMonoFrames.size > 1) {
                previewAnimIndex = (previewAnimIndex + 1) % previewMonoFrames.size
                doodlePad.setMonoBitmap(previewMonoFrames[previewAnimIndex])
                handler.postDelayed(this, 120L)
            }
        }
    }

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

    private fun styledInput(hintText: String, maxLen: Int, lines: Int = 1): EditText {
        return EditText(this).apply {
            hint = hintText
            setHintTextColor(colTextSecondary)
            setTextColor(colTextPrimary)
            textSize = 14f
            filters = arrayOf(InputFilter.LengthFilter(maxLen))
            if (lines > 1) {
                minLines = lines
                maxLines = lines + 1
                gravity = Gravity.TOP or Gravity.START
            } else {
                isSingleLine = true
            }
            background = GradientDrawable().apply {
                setColor(colBg)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), colCardBorder)
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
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

    // ================= 128x64 Live OLED Doodle & Interactive GIF Scaling Canvas =================
    inner class DoodleCanvasView(context: Context) : View(context) {
        private val pixels = BooleanArray(128 * 64)
        private val queue = ArrayList<String>()
        private val uiHandler = Handler(Looper.getMainLooper())

        var eraseMode = false
        var brushRadius = 1

        private var lastX = -1
        private var lastY = -1
        private var dragLastTouchX = 0f
        private var dragLastTouchY = 0f
        private var isScalingGesture = false

        private val scaleDetector = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                    isScalingGesture = true
                    return true
                }

                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    if (loadedFrames.isEmpty()) return false
                    userZoom = (userZoom * detector.scaleFactor).coerceIn(0.4f, 3.5f)
                    syncZoomSliderFromState()
                    renderPreviewOnly()
                    schedulePhotoUpload()
                    return true
                }

                override fun onScaleEnd(detector: ScaleGestureDetector) {
                    isScalingGesture = false
                }
            }
        )

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#060A12")
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2563EB")
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        private val gridPaint = Paint().apply {
            color = Color.parseColor("#131C31")
            strokeWidth = 1f
        }
        private val pixelPaint = Paint().apply {
            color = Color.parseColor("#38BDF8")
            style = Paint.Style.FILL
        }
        private val corePaint = Paint().apply {
            color = Color.parseColor("#E0F2FE")
            style = Paint.Style.FILL
        }
        private val rect = RectF()

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            setMeasuredDimension(w, (w / 2).coerceAtLeast(dp(120)))
        }

        fun setMonoBitmap(mono: BooleanArray) {
            uiHandler.removeCallbacks(flushRunnable)
            queue.clear()
            for (i in 0 until min(pixels.size, mono.size)) {
                pixels[i] = mono[i]
            }
            invalidate()
        }

        private fun toOledX(px: Float): Int =
            ((px / width.coerceAtLeast(1)) * 128f).toInt().coerceIn(0, 127)

        private fun toOledY(py: Float): Int =
            ((py / height.coerceAtLeast(1)) * 64f).toInt().coerceIn(0, 63)

        private fun stampLocal(cx: Int, cy: Int, r: Int, on: Boolean) {
            if (r <= 0) {
                if (cx in 0..127 && cy in 0..63) pixels[cy * 128 + cx] = on
                return
            }
            for (dy in -r..r) {
                for (dx in -r..r) {
                    if (dx * dx + dy * dy <= r * r + 1) {
                        val nx = cx + dx
                        val ny = cy + dy
                        if (nx in 0..127 && ny in 0..63) {
                            pixels[ny * 128 + nx] = on
                        }
                    }
                }
            }
        }

        private fun drawLocalLine(x0In: Int, y0In: Int, x1: Int, y1: Int, r: Int, on: Boolean) {
            var x0 = x0In
            var y0 = y0In
            val dx = abs(x1 - x0)
            val sx = if (x0 < x1) 1 else -1
            val dy = -abs(y1 - y0)
            val sy = if (y0 < y1) 1 else -1
            var err = dx + dy
            while (true) {
                stampLocal(x0, y0, r, on)
                if (x0 == x1 && y0 == y1) break
                val e2 = 2 * err
                if (e2 >= dy) { err += dy; x0 += sx }
                if (e2 <= dx) { err += dx; y0 += sy }
            }
        }

        private val flushRunnable = object : Runnable {
            override fun run() {
                flushQueue()
            }
        }

        private fun enqueueSegment(x0: Int, y0: Int, x1: Int, y1: Int) {
            val col = if (eraseMode) 0 else 1
            queue.add("$x0,$y0,$x1,$y1,$brushRadius,$col")
            if (queue.size >= 8) {
                uiHandler.removeCallbacks(flushRunnable)
                flushQueue()
            } else {
                uiHandler.removeCallbacks(flushRunnable)
                uiHandler.postDelayed(flushRunnable, 24L)
            }
        }

        private fun flushQueue() {
            if (queue.isEmpty()) return
            val count = queue.size.coerceAtMost(8)
            val batch = queue.subList(0, count).joinToString(";")
            queue.subList(0, count).clear()
            MochiListener.instance?.sendCommand("DRAW\tB\t$batch")
            if (queue.isNotEmpty()) {
                uiHandler.postDelayed(flushRunnable, 24L)
            }
        }

        fun clearCanvas() {
            uiHandler.removeCallbacks(flushRunnable)
            queue.clear()
            pixels.fill(false)
            invalidate()
            MochiListener.instance?.sendCommand("DRAW\tCLR")
        }

        fun exitDrawMode() {
            uiHandler.removeCallbacks(flushRunnable)
            flushQueue()
            MochiListener.instance?.sendCommand("DRAW\tEXIT")
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (loadedFrames.isNotEmpty()) {
                scaleDetector.onTouchEvent(event)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        parent?.requestDisallowInterceptTouchEvent(true)
                        dragLastTouchX = event.x
                        dragLastTouchY = event.y
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!isScalingGesture && event.pointerCount == 1) {
                            val dxOled = ((event.x - dragLastTouchX) / width.coerceAtLeast(1)) * 128f
                            val dyOled = ((event.y - dragLastTouchY) / height.coerceAtLeast(1)) * 64f
                            dragLastTouchX = event.x
                            dragLastTouchY = event.y
                            userPanX = (userPanX + dxOled).coerceIn(-96f, 96f)
                            userPanY = (userPanY + dyOled).coerceIn(-64f, 64f)
                            syncPanSlidersFromState()
                            renderPreviewOnly()
                            schedulePhotoUpload()
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        parent?.requestDisallowInterceptTouchEvent(false)
                        isScalingGesture = false
                        return true
                    }
                }
                return true
            }

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val ox = toOledX(event.x)
                    val oy = toOledY(event.y)
                    drawLocalLine(ox, oy, ox, oy, brushRadius, !eraseMode)
                    enqueueSegment(ox, oy, ox, oy)
                    lastX = ox
                    lastY = oy
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    for (h in 0 until event.historySize) {
                        val hx = toOledX(event.getHistoricalX(h))
                        val hy = toOledY(event.getHistoricalY(h))
                        if (lastX >= 0 && (hx != lastX || hy != lastY)) {
                            drawLocalLine(lastX, lastY, hx, hy, brushRadius, !eraseMode)
                            enqueueSegment(lastX, lastY, hx, hy)
                            lastX = hx
                            lastY = hy
                        }
                    }
                    val ox = toOledX(event.x)
                    val oy = toOledY(event.y)
                    if (lastX >= 0 && (ox != lastX || oy != lastY)) {
                        drawLocalLine(lastX, lastY, ox, oy, brushRadius, !eraseMode)
                        enqueueSegment(lastX, lastY, ox, oy)
                        lastX = ox
                        lastY = oy
                    }
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    lastX = -1
                    lastY = -1
                    uiHandler.removeCallbacks(flushRunnable)
                    flushQueue()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val rad = dp(12).toFloat()

            rect.set(1f, 1f, w - 1f, h - 1f)
            canvas.drawRoundRect(rect, rad, rad, bgPaint)

            val cellW = w / 128f
            val cellH = h / 64f

            for (gx in 16 until 128 step 16) {
                val x = gx * cellW
                canvas.drawLine(x, 4f, x, h - 4f, gridPaint)
            }
            for (gy in 16 until 64 step 16) {
                val y = gy * cellH
                canvas.drawLine(4f, y, w - 4f, y, gridPaint)
            }

            for (y in 0 until 64) {
                val rowOff = y * 128
                val top = y * cellH
                val bottom = top + cellH
                for (x in 0 until 128) {
                    if (pixels[rowOff + x]) {
                        val left = x * cellW
                        val right = left + cellW
                        canvas.drawRect(left, top, right, bottom, pixelPaint)
                        if (cellW > 3f) {
                            canvas.drawRect(left + 1f, top + 1f, right - 1f, bottom - 1f, corePaint)
                        }
                    }
                }
            }

            canvas.drawRoundRect(rect, rad, rad, borderPaint)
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

    private fun createLabeledSlider(
        parent: LinearLayout,
        title: String,
        maxVal: Int,
        initialVal: Int,
        onChanged: (Int, Boolean) -> Unit
    ): Pair<TextView, SeekBar> {
        val lbl = TextView(this).apply {
            text = title
            textSize = 12f
            setTextColor(colTextSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        val sb = SeekBar(this).apply {
            max = maxVal
            progress = initialVal
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    onChanged(progress, fromUser)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        parent.addView(lbl)
        parent.addView(sb)
        return Pair(lbl, sb)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = colBg
        window.navigationBarColor = colBg
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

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
            text = "Mochi (Blob)"
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(colTextPrimary)
        }

        moodBadge = TextView(this).apply {
            text = "Mood: Chilling ✨"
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

        // ================= 2. RENAME PET & DISPLAY TYPED MESSAGE =================
        val textCard = LinearLayout(this).apply {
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

        val textTitle = TextView(this).apply {
            text = "RENAME PET & DISPLAY MESSAGE"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#F472B6"))
        }
        textCard.addView(textTitle)

        val renameRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }

        nameInput = styledInput("New pet name (e.g. Mochi, Pixel)", 18, 1).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(8)
            }
        }

        val btnRename = Button(this).apply {
            text = "Rename"
            isAllCaps = false
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(colTextPrimary)
            background = buttonBg(colPink)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            stateListAnimator = null
            setOnClickListener {
                val clean = nameInput.text.toString().replace('\t', ' ').replace('\n', ' ').trim()
                if (clean.isNotEmpty()) {
                    MochiListener.petName = clean.take(18)
                    MochiListener.instance?.sendCommand("CMD\tNAME\t${MochiListener.petName}")
                    refreshUi()
                }
            }
        }
        renameRow.addView(nameInput)
        renameRow.addView(btnRename)
        textCard.addView(renameRow)

        msgInput = styledInput("Type a note to display on the pet's screen…", 135, 2).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        textCard.addView(msgInput)

        val msgBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        msgBtnRow.addView(actionChip("💬 Show on Pet", colBlue) {
            val clean = msgInput.text.toString().replace('\t', ' ').replace('\n', ' ').trim()
            if (clean.isNotEmpty()) {
                MochiListener.instance?.sendCommand("CMD\tMSG\t${clean.take(135)}")
            }
        })
        msgBtnRow.addView(actionChip("✕ Clear Text", colSlateBtn) {
            msgInput.setText("")
            MochiListener.instance?.sendCommand("CMD\tMSG_CLR")
        })
        textCard.addView(msgBtnRow)
        root.addView(textCard)

        // ================= 3. LIVE DOODLE PAD & PASTE / SCALE GIF =================
        val drawCard = LinearLayout(this).apply {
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

        val drawHeadRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val drawTitle = TextView(this).apply {
            text = "128×64 OLED SCREEN (PASTE / SCALE GIF)"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        uploadStatusText = TextView(this).apply {
            text = "Live sync"
            textSize = 12f
            setTextColor(colTextSecondary)
        }
        drawHeadRow.addView(drawTitle)
        drawHeadRow.addView(uploadStatusText)
        drawCard.addView(drawHeadRow)

        doodlePad = DoodleCanvasView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        drawCard.addView(doodlePad)

        val drawToolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }

        btnPenMode = actionChip("✏️ Pen", colBlue) {
            doodlePad.eraseMode = !doodlePad.eraseMode
            btnPenMode.text = if (doodlePad.eraseMode) "🧽 Erase" else "✏️ Pen"
            btnPenMode.background = buttonBg(if (doodlePad.eraseMode) colPink else colBlue)
        }

        btnBrushSize = actionChip("● Thick", colSlateBtn) {
            doodlePad.brushRadius = if (doodlePad.brushRadius == 1) 0 else 1
            btnBrushSize.text = if (doodlePad.brushRadius == 1) "● Thick" else "• Thin"
        }

        val btnClearDraw = actionChip("🗑️ Clear", colRed) {
            stopPreviewAnimation()
            clearLoadedFrames()
            photoControlsBox.visibility = View.GONE
            uploadStatusText.text = "Live sync"
            doodlePad.clearCanvas()
        }

        val btnExitDraw = actionChip("👀 Face", colEmerald) {
            stopPreviewAnimation()
            doodlePad.exitDrawMode()
        }

        drawToolsRow.addView(btnPenMode)
        drawToolsRow.addView(btnBrushSize)
        drawToolsRow.addView(btnClearDraw)
        drawToolsRow.addView(btnExitDraw)
        drawCard.addView(drawToolsRow)

        // Paste GIF + Pick File + Dither Toggle Row
        val photoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        photoRow.addView(actionChip("📋 Paste GIF", colPink) {
            pasteGifFromClipboard()
        })
        photoRow.addView(actionChip("🎞️ Pick File", colPurple) {
            val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(Intent.createChooser(pick, "Choose Photo or GIF for Pet"), REQ_PICK_PHOTO)
        })
        btnDitherMode = actionChip("✨ Dither", colSlateBtn) {
            useDither = !useDither
            btnDitherMode.text = if (useDither) "✨ Dither" else "🌓 Sharp"
            if (loadedFrames.isNotEmpty()) {
                renderPreviewOnly()
                schedulePhotoUpload()
            }
        }
        photoRow.addView(btnDitherMode)
        drawCard.addView(photoRow)

        // Interactive Scale, Position & Brightness Controls
        photoControlsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(colBg)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), colCardBorder)
            }
            setPadding(dp(12), dp(10), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }

        val fitHeadRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val pinchHint = TextView(this).apply {
            text = "Pinch or drag preview to scale & move"
            textSize = 11f
            setTextColor(Color.parseColor("#38BDF8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnFitMode = Button(this).apply {
            text = "Fit: Whole"
            isAllCaps = false
            textSize = 11f
            setTextColor(colTextPrimary)
            background = buttonBg(colSlateBtn)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            stateListAnimator = null
            setOnClickListener {
                fitCover = !fitCover
                text = if (fitCover) "Fit: Cover" else "Fit: Whole"
                if (loadedFrames.isNotEmpty()) {
                    renderPreviewOnly()
                    schedulePhotoUpload()
                }
            }
        }
        val btnResetScale = Button(this).apply {
            text = "Reset"
            isAllCaps = false
            textSize = 11f
            setTextColor(colTextPrimary)
            background = buttonBg(colSlateBtn)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(6)
            }
            setOnClickListener {
                userZoom = 1.0f
                userPanX = 0.0f
                userPanY = 0.0f
                brightnessBias = 0
                syncZoomSliderFromState()
                syncPanSlidersFromState()
                brightnessSeekBar.progress = 90
                if (loadedFrames.isNotEmpty()) {
                    renderPreviewOnly()
                    schedulePhotoUpload()
                }
            }
        }
        fitHeadRow.addView(pinchHint)
        fitHeadRow.addView(btnFitMode)
        fitHeadRow.addView(btnResetScale)
        photoControlsBox.addView(fitHeadRow)

        val zPair = createLabeledSlider(photoControlsBox, "Scale (Zoom): 100%", 310, 60) { prog, fromUser ->
            if (fromUser) {
                userZoom = (40 + prog) / 100f
                zoomLabelText.text = "Scale (Zoom): ${(userZoom * 100f).roundToInt()}%"
                if (loadedFrames.isNotEmpty()) {
                    renderPreviewOnly()
                    schedulePhotoUpload()
                }
            }
        }
        zoomLabelText = zPair.first
        zoomSeekBar = zPair.second

        val pxPair = createLabeledSlider(photoControlsBox, "Horizontal Position (Left / Right)", 192, 96) { prog, fromUser ->
            if (fromUser) {
                userPanX = (prog - 96).toFloat()
                if (loadedFrames.isNotEmpty()) {
                    renderPreviewOnly()
                    schedulePhotoUpload()
                }
            }
        }
        panXSeekBar = pxPair.second

        val pyPair = createLabeledSlider(photoControlsBox, "Vertical Position (Up / Down)", 128, 64) { prog, fromUser ->
            if (fromUser) {
                userPanY = (prog - 64).toFloat()
                if (loadedFrames.isNotEmpty()) {
                    renderPreviewOnly()
                    schedulePhotoUpload()
                }
            }
        }
        panYSeekBar = pyPair.second

        val brPair = createLabeledSlider(photoControlsBox, "Brightness / Contrast", 180, 90) { prog, fromUser ->
            if (fromUser) {
                brightnessBias = prog - 90
                if (loadedFrames.isNotEmpty()) {
                    renderPreviewOnly()
                    schedulePhotoUpload()
                }
            }
        }
        brightnessSeekBar = brPair.second

        drawCard.addView(photoControlsBox)
        root.addView(drawCard)

        // ================= 4. LIVE TAMAGOTCHI STAT BARS =================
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

        // ================= 5. CHOOSE PET APPEARANCE =================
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
            text = "CHOOSE PET APPEARANCE"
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
        val speciesLabels = listOf("🫧 Blob", "🐱 Neko", "🐰 Bunny", "🤖 Robo")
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

        // ================= 6. EMOTIONS & CAT GIF DECK =================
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
            text = "TRIGGER EMOTIONS & CAT GIF"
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
        emoRow1.addView(actionChip("🐱 Cat GIF", colPink) { MochiListener.instance?.sendCommand("CMD\tEMO\t10") })
        emoRow1.addView(actionChip("😊 Happy", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t0") })
        emoRow1.addView(actionChip("😍 Love", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t1") })
        emoRow1.addView(actionChip("😂 Laugh", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t9") })
        emoCard.addView(emoRow1)

        val emoRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        emoRow2.addView(actionChip("😳 Shy", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t8") })
        emoRow2.addView(actionChip("😢 Sad", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t2") })
        emoRow2.addView(actionChip("💢 Angry", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t3") })
        emoRow2.addView(actionChip("🙄 SideEye", colSlateBtn) { MochiListener.instance?.sendCommand("CMD\tEMO\t5") })
        emoCard.addView(emoRow2)
        root.addView(emoCard)

        // ================= 7. PERMISSIONS & CONNECTION =================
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

    private fun syncZoomSliderFromState() {
        val pct = (userZoom * 100f).roundToInt().coerceIn(40, 350)
        zoomLabelText.text = "Scale (Zoom): $pct%"
        zoomSeekBar.progress = pct - 40
    }

    private fun syncPanSlidersFromState() {
        panXSeekBar.progress = (userPanX.roundToInt() + 96).coerceIn(0, 192)
        panYSeekBar.progress = (userPanY.roundToInt() + 64).coerceIn(0, 128)
    }

    private fun stopPreviewAnimation() {
        handler.removeCallbacks(previewAnimRunnable)
        previewMonoFrames = emptyList()
        previewAnimIndex = 0
    }

    private fun clearLoadedFrames() {
        for (bmp in loadedFrames) {
            if (!bmp.isRecycled) bmp.recycle()
        }
        loadedFrames = emptyList()
    }

    private fun applyDecodedFrames(frames: List<Bitmap>) {
        if (frames.isEmpty()) return
        stopPreviewAnimation()
        clearLoadedFrames()
        loadedFrames = frames
        userZoom = 1.0f
        userPanX = 0.0f
        userPanY = 0.0f
        syncZoomSliderFromState()
        syncPanSlidersFromState()

        photoControlsBox.visibility = View.VISIBLE
        renderPreviewOnly()
        uploadScaledMediaToPet()
    }

    private fun pasteGifFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip
        if (clip == null || clip.itemCount == 0) {
            uploadStatusText.text = "Clipboard is empty"
            return
        }

        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            val uri = item.uri
            if (uri != null) {
                uploadStatusText.text = "Pasting GIF…"
                val frames = decodeMediaFramesFromUri(uri)
                if (frames.isNotEmpty()) {
                    applyDecodedFrames(frames)
                    return
                }
            }
            val txt = item.coerceToText(this)?.toString()?.trim() ?: ""
            if (txt.startsWith("http://", ignoreCase = true) || txt.startsWith("https://", ignoreCase = true)) {
                uploadStatusText.text = "Fetching pasted GIF…"
                Thread {
                    val bytes = downloadUrlBytes(txt)
                    val frames = if (bytes != null) decodeMediaFramesFromBytes(bytes) else emptyList()
                    handler.post {
                        if (frames.isNotEmpty()) {
                            applyDecodedFrames(frames)
                        } else {
                            uploadStatusText.text = "Could not load pasted link"
                        }
                    }
                }.start()
                return
            }
        }
        uploadStatusText.text = "Copy a GIF or image first"
    }

    private fun downloadUrlBytes(urlStr: String): ByteArray? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                instanceFollowRedirects = true
            }
            conn.inputStream.use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_PHOTO && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val frames = decodeMediaFramesFromUri(uri)
            if (frames.isNotEmpty()) {
                applyDecodedFrames(frames)
            }
        }
    }

    private fun decodeMediaFramesFromUri(uri: Uri): List<Bitmap> {
        return try {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return emptyList()
            decodeMediaFramesFromBytes(bytes)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun decodeMediaFramesFromBytes(bytes: ByteArray): List<Bitmap> {
        if (bytes.isEmpty()) return emptyList()

        // 1. Try Movie decoder for multi-frame GIFs (extracts 8 evenly spaced frames)
        try {
            @Suppress("DEPRECATION")
            val movie = Movie.decodeByteArray(bytes, 0, bytes.size)
            if (movie != null && movie.width() > 0 && movie.height() > 0 && movie.duration() > 0) {
                val dur = movie.duration()
                val count = 8
                val out = ArrayList<Bitmap>(count)
                for (i in 0 until count) {
                    val timeMs = (i * dur) / count
                    movie.setTime(timeMs)
                    val frameBmp = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
                    val c = Canvas(frameBmp)
                    c.drawColor(Color.BLACK)
                    movie.draw(c, 0f, 0f)
                    out.add(frameBmp)
                }
                return out
            }
        } catch (_: Exception) {
        }

        // 2. Fallback to Android 9+ ImageDecoder (handles single-frame GIF/WebP/PNG/JPEG cleanly)
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                val src = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
                val bmp = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > 512) {
                        val scale = 512f / maxDim
                        decoder.setTargetSize(
                            (info.size.width * scale).roundToInt().coerceAtLeast(1),
                            (info.size.height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
                return listOf(bmp)
            } catch (_: Exception) {
            }
        }

        // 3. Legacy BitmapFactory fallback
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var inSample = 1
            if (opts.outHeight > 512 || opts.outWidth > 512) {
                val halfH = opts.outHeight / 2
                val halfW = opts.outWidth / 2
                while ((halfH / inSample) >= 512 && (halfW / inSample) >= 512) {
                    inSample *= 2
                }
            }
            val decOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val single = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decOpts)
            if (single != null) listOf(single) else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun convertBitmapToMono(src: Bitmap): BooleanArray {
        val scaled = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(scaled)
        c.drawColor(Color.BLACK)

        val srcW = src.width.coerceAtLeast(1)
        val srcH = src.height.coerceAtLeast(1)
        val baseScale = if (fitCover) max(128f / srcW, 64f / srcH) else min(128f / srcW, 64f / srcH)
        val finalScale = baseScale * userZoom
        val drawW = srcW * finalScale
        val drawH = srcH * finalScale
        val left = (128f - drawW) / 2f + userPanX
        val top = (64f - drawH) / 2f + userPanY

        val dstRect = RectF(left, top, left + drawW, top + drawH)
        val srcRect = Rect(0, 0, srcW, srcH)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(src, srcRect, dstRect, paint)

        val argb = IntArray(128 * 64)
        scaled.getPixels(argb, 0, 128, 0, 0, 128, 64)
        scaled.recycle()

        val gray = FloatArray(128 * 64)
        for (i in 0 until 128 * 64) {
            val px = argb[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val lum = 0.299f * r + 0.587f * g + 0.114f * b + brightnessBias
            gray[i] = lum.coerceIn(0f, 255f)
        }

        val mono = BooleanArray(128 * 64)
        if (useDither) {
            for (y in 0 until 64) {
                for (x in 0 until 128) {
                    val idx = y * 128 + x
                    val oldVal = gray[idx]
                    val newVal = if (oldVal >= 128f) 255f else 0f
                    mono[idx] = newVal > 0f
                    val err = oldVal - newVal
                    if (x + 1 < 128) gray[idx + 1] += err * (7f / 16f)
                    if (y + 1 < 64) {
                        if (x > 0) gray[idx + 127] += err * (3f / 16f)
                        gray[idx + 128] += err * (5f / 16f)
                        if (x + 1 < 128) gray[idx + 129] += err * (1f / 16f)
                    }
                }
            }
        } else {
            for (i in 0 until 128 * 64) {
                mono[i] = gray[i] >= 128f
            }
        }
        return mono
    }

    private fun renderPreviewOnly() {
        if (loadedFrames.isEmpty()) return
        stopPreviewAnimation()
        val monos = loadedFrames.map { convertBitmapToMono(it) }
        previewMonoFrames = monos
        previewAnimIndex = 0
        doodlePad.setMonoBitmap(monos[0])
        if (monos.size > 1) {
            handler.postDelayed(previewAnimRunnable, 120L)
        }
    }

    private fun schedulePhotoUpload() {
        photoReprocessRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable { uploadScaledMediaToPet() }
        photoReprocessRunnable = r
        handler.postDelayed(r, 180L)
    }

    private fun packMonoToXbm(mono: BooleanArray): ByteArray {
        val xbm = ByteArray(1024)
        for (y in 0 until 64) {
            for (x in 0 until 128) {
                if (mono[y * 128 + x]) {
                    val byteIdx = y * 16 + (x shr 3)
                    xbm[byteIdx] = (xbm[byteIdx].toInt() or (1 shl (x and 7))).toByte()
                }
            }
        }
        return xbm
    }

    private fun uploadScaledMediaToPet() {
        val monos = if (previewMonoFrames.isNotEmpty()) previewMonoFrames else loadedFrames.map { convertBitmapToMono(it) }
        if (monos.isEmpty()) return

        val listener = MochiListener.instance
        if (listener == null) {
            uploadStatusText.text = "Scale preview ready (connect pet)"
            return
        }

        val packets = ArrayList<String>(monos.size * 16)
        if (monos.size == 1) {
            val xbm = packMonoToXbm(monos[0])
            for (offset in 0 until 1024 step 64) {
                val sb = StringBuilder(128)
                for (j in 0 until 64) {
                    sb.append(String.format(Locale.US, "%02x", xbm[offset + j].toInt() and 0xFF))
                }
                packets.add("IMG\t$offset\t$sb")
            }
            uploadStatusText.text = "Scaled photo sent ✓"
        } else {
            val tot = monos.size
            for (f in 0 until tot) {
                val xbm = packMonoToXbm(monos[f])
                for (offset in 0 until 1024 step 64) {
                    val sb = StringBuilder(128)
                    for (j in 0 until 64) {
                        sb.append(String.format(Locale.US, "%02x", xbm[offset + j].toInt() and 0xFF))
                    }
                    packets.add("GIF\t$f\t$tot\t$offset\t$sb")
                }
            }
            uploadStatusText.text = "Playing GIF ($tot frames) ✓"
        }
        listener.sendCommands(packets)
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
        val speciesNames = listOf("Blob", "Neko", "Bunny", "Robo")
        val displayName = MochiListener.petName.ifBlank { "Mochi" }
        petHeaderTitle.text = "$displayName (${speciesNames[speciesIdx]})"

        petButtons.forEachIndexed { idx, btn ->
            btn.background = buttonBg(
                if (idx == speciesIdx) colBlue else colSlateBtn,
                if (idx == speciesIdx) Color.parseColor("#60A5FA") else colCardBorder
            )
        }

        val (moodLabel, moodCol) = when (MochiListener.currentMood) {
            "GIF" -> Pair("Mood: Playing Animated GIF 🎞️", Color.parseColor("#F472B6"))
            "DRAWING" -> Pair("Mood: Photo / Doodle Mode 🎨", Color.parseColor("#38BDF8"))
            "MESSAGE" -> Pair("Mood: Displaying Note 💬", Color.parseColor("#F472B6"))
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
            st.contains("Connected to", ignoreCase = true) ->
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
        stopPreviewAnimation()
        super.onPause()
    }
}
