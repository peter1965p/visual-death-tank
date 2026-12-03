package com.paeffgen.vdtank

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val NEU = Color(0xFF39FF14)
internal val ORANGE = Color(0xFFF5A623)
internal val BLAU = Color(0xFF5AA0E6)
private val GRUND = Color(0xFF1A1C22)
internal val KARTE = Color(0xFF252833)
internal val RAND = Color(0xFF383B47)
internal val GEDIMMT = Color(0xFF9A9EAB)
private val DE = Locale.GERMANY
internal val TAG = DateTimeFormatter.ofPattern("dd.MM.yyyy")

internal fun geld(v: Double) = String.format(DE, "%,.2f €", v)
internal fun menge(v: Double) = String.format(DE, "%.2f", v)
internal fun kommazahl(s: String) = s.trim().replace(',', '.').toDoubleOrNull()

/** Eintrag im Formular, noch als Text. */
private data class Entwurf(val id: String, val datum: String, val liter: String, val preis: String, val betrag: String,
                           val km: String, val ort: String, val sorte: String, val hinweis: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val buch = Buch(this)
        Erinnerung.planen(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = ORANGE, onPrimary = GRUND, secondary = BLAU, background = GRUND,
                surface = GRUND, surfaceContainerHigh = KARTE, outline = RAND)) {
                Surface(Modifier.fillMaxSize()) { App(buch) }
            }
        }
    }
}

