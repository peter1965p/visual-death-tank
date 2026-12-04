package com.paeffgen.vdtank

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private data class Zeile(val name: String, val preis: String, val kat: String, val garantie: Boolean = false, val monate: Int = 24)
private data class Zettel(val id: String, val datum: String, val laden: String, val zeilen: List<Zeile>, val summe: String,
                          val notiz: String = "", val bilder: List<Uri> = emptyList())

/** Eine Buchung für die Auswertung: Positionen aus Einkäufen und Tankungen. */
private data class Posten(val kat: String, val laden: String, val betrag: Double)

private fun zahl(v: Double) = menge(v)

@Composable
fun HaushaltSeite(buch: Buch) {
    val activity = LocalContext.current as Activity
    val ordner = remember { File(activity.filesDir, "belege").apply { mkdirs() } }
    var liste by remember { mutableStateOf(buch.einkaeufe()) }
    var zettel by remember { mutableStateOf<Zettel?>(null) }
    var monat by remember { mutableStateOf(YearMonth.now()) }
    var wahl by remember { mutableStateOf<String?>(null) }
    var ganzesJahr by remember { mutableStateOf(false) }
    fun melden(t: String) = Toast.makeText(activity, t, Toast.LENGTH_LONG).show()

    /** Alle Seiten nacheinander lesen: lange Bons passen selten auf ein Bild. */
    fun lesen(bilder: List<Uri>) {
        val erkenner = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val texte = mutableListOf<String>()
        fun seite(i: Int) {
            if (i == bilder.size) {
                erkenner.close()
                val text = texte.joinToString("\n")
                val ort = Leser.lesen(text).ort
                val laden = Kategorien.laden(text) ?: Leser.bekannterOrt(ort, buch.einkaeufe().map { it.laden }.distinct())
                val pos = Kategorien.positionen(text, laden, buch.gelernt())
                val datum = Leser.lesen(text).datum?.let(LocalDate::parse) ?: LocalDate.now()
                val hinweise = Kategorien.garantieHinweise(text)
                zettel = Zettel("", datum.format(TAG), laden, pos.map {
                    // beide Schreibweisen kommen aus der Texterkennung und weichen oft leicht ab
                    val monate = hinweise[Leser.bekannterOrt(Kategorien.schluessel(it.name), hinweise.keys.toList())]
                    Zeile(it.name, zahl(it.preis), it.kat, monate != null || Kategorien.garantiefall(it), monate ?: 24)
                },
                    Leser.endbetrag(text)?.let(::zahl) ?: "", bilder = bilder)
                return
            }
            erkenner.process(InputImage.fromFilePath(activity, bilder[i]))
                .addOnSuccessListener { t ->
                    texte.add(bonZeilen(t))
                    seite(i + 1)
                }
                .addOnFailureListener { melden("Seite ${i + 1} nicht gelesen: ${it.message}"); seite(i + 1) }
        }
        seite(0)
    }

    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val bilder = GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pages?.map { it.imageUri } ?: emptyList()
        if (r.resultCode == Activity.RESULT_OK && bilder.isNotEmpty()) lesen(bilder)
    }
    fun scannen() {
        GmsDocumentScanning.getClient(
            GmsDocumentScannerOptions.Builder().setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG).setGalleryImportAllowed(true).setPageLimit(6).build(),
        ).getStartScanIntent(activity)
            .addOnSuccessListener { scanner.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { melden("Scanner nicht verfügbar: ${it.message}") }
    }

    val schluessel = if (ganzesJahr) "${monat.year}-" else monat.toString()
    val imMonat = liste.filter { it.datum.startsWith(schluessel) }
    val posten = imMonat.flatMap { e ->
        e.positionen.map { Posten(it.kat, e.laden, it.preis) } +
            // Was der Bon mehr zeigt als erkannt wurde, bleibt sichtbar
            listOfNotNull((cent(e.summe) - e.positionen.sumOf { cent(it.preis) }).takeIf { e.summe > 0 && it != 0L }?.let { Posten("Nicht zugeordnet", e.laden, it / 100.0) })
    } + remember(schluessel, liste) { buch.tankungen() }.filter { it.datum.startsWith(schluessel) }.map { Posten("Tanken", it.ort, it.betrag) }

    Column(Modifier.fillMaxSize()) {
        Button(onClick = ::scannen, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Einkaufsbon scannen", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        TabRow(selectedTabIndex = if (ganzesJahr) 1 else 0) {
            listOf("Monat", "Jahr").forEachIndexed { i, n -> Tab(ganzesJahr == (i == 1), { ganzesJahr = i == 1; wahl = null }, text = { Text(n) }) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { monat = if (ganzesJahr) monat.minusYears(1) else monat.minusMonths(1); wahl = null }) { Text("‹", color = BLAU, fontSize = 26.sp) }
            Text(if (ganzesJahr) "${monat.year}" else "${monat.month.getDisplayName(TextStyle.FULL, Locale.GERMANY)} ${monat.year}", fontWeight = FontWeight.Bold)
            TextButton(onClick = { monat = if (ganzesJahr) monat.plusYears(1) else monat.plusMonths(1); wahl = null }) { Text("›", color = BLAU, fontSize = 26.sp) }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Karte(ORANGE) {
                    Text("${if (ganzesJahr) "Jahressumme" else "Monatssumme"}: ${geld(posten.sumOf { cent(it.betrag) } / 100.0)}", color = ORANGE, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Wofür (antippen zeigt, wo)", color = GEDIMMT)
                    aufteilen(posten, { it.kat }, { it.betrag }).forEach { (kat, summe) ->
                        Summenzeile(kat, summe, wahl == kat) { wahl = if (wahl == kat) null else kat }
                        if (wahl == kat) aufteilen(posten.filter { it.kat == kat }, { it.laden.ifBlank { "ohne Laden" } }, { it.betrag })
                            .forEach { (l, s) -> Summenzeile("      $l", s, false) {} }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Wo", color = GEDIMMT)
                    aufteilen(posten, { it.laden.ifBlank { "ohne Laden" } }, { it.betrag }).forEach { (l, s) -> Summenzeile(l, s, false) {} }
                }
            }
            if (ganzesJahr) item {
                Karte(BLAU) {
                    Text("Monat für Monat (antippen öffnet den Monat)", color = GEDIMMT)
                    val tanken = buch.tankungen()
                    (1..12).forEach { m ->
                        val ym = YearMonth.of(monat.year, m)
                        val s = imMonat.filter { it.datum.startsWith("$ym") }.sumOf { e -> cent(if (e.summe > 0) e.summe else e.positionen.sumOf { it.preis }) } +
                            tanken.filter { it.datum.startsWith("$ym") }.sumOf { cent(it.betrag) }
                        if (s != 0L) Summenzeile(ym.month.getDisplayName(TextStyle.FULL, Locale.GERMANY), s / 100.0, false) { monat = ym; ganzesJahr = false; wahl = null }
                    }
                }
            }
            if (imMonat.isEmpty()) item { Text(if (ganzesJahr) "In diesem Jahr noch kein Bon." else "In diesem Monat noch kein Bon.", color = GEDIMMT) }
            items(imMonat, key = { it.id }) { e ->
                Karte(RAND, Modifier.clickable {
                    zettel = Zettel(e.id, LocalDate.parse(e.datum).format(TAG), e.laden, e.positionen.map { Zeile(it.name, zahl(it.preis), it.kat) },
                        if (e.summe > 0) zahl(e.summe) else "", e.notiz)
                }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(e.laden.ifBlank { "Einkauf" }, fontWeight = FontWeight.Bold)
                        Text(geld(if (e.summe > 0) e.summe else e.positionen.sumOf { cent(it.preis) } / 100.0), color = ORANGE, fontWeight = FontWeight.Bold)
                    }
                    Text("${LocalDate.parse(e.datum).format(TAG)} · ${e.positionen.size} Positionen", color = GEDIMMT)
                }
            }
        }
    }

    zettel?.let { z ->
        ZettelFenster(z, aendern = { zettel = it }, zu = { zettel = null }, loeschen = {
            buch.loeschen(z.id)
            ordner.listFiles { f -> f.name.startsWith("${z.id}_") }?.forEach { it.delete() }
            liste = buch.einkaeufe(); zettel = null
        }) {
            val datum = runCatching { LocalDate.parse(z.datum.trim(), TAG) }.getOrNull()
            val pos = z.zeilen.filter { it.name.isNotBlank() }.map { it to kommazahl(it.preis) }
            val summe = kommazahl(z.summe) ?: 0.0
            if (datum == null || pos.any { it.second == null } || (pos.isEmpty() && summe <= 0)) melden("Datum (TT.MM.JJJJ) und für jede Zeile ein Preis werden gebraucht.")
            else {
                val id = buch.setzen(Einkauf(z.id, datum.toString(), z.laden.trim(), pos.map { (l, p) -> Position(l.name.trim(), p!!, l.kat) }, summe, z.notiz))
                fun ablegen(name: String) = runCatching {
                    z.bilder.forEachIndexed { i, u ->
                        activity.contentResolver.openInputStream(u)!!.use { rein -> File(ordner, "${name}_$i.jpg").outputStream().use { rein.copyTo(it) } }
                    }
                }.isSuccess
                var ok = ablegen(id)
                pos.filter { it.first.garantie }.forEach { (l, p) ->
                    val g = buch.setzen(Garantie("", l.name.trim(), z.laden.trim(), datum.toString(), p!!, l.monate, "aus dem Einkaufsbon"))
                    ok = ablegen(g) && ok
                }
                if (!ok) melden("Achtung: das Bild wurde nicht gespeichert. Bon bitte noch einmal scannen!")
                monat = YearMonth.from(datum); liste = buch.einkaeufe(); zettel = null
            }
        }
    }
}

