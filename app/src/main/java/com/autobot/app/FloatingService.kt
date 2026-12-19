package com.autobot.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.abs

class FloatingService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var store: BotStore
    private val ui = Handler(Looper.getMainLooper())

    private var pkg: String = ""
    private var appLabel: String = "AutoBot"
    private var trainKey: String? = null
    private var trainLabel: String = ""
    private var popupMode: Boolean = false

    private var panelView: View? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var targetView: View? = null
    private var targetParams: WindowManager.LayoutParams? = null

    private var statusTv: TextView? = null
    private var startBtn: Button? = null
    private var stopBtn: Button? = null

    private val running = AtomicBoolean(false)
    private var lastTrainMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        store = BotStore(this)
        startNotif()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pkg = intent?.getStringExtra("pkg") ?: pkg
        appLabel = intent?.getStringExtra("label") ?: appLabel
        trainKey = intent?.getStringExtra("trainKey")
        trainLabel = intent?.getStringExtra("trainLabel") ?: ""
        popupMode = intent?.getBooleanExtra("popupMode", false) ?: false

        removeAllViews()
        showPanel()
        if (trainKey != null || popupMode) {
            showCrosshair()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running.set(false)
        removeAllViews()
        super.onDestroy()
    }

    private fun startNotif() {
        val chId = "autobot_fg"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(chId, "AutoBot Overlay", NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, chId)
            .setContentTitle("AutoBot Active")
            .setContentText("Floating control panel running")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun pill(bg: String, radius: Int = 12, stroke: String? = null) =
        GradientDrawable().apply {
            setColor(Color.parseColor(bg))
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), Color.parseColor(stroke))
        }

    private fun mkBtn(txt: String, bg: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = txt
            setTextColor(Color.WHITE)
            textSize = 11f
            isAllCaps = false
            background = pill(bg, 10)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            minHeight = dp(32)
            minimumHeight = dp(32)
            minWidth = dp(44)
            minimumWidth = dp(44)
            setOnClickListener { onClick() }
        }

    private fun overlayParams(x: Int, y: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }

    private fun makeDraggable(handle: View, target: View, params: WindowManager.LayoutParams) {
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f
        handle.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    ix = params.x; iy = params.y; tx = ev.rawX; ty = ev.rawY; true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = ix + (ev.rawX - tx).toInt()
                    params.y = iy + (ev.rawY - ty).toInt()
                    try { wm.updateViewLayout(target, params) } catch (_: Exception) {}
                    true
                }
                else -> false
            }
        }
    }

    private fun showPanel() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pill("#EB0F172A", 16, "#38BDF8")
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "⚡ $appLabel"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            setPadding(0, 0, dp(10), 0)
        }
        val bMin = mkBtn("—", "#334155") { minimizeToBubble() }
        val bNorm = mkBtn("⤢", "#6366F1") { openNormalApp() }
        val bClose = mkBtn("✕", "#DC2626") { stopSelf() }

        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        listOf(bMin, bNorm, bClose).forEach {
            val lp = LinearLayout.LayoutParams(dp(34), dp(28)).apply { leftMargin = dp(4) }
            header.addView(it, lp)
        }
        root.addView(header)

        statusTv = TextView(this).apply {
            text = when {
                popupMode -> "Move 🎯 to Popup/Skip & tap Save"
                trainKey != null -> "Training: $trainLabel (${store.getSteps(pkg, trainKey!!).size})"
                else -> "Ready — Tap Start"
            }
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(statusTv)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (trainKey != null || popupMode) {
            val bSave = mkBtn(if (popupMode) "Save Popup" else "+ Save Tap", "#10B981") {
                saveCrosshairPoint()
            }
            val bUndo = mkBtn("Undo", "#F59E0B") { undoLastTap() }
            val bDone = mkBtn("Done", "#3B82F6") {
                trainKey = null
                popupMode = false
                removeCrosshair()
                removePanel()
                showPanel()
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)).apply { rightMargin = dp(5) }
            row.addView(bSave, lp)
            if (!popupMode) row.addView(bUndo, lp)
            row.addView(bDone, lp)
        } else {
            val bStart = mkBtn("▶ Start", "#10B981") { startLoop() }
            val bStop = mkBtn("■ Stop", "#EF4444") { running.set(false) }.apply { isEnabled = false }
            val bPop = mkBtn("Popup/Skip", "#F59E0B") {
                popupMode = true
                removePanel()
                showPanel()
                showCrosshair()
            }
            startBtn = bStart
            stopBtn = bStop
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)).apply { rightMargin = dp(5) }
            row.addView(bStart, lp)
            row.addView(bStop, lp)
            row.addView(bPop, lp)
        }
        root.addView(row)

        val p = overlayParams(dp(16), dp(90))
        makeDraggable(header, root, p)
        panelView = root
        panelParams = p
        wm.addView(root, p)
    }

    private fun showCrosshair() {
        removeCrosshair()
        val size = dp(52)
        val tv = TextView(this).apply {
            text = "⊕"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FF2E63"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#44FF2E63"))
                setStroke(dp(2), Color.parseColor("#FF2E63"))
            }
        }
        val p = overlayParams(dp(140), dp(300)).apply {
            width = size
            height = size
        }
        makeDraggable(tv, tv, p)
        targetView = tv
        targetParams = p
        wm.addView(tv, p)
    }

    private fun minimizeToBubble() {
        panelView?.visibility = View.GONE
        targetView?.visibility = View.GONE
        if (bubbleView != null) {
            bubbleView?.visibility = View.VISIBLE
            return
        }
        val size = dp(48)
        val b = TextView(this).apply {
            text = "⚡"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0EA5E9"))
                setStroke(dp(2), Color.WHITE)
            }
        }
        val p = overlayParams(dp(10), dp(200)).apply { width = size; height = size }
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
        b.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    ix = p.x; iy = p.y; tx = ev.rawX; ty = ev.rawY; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(ev.rawX - tx) > 8 || abs(ev.rawY - ty) > 8) moved = true
                    p.x = ix + (ev.rawX - tx).toInt()
                    p.y = iy + (ev.rawY - ty).toInt()
                    try { wm.updateViewLayout(b, p) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        b.visibility = View.GONE
                        panelView?.visibility = View.VISIBLE
                        targetView?.visibility = View.VISIBLE
                    }
                    true
                }
                else -> false
            }
        }
        bubbleView = b
        bubbleParams = p
        wm.addView(b, p)
    }

    private fun openNormalApp() {
        running.set(false)
        val i = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(i)
        stopSelf()
    }

    private fun setStatus(s: String) = ui.post { statusTv?.text = s }

    private fun captureClean(): android.graphics.Bitmap? {
        val acc = BotAccessibilityService.instance ?: return null
        ui.post {
            panelView?.visibility = View.INVISIBLE
            targetView?.visibility = View.INVISIBLE
            bubbleView?.visibility = View.INVISIBLE
        }
        Thread.sleep(90)
        val bmp = acc.captureScreenSync()
        ui.post {
            if (bubbleView?.visibility != View.GONE) {
                panelView?.visibility = View.VISIBLE
                targetView?.visibility = View.VISIBLE
            }
        }
        return bmp
    }

    private fun saveCrosshairPoint() {
        val tp = targetParams ?: return
        val acc = BotAccessibilityService.instance
        if (acc == null) {
            setStatus("Enable Accessibility Service first!")
            return
        }
        val loc = IntArray(2)
        targetView?.getLocationOnScreen(loc)
        val cx = loc[0] + (targetView?.width ?: tp.width) / 2
        val cy = loc[1] + (targetView?.height ?: tp.height) / 2

        thread {
            val bmp = captureClean()
            if (bmp == null) {
                setStatus("Screen capture failed (Android 11+ needed)")
                return@thread
            }
            if (popupMode) {
                val name = store.savePopupCrop(bmp, cx, cy)
                bmp.recycle()
                setStatus(if (name != null) "Saved $name (Global)!" else "Save failed")
                acc.tap(cx.toFloat(), cy.toFloat())
                return@thread
            }
            val key = trainKey ?: return@thread
            val steps = store.getSteps(pkg, key)
            val idx = steps.size + 1
            val outFile = File(store.itemDir(pkg, key), "step_$idx.png")
            val ok = store.saveAnchorCrop(bmp, cx, cy, outFile)
            bmp.recycle()
            if (!ok) {
                setStatus("Crop failed!")
                return@thread
            }
            val now = System.currentTimeMillis()
            val delay = if (lastTrainMs == 0L) 1200L else (now - lastTrainMs).coerceIn(800L, 4000L)
            lastTrainMs = now
            steps.add(TapStep(cx, cy, delay, outFile.absolutePath))
            store.saveSteps(pkg, key, steps)
            setStatus("Saved #$idx ($cx,$cy) — Tapping...")
            acc.tap(cx.toFloat(), cy.toFloat())
        }
    }

    private fun undoLastTap() {
        val key = trainKey ?: return
        val steps = store.getSteps(pkg, key)
        if (steps.isNotEmpty()) {
            val last = steps.removeAt(steps.size - 1)
            File(last.anchorPath).delete()
            store.saveSteps(pkg, key, steps)
            setStatus("Undone! Steps: ${steps.size}")
        }
    }

    private fun startLoop() {
        val acc = BotAccessibilityService.instance
        if (acc == null) {
            setStatus("Enable Accessibility first!")
            return
        }
        val selTasks = store.getItems(pkg, "task")
            .filter { it.enabled }
            .map { it.label to store.getSteps(pkg, it.key) }
            .filter { it.second.isNotEmpty() }
        val selAccs = store.getItems(pkg, "acc")
            .filter { it.enabled }
            .map { it.label to store.getSteps(pkg, it.key) }
            .filter { it.second.isNotEmpty() }

        if (selTasks.isEmpty() && selAccs.isEmpty()) {
            setStatus("Train & Tick at least 1 Task/Account!")
            return
        }

        running.set(true)
        ui.post { startBtn?.isEnabled = false; stopBtn?.isEnabled = true }

        thread {
            var loops = 0
            while (running.get()) {
                if (selAccs.isNotEmpty()) {
                    for ((aLbl, aSteps) in selAccs) {
                        if (!running.get()) break
                        runSteps(acc, aLbl, aSteps)
                        for ((tLbl, tSteps) in selTasks) {
                            if (!running.get()) break
                            runSteps(acc, "$aLbl:$tLbl", tSteps)
                        }
                    }
                } else {
                    for ((tLbl, tSteps) in selTasks) {
                        if (!running.get()) break
                        runSteps(acc, tLbl, tSteps)
                    }
                }
                if (running.get()) {
                    loops++
                    setStatus("Loop $loops done!")
                    sleepSafe(1000)
                }
            }
            ui.post {
                startBtn?.isEnabled = true
                stopBtn?.isEnabled = false
                statusTv?.text = "Stopped ($loops loops)"
            }
        }
    }

    private fun runSteps(acc: BotAccessibilityService, tag: String, steps: List<TapStep>) {
        for ((idx, s) in steps.withIndex()) {
            if (!running.get()) return
            sleepSafe(s.delayMs.coerceAtLeast(600L))
            var deadline = System.currentTimeMillis() + 30_000L
            var matched: MatchResult? = null

            while (running.get() && matched == null && System.currentTimeMillis() < deadline) {
                setStatus("[$tag] Step ${idx + 1}/${steps.size}...")
                val bmp = captureClean()
                if (bmp == null) {
                    sleepSafe(500)
                    continue
                }
                val res = BotStore.findTemplate(bmp, File(s.anchorPath), s.x, s.y, 0.78)
                if (res != null && res.score >= 0.78) {
                    matched = res
                } else {
                    for (pf in store.getPopupFiles()) {
                        val pr = BotStore.findTemplate(bmp, pf, -1, -1, 0.80)
                        if (pr != null && pr.score >= 0.80) {
                            setStatus("Popup ${pf.name}${(pr.score * 100).toInt()}%")
                            acc.tap(pr.x.toFloat(), pr.y.toFloat())
                            deadline = System.currentTimeMillis() + 30_000L
                            sleepSafe(1000)
                            break
                        }
                    }
                }
                bmp.recycle()
                if (matched == null) sleepSafe(400)
            }
            if (!running.get()) return
            if (matched != null) {
                setStatus("[$tag] Tap ${idx + 1} (${(matched.score * 100).toInt()}%)")
                acc.tap(matched.x.toFloat(), matched.y.toFloat())
            } else {
                setStatus("[$tag] Skipped${idx + 1}")
            }
        }
    }

    private fun sleepSafe(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (running.get() && System.currentTimeMillis() < end) {
            Thread.sleep(100)
        }
    }

    private fun removePanel() {
        panelView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panelView = null
    }

    private fun removeCrosshair() {
        targetView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        targetView = null
    }

    private fun removeAllViews() {
        removePanel()
        removeCrosshair()
        bubbleView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubbleView = null
    }
}