@Composable
private fun App(buch: Buch) {
    val activity = LocalContext.current as Activity
    var liste by remember { mutableStateOf(buch.tankungen()) }
    var entwurf by remember { mutableStateOf<Entwurf?>(null) }
    var reiter by rememberSaveable { mutableIntStateOf(0) }
    var bereich by rememberSaveable { mutableIntStateOf(0) }
    fun melden(t: String) = Toast.makeText(activity, t, Toast.LENGTH_LONG).show()
    var neu by remember { mutableStateOf<Neu?>(null) }
    var laedt by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (Update.automatisch(activity)) neu = withContext(Dispatchers.IO) { runCatching { Update.suchen(Update.version(activity)) }.getOrNull() }
    }
    var einstellungen by remember { mutableStateOf(false) }
    var abgleichStand by remember { mutableStateOf("") }
    var nochmal by remember { mutableIntStateOf(0) }
    val heimnetz = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { erlaubt ->
        if (erlaubt) nochmal++ else abgleichStand = "Ohne „Geräte in der Nähe / lokales Netzwerk“ ist die Datenbank nicht erreichbar."
    }
    fun abgleichen() {
        val z = Tresor.holen(activity) ?: return
        val recht = "android.permission.ACCESS_LOCAL_NETWORK"
        if (Build.VERSION.SDK_INT >= 37 && activity.checkSelfPermission(recht) != PackageManager.PERMISSION_GRANTED) {
            heimnetz.launch(recht)
            return
        }
        val kopie = buch.stand()
        abgleichStand = "Abgleich läuft …"
        val ordner = java.io.File(activity.filesDir, "belege").apply { mkdirs() }
        thread {
            val erg = runCatching { Abgleich.fern(kopie, z) }
            // Fotos erst nach den Einträgen: nach einem Handywechsel kennt das Buch sie erst dann
            val gueltig = java.util.concurrent.FutureTask {
                erg.getOrNull()?.let { buch.uebernehmen(it) to buch.mitFotos() }
            }
            activity.runOnUiThread(gueltig)
            val uebernommen = gueltig.get()
            val fotos = uebernommen?.let { (_, ids) -> runCatching { Abgleich.fotos(ordner, ids, z) } }
            activity.runOnUiThread {
                erg.onSuccess {
                    val n = uebernommen!!.first
                    liste = buch.tankungen()
                    abgleichStand = "Abgeglichen · $n neu vom Server" + (fotos?.fold(
                        { (hoch, runter) -> " · Fotos: $hoch gesichert, $runter geholt" },
                        { f -> android.util.Log.w("vdtank", "Fotos: ${Abgleich.grund(f)}"); " · Fotos NICHT gesichert: ${Abgleich.grund(f)}" },
                    ) ?: "")
                }.onFailure {
                    android.util.Log.w("vdtank", "Abgleich: ${Abgleich.grund(it)}")
                    abgleichStand = "Nicht abgeglichen: ${Abgleich.grund(it)}"
                }
            }
        }
    }
    // Beim Start still versuchen; unterwegs schlägt das einfach fehl und alles bleibt auf dem Handy
    LaunchedEffect(nochmal) { abgleichen() }
    if (einstellungen) Einstellungen(zu = { einstellungen = false }, gefunden = { neu = it }, abgleichStand, ::abgleichen)
    fun leer(hinweis: String = "") = Entwurf("", LocalDate.now().format(TAG), "", "", "", "", "", "Super E5", hinweis)

    fun erkennen(bild: Uri) {
        val erkenner = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        erkenner.process(InputImage.fromFilePath(activity, bild))
            .addOnSuccessListener { r ->
                val q = Leser.lesen(r.text)
                entwurf = Entwurf("", (q.datum?.let(LocalDate::parse) ?: LocalDate.now()).format(TAG),
                    q.liter?.let(::menge) ?: "", q.preis?.let { String.format(DE, "%.3f", it) } ?: "", q.betrag?.let(::menge) ?: "",
                    "", Leser.bekannterOrt(q.ort, buch.tankungen().map { it.ort }.distinct()), q.sorte.ifEmpty { "Super E5" },
                    if (q.geprueft) "✓ Liter × Preis passt zum Betrag" + (if (q.datum == null) " · Datum bitte prüfen" else "")
                    else "Bitte prüfen: nicht alles sicher gelesen")
            }
            .addOnFailureListener { entwurf = leer("Text nicht erkannt: ${it.message}") }
            .addOnCompleteListener { erkenner.close() }
    }

    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val seite = GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pages?.firstOrNull()
        if (r.resultCode == Activity.RESULT_OK && seite != null) erkennen(seite.imageUri)
    }
    fun scannen() {
        GmsDocumentScanning.getClient(
            GmsDocumentScannerOptions.Builder().setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG).setGalleryImportAllowed(true).setPageLimit(1).build(),
        ).getStartScanIntent(activity)
            .addOnSuccessListener { scanner.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { melden("Scanner nicht verfügbar: ${it.message}") }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Visual Death ", color = BLAU, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Tank", color = ORANGE, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { einstellungen = true }) { Text("⚙", color = BLAU, fontSize = 24.sp) }
        }
        neu?.let { n ->
            Spacer(Modifier.height(8.dp))
            Karte(NEU, Modifier.clickable(enabled = !laedt) {
                laedt = true
                thread {
                    val erg = runCatching { Update.laden(activity, n) }
                    activity.runOnUiThread {
                        laedt = false
                        erg.onSuccess { Update.installieren(activity, it) }.onFailure { melden("Update nicht geladen: ${it.message}") }
                    }
                }
            }) { Text(if (laedt) "Wird geladen …" else "NEU: Version ${n.version} · antippen zum Installieren", color = NEU, fontWeight = FontWeight.Bold) }
        }
        TabRow(selectedTabIndex = bereich, containerColor = GRUND) {
            listOf("Tanken", "Haushalt", "Garantie").forEachIndexed { i, n -> Tab(bereich == i, { bereich = i }, text = { Text(n, fontWeight = FontWeight.Bold) }) }
        }
        Spacer(Modifier.height(10.dp))
        if (bereich == 1) {
            HaushaltSeite(buch)
            return@Column
        }
        if (bereich == 2) {
            GarantieSeite(buch)
            return@Column
        }
        val heute = LocalDate.now()
        val monat = summe(liste.filter { it.datum.startsWith("%04d-%02d".format(heute.year, heute.monthValue)) })
        val jahr = summe(liste.filter { it.datum.startsWith("${heute.year}-") })
        Karte(ORANGE) {
            Text("${heute.month.getDisplayName(TextStyle.FULL, DE)}: ${geld(monat.betrag)}", color = ORANGE, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("${heute.year}: ${geld(jahr.betrag)}", color = ORANGE, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("${jahr.anzahl}× getankt · ${menge(jahr.liter)} l in diesem Jahr", color = GEDIMMT)
        }
        Spacer(Modifier.height(10.dp))
        Button(onClick = ::scannen, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Quittung scannen", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = { entwurf = leer() }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("von Hand eintragen", color = BLAU) }
        TabRow(selectedTabIndex = reiter, containerColor = GRUND) {
            listOf("Quittungen", "Kosten").forEachIndexed { i, n -> Tab(reiter == i, { reiter = i }, text = { Text(n) }) }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (reiter == 0) {
                if (liste.isEmpty()) item { Text("Noch keine Quittung. Oben auf „Quittung scannen“ tippen.", color = GEDIMMT) }
                items(liste, key = { it.id }) { t ->
                    Karte(RAND, Modifier.clickable {
                        entwurf = Entwurf(t.id, LocalDate.parse(t.datum).format(TAG), menge(t.liter), String.format(DE, "%.3f", t.preis),
                            menge(t.betrag), if (t.km > 0) String.format(DE, "%.0f", t.km) else "", t.ort, t.sorte, "")
                    }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(LocalDate.parse(t.datum).format(TAG), fontWeight = FontWeight.Bold)
                            Text(geld(t.betrag), color = ORANGE, fontWeight = FontWeight.Bold)
                        }
                        Text("${menge(t.liter)} l · ${t.sorte} · ${t.ort}", color = GEDIMMT)
                    }
                }
            } else {
                liste.groupBy { it.datum.take(4) }.toSortedMap(reverseOrder()).forEach { (j, imJahr) ->
                    item(key = j) {
                        Karte(BLAU) {
                            Zeile(j, summe(imJahr), true)
                            imJahr.groupBy { it.datum.substring(5, 7).toInt() }.toSortedMap().forEach { (m, imMonat) ->
                                Zeile(Month.of(m).getDisplayName(TextStyle.FULL, DE), summe(imMonat), false)
                            }
                        }
                    }
                }
            }
        }
    }

    entwurf?.let { e ->
        Formular(e, aendern = { entwurf = it }, abbrechen = { entwurf = null }, loeschen = {
            buch.loeschen(e.id); liste = buch.tankungen(); entwurf = null
        }, speichern = {
            val datum = runCatching { LocalDate.parse(e.datum.trim(), TAG) }.getOrNull()
            val liter = kommazahl(e.liter)
            val betrag = kommazahl(e.betrag)
            if (datum == null || liter == null || liter <= 0 || betrag == null || betrag <= 0) melden("Datum (TT.MM.JJJJ), Liter und Betrag werden gebraucht.")
            else {
                buch.setzen(Tankung(e.id, datum.toString(), liter, kommazahl(e.km) ?: 0.0, kommazahl(e.preis) ?: (betrag / liter), betrag, e.ort.trim(), e.sorte))
                liste = buch.tankungen(); entwurf = null
            }
        })
    }
}

