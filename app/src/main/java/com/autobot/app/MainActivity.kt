package com.autobot.app

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var store: BotStore
    private var selectedPkg: String = ""
    private var selectedLabel: String = ""

    private lateinit var permRow: LinearLayout
    private lateinit var appChipRow: LinearLayout
    private lateinit var tasksBox: LinearLayout
    private lateinit var accsBox: LinearLayout
    private lateinit var popBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = BotStore(this)
        buildUI()
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun cardBg(bg: String, stroke: String? = null, r: Int = 14) =
        GradientDrawable().apply {
            setColor(Color.parseColor(bg))
            cornerRadius = dp(r).toFloat()
            if (stroke != null) setStroke(dp(1), Color.parseColor(stroke))
        }

    private fun btn(txt: String, bg: String, onClick: () -> Unit) =
        Button(this).apply {
            text = txt
            setTextColor(Color.WHITE)
            textSize = 12f
            isAllCaps = false
            background = cardBg(bg, null, 10)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            minHeight = dp(36)
            minimumHeight = dp(36)
            setOnClickListener { onClick() }
        }

    private fun buildUI() {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0F172A")) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(22), dp(14), dp(24))
        }
        scroll.addView(root)

        val title = TextView(this).apply {
            text = "⚡ AutoBot — Personal Dashboard"
            textSize = 20f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 0, 0, dp(10))
        }
        root.addView(title)

        permRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(permRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        // Apps Card
        val appCard = makeCard("📱 Target Apps")
        val appBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        appBar.addView(btn("+ Add App", "#0EA5E9") { pickInstalledApp() })
        appCard.addView(appBar)
        appChipRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        appCard.addView(appChipRow)
        root.addView(appCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        // Tasks Card
        val tCard = makeCard("✅ Tasks (Run on each Account)")
        tCard.addView(makeAddRow("New task (e.g. Gathering)...") { addItem("task", it) })
        tasksBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tCard.addView(tasksBox)
        root.addView(tCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        // Accounts Card
        val aCard = makeCard("👤 Accounts (Gmail Switch)")
        aCard.addView(makeAddRow("Gmail / Account name...") { addItem("acc", it) })
        accsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        aCard.addView(accsBox)
        root.addView(aCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

        // Bottom Bar
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bLaunch = btn("🚀 Launch Floating Mode", "#10B981") { launchFloating(null, "", false) }
        popBtn = btn("Popup/Skip (0)", "#F59E0B") { launchFloating(null, "", true) }
        val bClrPop = btn("✕", "#DC2626") {
            store.clearPopups()
            refreshAll()
        }
        bottom.addView(bLaunch, LinearLayout.LayoutParams(0, dp(44), 1.4f).apply { rightMargin = dp(6) })
        bottom.addView(popBtn, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) })
        bottom.addView(bClrPop, LinearLayout.LayoutParams(dp(42), dp(44)))
        root.addView(bottom)

        setContentView(scroll)
    }

    private fun makeCard(header: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = cardBg("#1E293B", "#334155", 14)
        setPadding(dp(12), dp(10), dp(12), dp(12))
        addView(TextView(this@MainActivity).apply {
            text = header
            textSize = 15f
            setTextColor(Color.parseColor("#F8FAFC"))
            setPadding(0, 0, 0, dp(8))
        })
    }

    private fun makeAddRow(hint: String, onAdd: (String) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8))
        }
        val ed = EditText(this).apply {
            this.hint = hint
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            background = cardBg("#0F172A", "#475569", 10)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            textSize = 13f
        }
        val b = btn("+ Add", "#3B82F6") {
            val txt = ed.text.toString().trim()
            if (txt.isNotEmpty()) {
                onAdd(txt)
                ed.setText("")
            }
        }
        row.addView(ed, LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(6) })
        row.addView(b, LinearLayout.LayoutParams(dp(72), dp(40)))
        return row
    }

    private fun refreshAll() {
        // Permissions
        permRow.removeAllViews()
        val hasOv = Settings.canDrawOverlays(this)
        val hasAcc = BotAccessibilityService.instance != null
        val b1 = btn(if (hasOv) "Overlay: OK ✓" else "Grant Overlay", if (hasOv) "#059669" else "#EF4444") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        val b2 = btn(if (hasAcc) "Accessibility: OK ✓" else "Enable Accessibility", if (hasAcc) "#059669" else "#EF4444") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        permRow.addView(b1, LinearLayout.LayoutParams(0, dp(38), 1f).apply { rightMargin = dp(6) })
        permRow.addView(b2, LinearLayout.LayoutParams(0, dp(38), 1f))

        // Apps
        val apps = store.getApps()
        if (selectedPkg.isEmpty() && apps.isNotEmpty()) {
            selectedPkg = apps[0].pkg
            selectedLabel = apps[0].label
        }
        appChipRow.removeAllViews()
        if (apps.isEmpty()) {
            appChipRow.addView(TextView(this).apply {
                text = "Tap '+ Add App' to select any game or app"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
            })
        } else {
            for (app in apps) {
                val active = app.pkg == selectedPkg
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(3), 0, dp(3))
                }
                val bSel = btn(if (active) "● ${app.label}" else app.label, if (active) "#0284C7" else "#334155") {
                    selectedPkg = app.pkg
                    selectedLabel = app.label
                    refreshAll()
                }
                val bDel = btn("✕", "#991B1B") {
                    val updated = store.getApps().filterNot { it.pkg == app.pkg }
                    store.saveApps(updated)
                    if (selectedPkg == app.pkg) {
                        selectedPkg = updated.firstOrNull()?.pkg ?: ""
                        selectedLabel = updated.firstOrNull()?.label ?: ""
                    }
                    refreshAll()
                }
                row.addView(bSel, LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(6) })
                row.addView(bDel, LinearLayout.LayoutParams(dp(38), dp(36)))
                appChipRow.addView(row)
            }
        }

        renderList(tasksBox, "task")
        renderList(accsBox, "acc")
        popBtn.text = "Popup/Skip (${store.getPopupFiles().size})"
    }

    private fun renderList(box: LinearLayout, kind: String) {
        box.removeAllViews()
        if (selectedPkg.isEmpty()) {
            box.addView(TextView(this).apply {
                text = "Add & select an App above first"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
            })
            return
        }
        val items = store.getItems(selectedPkg, kind)
        for ((idx, item) in items.withIndex()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(3), 0, dp(3))
            }
            val cb = CheckBox(this).apply {
                text = "${idx + 1}. ${item.label}"
                setTextColor(Color.WHITE)
                textSize = 13f
                isChecked = item.enabled
                setOnCheckedChangeListener { _, ch ->
                    item.enabled = ch
                    store.saveItems(selectedPkg, kind, items)
                }
            }
            val stepsCount = store.getSteps(selectedPkg, item.key).size
            val bUp = btn("▲", "#334155") { moveItem(kind, idx, -1) }
            val bDn = btn("▼", "#334155") { moveItem(kind, idx, 1) }
            val bTr = btn(if (stepsCount > 0) "($stepsCount)" else "Train", "#2563EB") {
                launchFloating(item.key, item.label, false)
            }
            val bDel = btn("✕", "#991B1B") {
                store.deleteItemData(selectedPkg, item.key)
                items.removeAt(idx)
                store.saveItems(selectedPkg, kind, items)
                refreshAll()
            }
            row.addView(cb, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(bUp, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(3) })
            row.addView(bDn, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(3) })
            row.addView(bTr, LinearLayout.LayoutParams(dp(56), dp(34)).apply { rightMargin = dp(3) })
            row.addView(bDel, LinearLayout.LayoutParams(dp(34), dp(34)))
            box.addView(row)
        }
    }

    private fun addItem(kind: String, label: String) {
        if (selectedPkg.isEmpty()) {
            Toast.makeText(this, "Add an App first!", Toast.LENGTH_SHORT).show()
            return
        }
        val items = store.getItems(selectedPkg, kind)
        val slug = label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { kind }
        val key = "${kind}_${slug}_${System.currentTimeMillis() % 10000}"
        items.add(NamedItem(key, label, true))
        store.saveItems(selectedPkg, kind, items)
        refreshAll()
    }

    private fun moveItem(kind: String, idx: Int, delta: Int) {
        val items = store.getItems(selectedPkg, kind)
        val ni = idx + delta
        if (ni in items.indices) {
            val tmp = items[idx]
            items[idx] = items[ni]
            items[ni] = tmp
            store.saveItems(selectedPkg, kind, items)
            refreshAll()
        }
    }

    private fun pickInstalledApp() {
        val pm = packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(launchIntent, 0)
            .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.pkg }
            .filter { it.pkg != packageName }
            .sortedBy { it.label.lowercase() }

        val labels = list.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select App to Automate")
            .setItems(labels) { _, which ->
                val chosen = list[which]
                val cur = store.getApps()
                if (cur.none { it.pkg == chosen.pkg }) {
                    cur.add(chosen)
                    store.saveApps(cur)
                }
                selectedPkg = chosen.pkg
                selectedLabel = chosen.label
                refreshAll()
            }
            .show()
    }

    private fun launchFloating(trainKey: String?, trainLabel: String, popupMode: Boolean) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Tap 'Grant Overlay' first!", Toast.LENGTH_SHORT).show()
            return
        }
        if (BotAccessibilityService.instance == null) {
            Toast.makeText(this, "Tap 'Enable Accessibility' first!", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedPkg.isEmpty()) {
            Toast.makeText(this, "Add an App first!", Toast.LENGTH_SHORT).show()
            return
        }
        val svc = Intent(this, FloatingService::class.java).apply {
            putExtra("pkg", selectedPkg)
            putExtra("label", selectedLabel)
            putExtra("trainKey", trainKey)
            putExtra("trainLabel", trainLabel)
            putExtra("popupMode", popupMode)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc)
        packageManager.getLaunchIntentForPackage(selectedPkg)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(it)
        }
    }
}