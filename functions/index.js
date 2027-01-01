const { onSchedule } = require("firebase-functions/v2/scheduler");
const { logger } = require("firebase-functions");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();
const db = getFirestore();

const MIN_MAGNITUDE = Number(process.env.MIN_MAGNITUDE || 4.8);
const EUROPE = { minlatitude: 34, maxlatitude: 72, minlongitude: -25, maxlongitude: 45 };

async function getText(url) {
  const response = await fetch(url, {
    headers: { "User-Agent": "AlertaVranceaCloud/1.0", "Accept": "application/json, text/plain" },
    signal: AbortSignal.timeout(25000)
  });
  if (!response.ok) throw new Error(`HTTP ${response.status} for ${url}`);
  return response.text();
}

function fromGeoJson(body, source) {
  const json = JSON.parse(body);
  return (json.features || []).map((f) => {
    const p = f.properties || {};
    const c = (f.geometry && f.geometry.coordinates) || [];
    return {
      id: String(p.id || f.id || ""),
      time: Number(p.time),
      magnitude: Number(p.mag),
      place: p.place || p.Flynn_region || p.EventLocationName || "Epicentru neprecizat",
      depth: Number(c[2]),
      lat: Number(c[1]),
      lon: Number(c[0]),
      source
    };
  }).filter(validEvent);
}

function fromInfp(body) {
  return body.split(/\r?\n/).filter((line) => line && !line.startsWith("#")).map((line) => {
    const f = line.split("|");
    if (f.length < 13) return null;
    const time = Date.parse(f[1].trim());
    return {
      id: `INFP-${time}-${f[2]}-${f[3]}`,
      time,
      lat: Number(f[2]),
      lon: Number(f[3]),
      depth: Number(f[4]),
      magnitude: Number(f[10]),
      place: f[12].trim() || "Epicentru raportat de INFP",
      source: "INFP"
    };
  }).filter((e) => e && validEvent(e));
}

function validEvent(e) {
  return Number.isFinite(e.time) && e.time > 0 &&
    Number.isFinite(e.magnitude) && e.magnitude >= MIN_MAGNITUDE &&
    Number.isFinite(e.lat) && Number.isFinite(e.lon);
}

function eventId(e) {
  // Cheie independentă de sursă: reduce duplicatele INFP/USGS/EMSC pentru același eveniment.
  const identity = `${Math.round(e.time / 60000)}-${e.lat.toFixed(1)}-${e.lon.toFixed(1)}-${e.magnitude.toFixed(1)}`;
  return Buffer.from(identity).toString("base64url").slice(0, 120);
}

async function fetchAllEvents() {
  const since = new Date(Date.now() - 48 * 60 * 60 * 1000).toISOString();
  const encodedSince = encodeURIComponent(since);
  const minMag = encodeURIComponent(String(MIN_MAGNITUDE));
  const usgsUrl = `https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&minlatitude=${EUROPE.minlatitude}&maxlatitude=${EUROPE.maxlatitude}&minlongitude=${EUROPE.minlongitude}&maxlongitude=${EUROPE.maxlongitude}&starttime=${encodedSince}&minmagnitude=${minMag}&orderby=time&limit=500`;
  const emscUrl = `https://www.seismicportal.eu/fdsnws/event/1/query?format=json&minlatitude=${EUROPE.minlatitude}&maxlatitude=${EUROPE.maxlatitude}&minlongitude=${EUROPE.minlongitude}&maxlongitude=${EUROPE.maxlongitude}&starttime=${encodedSince}&minmag=${minMag}&orderby=time&limit=500`;
  const infpUrl = `https://eida-sc3.infp.ro/fdsnws/event/1/query?format=text&starttime=${encodedSince}&minmag=${minMag}&orderby=time&limit=200`;

  const jobs = [
    getText(usgsUrl).then((body) => fromGeoJson(body, "USGS")),
    getText(emscUrl).then((body) => fromGeoJson(body, "EMSC")),
    getText(infpUrl).then(fromInfp)
  ];
  const settled = await Promise.allSettled(jobs);
  const successful = settled.filter((r) => r.status === "fulfilled");
  if (!successful.length) throw new Error("Niciuna dintre sursele INFP, USGS sau EMSC nu a răspuns.");
  for (const failed of settled.filter((r) => r.status === "rejected")) {
    logger.warn("O sursă de cutremure nu a răspuns", String(failed.reason));
  }
  return successful.flatMap((r) => r.value);
}

exports.checkEarthquakesAndSendPush = onSchedule(
  { schedule: "every 5 minutes", timeZone: "Europe/Bucharest", region: "europe-west1", memory: "256MiB", timeoutSeconds: 120 },
  async () => {
    const events = await fetchAllEvents();
    let sent = 0;
    for (const event of events) {
      const ref = db.collection("sentEarthquakeAlerts").doc(eventId(event));
      const claim = await db.runTransaction(async (tx) => {
        const existing = await tx.get(ref);
        if (existing.exists) return false;
        tx.create(ref, {
          time: event.time,
          magnitude: event.magnitude,
          place: event.place,
          source: event.source,
          createdAt: FieldValue.serverTimestamp()
        });
        return true;
      });
      if (!claim) continue;

      const depth = Number.isFinite(event.depth) ? `${event.depth.toFixed(1)} km` : "necunoscută";
      const magnitude = event.magnitude.toFixed(1);
      const message = {
        topic: "alertavrancea",
        notification: {
          title: `CUTREMUR M ${magnitude}`,
          body: `${event.place} • Adâncime: ${depth}`
        },
        data: {
          magnitude,
          place: String(event.place).slice(0, 180),
          source: event.source,
          time: String(event.time),
          latitude: String(event.lat),
          longitude: String(event.lon)
        },
        android: { priority: "high", notification: { channelId: "earthquake_alerts" } }
      };
      try {
        await getMessaging().send(message);
        sent += 1;
      } catch (error) {
        await ref.delete();
        throw error;
      }
    }
    logger.info("Verificare cutremure terminată", {
      events: events.length, sent, minMagnitude: MIN_MAGNITUDE
    });
  }
);