@Composable
private fun Summenzeile(name: String, summe: Double, an: Boolean, tippen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = tippen).padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, color = if (an) BLAU else Color.Unspecified, fontWeight = if (an) FontWeight.Bold else FontWeight.Normal)
        Text(geld(summe))
    }
}

@Composable
private fun ZettelFenster(z: Zettel, aendern: (Zettel) -> Unit, zu: () -> Unit, loeschen: () -> Unit, speichern: () -> Unit) {
    var sicher by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = zu, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 12.dp)) {
                val erkannt = z.zeilen.sumOf { cent(kommazahl(it.preis) ?: 0.0) }
                val soll = kommazahl(z.summe)?.let(::cent)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        @Composable
                        fun feld(name: String, wert: String, neu: (String) -> Zettel) =
                            OutlinedTextField(wert, { aendern(neu(it)) }, label = { Text(name) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        feld("Laden", z.laden) { z.copy(laden = it) }
                        feld("Gekauft am", z.datum) { z.copy(datum = it) }
                        feld("Bezahlt laut Bon (€)", z.summe) { z.copy(summe = it) }
                        Text(
                            "Positionen zusammen: ${geld(erkannt / 100.0)}" + when {
                                soll == null -> ""
                                soll == erkannt -> " ✓ passt"
                                else -> " · Unterschied ${geld((soll - erkannt) / 100.0)}"
                            }, color = if (soll == erkannt) BLAU else ORANGE,
                        )
                    }
                    itemsIndexed(z.zeilen) { i, l ->
                        fun neu(n: Zeile) = aendern(z.copy(zeilen = z.zeilen.toMutableList().also { it[i] = n }))
                        var offen by remember { mutableStateOf(false) }
                        Karte(RAND) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(l.name, { neu(l.copy(name = it)) }, label = { Text("Artikel") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(l.preis, { neu(l.copy(preis = it)) }, label = { Text("€") }, singleLine = true, modifier = Modifier.width(96.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box {
                                    TextButton(onClick = { offen = true }) { Text("${l.kat} ▾", color = BLAU) }
                                    DropdownMenu(offen, { offen = false }) {
                                        Kategorien.ALLE.forEach { k -> DropdownMenuItem(text = { Text(k) }, onClick = { offen = false; neu(l.copy(kat = k)) }) }
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { aendern(z.copy(zeilen = z.zeilen.filterIndexed { n, _ -> n != i })) }) { Text("✕", color = GEDIMMT) }
                            }
                            if (z.id.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(l.garantie, { neu(l.copy(garantie = it)) })
                                Text("Garantiefall merken (${l.monate} Monate)", color = if (l.garantie) ORANGE else GEDIMMT)
                            }
                        }
                    }
                    item {
                        TextButton(onClick = { aendern(z.copy(zeilen = z.zeilen + Zeile("", "", "Sonstiges"))) }) { Text("+ Zeile", color = BLAU) }
                        if (z.id.isNotEmpty()) TextButton(onClick = { if (sicher) loeschen() else sicher = true }) {
                            Text(if (sicher) "Wirklich löschen? Noch einmal tippen" else "Einkauf löschen", color = Color(0xFFF0716F))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = zu) { Text("Abbrechen") }
                    Button(onClick = speichern) { Text("Speichern") }
                }
            }
        }
    }
}
