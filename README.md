# Visual Death Tank

<img src="docs/screenshots/tanken.png" width="320" alt="Visual Death Tank: Reiter Tanken">
<img src="docs/screenshots/haushalt.png" width="320" alt="Visual Death Tank: Reiter Haushalt">

Tankquittungen scannen statt tippen. Die Texterkennung läuft auf dem Handy, ohne Cloud und ohne API-Schlüssel.
Summen je Monat und Jahr.
**Garantie:** Kassenbons scannen und als Bild aufheben, bevor sie verbleichen; Artikel wird vom Bon gelesen, Ablaufdatum, Benachrichtigung 30 Tage vorher und am Ablauftag, Suche, Teilen, Kalender. Private APK (kein Play Store). Datenformat wie Visual Death Route.
**Abgleich** mit dessen PostgreSQL (⚙, nur im Heimnetz, TLS, eigener eingeschränkter Benutzer: `server/handy-zugang.sql`). Bon-Bilder werden nicht abgeglichen.
Updates kommen aus den GitHub-Releases (sonst keine Netzverbindungen); unter ⚙ abschaltbar oder per Hand suchen.

Installieren: APK aus dem neuesten Release herunterladen und öffnen.

Bauen: `./gradlew testDebugUnitTest assembleRelease` (Signierschlüssel: `VDTANK_KEYSTORE_*` in den Gradle-Properties).

Offen: Abgleich mit Visual Death Route / PostgreSQL.

## Haushaltsbuch (ab 0.7)

- Reiter „Haushalt“: ganzen Einkaufsbon scannen (bis 6 Seiten), jede Position bekommt eine Kategorie, Korrekturen merkt sich die App
- Monats- und Jahressumme, gegliedert nach wofür und wo; Tankungen zählen mit
- Garantiefälle landen samt Bonfoto im Reiter „Garantie“
- Belegfotos werden mit dem Abgleich auf die eigene PostgreSQL gesichert (einmal `server/haushalt.sql` einspielen)
- Am Rechner: Visual Death Haushalt

