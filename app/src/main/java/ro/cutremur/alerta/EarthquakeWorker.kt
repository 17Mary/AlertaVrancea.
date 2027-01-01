package ro.cutremur.alerta

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class EarthquakeWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    private data class Event(val time: Long, val magnitude: Double, val place: String, val depth: Double, val lat: Double, val lon: Double, val source: String)

    override fun doWork(): Result {
        return try {
            val prefs = applicationContext.getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
            val lastAlerted = prefs.getLong("last_alerted_event", 0L)
            val events = mutableListOf<Event>()
            events += runCatching { fetchGeoJson("https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&latitude=45.7&longitude=26.6&maxradiuskm=10000&minmagnitude=4.5&orderby=time&limit=100", "USGS") }.getOrElse { emptyList() }
            events += runCatching { fetchGeoJson("https://www.seismicportal.eu/fdsnws/event/1/query?format=json&limit=200&minmag=4.5&orderby=time", "EMSC") }.getOrElse { emptyList() }

            var newestAlerted = lastAlerted
            val seen = prefs.getStringSet("seen_event_keys", emptySet())?.toMutableSet() ?: mutableSetOf()
            for (event in events.filter { it.time > lastAlerted && it.magnitude >= 4.5 }.sortedBy { it.time }) {
                val fingerprint = "${event.time / 60000}_${(event.lat * 10).toInt()}_${(event.lon * 10).toInt()}"
                if (seen.add(fingerprint)) {
                    val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale("ro", "RO")).apply { timeZone = TimeZone.getDefault() }
                    val depthText = if (event.depth.isFinite()) String.format(Locale.US, "%.1f km", event.depth) else "necunoscută"
                    val magText = String.format(Locale.US, "%.1f", event.magnitude)
                    MainActivity.alert(applicationContext, "CUTREMUR M $magText", "${event.place}\nAdâncime: $depthText\nData: ${dateFormat.format(Date(event.time))}\nSursă: ${event.source}")
                }
                if (event.time > newestAlerted) newestAlerted = event.time
            }
            prefs.edit().putLong("last_alerted_event", newestAlerted)
                .putStringSet("seen_event_keys", seen.toList().takeLast(300).toSet())
                .putLong("last_successful_check", System.currentTimeMillis()).apply()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun fetchGeoJson(endpoint: String, source: String): List<Event> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 12000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "AlertaVranceaAndroid/1.1")
                setRequestProperty("Accept", "application/json")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
            buildList {
                for (i in 0 until features.length()) {
                    val feature = features.optJSONObject(i) ?: continue
                    val properties = feature.optJSONObject("properties") ?: continue
                    val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates")
                    val lat = coordinates?.optDouble(1) ?: Double.NaN
                    val lon = coordinates?.optDouble(0) ?: Double.NaN
                    val depth = coordinates?.optDouble(2) ?: Double.NaN
                    val timeValue = properties.opt("time")
                    val time = when (timeValue) {
                        is Number -> timeValue.toLong()
                        is String -> try { java.time.Instant.parse(timeValue).toEpochMilli() } catch (_: Exception) { 0L }
                        else -> 0L
                    }
                    val magnitude = properties.optDouble("mag", Double.NaN)
                    if (time <= 0L || !magnitude.isFinite() || magnitude < 4.5) continue
                    val place = properties.optString("place").takeIf { it.isNotBlank() && it != "null" } ?: "Epicentru neprecizat"
                    add(Event(time, magnitude, place, depth, lat, lon, source))
                }
            }
        } finally {
            connection?.disconnect()
        }
    }
}
