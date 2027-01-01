package ro.cutremur.alerta

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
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
    private val navy = Color.rgb(9, 18, 38)
    private val panel = Color.rgb(20, 34, 59)
    private val cyan = Color.rgb(50, 210, 220)
    private val white = Color.WHITE
    private val muted = Color.rgb(172, 190, 211)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createChannel()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(24))
            setBackgroundColor(navy)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val brand = TextView(this).apply {
            text = "●  ALERTAVRANCEA"
            textSize = 14f
            letterSpacing = 0.12f
            setTextColor(cyan)
            setTypeface(null, Typeface.BOLD)
        }
        content.addView(brand)

        val heading = TextView(this).apply {
            text = "Fii pregătit.\nRămâi informat."
            textSize = 31f
            setTextColor(white)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(22), 0, dp(10))
        }
        content.addView(heading)
        content.addView(TextView(this).apply {
            text = "Monitorizare seismică pentru zona Vrancea, București și Adunații-Copăceni."
            textSize = 16f
            setTextColor(muted)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, 0, 0, dp(24))
        })

        val status = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = rounded(panel, 22)
        }
        status.addView(TextView(this).apply {
            text = "●  MONITORIZARE ACTIVĂ"
            textSize = 13f
            letterSpacing = 0.06f
            setTextColor(cyan)
            setTypeface(null, Typeface.BOLD)
        })
        status.addView(TextView(this).apply {
            text = "Verificăm activitatea seismică"
            textSize = 19f
            setTextColor(white)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(12), 0, dp(5))
        })
        status.addView(TextView(this).apply {
            text = "Date publice USGS • verificare periodică"
            textSize = 13f
            setTextColor(muted)
        })
        content.addView(status, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) })

        val settings = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
            background = rounded(panel, 22)
        }
        addInfoRow(settings, "PRAG DE ALERTĂ", "Magnitudine 4,5+")
        addInfoRow(settings, "RAZĂ DE MONITORIZARE", "1.000 km")
        addInfoRow(settings, "ZONĂ URMĂRITĂ", "Include București și Adunații-Copăceni")
        content.addView(settings)

        val test = Button(this).apply {
            text = "TESTEAZĂ ALARMA"
            textSize = 15f
            isAllCaps = false
            setTextColor(navy)
            setTypeface(null, Typeface.BOLD)
            background = rounded(cyan, 16)
            setPadding(dp(12), dp(15), dp(12), dp(15))
            setOnClickListener {
                alert(this@MainActivity, "TEST ALARMĂ", "Notificările și vibrația funcționează.")
            }
        }
        content.addView(test, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(22)
            bottomMargin = dp(18)
        })

        content.addView(TextView(this).apply {
            text = "IMPORTANT\nAplicația verifică periodic datele publice și poate întârzia în funcție de conexiune și de sistemul Android. Nu este un sistem de avertizare timpurie și nu poate garanta alertarea înainte de producerea unui cutremur."
            textSize = 12f
            setTextColor(muted)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(2), dp(8), dp(2), dp(12))
        })

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
        scheduleChecks()
    }

    private fun addInfoRow(parent: LinearLayout, label: String, value: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(13), 0, dp(13))
        }
        row.addView(TextView(this).apply {
            text = label
            textSize = 11f
            letterSpacing = 0.08f
            setTextColor(muted)
            setTypeface(null, Typeface.BOLD)
        })
        row.addView(TextView(this).apply {
            text = value
            textSize = 16f
            setTextColor(white)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(5), 0, 0)
        })
        parent.addView(row)
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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