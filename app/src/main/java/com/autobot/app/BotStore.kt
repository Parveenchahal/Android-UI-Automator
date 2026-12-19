package com.autobot.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class AppEntry(val pkg: String, val label: String)
data class NamedItem(val key: String, val label: String, var enabled: Boolean = true)
data class TapStep(val x: Int, val y: Int, val delayMs: Long, val anchorPath: String)
data class MatchResult(val x: Int, val y: Int, val score: Double, val name: String = "")

class BotStore(ctx: Context) {
    val root = File(ctx.filesDir, "autobot").apply { mkdirs() }
    val popupsDir = File(root, "popups").apply { mkdirs() }
    private val appsFile = File(root, "apps.json")

    fun getApps(): MutableList<AppEntry> {
        if (!appsFile.exists()) return mutableListOf()
        val arr = JSONArray(appsFile.readText())
        return MutableList(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            AppEntry(o.getString("pkg"), o.getString("label"))
        }
    }

    fun saveApps(list: List<AppEntry>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("pkg", it.pkg).put("label", it.label)) }
        appsFile.writeText(arr.toString(2))
    }

    private fun appDir(pkg: String) = File(root, "app_${pkg.replace(Regex("[^a-zA-Z0-9_]"), "_")}").apply { mkdirs() }

    fun getItems(pkg: String, kind: String): MutableList<NamedItem> {
        val f = File(appDir(pkg), "${kind}s.json")
        if (!f.exists()) return mutableListOf()
        val arr = JSONArray(f.readText())
        return MutableList(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            NamedItem(o.getString("key"), o.getString("label"), o.optBoolean("enabled", true))
        }
    }

    fun saveItems(pkg: String, kind: String, list: List<NamedItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("key", it.key).put("label", it.label).put("enabled", it.enabled))
        }
        File(appDir(pkg), "${kind}s.json").writeText(arr.toString(2))
    }

    fun itemDir(pkg: String, key: String) = File(appDir(pkg), key).apply { mkdirs() }

    fun getSteps(pkg: String, key: String): MutableList<TapStep> {
        val f = File(itemDir(pkg, key), "steps.json")
        if (!f.exists()) return mutableListOf()
        val arr = JSONArray(f.readText())
        return MutableList(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            TapStep(o.getInt("x"), o.getInt("y"), o.optLong("delayMs", 1200L), o.getString("anchor"))
        }
    }

    fun saveSteps(pkg: String, key: String, steps: List<TapStep>) {
        val arr = JSONArray()
        steps.forEach {
            arr.put(JSONObject().put("x", it.x).put("y", it.y).put("delayMs", it.delayMs).put("anchor", it.anchorPath))
        }
        File(itemDir(pkg, key), "steps.json").writeText(arr.toString(2))
    }

    fun saveAnchorCrop(screen: Bitmap, x: Int, y: Int, outFile: File, half: Int = 54): Boolean {
        val left = max(0, x - half)
        val top = max(0, y - half)
        val w = min(screen.width - left, half * 2)
        val h = min(screen.height - top, half * 2)
        if (w < 16 || h < 16) return false
        val crop = Bitmap.createBitmap(screen, left, top, w, h)
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        crop.recycle()
        return true
    }

    fun getPopupFiles(): List<File> =
        popupsDir.listFiles { f -> f.extension == "png" }?.sortedBy { it.name } ?: emptyList()

    fun savePopupCrop(screen: Bitmap, x: Int, y: Int): String? {
        val n = getPopupFiles().size + 1
        val out = File(popupsDir, "popup_$n.png")
        return if (saveAnchorCrop(screen, x, y, out, 54)) out.name else null
    }

    fun clearPopups() {
        getPopupFiles().forEach { it.delete() }
    }

    fun deleteItemData(pkg: String, key: String) {
        itemDir(pkg, key).deleteRecursively()
    }

    companion object {
        private fun toGray(bmp: Bitmap): Pair<IntArray, Int> {
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            for (i in px.indices) {
                val c = px[i]
                px[i] = (((c shr 16) and 0xFF) * 30 + ((c shr 8) and 0xFF) * 59 + (c and 0xFF) * 11) / 100
            }
            return px to w
        }

        private fun nccScore(
            sGray: IntArray, sw: Int, sx: Int, sy: Int,
            tGray: IntArray, tw: Int, th: Int, stride: Int
        ): Double {
            var sumS = 0.0
            var sumT = 0.0
            var count = 0
            var y = 0
            while (y < th) {
                val sRow = (sy + y) * sw + sx
                val tRow = y * tw
                var x = 0
                while (x < tw) {
                    sumS += sGray[sRow + x]
                    sumT += tGray[tRow + x]
                    count++
                    x += stride
                }
                y += stride
            }
            if (count == 0) return 0.0
            val mS = sumS / count
            val mT = sumT / count
            var num = 0.0
            var dS = 0.0
            var dT = 0.0
            y = 0
            while (y < th) {
                val sRow = (sy + y) * sw + sx
                val tRow = y * tw
                var x = 0
                while (x < tw) {
                    val a = sGray[sRow + x] - mS
                    val b = tGray[tRow + x] - mT
                    num += a * b
                    dS += a * a
                    dT += b * b
                    x += stride
                }
                y += stride
            }
            val den = sqrt(dS * dT)
            return if (den < 1e-6) 0.0 else num / den
        }

        fun findTemplate(
            screen: Bitmap,
            tplFile: File,
            hintX: Int = -1,
            hintY: Int = -1,
            threshold: Double = 0.78
        ): MatchResult? {
            if (!tplFile.exists()) return null
            val tpl = BitmapFactory.decodeFile(tplFile.absolutePath) ?: return null
            val tw = tpl.width
            val th = tpl.height
            val sw = screen.width
            val sh = screen.height
            if (sw < tw || sh < th) {
                tpl.recycle()
                return null
            }
            val (sGray, _) = toGray(screen)
            val (tGray, _) = toGray(tpl)
            tpl.recycle()

            var bestScore = -1.0
            var bestX = 0
            var bestY = 0

            fun searchRegion(x0: Int, y0: Int, x1: Int, y1: Int, step: Int, stride: Int) {
                val maxX = min(sw - tw, x1)
                val maxY = min(sh - th, y1)
                var y = max(0, y0)
                while (y <= maxY) {
                    var x = max(0, x0)
                    while (x <= maxX) {
                        val sc = nccScore(sGray, sw, x, y, tGray, tw, th, stride)
                        if (sc > bestScore) {
                            bestScore = sc
                            bestX = x
                            bestY = y
                        }
                        x += step
                    }
                    y += step
                }
            }

            if (hintX >= 0 && hintY >= 0) {
                val hx = hintX - tw / 2
                val hy = hintY - th / 2
                searchRegion(hx - 120, hy - 120, hx + 120, hy + 120, 6, 4)
                searchRegion(bestX - 8, bestY - 8, bestX + 8, bestY + 8, 2, 2)
            }
            if (bestScore < threshold) {
                searchRegion(0, 0, sw - tw, sh - th, 10, 4)
                searchRegion(bestX - 12, bestY - 12, bestX + 12, bestY + 12, 2, 2)
            }
            return MatchResult(bestX + tw / 2, bestY + th / 2, max(0.0, bestScore), tplFile.name)
        }
    }
}