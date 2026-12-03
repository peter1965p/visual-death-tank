# Visual Death Tank

Tankquittungen scannen statt tippen. Die Texterkennung läuft auf dem Handy, ohne Cloud und ohne API-Schlüssel.
Summen je Monat und Jahr.
**Garantie:** Kassenbons scannen und als Bild aufheben, bevor sie verbleichen; Artikel wird vom Bon gelesen, Ablaufdatum, Benachrichtigung 30 Tage vorher und am Ablauftag, Suche, Teilen, Kalender. Private APK (kein Play Store). Datenformat wie Visual Death Route.
**Abgleich** mit dessen PostgreSQL (⚙, nur im Heimnetz, TLS, eigener eingeschränkter Benutzer: `server/handy-zugang.sql`). Bon-Bilder werden nicht abgeglichen.
Updates kommen aus den GitHub-Releases (sonst keine Netzverbindungen); unter ⚙ abschaltbar oder per Hand suchen.

Installieren: APK aus dem neuesten Release herunterladen und öffnen.

Bauen: `./gradlew testDebugUnitTest assembleRelease` (Signierschlüssel: `VDTANK_KEYSTORE_*` in den Gradle-Properties).

Offen: Abgleich mit Visual Death Route / PostgreSQL.
