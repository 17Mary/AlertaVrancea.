package ro.cutremur.alerta

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createChannel()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 32)
        }
        layout.addView(TextView(this).apply {
            text = "CUTREMUR"
            textSize = 30f
            setTextColor(0xff17324d.toInt())
        })
        layout.addView(TextView(this).apply {
            text = "Monitorizare seismică pentru Vrancea, București și Adunații-Copăceni"
            textSize = 17f
            setPadding(0, 16, 0, 24)
        })
        layout.addView(TextView(this).apply {
            text = "Prag alertă: magnitudine 4,5 sau mai mare\nZonă urmărită: rază de 1000 km în jurul Vrancei\nInclude București și Adunații-Copăceni\nSursă: USGS"
            textSize = 16f
            setPadding(0, 0, 0, 24)
        })
        layout.addView(Button(this).apply {
            text = "TESTEAZĂ ALARMA"
            setOnClickListener { alert(this@MainActivity, "TEST ALARMĂ", "Notificările și vibrația funcționează.") }
        })
        layout.addView(TextView(this).apply {
            text = "Aplicația verifică periodic datele publice. Nu este un sistem de avertizare timpurie și nu poate garanta alertarea înainte de cutremur."
            textSize = 14f
            setPadding(0, 28, 0, 0)
        })
        setContentView(layout)
        scheduleChecks()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("earthquake_alerts", "Alerte cutremur", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Alerte pentru cutremure cu magnitudine de cel puțin 4,5"
            channel.enableVibration(true)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun scheduleChecks() {
        val request = PeriodicWorkRequestBuilder<EarthquakeWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("vrancea-earthquake-check", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    companion object {
        fun alert(context: Context, title: String, message: String) {
            val notification = NotificationCompat.Builder(context, "earthquake_alerts")
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .build()
            if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
            }
            try {
                val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
                else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
                if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 300, 700, 300, 1000), -1))
                else @Suppress("DEPRECATION") vibrator.vibrate(longArrayOf(0, 700, 300, 700, 300, 1000), -1)
            } catch (_: Exception) { }
            try {
                val tone = ToneGenerator(AudioManager.STREAM_ALARM, 100)
                tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1800)
                android.os.Handler(context.mainLooper).postDelayed({ tone.release() }, 2000)
            } catch (_: Exception) { }
        }
    }
}
