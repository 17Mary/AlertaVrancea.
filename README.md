# AlertaVrancea

Aplicație Android experimentală pentru monitorizarea evenimentelor seismice din România și Europa, cu prag de magnitudine configurabil. Nu există o limită circulară de 250 km în jurul Vrancei.

## Surse de date
- **INFP** – catalogul FDSN al Institutului Național pentru Fizica Pământului.
- **USGS** – catalog global FDSN, folosit pentru zona României și aria europeană.
- **EMSC** – catalog FDSN SeismicPortal, folosit pentru zona României și aria europeană.

Aplicația interoghează sursele prin Android WorkManager, cu un interval periodic minim de 15 minute impus de Android. Monitorizarea folosește zone geografice distincte pentru România și Europa. Dacă o sursă nu răspunde, verificarea continuă cu celelalte surse disponibile; dacă toate eșuează, lucrarea este reîncercată.

## Notificări
- Notificări locale cu sunet și vibrație pentru evenimentele detectate care ating pragul configurat.
- Integrare client **Firebase Cloud Messaging (FCM)** pentru recepția mesajelor push și abonarea la topicul `alertavrancea`.
- Configurația Firebase Android se află în `app/google-services.json` și trebuie să corespundă pachetului `ro.cutremur.alerta`.
- Trimiterea efectivă a mesajelor FCM necesită un backend securizat configurat cu Firebase Admin SDK sau Cloud Functions. Cheile de server nu trebuie introduse în aplicația Android.

## Compilare
Workflow-urile GitHub Actions pot genera un APK debug prin `gradle assembleDebug`. APK-ul debug este destinat testării și nu este un pachet semnat pentru distribuție în Google Play.

## Limitări importante
Aplicația nu este un sistem oficial de avertizare timpurie și nu poate garanta notificarea înainte de producerea sau resimțirea mișcării seismice. Actualizarea cataloagelor, conexiunea la internet, restricțiile de baterie și programarea Android pot întârzia notificările. Acoperirea depinde de aria interogată și de datele publicate de fiecare catalog.
