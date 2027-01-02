package ro.cutremur.alerta

import android.content.Context
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class EarthquakeMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        com.google.firebase.messaging.FirebaseMessaging.getInstance().subscribeToTopic("alertavrancea")
        getSharedPreferences("firebase_state", MODE_PRIVATE)
            .edit()
            .putString("fcm_registration_token", token)
            .apply()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.data["title"]
            ?: message.notification?.title
            ?: "ALERTĂ SEISMICĂ"
        val body = message.data["body"]
            ?: message.notification?.body
            ?: "A fost primit un mesaj nou de alertă."

        // Testele Firebase trebuie să ajungă indiferent de pragul selectat.
        val isTest = message.data["test"] == "true" || title.contains("TEST FIREBASE", ignoreCase = true)
        if (!isTest && title.startsWith("CUTREMUR", ignoreCase = true)) {
            val magnitude = message.data["magnitude"]?.toDoubleOrNull()
                ?: Regex("""M\\s*([0-9]+(?:[.,][0-9]+)?)""", RegexOption.IGNORE_CASE)
                    .find(title)?.groupValues?.getOrNull(1)?.replace(',', '.')?.toDoubleOrNull()
            val threshold = getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
                .getFloat("min_magnitude", 4.8f).toDouble()

            // Dacă magnitudinea lipsește sau nu poate fi citită, nu trimitem o alertă neverificată.
            if (magnitude == null || magnitude < threshold) return
        }

        MainActivity.alert(applicationContext, title, body)
    }
}
