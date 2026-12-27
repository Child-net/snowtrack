package com.snowtrack.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import com.snowtrack.app.model.ResortData
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.Polyline
import kotlin.math.max

/** A MapView-hoz tartozó, újrafelhasznált overlay-csoportok. */
class MapHolder(
    val resortFolder: FolderOverlay,
    val friendsFolder: FolderOverlay,
    val meFolder: FolderOverlay
) {
    var resortKey: String? = null
    var topo: Boolean? = null
    var fitToken: Int = 0
    var tilesInitialized = false
}

/** Térképállapot megőrzése fülváltáskor. */
object MapMemory {
    var lat = 49.2650
    var lon = 20.2900
    var zoom = 14.0
    var topo = false
    var askedPermission = false
    var fittedKey: String? = null

    fun save(mv: MapView) {
        val c = mv.mapCenter
        lat = c.latitude
        lon = c.longitude
        zoom = mv.zoomLevelDouble
    }
}

object MapOverlays {

    const val COLOR_BLUE = 0xFF2979FF.toInt()
    const val COLOR_RED = 0xFFFF1744.toInt()
    const val COLOR_BLACK = 0xFF111111.toInt()
    const val COLOR_GREEN = 0xFF00C853.toInt()
    const val COLOR_UNKNOWN = 0xFF8E8E8E.toInt()
    const val COLOR_LIFT = 0xFFFFC400.toInt()

    /** Nehézség szerinti szín: kék / piros / fekete (+ zöld kezdő, szürke ismeretlen). */
    fun pisteColor(difficulty: String?): Int = when (difficulty?.lowercase()) {
        "novice" -> COLOR_GREEN
        "easy" -> COLOR_BLUE
        "intermediate" -> COLOR_RED
        "advanced", "expert", "freeride", "extreme" -> COLOR_BLACK
        else -> COLOR_UNKNOWN
    }

    fun rebuildResort(mv: MapView, folder: FolderOverlay, resort: ResortData?) {
        folder.items.clear()
        if (resort == null) return
        for (p in resort.pistes) {
            val line = Polyline(mv)
            line.setPoints(p.points.map { GeoPoint(it.lat, it.lon) })
            line.outlinePaint.color = pisteColor(p.difficulty)
            line.outlinePaint.strokeWidth = 8f
            line.outlinePaint.strokeCap = Paint.Cap.ROUND
            if (p.name.isNotBlank()) line.title = p.name
            line.snippet = difficultyLabel(p.difficulty)
            folder.add(line)
        }
        for (l in resort.lifts) {
            val line = Polyline(mv)
            line.setPoints(l.points.map { GeoPoint(it.lat, it.lon) })
            line.outlinePaint.color = COLOR_LIFT
            line.outlinePaint.strokeWidth = 5f
            line.outlinePaint.pathEffect = DashPathEffect(floatArrayOf(22f, 16f), 0f)
            line.title = l.name.ifBlank { "Felvonó" }
            line.snippet = l.type
            folder.add(line)
        }
    }

    fun difficultyLabel(difficulty: String?): String = when (difficulty?.lowercase()) {
        "novice" -> "Kezdő (zöld)"
        "easy" -> "Könnyű (kék)"
        "intermediate" -> "Közepes (piros)"
        "advanced" -> "Nehéz (fekete)"
        "expert", "extreme", "freeride" -> "Expert (fekete)"
        else -> "Nehézség ismeretlen"
    }

    fun fitToResort(mv: MapView, resort: ResortData) {
        var north = -90.0
        var south = 90.0
        var east = -180.0
        var west = 180.0
        var any = false
        fun visit(lat: Double, lon: Double) {
            any = true
            north = max(north, lat)
            south = minOf(south, lat)
            east = max(east, lon)
            west = minOf(west, lon)
        }
        resort.pistes.forEach { p -> p.points.forEach { visit(it.lat, it.lon) } }
        resort.lifts.forEach { l -> l.points.forEach { visit(it.lat, it.lon) } }
        if (!any) {
            north = resort.north
            south = resort.south
            east = resort.east
            west = resort.west
        }
        if (north - south < 0.002) {
            north += 0.002
            south -= 0.002
        }
        if (east - west < 0.002) {
            east += 0.002
            west -= 0.002
        }
        val box = BoundingBox(north, east, south, west)
        mv.post { mv.zoomToBoundingBox(box, false, 90) }
    }

    /** Név-címkés, színes pont marker-ikon. A visszaadott pár: (ikon, horgony Y arány). */
    fun labelIcon(context: Context, text: String, color: Int): Pair<BitmapDrawable, Float> {
        val d = context.resources.displayMetrics.density
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = android.graphics.Color.WHITE
            textSize = 13f * d
            typeface = Typeface.DEFAULT_BOLD
        }
        val pad = 7f * d
        val textWidth = textPaint.measureText(text)
        val r = 9f * d
        val w = max(textWidth + 2 * pad, 2 * r + 6 * d).toInt()
        val textH = 21f * d
        val gap = 3f * d
        val cy = textH + gap + r
        val h = (cy + r + 3 * d).toInt()

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xCC000000.toInt() }
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), textH), 9f * d, 9f * d, bg)
        c.drawText(text, (w - textWidth) / 2f, textH * 0.72f, textPaint)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * d
        }
        c.drawCircle(w / 2f, cy, r, fill)
        c.drawCircle(w / 2f, cy, r, stroke)
        return BitmapDrawable(context.resources, bmp) to (cy / h)
    }
}
