package com.catpilot

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.*
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class CatService : AccessibilityService() {
    companion object {
        var instance: CatService? = null
        var status = "stopped"
    }
    private val handler = Handler(Looper.getMainLooper())
    private val ocr by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private var running = false
    private var paused = false
    private var generation = 0
    private var overlay: LinearLayout? = null
    private var label: TextView? = null
    private var lastPair: Pair<Int, Int>? = null
    private val failed = mutableSetOf<Pair<Int, Int>>()
    private var buyAfter = 0L
    private var emptyBeforeBuy = -1
    private var freeAfter = 0L

    private val prefs get() = getSharedPreferences("cfg", MODE_PRIVATE)

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() = stop()
    override fun onDestroy() { stop(); instance = null; super.onDestroy() }

    fun start() {
        stop()
        running = true; paused = false
        failed.clear(); lastPair = null; emptyBeforeBuy = -1
        showControls()
        next(generation, 3000)
    }

    fun stop() {
        running = false; generation++
        handler.removeCallbacksAndMessages(null)
        overlay?.let { view ->
            try { getSystemService(WindowManager::class.java).removeView(view) } catch (_: Exception) { }
        }
        overlay = null
        label = null
        status = "stopped"
    }

    private fun showControls() {
        val bar = LinearLayout(this).apply { setBackgroundColor(Color.argb(200, 0, 0, 0)) }
        val pause = Button(this).apply { text = "PAUSE" }
        pause.setOnClickListener { paused = !paused; pause.text = if (paused) "RESUME" else "PAUSE" }
        bar.addView(pause)
        bar.addView(Button(this).apply { text = "STOP"; setOnClickListener { stop() } })
        label = TextView(this).apply { setTextColor(Color.WHITE); setPadding(16, 0, 16, 0); bar.addView(this) }
        val lp = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP }
        getSystemService(WindowManager::class.java).addView(bar, lp)
        overlay = bar
    }

    private fun say(s: String) { status = s; label?.text = s }

    private fun next(g: Int, delay: Long = 1800) {
        handler.postDelayed({ if (running && g == generation) tick(g) }, delay)
    }

    private fun allowed(g: Int) = running && !paused && g == generation &&
        rootInActiveWindow?.packageName?.toString() == prefs.getString("pkg", null)

    private fun tick(g: Int) {
        if (!allowed(g)) { say("waiting"); next(g); return }
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(r: ScreenshotResult) {
                val img = Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                r.hardwareBuffer.close()
                if (img == null) { say("screenshot unavailable"); next(g); return }
                ocr.process(InputImage.fromBitmap(img, 0))
                    .addOnSuccessListener {
                        try { if (allowed(g)) decide(img, it) }
                        finally { if (!img.isRecycled) img.recycle(); next(g) }
                    }
                    .addOnFailureListener {
                        if (!img.isRecycled) img.recycle()
                        say("OCR failed"); next(g)
                    }
            }
            override fun onFailure(code: Int) { say("screenshot failed $code"); next(g) }
        })
    }

    private fun decide(img: Bitmap, text: Text) {
        val lines = text.textBlocks.flatMap { it.lines }
        fun find(word: String): Rect? {
            val target = word.trim().lowercase().replace(Regex("\\s+"), " ")
            if (target.isEmpty()) return null
            return lines.firstOrNull {
                val candidate = it.text.trim().lowercase().replace(Regex("\\s+"), " ")
                candidate == target || candidate.contains(target)
            }?.boundingBox
        }

        // Deliberately stop on ad/reward screens. The app never clicks ad creatives,
        // install buttons, or third-party ad controls automatically.
        val adWords = Regex("(?i)\\b(install|skip|reward|advertisement|sponsored|google play|watch)\\b")
        if (lines.any { adWords.containsMatchIn(it.text) }) { say("ad/reward screen detected — paused for you"); return }

        find("Treat")?.let { say("treating"); tap(it); return }

        val buy = find(prefs.getString("buy", "Buy")!!)
        if (buy == null) { say("game board not seen: your turn"); return }

        fun num(k: String, d: Float) = prefs.getString(k, null)?.toFloatOrNull() ?: d
        val l = num("left", 5f).coerceIn(0f, 90f) / 100
        val t = num("top", 30f).coerceIn(0f, 90f) / 100
        val cells = Vision.cells(img, l, t,
            (num("right", 95f) / 100).coerceIn(l + .05f, 1f), (num("bottom", 75f) / 100).coerceIn(t + .05f, 1f),
            num("rows", 4f).toInt().coerceIn(1, 8), num("cols", 3f).toInt().coerceIn(1, 8))
        val empty = cells.count { it.empty }

        // Failed merge: both cells still occupied and alike
        lastPair?.let { (a, b) ->
            if (b < cells.size && !cells[a].empty && !cells[b].empty && Vision.diff(cells[a], cells[b]) < 14) failed.add(a to b)
            else failed.clear()
        }
        lastPair = null
        if (emptyBeforeBuy >= 0 && empty >= emptyBeforeBuy) buyAfter = SystemClock.elapsedRealtime() + 30000
        emptyBeforeBuy = -1

        Vision.bestPair(cells, failed)?.let { pair ->
            say("merging"); lastPair = pair
            gesture(cells[pair.first].center, cells[pair.second].center, 400)
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (empty == 0) { say("board full, no match"); return }
        val free = find("FREE")
        if (prefs.getBoolean("free", false) && free != null && now > freeAfter) {
            say("free cat"); freeAfter = now + 30000; tap(free); return
        }
        if (now > buyAfter) { say("buying"); emptyBeforeBuy = empty; tap(buy) } else say("waiting for coins")
    }

    private fun tap(r: Rect) {
        val p = PointF(r.exactCenterX(), r.exactCenterY())
        gesture(p, p, 80)
    }

    private fun gesture(a: PointF, b: PointF, ms: Long) {
        val path = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build(), null, null)
    }
}