@Composable
internal fun Karte(rand: Color, modifier: Modifier = Modifier, inhalt: @Composable ColumnScope.() -> Unit) {
    Surface(color = KARTE, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, rand), modifier = Modifier.fillMaxWidth()) {
        Column(modifier.fillMaxWidth().padding(14.dp), content = inhalt)
    }
}

@Composable
private fun Zeile(name: String, s: Summe, kopf: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, color = if (kopf) BLAU else Color.Unspecified, fontWeight = if (kopf) FontWeight.Bold else FontWeight.Normal)
        Text("${s.anzahl}× · ${menge(s.liter)} l · ${geld(s.betrag)}", fontWeight = if (kopf) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun Formular(e: Entwurf, aendern: (Entwurf) -> Unit, abbrechen: () -> Unit, loeschen: () -> Unit, speichern: () -> Unit) {
    @Composable
    fun feld(name: String, wert: String, zahl: Boolean, neu: (String) -> Entwurf) = OutlinedTextField(
        wert, { aendern(neu(it)) }, label = { Text(name) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = if (zahl) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
    )
    AlertDialog(
        onDismissRequest = abbrechen,
        title = { Text(if (e.id.isEmpty()) "Neue Tankung" else "Tankung ändern") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.hinweis.isNotEmpty()) Text(e.hinweis, color = if (e.hinweis.startsWith("✓")) BLAU else ORANGE)
                feld("Datum", e.datum, false) { e.copy(datum = it) }
                feld("Liter", e.liter, true) { e.copy(liter = it) }
                feld("Preis je Liter", e.preis, true) { e.copy(preis = it) }
                feld("Bezahlt (€)", e.betrag, true) { e.copy(betrag = it) }
                feld("Sorte", e.sorte, false) { e.copy(sorte = it) }
                feld("Tankstelle / Ort", e.ort, false) { e.copy(ort = it) }
                feld("km seit letztem Voll (freiwillig)", e.km, true) { e.copy(km = it) }
                if (e.id.isNotEmpty()) TextButton(onClick = loeschen) { Text("Löschen", color = Color(0xFFF0716F)) }
            }
        },
        confirmButton = { Button(onClick = speichern) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = abbrechen) { Text("Abbrechen") } },
    )
}

