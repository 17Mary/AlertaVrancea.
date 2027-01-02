package ro.cutremur.alerta

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class EarthquakeWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    private data class Event(
        val time: Long,
        val magnitude: Double,
        val place: String,
        val depth: Double,
        val lat: Double,
        val lon: Double,
        val source: String
    )

    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
        // Recheck the latest 30 minutes on every run. Catalogs can publish events late
        // or return them out of order, so a single global timestamp must not suppress them.
        val alertCutoff = System.currentTimeMillis() - 30L * 60L * 1000L
        val minMagnitude = prefs.getFloat("min_magnitude", 4.8f).toDouble()
        val minMagParam = String.format(Locale.US, "%.1f", minMagnitude)
        val since = java.time.Instant.now().minusSeconds(90L * 24L * 60L * 60L).toString()
        val encodedSince = java.net.URLEncoder.encode(since, "UTF-8")
        val events = mutableListOf<Event>()

        // O singură interogare europeană pentru fiecare catalog, plus INFP național.
        // Astfel evităm descărcarea repetată a acelorași evenimente și reducem traficul/bateria.
        fun labelRegion(events: List<Event>, catalog: String): List<Event> = events.map { event ->
            val region = when {
                event.lat in 45.0..46.5 && event.lon in 25.0..28.0 -> "Vrancea"
                event.lat in 43.0..49.0 && event.lon in 19.0..30.5 -> "România"
                else -> "Europa"
            }
            event.copy(source = "$catalog • $region")
        }

        val results = listOf(
            runCatching {
                val url = "https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&minlatitude=34.0&maxlatitude=72.0&minlongitude=-25.0&maxlongitude=45.0&starttime=$encodedSince&minmagnitude=$minMagParam&orderby=time&limit=500"
                labelRegion(fetchGeoJson(url, "USGS", minMagnitude), "USGS")
            },
            runCatching {
                val url = "https://www.seismicportal.eu/fdsnws/event/1/query?format=json&minlatitude=34.0&maxlatitude=72.0&minlongitude=-25.0&maxlongitude=45.0&starttime=$encodedSince&minmag=$minMagParam&orderby=time&limit=500"
                labelRegion(fetchGeoJson(url, "EMSC", minMagnitude), "EMSC")
            },
            runCatching { labelRegion(fetchInfpText(minMagnitude, minMagParam), "INFP") }
        )

        val successfulSources = results.count { it.isSuccess }
        results.forEach { result -> result.getOrNull()?.let { events.addAll(it) } }
        if (successfulSources == 0) return Result.retry()

        // Păstrează un istoric local recent pentru ecranul de evenimente.
        val history = linkedMapOf<String, Event>()
        val previous = prefs.getString("recent_events_json", null)
        if (!previous.isNullOrBlank()) {
            runCatching {
                val array = JSONArray(previous)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val event = Event(
                        item.optLong("time"), item.optDouble("magnitude"), item.optString("place"),
                        item.optDouble("depth", Double.NaN), item.optDouble("lat", Double.NaN),
                        item.optDouble("lon", Double.NaN), item.optString("source")
                    )
                    history[eventKey(event)] = event
                }
            }
        }
        events.forEach { history.putIfAbsent(eventKey(it), it) }
        val historyJson = JSONArray()
        history.values.sortedByDescending { it.time }.take(500).forEach { event ->
            historyJson.put(JSONObject().apply {
                put("time", event.time); put("magnitude", event.magnitude); put("place", event.place)
                put("depth", event.depth); put("lat", event.lat); put("lon", event.lon); put("source", event.source)
            })
        }

        var newestAlerted = prefs.getLong("last_alerted_event", 0L)
        val seen = prefs.getStringSet("seen_event_keys", emptySet())?.toMutableSet() ?: mutableSetOf()
        for (event in events.filter { it.time > alertCutoff && it.magnitude >= minMagnitude }.sortedBy { it.time }) {
            val fingerprint = eventKey(event)
            if (seen.add(fingerprint)) {
                val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale("ro", "RO")).apply {
                    timeZone = TimeZone.getDefault()
                }
                val depthText = if (event.depth.isFinite()) String.format(Locale.US, "%.1f km", event.depth) else "necunoscută"
                val magText = String.format(Locale.US, "%.1f", event.magnitude)
                MainActivity.alert(
                    applicationContext,
                    "CUTREMUR M $magText",
                    "${event.place}\nAdâncime: $depthText\nData: ${dateFormat.format(Date(event.time))}\nSursă: ${event.source}"
                )
            }
            if (event.time > newestAlerted) newestAlerted = event.time
        }

        prefs.edit()
            .putLong("last_alerted_event", newestAlerted)
            .putStringSet("seen_event_keys", seen.toList().takeLast(500).toSet())
            .putString("recent_events_json", historyJson.toString())
            .putLong("last_successful_check", System.currentTimeMillis())
            .putInt("last_successful_source_count", successfulSources)
            .apply()
        return Result.success()
    }

    private fun coordinateLabel(lat: Double, lon: Double): String {
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lon >= 0) "E" else "W"
        return "Coordonate ${String.format(Locale.US, "%.3f°%s, %.3f°%s", kotlin.math.abs(lat), ns, kotlin.math.abs(lon), ew)}"
    }

    private fun eventKey(event: Event): String =
        "${event.time / 60000}_${(event.lat * 10).toInt()}_${(event.lon * 10).toInt()}"

    private fun fetchInfpText(minMagnitude: Double, minMagParam: String): List<Event> {
        val start = java.time.Instant.now().minusSeconds(90L * 24L * 60L * 60L).toString()
        val encodedStart = java.net.URLEncoder.encode(start, "UTF-8")
        val endpoint = "https://eida-sc3.infp.ro/fdsnws/event/1/query?format=text&starttime=$encodedStart&minmag=$minMagParam&orderby=time&limit=200"
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000; readTimeout = 15000; requestMethod = "GET"
                setRequestProperty("User-Agent", "AlertaVranceaAndroid/1.3")
                setRequestProperty("Accept", "text/plain")
            }
            if (connection.responseCode !in 200..299) throw IllegalStateException("INFP HTTP ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            buildList {
                body.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
                    val fields = line.split("|")
                    if (fields.size < 13) return@forEach
                    val time = try {
                        val rawTime = fields[1].trim()
                        try { java.time.Instant.parse(rawTime).toEpochMilli() }
                        catch (_: Exception) { java.time.LocalDateTime.parse(rawTime).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }
                    } catch (_: Exception) { 0L }
                    val lat = fields[2].trim().toDoubleOrNull() ?: Double.NaN
                    val lon = fields[3].trim().toDoubleOrNull() ?: Double.NaN
                    val depth = fields[4].trim().toDoubleOrNull() ?: Double.NaN
                    val magnitude = fields[10].trim().toDoubleOrNull() ?: Double.NaN
                    if (time <= 0L || !magnitude.isFinite() || magnitude < minMagnitude) return@forEach
                    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return@forEach
                    val place = fields.getOrNull(12)?.trim().orEmpty()
                        .takeIf { it.isNotBlank() && !it.equals("null", true) }
                        ?: coordinateLabel(lat, lon)
                    val validDepth = depth.takeIf { it.isFinite() && it in 0.0..700.0 } ?: Double.NaN
                    add(Event(time, magnitude, place, validDepth, lat, lon, "INFP"))
                }
            }
        } finally { connection?.disconnect() }
    }

    private fun fetchGeoJson(endpoint: String, source: String, minMagnitude: Double): List<Event> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000; readTimeout = 20000; requestMethod = "GET"
                setRequestProperty("User-Agent", "AlertaVranceaAndroid/1.3")
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode !in 200..299) throw IllegalStateException("$source HTTP ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
            buildList {
                for (i in 0 until features.length()) {
                    val feature = features.optJSONObject(i) ?: continue
                    val properties = feature.optJSONObject("properties") ?: continue
                    val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates")
                    val lat = coordinates?.optDouble(1) ?: properties.optDouble("Lat", Double.NaN)
                    val lon = coordinates?.optDouble(0) ?: properties.optDouble("Lon", Double.NaN)
                    val rawDepth = coordinates?.optDouble(2) ?: properties.optDouble("Depth", Double.NaN)
                    val depth = rawDepth.takeIf { it.isFinite() && it in 0.0..700.0 } ?: Double.NaN
                    val timeValue = properties.opt("time") ?: properties.opt("Time")
                    val time = when (timeValue) {
                        is Number -> timeValue.toLong()
                        is String -> try { java.time.Instant.parse(timeValue).toEpochMilli() } catch (_: Exception) { 0L }
                        else -> 0L
                    }
                    val magnitude = properties.optDouble("mag", properties.optDouble("Mag", Double.NaN))
                    if (time <= 0L || !magnitude.isFinite() || magnitude < minMagnitude) continue
                    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
                    val place = sequenceOf("place", "flynn_region", "Flynn_region", "EventLocationName",
                        "region", "region_name", "location", "name", "description")
                        .map { properties.optString(it, "").trim() }
                        .firstOrNull { it.isNotBlank() && !it.equals("null", true) }
                        ?: coordinateLabel(lat, lon)
                    add(Event(time, magnitude, place, depth, lat, lon, source))
                }
            }
        } finally { connection?.disconnect() }
    }
}
