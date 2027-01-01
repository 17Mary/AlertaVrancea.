package ro.cutremur.alerta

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
        MainActivity.alert(applicationContext, title, body)
    }
}