@Composable
private fun Einstellungen(zu: () -> Unit, gefunden: (Neu?) -> Unit, abgleichStand: String, abgleichen: () -> Unit) {
    val activity = LocalContext.current as Activity
    var auto by remember { mutableStateOf(Update.automatisch(activity)) }
    var stand by remember { mutableStateOf("") }
    val alt = remember { Tresor.holen(activity) }
    var host by remember { mutableStateOf(alt?.host ?: "") }
    var port by remember { mutableStateOf((alt?.port ?: 5432).toString()) }
    var db by remember { mutableStateOf(alt?.datenbank ?: "deathroute") }
    var user by remember { mutableStateOf(alt?.benutzer ?: "vdtank") }
    var passwort by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = zu,
        title = { Text("Einstellungen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Installierte Version: ${Update.version(activity)}", color = GEDIMMT)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Automatisch nach Updates suchen", fontWeight = FontWeight.Bold)
                        Text("Beim Start und im Hintergrund, mit Meldung. Installiert wird erst, wenn du antippst.", color = GEDIMMT)
                    }
                    Switch(auto, { auto = it; Update.einstellungen(activity).edit().putBoolean("update_auto", it).apply() })
                }
                Button(onClick = {
                    stand = "Suche …"
                    thread {
                        val erg = runCatching { Update.suchen(Update.version(activity)) }
                        activity.runOnUiThread {
                            erg.onSuccess { n ->
                                gefunden(n)
                                stand = if (n == null) "Du hast die neueste Version." else "Version ${n.version} ist da: Fenster schließen, NEU-Karte antippen."
                            }.onFailure { stand = "Suche fehlgeschlagen: ${it.message}" }
                        }
                    }
                }) { Text("Jetzt suchen") }
                if (stand.isNotEmpty()) Text(stand, color = BLAU)
                if (!activity.packageManager.canRequestPackageInstalls()) {
                    TextButton(onClick = {
                        activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
                    }) { Text("Installieren von Updates erlauben", color = ORANGE) }
                }
                HorizontalDivider()
                Text("Datenbank (PostgreSQL im Heimnetz)", color = BLAU, fontWeight = FontWeight.Bold)
                OutlinedTextField(host, { host = it }, label = { Text("Server-Adresse") }, singleLine = true)
                OutlinedTextField(port, { port = it }, label = { Text("Port") }, singleLine = true)
                OutlinedTextField(db, { db = it }, label = { Text("Datenbank") }, singleLine = true)
                OutlinedTextField(user, { user = it }, label = { Text("Benutzer") }, singleLine = true)
                OutlinedTextField(passwort, { passwort = it }, singleLine = true,
                    label = { Text(if (alt == null) "Passwort" else "Passwort (leer = unverändert)") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Button(onClick = {
                    val pw = passwort.ifEmpty { Tresor.holen(activity)?.passwort ?: "" }
                    if (host.isBlank() || pw.isEmpty()) stand = "Server-Adresse und Passwort fehlen."
                    else {
                        Tresor.speichern(activity, Zugang(host.trim(), port.trim().toIntOrNull() ?: 5432, db.trim(), user.trim(), pw))
                        passwort = ""
                        abgleichen()
                    }
                }) { Text("Speichern und abgleichen") }
                if (abgleichStand.isNotEmpty()) Text(abgleichStand, color = ORANGE)
            }
        },
        confirmButton = { TextButton(onClick = zu) { Text("Fertig") } },
    )
}
