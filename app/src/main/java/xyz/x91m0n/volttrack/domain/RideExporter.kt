package xyz.x91m0n.volttrack.domain

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import java.io.File
import java.util.Locale

object RideExporter {
    private val prettyJson = Json { prettyPrint = true }

    fun buildGpx(
        ride: RideEntity,
        rawPoints: List<LiveTrackPoint>,
        privacyZones: List<PrivacyZoneEntity>
    ): String {
        val points = PrivacyTrimmer.trimTrack(rawPoints, privacyZones)
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<gpx version="1.1" creator="VoltTrack Android" xmlns="http://www.topografix.com/GPX/1/1">""")
        sb.appendLine("  <metadata>")
        sb.appendLine("    <name>VoltTrack Ride #${ride.id}</name>")
        sb.appendLine("    <time>${Formatters.isoTimestamp(ride.startedAtMs)}</time>")
        sb.appendLine("  </metadata>")
        sb.appendLine("  <trk>")
        sb.appendLine("    <name>E-Scooter Ride ${Formatters.dateTimeShort(ride.startedAtMs)}</name>")
        sb.appendLine("    <trkseg>")
        for (pt in points) {
            sb.appendLine(
                String.format(
                    Locale.US,
                    """      <trkpt lat="%.7f" lon="%.7f">""",
                    pt.latitude,
                    pt.longitude
                )
            )
            sb.appendLine(String.format(Locale.US, "        <ele>%.1f</ele>", pt.altitudeMeters))
            sb.appendLine("        <time>${Formatters.isoTimestamp(pt.timestampMs)}</time>")
            sb.appendLine("        <extensions><speed_kmh>${String.format(Locale.US, "%.2f", pt.smoothedSpeedKmh)}</speed_kmh></extensions>")
            sb.appendLine("      </trkpt>")
        }
        sb.appendLine("    </trkseg>")
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    fun buildGeoJson(
        ride: RideEntity,
        rawPoints: List<LiveTrackPoint>,
        privacyZones: List<PrivacyZoneEntity>
    ): String {
        val points = PrivacyTrimmer.trimTrack(rawPoints, privacyZones)
        val coords: JsonArray = buildJsonArray {
            points.forEach { pt ->
                add(
                    buildJsonArray {
                        add(JsonPrimitive(pt.longitude))
                        add(JsonPrimitive(pt.latitude))
                        add(JsonPrimitive(pt.altitudeMeters))
                    }
                )
            }
        }
        val root: JsonObject = buildJsonObject {
            put("type", "FeatureCollection")
            put("features", buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", "Feature")
                        put("properties", buildJsonObject {
                            put("rideId", ride.id)
                            put("startedAt", Formatters.isoTimestamp(ride.startedAtMs))
                            put("distanceKm", ride.distanceMeters / 1000.0)
                            put("movingDurationMs", ride.movingDurationMs)
                            put("movingAvgSpeedKmh", ride.movingAvgSpeedKmh)
                            put("maxSpeedKmh", ride.maxSpeedKmh)
                            ride.whPerKm?.let { put("whPerKm", it) }
                            ride.weatherTempC?.let { put("weatherTempC", it) }
                            put("privacyTrimmed", points.size != rawPoints.size)
                        })
                        put("geometry", buildJsonObject {
                            put("type", "LineString")
                            put("coordinates", coords)
                        })
                    }
                )
            })
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    fun shareExportFile(
        context: Context,
        fileName: String,
        mimeType: String,
        content: String
    ) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Экспорт поездки").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
