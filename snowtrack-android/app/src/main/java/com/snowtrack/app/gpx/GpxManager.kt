package com.snowtrack.app.gpx

import android.content.Context
import android.net.Uri
import android.util.Xml
import androidx.room.withTransaction
import com.snowtrack.app.data.db.AppDatabase
import com.snowtrack.app.data.db.HighlightEntity
import com.snowtrack.app.data.db.SegmentEntity
import com.snowtrack.app.data.db.SessionEntity
import com.snowtrack.app.data.db.TrackPointEntity
import com.snowtrack.app.tracking.Sample
import com.snowtrack.app.tracking.TrackingEngine
import com.snowtrack.app.util.Fmt
import com.snowtrack.app.util.GeoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** GPX 1.1 export / import. Importáláskor a pontokat ugyanaz a motor osztályozza, mint élő méréskor. */
class GpxManager(private val context: Context, private val db: AppDatabase) {

    private class RawPoint(val time: Long, val lat: Double, val lon: Double, val ele: Double, val speedMs: Double?)

    suspend fun export(sessionId: Long): File = withContext(Dispatchers.IO) {
        val session = db.sessionDao().getById(sessionId)
            ?: throw IllegalArgumentException("Ismeretlen mérés")
        val points = db.trackPointDao().getForSession(sessionId)
        val highlights = db.highlightDao().getForSession(sessionId)

        val dir = File(context.cacheDir, "gpx").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(session.startTime))
        val file = File(dir, "snowtrack_$stamp.gpx")

        file.bufferedWriter(Charsets.UTF_8).use { w ->
            w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            w.write("<gpx version=\"1.1\" creator=\"SnowTrack\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
            w.write("  <metadata><name>${escape(session.title)}</name><time>${iso(session.startTime)}</time></metadata>\n")
            for (h in highlights) {
                w.write(
                    String.format(
                        Locale.US,
                        "  <wpt lat=\"%.6f\" lon=\"%.6f\"><time>%s</time><name>%s</name><desc>%s</desc><type>%s</type></wpt>\n",
                        h.lat, h.lon, iso(h.timestamp), escape(h.label),
                        escape("Videó időpont: " + Fmt.duration(h.timestamp - session.startTime)), h.type
                    )
                )
            }
            w.write("  <trk>\n    <name>${escape(session.title)}</name>\n    <trkseg>\n")
            for (p in points) {
                w.write(
                    String.format(
                        Locale.US,
                        "      <trkpt lat=\"%.6f\" lon=\"%.6f\"><ele>%.1f</ele><time>%s</time>" +
                            "<extensions><speed>%.2f</speed><type>%s</type></extensions></trkpt>\n",
                        p.lat, p.lon, p.altitude, iso(p.timestamp), p.speedKmh / 3.6, p.type
                    )
                )
            }
            w.write("    </trkseg>\n  </trk>\n</gpx>\n")
        }
        file
    }

    /** @return az újonnan létrehozott mérés azonosítója */
    suspend fun import(uri: Uri): Long = withContext(Dispatchers.IO) {
        val raw = parse(uri)
        if (raw.size < 2) {
            throw IllegalArgumentException("A GPX fájl nem tartalmaz használható, időbélyeges pontokat.")
        }
        val first = raw.first()
        val last = raw.last()
        val sessionId = db.sessionDao().insert(
            SessionEntity(
                startTime = first.time,
                endTime = last.time,
                title = "GPX import " + Fmt.dateLong(first.time),
                source = "GPX"
            )
        )

        val points = ArrayList<TrackPointEntity>()
        val segments = ArrayList<SegmentEntity>()
        val highlights = ArrayList<HighlightEntity>()
        val engine = TrackingEngine(sessionId, object : TrackingEngine.Listener {
            override fun onPoint(point: TrackPointEntity) { points.add(point) }
            override fun onSegment(segment: SegmentEntity) { segments.add(segment) }
            override fun onTypeChanged(oldType: String, newType: String, time: Long) = Unit
            override fun onHighlight(highlight: HighlightEntity) { highlights.add(highlight) }
        })

        var prev: RawPoint? = null
        for (p in raw) {
            val speed = p.speedMs ?: run {
                val pr = prev
                if (pr == null) 0.0 else {
                    val dt = (p.time - pr.time) / 1000.0
                    if (dt > 0) GeoUtils.haversineM(pr.lat, pr.lon, p.lat, p.lon) / dt else 0.0
                }
            }
            engine.process(Sample(p.time, p.lat, p.lon, p.ele, speed))
            prev = p
        }
        engine.finish(last.time)

        db.withTransaction {
            db.trackPointDao().insertAll(points)
            db.segmentDao().insertAll(segments)
            db.highlightDao().insertAll(highlights)
        }
        sessionId
    }

    private fun parse(uri: Uri): List<RawPoint> {
        val out = ArrayList<RawPoint>()
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("A fájl nem olvasható")
        stream.use { input ->
            val parser = Xml.newPullParser()
            parser.setInput(input, null)
            var inTrkpt = false
            var inWpt = false
            var lat = 0.0
            var lon = 0.0
            var ele = 0.0
            var time: Long? = null
            var speed: Double? = null
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name.substringAfter(':')) {
                        "trkpt" -> {
                            inTrkpt = true
                            lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: 0.0
                            lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: 0.0
                            ele = 0.0
                            time = null
                            speed = null
                        }
                        "wpt" -> inWpt = true
                        "ele" -> if (inTrkpt) ele = parser.nextText().trim().toDoubleOrNull() ?: 0.0
                        "time" -> if (inTrkpt && !inWpt) time = parseTime(parser.nextText())
                        "speed" -> if (inTrkpt) speed = parser.nextText().trim().toDoubleOrNull()
                    }
                } else if (event == XmlPullParser.END_TAG) {
                    when (parser.name.substringAfter(':')) {
                        "trkpt" -> {
                            val t = time
                            if (t != null) out.add(RawPoint(t, lat, lon, ele, speed))
                            inTrkpt = false
                        }
                        "wpt" -> inWpt = false
                    }
                }
                event = parser.next()
            }
        }
        val sorted = out.sortedBy { it.time }
        // azonos időbélyegű duplikátumok kiszűrése
        val result = ArrayList<RawPoint>()
        for (p in sorted) {
            if (result.isEmpty() || p.time > result.last().time) result.add(p)
        }
        return result
    }

    private fun parseTime(text: String): Long? = try {
        OffsetDateTime.parse(text.trim()).toInstant().toEpochMilli()
    } catch (e: Exception) {
        try {
            Instant.parse(text.trim()).toEpochMilli()
        } catch (e2: Exception) {
            null
        }
    }

    private fun iso(ms: Long): String = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(ms))

    private fun escape(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
