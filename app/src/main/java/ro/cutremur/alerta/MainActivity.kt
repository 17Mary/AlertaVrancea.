package ro.cutremur.alerta

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import java.util.Locale
import android.widget.TextView
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessaging
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private val navy = Color.rgb(9,18,38)
    private val panel = Color.rgb(20,34,59)
    private val cyan = Color.rgb(50,210,220)
    private val white = Color.WHITE
    private val muted = Color.rgb(172,190,211)
    private lateinit var body: LinearLayout
    private lateinit var nav: LinearLayout
    private var pendingCsv: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createChannel()
        FirebaseMessaging.getInstance().subscribeToTopic("alertavrancea")
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
        val root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(navy) }
        val header = TextView(this).apply {
            text = "◈  ALERTAVRANCEA"
            textSize = 19f; setTextColor(cyan); setTypeface(null,Typeface.BOLD)
            setPadding(dp(20),dp(18),dp(20),dp(14))
        }
        root.addView(header)
        val contentRow = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setBackgroundColor(navy) }
        nav = LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(3),dp(8),dp(3),dp(8))
            setBackgroundColor(Color.rgb(13,25,48))
        }
        val navScroll = ScrollView(this).apply { isFillViewport=false; isVerticalScrollBarEnabled=false }
        navScroll.addView(nav)
        contentRow.addView(navScroll, LinearLayout.LayoutParams(dp(88),-1))
        val scroll = ScrollView(this).apply { isFillViewport=true }
        body = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(14),dp(8),dp(14),dp(18)) }
        scroll.addView(body)
        contentRow.addView(scroll,LinearLayout.LayoutParams(0,-1,1f))
        root.addView(contentRow,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        showPage("Acasă")
        scheduleChecks()
    }

    private fun showPage(page:String) {
        body.removeAllViews()
        when(page) {
            "Acasă" -> {
                title("Fii pregătit.\nRămâi informat.")
                card("●  MONITORIZARE ACTIVĂ","Surse automate: INFP + USGS + EMSC. Verificarea Android rulează la intervale de minimum 15 minute.")
                card("PRAG DE ALERTĂ","Magnitudine ${getThreshold().toOneDecimal()} sau mai mare")
                card("ACOPERIRE ALERTE", "Notificările urmăresc evenimentele raportate în România și Europa, indiferent de distanța față de Vrancea.")
                card("SURSE SEISMICE","INFP • USGS • EMSC – verificare automată a celor trei cataloage")
                action("DESCHIDE INFP ROMÂNIA") { openMap("https://www.infp.ro/") }
                action("TESTEAZĂ ALARMA") { alert(this,"TEST ALARMĂ","Notificările și vibrația funcționează.") }
                note("România și Europa sunt monitorizate prin cataloagele seismice disponibile. Verificările automate rulează prin Android WorkManager, la intervale de minimum 15 minute, în funcție de sistem și conexiune. Aplicația nu este un sistem de avertizare timpurie și nu poate garanta notificarea înainte de sosirea undelor seismice.")
            }
            "Hartă" -> showInteractiveMap()
            "Epicentre" -> {
                title("Epicentre și cutremure")
                card("EVENIMENTE MONITORIZATE", "Evenimentele recente sunt preluate automat din INFP, USGS și EMSC. Lista se actualizează după verificările reușite.")
                renderEvents(7, false)
                action("VEZI HARTA EUROPEI") { showInteractiveMap(true) }
            }
            "Europa" -> {
                showInteractiveMap(true)
                card("SURSE EUROPENE", "Cutremure din Europa preluate din USGS și EMSC. Evenimentele din România sunt păstrate și prin INFP.")
                card("PRAG ACTIV", "M ${getThreshold().toOneDecimal()} sau mai mare")
                renderEvents(2, true)
                note("Harta folosește OpenStreetMap și afișează epicentrele europene salvate pe telefon. Datele sunt furnizate de cataloagele USGS și EMSC; INFP rămâne sursa națională.")
            }
            "Istoric" -> {
                title("Istoric cutremure")
                card("EVENIMENTE SALVATE", "Istoricul se completează după verificările automate reușite.")
                action("ULTIMELE 7 ZILE") { showHistory(7) }
                action("ULTIMELE 30 DE ZILE") { showHistory(30) }
                action("ULTIMELE 90 DE ZILE") { showHistory(90) }
                action("EXPORTĂ ISTORIC CSV") { exportHistory() }
                renderEvents(7, false)
            }
            "Pregătire" -> {
                title("Pregătire pentru cutremur")
                card("URGENȚE", "112 – numărul unic de urgență. Sună doar dacă există o urgență reală.")
                card("RUCSAC DE URGENȚĂ", "Apă potabilă • alimente neperisabile • lanternă și baterii • radio • baterie externă • medicamente personale • trusă de prim ajutor • copii acte • bani cash.")
                card("ÎN TIMPUL CUTREMURULUI", "Apleacă-te, adăpostește-te sub o masă solidă și ține-te de ea. Protejează capul și gâtul. Stai departe de ferestre. Nu folosi liftul.")
                card("DUPĂ CUTREMUR", "Verifică dacă sunt răniți, oprește gazul dacă simți miros și este sigur, ieși pe scări dacă clădirea este avariată și urmează instrucțiunile autorităților.")
                card("PLANUL FAMILIEI", "Stabiliți un loc de întâlnire, un contact din afara localității și locurile sigure din fiecare cameră.")
                addPreparationChecklist()
                note("Bifele se salvează pe telefon. Informațiile sunt orientative; în situații reale urmează recomandările IGSU și ale autorităților.")
                action("INFORMAȚII OFICIALE IGSU") { openMap("https://www.igsu.ro/") }
            }
            "Statistici" -> showVranceaStats()
            "Orașe" -> {
                title("Orașe urmărite")
                card("ROMÂNIA","București • Adunații-Copăceni • Focșani • Buzău • Ploiești • Brașov • Iași • Constanța")
                note("Acestea sunt localități de interes, nu estimări de pagube sau intensitate. Impactul local necesită date și modele seismologice suplimentare.")
                action("VEZI LOCALITĂȚILE PE HARTĂ") { openMap("https://www.openstreetmap.org/#map=6/45.7/26.6") }
            }
            "Munți" -> {
                title("Zone montane")
                card("CARPAȚII ROMÂNEȘTI","Carpații Orientali • Carpații Meridionali • Carpații Occidentali")
                card("ZONE DE INTERES","Vrancea • Bucegi • Făgăraș • Ceahlău • Apuseni")
                note("Secțiunea este informativă. Nu indică risc de alunecare, avalanșă sau efecte locale ale unui cutremur.")
                action("DESCHIDE HARTA CARPAȚILOR") { openMap("https://www.openstreetmap.org/#map=7/45.6/25.0") }
            }
            else -> {
                title("Setări monitorizare")
                val threshold = getThreshold()
                val thresholdCardValue = TextView(this).apply {
                    text = "Alertă de la M ${threshold.toOneDecimal()} în sus"
                    textSize = 16f; setTextColor(white); setPadding(0, dp(8), 0, 0)
                }
                val thresholdCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(17), dp(15), dp(17), dp(15))
                    background = rounded(panel, 18)
                    addView(TextView(this@MainActivity).apply {
                        text = "MAGNITUDINE MINIMĂ"; textSize = 12f
                        setTextColor(cyan); setTypeface(null, Typeface.BOLD)
                    })
                    addView(thresholdCardValue)
                }
                body.addView(thresholdCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
                note("Pragul implicit este M 2,0. Îl poți modifica între M 2,0 și M 9,0; un prag mai mic produce mai multe notificări.")
                val value = TextView(this).apply {
                    text = "Prag selectat: M ${threshold.toOneDecimal()}"
                    textSize = 16f; setTextColor(white); setTypeface(null, Typeface.BOLD)
                    setPadding(dp(4), dp(4), dp(4), dp(8))
                }
                body.addView(value)
                val slider = SeekBar(this).apply {
                    max = 70
                    progress = ((threshold - 2.0) * 10).toInt().coerceIn(0, 70)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                            val selected = 2.0 + progress / 10.0
                            value.text = "Prag selectat: M ${selected.toOneDecimal()}"
                            thresholdCardValue.text = "Alertă de la M ${selected.toOneDecimal()} în sus"
                            if (fromUser) getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
                                .edit().putFloat("min_magnitude", selected.toFloat()).apply()
                        }
                        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                    })
                }
                body.addView(slider, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
                card("INTERVAL", "Verificare automată la intervale de minimum 15 minute (în funcție de Android).")
                card("ACOPERIRE GEOGRAFICĂ", "Fără limită de rază. Alertele sunt trimise pentru cutremurele detectate în România și Europa.")
                note("Pragul de magnitudine este singurul filtru al notificărilor. Istoricul păstrează evenimentele din aria monitorizată.")
                card("SURSE AUTOMATE", "INFP • USGS • EMSC")
                note("Setarea se salvează automat și este folosită la următoarea verificare. Pragul este magnitudinea raportată de fiecare catalog, nu intensitatea resimțită.")
                card("NOTIFICĂRI PUSH FIREBASE", "Obține tokenul acestui telefon pentru a trimite un mesaj de test din Firebase Console.")
                val fcmTokenView = TextView(this).apply {
                    text = "Token FCM: încă nu a fost solicitat"
                    textSize = 11f; setTextColor(muted); setTextIsSelectable(true)
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                }
                body.addView(fcmTokenView)
                action("OBȚINE TOKEN FCM") {
                    fcmTokenView.text = "Se solicită tokenul Firebase…"
                    FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                        if (task.isSuccessful && !task.result.isNullOrBlank()) {
                            val token = task.result
                            getSharedPreferences("firebase_state", Context.MODE_PRIVATE).edit()
                                .putString("fcm_registration_token", token).apply()
                            fcmTokenView.text = "Token FCM disponibil. Apasă butonul de copiere."
                            action("COPIAZĂ TOKEN FCM") {
                                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("AlertaVrancea FCM token", token))
                                note("Tokenul FCM a fost copiat. Păstrează-l privat și folosește-l doar în Firebase Console pentru test.")
                            }
                        } else {
                            fcmTokenView.text = "Nu s-a putut obține tokenul: ${task.exception?.localizedMessage ?: "verifică Firebase și conexiunea"}"
                        }
                    }
                }
            }
        }
        nav.removeAllViews()
        val items=listOf("Acasă","Hartă","Epicentre","Europa","Istoric","Statistici","Pregătire","Orașe","Munți","Setări")
        items.forEach { item ->
            val b=TextView(this).apply {
                text=when(item){"Acasă"->"⌂\nAcasă";"Hartă"->"⌖\nHartă";"Epicentre"->"〰\nEpicentre"; "Europa"->"🌍\nEuropa"; "Istoric"->"◷\nIstoric"; "Statistici"->"▥\nStatistici"; "Pregătire"->"＋\nPregătire"; "Orașe"->"▦\nOrașe";"Munți"->"△\nMunți";else->"⚙\nSetări"}
                gravity=android.view.Gravity.CENTER
                textSize=10f
                maxLines=2
                setTextColor(if(item==page) cyan else muted)
                background = if(item==page) rounded(panel,10) else null
                setPadding(dp(2),dp(7),dp(2),dp(7))
                setOnClickListener { showPage(item) }
            }
            nav.addView(b,LinearLayout.LayoutParams(-1,dp(62)).apply { bottomMargin=dp(3) })
        }
    }


    private fun addPreparationChecklist() {
        title("Checklist de pregătire")
        val items = listOf(
            "Am apă potabilă și alimente neperisabile",
            "Am lanternă și baterii de rezervă",
            "Am baterie externă încărcată",
            "Am trusă de prim ajutor și medicamente personale",
            "Am copii ale documentelor și bani cash",
            "Știu unde sunt locurile sigure în locuință",
            "Familia are stabilit un loc de întâlnire",
            "Avem un contact de legătură din afara localității"
        )
        val prefs = getSharedPreferences("preparedness_checklist", Context.MODE_PRIVATE)
        val summary = TextView(this).apply {
            textSize = 14f; setTextColor(cyan); setTypeface(null, Typeface.BOLD)
            setPadding(dp(4), dp(4), dp(4), dp(10))
        }
        fun refreshSummary() {
            val done = items.indices.count { prefs.getBoolean("item_$it", false) }
            summary.text = "Pregătire: $done din ${items.size} completate"
        }
        body.addView(summary)
        items.forEachIndexed { index, label ->
            val check = CheckBox(this).apply {
                text = label; textSize = 14f; setTextColor(white)
                buttonTintList = android.content.res.ColorStateList.valueOf(cyan)
                isChecked = prefs.getBoolean("item_$index", false)
                setPadding(dp(4), dp(5), dp(4), dp(5))
                setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean("item_$index", checked).apply()
                    refreshSummary()
                }
            }
            body.addView(check, LinearLayout.LayoutParams(-1, -2))
        }
        refreshSummary()
    }

    private fun showVranceaStats() {
        title("Statistici seismice – Vrancea")
        val raw = getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
            .getString("recent_events_json", "[]") ?: "[]"
        val cutoff30 = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        val cutoff90 = System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000
        val unique = linkedMapOf<String, org.json.JSONObject>()
        runCatching {
            val array = org.json.JSONArray(raw)
            for (i in 0 until array.length()) {
                val event = array.optJSONObject(i) ?: continue
                if (!event.optString("source").contains("Vrancea")) continue
                val time = event.optLong("time")
                val lat = event.optDouble("lat", Double.NaN)
                val lon = event.optDouble("lon", Double.NaN)
                val mag = event.optDouble("magnitude", Double.NaN)
                if (time <= 0L || !lat.isFinite() || !lon.isFinite() || !mag.isFinite()) continue
                val key = "${time / 60000}_${(lat * 10).toInt()}_${(lon * 10).toInt()}"
                unique.putIfAbsent(key, event)
            }
        }
        val events = unique.values.toList()
        val last30 = events.filter { it.optLong("time") >= cutoff30 }
        val last90 = events.filter { it.optLong("time") >= cutoff90 }
        val strongest = events.maxByOrNull { it.optDouble("magnitude", 0.0) }
        card("ULTIMELE 30 DE ZILE", "${last30.size} evenimente salvate din fluxurile etichetate Vrancea.")
        card("ULTIMELE 90 DE ZILE", "${last90.size} evenimente salvate din fluxurile etichetate Vrancea.")
        card("CEL MAI PUTERNIC EVENIMENT SALVAT",
            strongest?.let { "M ${String.format(Locale.US, "%.1f", it.optDouble("magnitude"))} • ${it.optString("place")}" }
                ?: "Nu există încă date Vrancea salvate.")
        note("Statisticile se calculează din evenimentele deja primite și salvate pe acest telefon. Nu reprezintă un catalog seismic complet și nu sunt prognoze.")
        action("DESCHIDE ISTORICUL VRANCEA") { showVranceaHistory() }
    }

    private fun showVranceaHistory() {
        body.removeAllViews()
        title("Istoric – Vrancea")
        val raw = getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
            .getString("recent_events_json", "[]") ?: "[]"
        val events = mutableListOf<org.json.JSONObject>()
        runCatching {
            val array = org.json.JSONArray(raw)
            for (i in 0 until array.length()) {
                val event = array.optJSONObject(i) ?: continue
                if (event.optString("source").contains("Vrancea") &&
                    event.optDouble("magnitude", 0.0) >= getThreshold()) events.add(event)
            }
        }
        val sorted = events.sortedByDescending { it.optLong("time") }
        card("EVENIMENTE VRANCEA", "${sorted.size} înregistrări care respectă pragul M ${getThreshold().toOneDecimal()}.")
        sorted.take(100).forEach { event ->
            val date = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ro", "RO"))
                .format(java.util.Date(event.optLong("time")))
            card("M ${String.format(Locale.US, "%.1f", event.optDouble("magnitude"))} • $date",
                "${event.optString("place")} • ${event.optString("source")}")
        }
        action("ÎNAPOI LA STATISTICI") { showPage("Statistici") }
    }

    private fun showInteractiveMap(europeOnly: Boolean = false) {
        title(if (europeOnly) "Hartă seismică Europa" else "Hartă seismică interactivă")
        card(if (europeOnly) "ACOPERIRE EUROPEANĂ" else "ZONA DE REFERINȚĂ",
            if (europeOnly) "Europa • epicentre din USGS și EMSC, inclusiv România." else "Vrancea • România și Europa. Caută localități și țări; epicentrele arată distanța față de București și Adunații-Copăceni.")
        val raw = getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
            .getString("recent_events_json", "[]") ?: "[]"
        val safeEvents = raw.replace("<", "\\u003c")
        val mapCenter = if (europeOnly) "[50.0,15.0],4" else "[45.7,26.6],6"
        val html = """
            <!doctype html>
            <html><head><meta name="viewport" content="width=device-width, initial-scale=1.0">
            <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.css">
            <style>
              html,body{margin:0;background:#101d35;color:#fff;font-family:Arial}
              #map{height:390px;width:100%}
              .search{display:flex;gap:6px;padding:8px;background:#14223b}
              .search input{min-width:0;flex:1;padding:10px;border:0;border-radius:7px;font-size:14px}
              .search button{padding:9px 12px;border:0;border-radius:7px;background:#32d2dc;color:#091226;font-weight:bold}
              .legend{font:13px Arial;color:#fff;background:#14223b;padding:9px 11px;border-radius:8px;line-height:1.55}
              .leaflet-popup-content-wrapper,.leaflet-popup-tip{background:#14223b;color:#fff}
              .leaflet-control-attribution{font-size:9px}
            </style></head><body>
            <div class="search"><input id="place" placeholder="Caută oraș sau țară"><button onclick="searchPlace()">CAUTĂ</button></div>
            <div id="map"></div>
            <script src="https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.js"></script>
            <script>
              if(typeof L==='undefined'){document.getElementById('map').innerHTML='<div style="padding:24px;color:white">Harta nu s-a putut încărca. Verifică internetul și reîncarcă.</div>';throw new Error('Leaflet unavailable');}
              const map=L.map('map').setView($mapCenter);
              L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:18,attribution:'&copy; OpenStreetMap contributors'}).addTo(map);
              const places=[['Vrancea',45.7,26.6],['București',44.4268,26.1025],['Adunații-Copăceni',44.255,26.09]];
              places.forEach(p=>L.circleMarker([p[1],p[2]],{radius:6,color:'#32d2dc',fillColor:'#32d2dc',fillOpacity:1}).addTo(map).bindPopup(p[0]));
              const events=${safeEvents};
              const rad=x=>x*Math.PI/180;
              function dist(a,b,c,d){const R=6371,dl=rad(c-a),dn=rad(d-b),q=Math.sin(dl/2)**2+Math.cos(rad(a))*Math.cos(rad(c))*Math.sin(dn/2)**2;return 2*R*Math.asin(Math.sqrt(q));}
              let count=0;
              try{events.forEach(e=>{
                const lat=Number(e.lat),lon=Number(e.lon),mag=Number(e.magnitude);
                if(!Number.isFinite(lat)||!Number.isFinite(lon)||!Number.isFinite(mag)||Math.abs(lat)>90||Math.abs(lon)>180)return;
                if(${europeOnly}&&(lat<34||lat>72||lon< -25||lon>45))return;
                const color=mag>=5?'#ff5252':mag>=4?'#ffb74d':'#80cbc4';
                const date=new Date(Number(e.time)).toLocaleString('ro-RO');
                const b=dist(lat,lon,44.4268,26.1025),a=dist(lat,lon,44.255,26.09);
                const safe=s=>String(s||'').replace(/[<>&]/g,'');
                L.circleMarker([lat,lon],{radius:Math.max(5,Math.min(13,mag*1.7)),color,fillColor:color,fillOpacity:.75,weight:2})
                 .addTo(map).bindPopup('<b>M '+mag.toFixed(1)+'</b><br>'+safe(e.place)+'<br>'+date+
                 '<br>Adâncime: '+(Number.isFinite(Number(e.depth))&&Number(e.depth)>=0&&Number(e.depth)<=700?Number(e.depth).toFixed(1)+' km':'necunoscută')+
                 '<br>Distanță București: '+Math.round(b)+' km<br>Distanță Adunații-Copăceni: '+Math.round(a)+' km<br>'+safe(e.source));
                count++;
              });}catch(err){}
              const legend=L.control({position:'bottomleft'});
              legend.onAdd=()=>{const d=L.DomUtil.create('div','legend');d.innerHTML='Epicentre salvate: '+count+'<br>● M sub 4 · 🟠 M 4–4,9 · 🔴 M 5+';return d;};
              legend.addTo(map);
              async function searchPlace(){
                const q=document.getElementById('place').value.trim();if(!q)return;
                const btn=document.querySelector('.search button');btn.disabled=true;btn.textContent='...';
                try{
                  const url='https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q='+encodeURIComponent(q);
                  const response=await fetch(url,{headers:{'Accept-Language':'ro'}});
                  const found=await response.json();
                  if(!found.length){alert('Nu am găsit localitatea sau țara.');return;}
                  const p=found[0],lat=Number(p.lat),lon=Number(p.lon);
                  map.setView([lat,lon],Math.max(map.getZoom(),7));
                  L.marker([lat,lon]).addTo(map).bindPopup(String(p.display_name).replace(/[<>&]/g,'')).openPopup();
                }catch(err){alert('Căutarea nu este disponibilă acum. Verifică internetul.');}
                finally{btn.disabled=false;btn.textContent='CAUTĂ';}
              }
              document.getElementById('place').addEventListener('keydown',e=>{if(e.key==='Enter')searchPlace();});
            </script></body></html>
        """.trimIndent()
        val web = WebView(this).apply {
            setBackgroundColor(Color.rgb(16,29,53))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            loadDataWithBaseURL("https://cdn.jsdelivr.net/", html, "text/html", "UTF-8", null)
        }
        body.addView(web, LinearLayout.LayoutParams(-1, dp(430)).apply { bottomMargin = dp(12) })
        note("Căutarea folosește serviciul Nominatim al OpenStreetMap. Distanțele sunt calculate în linie dreaptă, nu pe șosea. Epicentrele apar după ce sunt salvate de verificările automate.")
        action("REÎNCARCĂ HARTA") { showInteractiveMap(europeOnly) }
    }

    private fun exportHistory() {
        val raw = getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
            .getString("recent_events_json", "[]") ?: "[]"
        val rows = mutableListOf<String>()
        rows.add("Data;Magnitudine;Loc;Adancime_km;Latitudine;Longitudine;Sursa")
        runCatching {
            val array = org.json.JSONArray(raw)
            for (i in 0 until array.length()) {
                val e = array.optJSONObject(i) ?: continue
                val date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    .format(java.util.Date(e.optLong("time")))
                fun csv(v: String) = "\"" + v.replace("\"", "\"\"").replace("\n", " ") + "\""
                rows.add(listOf(
                    csv(date), csv(String.format(Locale.US,"%.1f",e.optDouble("magnitude"))),
                    csv(e.optString("place")), csv(e.optDouble("depth").toString()),
                    csv(e.optDouble("lat").toString()), csv(e.optDouble("lon").toString()),
                    csv(e.optString("source"))
                ).joinToString(";"))
            }
        }
        if (rows.size == 1) {
            note("Nu există încă evenimente salvate pentru export.")
            return
        }
        pendingCsv = "\uFEFF" + rows.joinToString("\n")
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/csv"
            putExtra(Intent.EXTRA_TITLE, "AlertaVrancea_istoric_cutremure.csv")
        }
        startActivityForResult(intent, 201)
    }

    @Deprecated("Handled for compatibility with the document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 201) {
            val csv = pendingCsv
            pendingCsv = null
            if (resultCode == RESULT_OK && data?.data != null && csv != null) {
                runCatching {
                    contentResolver.openOutputStream(data.data!!)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                }.onSuccess { note("Istoricul a fost exportat în fișierul CSV ales.") }
                 .onFailure { note("Exportul nu a reușit: ${it.message ?: "eroare necunoscută"}") }
            }
        }
    }

    private fun showHistory(days: Int) {
        body.removeAllViews()
        title("Istoric – ultimele $days zile")
        renderEvents(days, false)
        action("ÎNAPOI LA ISTORIC") { showPage("Istoric") }
    }

    private fun renderEvents(days: Int, europeOnly: Boolean) {
        val prefs = getSharedPreferences("earthquake_state", Context.MODE_PRIVATE)
        val raw = prefs.getString("recent_events_json", null)
        if (raw.isNullOrBlank()) {
            note("Nu există încă evenimente salvate. Deschide aplicația cu internet și așteaptă prima verificare automată.")
            return
        }
        val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        val items = mutableListOf<org.json.JSONObject>()
        runCatching {
            val array = org.json.JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                if (item.optLong("time") < cutoff) continue
                if (item.optDouble("magnitude", 0.0) < getThreshold()) continue
                if (europeOnly) {
                    val lat = item.optDouble("lat", Double.NaN)
                    val lon = item.optDouble("lon", Double.NaN)
                    // Europa include toate evenimentele din aria europeana, inclusiv Romania.
                    if (!lat.isFinite() || !lon.isFinite() || lat !in 34.0..72.0 || lon !in -25.0..45.0) continue
                }
                items.add(item)
            }
        }
        val sorted = items.sortedByDescending { it.optLong("time") }
        card("REZULTAT", "${sorted.size} evenimente înregistrate în perioada selectată")
        if (sorted.isEmpty()) {
            note("Nu au fost găsite evenimente salvate care să respecte pragul actual. Istoricul începe să se completeze după verificările automate.")
            return
        }
        sorted.take(100).forEach { item ->
            val date = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ro", "RO")).format(java.util.Date(item.optLong("time")))
            val mag = String.format(Locale.US, "%.1f", item.optDouble("magnitude"))
            val depth = item.optDouble("depth", Double.NaN)
            val depthText = if (depth.isFinite() && depth in 0.0..700.0) String.format(Locale.US, "%.1f km", depth) else "adâncime necunoscută"
            val place = displayPlace(item)
            card("M $mag • $date", "$place\n$depthText • ${item.optString("source")}")
        }
    }

    private fun displayPlace(item: org.json.JSONObject): String {
        val place = item.optString("place", "").trim()
        if (place.isNotBlank() && !place.equals("null", true) && !place.equals("Epicentru neprecizat", true)) return place
        val lat = item.optDouble("lat", Double.NaN)
        val lon = item.optDouble("lon", Double.NaN)
        if (!lat.isFinite() || !lon.isFinite()) return "Locație necunoscută"
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lon >= 0) "E" else "W"
        return "Coordonate ${String.format(Locale.US, "%.3f°%s, %.3f°%s", kotlin.math.abs(lat), ns, kotlin.math.abs(lon), ew)}"
    }

    private fun getThreshold(): Double =
        getSharedPreferences("earthquake_state", Context.MODE_PRIVATE).getFloat("min_magnitude", 2.0f).toDouble()

    private fun Double.toOneDecimal(): String = String.format(Locale.US, "%.1f", this)

    private fun title(value:String) { body.addView(TextView(this).apply { text=value; textSize=28f; setTextColor(white); setTypeface(null,Typeface.BOLD); setPadding(0,dp(12),0,dp(18)) }) }
    private fun card(label:String,value:String) {
        val box=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(17),dp(15),dp(17),dp(15)); background=rounded(panel,18) }
        box.addView(TextView(this).apply { text=label; textSize=12f; setTextColor(cyan); setTypeface(null,Typeface.BOLD) })
        box.addView(TextView(this).apply { text=value; textSize=16f; setTextColor(white); setPadding(0,dp(8),0,0) })
        body.addView(box,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
    }
    private fun note(value:String) { body.addView(TextView(this).apply { text=value; textSize=13f; setTextColor(muted); setPadding(dp(3),dp(8),dp(3),dp(14)) }) }
    private fun action(label:String,run:()->Unit) {
        val b=Button(this).apply { text=label; isAllCaps=false; textSize=14f; setTextColor(navy); setTypeface(null,Typeface.BOLD); background=rounded(cyan,14); setOnClickListener { run() } }
        body.addView(b,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8); bottomMargin=dp(12) })
    }
    private fun openMap(url:String) {
        body.removeAllViews()
        title("Hartă și pagină web")
        note("Pagina se deschide în interiorul AlertaVrancea. Folosește meniul din stânga pentru a reveni la celelalte secțiuni.")
        val web = WebView(this).apply {
            setBackgroundColor(navy)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean = false
            }
            loadUrl(url)
        }
        body.addView(web, LinearLayout.LayoutParams(-1, dp(520)).apply { bottomMargin = dp(12) })
        action("ÎNAPOI LA ACASĂ") { showPage("Acasă") }
    }
    private fun rounded(color:Int,radius:Int)=GradientDrawable().apply { setColor(color); cornerRadius=dp(radius).toFloat() }
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()

    private fun createChannel() {
        if(Build.VERSION.SDK_INT>=26) {
            val channel=NotificationChannel("earthquake_alerts","Alerte cutremur",NotificationManager.IMPORTANCE_HIGH)
            channel.description="Alerte pentru cutremure care respectă pragul de magnitudine selectat în aplicație"
            channel.enableVibration(true)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    private fun scheduleChecks() {
        val request=PeriodicWorkRequestBuilder<EarthquakeWorker>(15,TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("vrancea-earthquake-check",ExistingPeriodicWorkPolicy.KEEP,request)
    }
    companion object {
        fun alert(context:Context,title:String,message:String) {
            val notification=NotificationCompat.Builder(context,"earthquake_alerts")
                .setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle(title).setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message)).setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM).setAutoCancel(true).build()
            if(Build.VERSION.SDK_INT<33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
                NotificationManagerCompat.from(context).notify((System.currentTimeMillis()%Int.MAX_VALUE).toInt(),notification)
            try {
                val vibrator=if(Build.VERSION.SDK_INT>=31) context.getSystemService(VibratorManager::class.java).defaultVibrator else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
                if(Build.VERSION.SDK_INT>=26) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0,700,300,700,300,1000),-1))
                else @Suppress("DEPRECATION") vibrator.vibrate(longArrayOf(0,700,300,700,300,1000),-1)
            } catch (_:Exception) {}
            try { val tone=ToneGenerator(AudioManager.STREAM_ALARM,100); tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD,1800); android.os.Handler(context.mainLooper).postDelayed({tone.release()},2000) } catch (_:Exception) {}
        }
    }
}