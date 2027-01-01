# AlertaVrancea

Aplicație Android experimentală pentru notificarea evenimentelor seismice publicate de USGS în zona Vrancea și în aria extinsă care include București și Adunații-Copăceni.

- Prag de alertă: magnitudine 4,5 sau mai mare.
- Zonă urmărită: rază de 10000 km în jurul coordonatelor Vrancea.
- Alerte prin notificare, sunet și vibrație.
- Include buton pentru testarea alarmei.

**Limitare importantă:** aplicația verifică periodic un flux public de date. Android WorkManager rulează verificările periodice în condițiile stabilite de sistem, cu un interval minim de 15 minute; conexiunea, economisirea bateriei și publicarea datelor pot întârzia notificarea. Aplicația nu este un sistem de avertizare timpurie și nu poate garanta notificarea înainte de producerea sau resimțirea mișcării seismice.
