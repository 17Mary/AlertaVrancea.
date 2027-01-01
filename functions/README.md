# Backend Firebase AlertaVrancea

Funcția programată verifică la fiecare 5 minute cataloagele INFP, USGS și EMSC și trimite notificări FCM către topicul `alertavrancea`. Pragul serverului este implicit M 4.8 și poate fi schimbat prin variabila de mediu `MIN_MAGNITUDE`.

## Implementare

1. Activează planul Blaze în proiectul Firebase `alertavrancea` (Cloud Functions programate necesită facturare activată; pot exista costuri).
2. Instalează Firebase CLI și autentifică-te cu propriul cont Google:
   `npm install -g firebase-tools`
   `firebase login`
3. Din directorul proiectului:
   `firebase use alertavrancea`
   `cd functions && npm install && cd ..`
4. Publică funcția:
   `firebase deploy --only functions`

Firebase Admin folosește identitatea de serviciu gestionată de Google. Nu adăuga chei private sau fișiere service-account în GitHub și nu le trimite în chat.

## Important
- Aplicația Android trebuie să fie instalată și abonată la topicul FCM `alertavrancea`.
- Acest backend folosește pragul serverului (implicit M 4.8), independent de pragul local configurat în aplicație.
- Firestore păstrează identificatorii alertelor deja trimise pentru a evita notificările repetate.
- O verificare reușită a unei surse este suficientă; erorile celorlalte surse sunt înregistrate în loguri.
