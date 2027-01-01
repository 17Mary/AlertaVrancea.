package ro.cutremur.alerta

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class EarthquakeWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        var connection: HttpURLConnection? = null
        return try {
            val endpoint = "https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&latitude=45.7&longitude=26.6&maxradiuskm=10000&minmagnitude=4.5&orderby=time&limit=50"
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "AlertaVranceaAndroid/1.0")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val features = JSONObject(body).optJSONArray("features") ?: return Result.retry()
            val prefs = applicationContext.getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
            val lastAlerted = prefs.getLong("last_alerted_event", 0L)
            var newestAlerted = lastAlerted
            for (i in 0 until features.length()) {
                val feature = features.optJSONObject(i) ?: continue
                val properties = feature.optJSONObject("properties") ?: continue
                val eventTime = properties.optLong("time", 0L)
                val magnitude = properties.optDouble("mag", 0.0)
                if (eventTime <= lastAlerted || magnitude < 4.5) continue
                val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates")
                val depth = if (coordinates != null && coordinates.length() > 2) coordinates.optDouble(2) else Double.NaN
                val place = properties.optString("place", "Zona Vrancea")
                val date = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale("ro", "RO")).format(java.util.Date(eventTime))
                val depthText = if (depth.isFinite()) String.format(java.util.Locale.US, "%.1f km", depth) else "necunoscută"
                val magText = String.format(java.util.Locale.US, "%.1f", magnitude)
                MainActivity.alert(applicationContext, "CUTREMUR M $magText", "$place\nAdâncime: $depthText\nData: $date")
                if (eventTime > newestAlerted) newestAlerted = eventTime
            }
            if (newestAlerted > lastAlerted) prefs.edit().putLong("last_alerted_event", newestAlerted).apply()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            connection?.disconnect()
        }
    }
}
