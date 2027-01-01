# AlertaVrancea

Aplicație Android experimentală pentru monitorizarea evenimentelor seismice din zona Vrancea și notificarea evenimentelor cu magnitudine de cel puțin **4,8** în raza de **250 km** în jurul coordonatelor de referință Vrancea (45,7° N, 26,6° E). Raza include București și Adunații-Copăceni.

## Surse de date
- **INFP** – catalogul FDSN al Institutului Național pentru Fizica Pământului.
- **USGS** – serviciul FDSN Earthquake Catalog, format GeoJSON.
- **EMSC** – serviciul FDSN SeismicPortal, format GeoJSON.

Aplicația interoghează cele trei surse prin Android WorkManager, cu un interval periodic minim de 15 minute impus de Android. Dacă o sursă nu răspunde, verificarea continuă cu celelalte surse disponibile; dacă toate eșuează, lucrarea este reîncercată.

## Notificări
- Notificare locală cu sunet și vibrație pentru evenimentele detectate.
- Integrare client Firebase Cloud Messaging (FCM) pentru recepția mesajelor push.
- Trimiterea efectivă a mesajelor FCM necesită un serviciu backend configurat cu Firebase Admin SDK sau o funcție Cloud Functions; cheia de server nu trebuie introdusă în aplicația Android.

## Limitări importante
Aplicația nu este un sistem oficial de avertizare timpurie și nu poate garanta notificarea înainte de producerea sau resimțirea mișcării seismice. Actualizarea cataloagelor, conexiunea la internet, restricțiile de baterie și programarea Android pot întârzia notificările. Pragul și raza sunt fixe în această versiune.
