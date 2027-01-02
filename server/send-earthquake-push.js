import fs from "node:fs";
import { GoogleAuth } from "google-auth-library";

const projectId = "alertavrancea";
const topic = "alertavrancea";
const minMagnitude = Number(process.env.ALERT_MIN_MAGNITUDE || "2.0");
const statePath = "state/seen-events.json";
const now = Date.now();
const start = new Date(now - 20 * 60 * 1000).toISOString();
const state = fs.existsSync(statePath) ? JSON.parse(fs.readFileSync(statePath, "utf8")) : {};
const seen = new Set(Object.keys(state));

async function getJson(url) {
  let lastError;
  for (let attempt = 1; attempt <= 2; attempt++) {
    try {
      const response = await fetch(url, {
        headers: { "User-Agent": "AlertaVrancea/1.0", "Accept": "application/json" },
        signal: AbortSignal.timeout(15000)
      });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const body = await response.text();
      if (!body.trim()) throw new Error("empty response");
      try { return JSON.parse(body); }
      catch { throw new Error("invalid or incomplete JSON response"); }
    } catch (error) {
      lastError = error;
      if (attempt < 2) await new Promise(resolve => setTimeout(resolve, 1500));
    }
  }
  throw new Error(`EMSC/USGS request failed after retry: ${lastError?.message || "unknown error"}`);
}
async function getText(url) {
  const response = await fetch(url, { headers: { "User-Agent": "AlertaVrancea/1.0", "Accept": "text/plain" } });
  if (!response.ok) throw new Error(`HTTP ${response.status} for INFP`);
  return response.text();
}
function normalizeGeoJson(data, source) {
  const features = data.features || data.events || [];
  return features.map((f) => {
    const p = f.properties || f;
    const c = f.geometry?.coordinates || [];
    const rawTime = p.time ?? p.Time;
    const time = typeof rawTime === "number" ? rawTime : Date.parse(rawTime || "");
    const lat = Number(c[1] ?? p.Lat), lon = Number(c[0] ?? p.Lon);
    const rawDepth = Number(c[2] ?? p.Depth);
    const depth = Number.isFinite(rawDepth) && rawDepth >= 0 && rawDepth <= 700 ? rawDepth : NaN;
    const place = [p.place, p.flynn_region, p.Flynn_region, p.EventLocationName, p.region, p.region_name, p.location, p.name, p.description]
      .find(value => typeof value === "string" && value.trim() && value.trim().toLowerCase() !== "null")
      || coordinateLabel(lat, lon);
    return { time, mag: Number(p.mag ?? p.Mag), lat, lon, depth, place, source };
  }).filter(valid);
}
function coordinateLabel(lat, lon) {
  if (!Number.isFinite(lat) || !Number.isFinite(lon)) return "Locație necunoscută";
  const ns = lat >= 0 ? "N" : "S", ew = lon >= 0 ? "E" : "W";
  return `Coordonate ${Math.abs(lat).toFixed(3)}°${ns}, ${Math.abs(lon).toFixed(3)}°${ew}`;
}
function valid(e) {
  return Number.isFinite(e.time) && e.time > now - 20 * 60 * 1000 && e.time <= now + 60 * 1000 &&
    Number.isFinite(e.mag) && e.mag >= minMagnitude && Number.isFinite(e.lat) && Number.isFinite(e.lon) && e.lat >= 34 && e.lat <= 72 && e.lon >= -25 && e.lon <= 45;
}
async function collect() {
  const events = [];
  const urls = [
    ["USGS", `https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&starttime=${encodeURIComponent(start)}&minmagnitude=${minMagnitude}&orderby=time&limit=200`],
    ["EMSC", `https://www.seismicportal.eu/fdsnws/event/1/query?format=json&starttime=${encodeURIComponent(start)}&minmag=${minMagnitude}&orderby=time&limit=200`]
  ];
  for (const [source, url] of urls) {
    try { events.push(...normalizeGeoJson(await getJson(url), source)); }
    catch (error) { console.error(`${source} feed failed:`, error.message); }
  }
  try {
    const url = `https://eida-sc3.infp.ro/fdsnws/event/1/query?format=text&starttime=${encodeURIComponent(start)}&minmag=${minMagnitude}&orderby=time&limit=200`;
    const body = await getText(url);
    for (const line of body.split(/\r?\n/)) {
      if (!line || line.startsWith("#")) continue;
      const f = line.split("|");
      if (f.length < 13) continue;
      const lat = Number(f[2]), lon = Number(f[3]), rawDepth = Number(f[4]);
      const depth = Number.isFinite(rawDepth) && rawDepth >= 0 && rawDepth <= 700 ? rawDepth : NaN;
      const e = { time: Date.parse(f[1]), lat, lon, depth,
        mag: Number(f[10]), place: f[12]?.trim() || coordinateLabel(lat, lon), source: "INFP" };
      if (valid(e)) events.push(e);
    }
  } catch (error) { console.error("INFP feed failed:", error.message); }
  return events;
}
function eventKey(e) {
  return `${Math.floor(e.time / 60000)}_${e.mag.toFixed(1)}_${e.lat.toFixed(1)}_${e.lon.toFixed(1)}`;
}
async function sendFcm(e) {
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!raw) throw new Error("Missing GitHub secret FIREBASE_SERVICE_ACCOUNT_JSON");
  const credentials = JSON.parse(raw);
  const auth = new GoogleAuth({ credentials, scopes: ["https://www.googleapis.com/auth/firebase.messaging"] });
  const client = await auth.getClient();
  const token = await client.getAccessToken();
  if (!token.token) throw new Error("Could not obtain Google OAuth access token");
  const mag = e.mag.toFixed(1);
  const depth = Number.isFinite(e.depth) && e.depth >= 0 && e.depth <= 700 ? `${e.depth.toFixed(1)} km` : "necunoscută";
  const body = `${e.place} • Adâncime: ${depth} • Sursă: ${e.source}`;
  const response = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token.token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ message: { topic, data: { title: e.test ? "TEST FIREBASE" : `CUTREMUR M ${mag}`, body: e.test ? "Notificările push AlertaVrancea funcționează." : body, magnitude: mag, test: e.test ? "true" : "false" }, android: { priority: "high" } } })
  });
  const payload = await response.json();
  if (!response.ok) throw new Error(`FCM ${response.status}: ${JSON.stringify(payload)}`);
  console.log(`Push sent: M${mag} ${e.place} (${e.source})`);
}
if (process.env.SEND_TEST_PUSH === "true") {
  await sendFcm({ mag: 0, place: "Test notificare", depth: NaN, source: "Test", test: true });
  process.exit(0);
}
const events = (await collect()).sort((a,b) => a.time - b.time);
console.log(`Feeds produced ${events.length} event(s), threshold M${minMagnitude.toFixed(1)}.`);
for (const event of events) {
  const key = eventKey(event);
  if (seen.has(key)) continue;
  await sendFcm(event);
  seen.add(key);
  state[key] = now;
}
for (const [key, timestamp] of Object.entries(state)) if (timestamp < now - 7 * 24 * 60 * 60 * 1000) delete state[key];
fs.mkdirSync("state", { recursive: true });
fs.writeFileSync(statePath, JSON.stringify(state, null, 2) + "\n");
