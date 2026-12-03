package com.paeffgen.vdtank

import android.Manifest
import android.app.Activity
import android.os.Build
import android.content.ClipData
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Formular noch als Text. bilder = frisch gescannte Seiten, die erst beim Speichern übernommen werden. */
private data class Bon(val id: String, val artikel: String, val laden: String, val datum: String, val preis: String,
                       val monate: String, val notiz: String, val bilder: List<Uri> = emptyList(), val hinweis: String = "",
                       val vorschlaege: List<Artikel> = emptyList())

private fun seiten(ordner: File, id: String) = ordner.listFiles { f -> f.name.startsWith("${id}_") }?.sortedBy { it.name } ?: emptyList()

@Composable
fun GarantieSeite(buch: Buch) {
    val activity = LocalContext.current as Activity
    val ordner = remember { File(activity.filesDir, "belege").apply { mkdirs() } }
    var liste by remember { mutableStateOf(buch.garantien()) }
    var bon by remember { mutableStateOf<Bon?>(null) }
    var suche by remember { mutableStateOf("") }
    var loeschen by remember { mutableStateOf<String?>(null) }
    fun melden(t: String) = Toast.makeText(activity, t, Toast.LENGTH_LONG).show()
    fun leer(bilder: List<Uri> = emptyList()) = Bon("", "", "", LocalDate.now().format(TAG), "", "24", "", bilder)

    val erlauben = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) erlauben.launch(Manifest.permission.POST_NOTIFICATIONS) }

    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val bilder = GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pages?.map { it.imageUri } ?: emptyList()
        if (r.resultCode == Activity.RESULT_OK && bilder.isNotEmpty()) {
            val erkenner = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            erkenner.process(InputImage.fromFilePath(activity, bilder.first()))
                .addOnSuccessListener { t ->
                    val text = BonLeser.zeilen(t.textBlocks.flatMap { it.lines }.mapNotNull { z ->
                        z.boundingBox?.let { r -> Stueck(z.text, r.top, r.bottom, r.left) }
                    })
                    val q = Leser.lesen(text)
                    val gefunden = BonLeser.artikel(text).take(6)
                    bon = leer(bilder).copy(laden = Leser.bekannterOrt(q.ort, buch.garantien().map { it.laden }.distinct()),
                        datum = (q.datum?.let(LocalDate::parse) ?: LocalDate.now()).format(TAG),
                        preis = (gefunden.firstOrNull()?.preis ?: Leser.endbetrag(text))?.let(::menge) ?: "",
                        artikel = gefunden.firstOrNull()?.name ?: "", vorschlaege = gefunden,
                        hinweis = if (q.datum == null) "Kaufdatum nicht erkannt, bitte prüfen" else if (gefunden.isEmpty()) "Artikel nicht erkannt, bitte eintragen" else "Artikel erkannt, bitte kurz prüfen")
                }
                .addOnFailureListener { bon = leer(bilder) }
                .addOnCompleteListener { erkenner.close() }
        }
    }
    fun scannen() {
        GmsDocumentScanning.getClient(
            GmsDocumentScannerOptions.Builder().setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG).setGalleryImportAllowed(true).setPageLimit(4).build(),
        ).getStartScanIntent(activity)
            .addOnSuccessListener { scanner.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { melden("Scanner nicht verfügbar: ${it.message}") }
    }

    Column(Modifier.fillMaxSize()) {
        Button(onClick = ::scannen, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Kassenbon scannen", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(suche, { suche = it }, label = { Text("Artikel oder Laden suchen") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val heute = LocalDate.now()
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (liste.isEmpty()) item { Text("Noch kein Bon. Scannen, Artikel eintragen, fertig.", color = GEDIMMT) }
            items(liste.filter { "${it.artikel} ${it.laden}".contains(suche.trim(), true) }.sortedBy { it.ende() }, key = { it.id }) { g ->
                val tage = g.ende().toEpochDay() - heute.toEpochDay()
                val farbe = if (tage < 0) GEDIMMT else if (tage <= 60) ORANGE else BLAU
                Karte(if (tage in 0..60) ORANGE else RAND, Modifier.clickable {
                    bon = Bon(g.id, g.artikel, g.laden, LocalDate.parse(g.datum).format(TAG), if (g.preis > 0) menge(g.preis) else "",
                        g.monate.toString(), g.notiz)
                }) {
                    Text(g.artikel, fontWeight = FontWeight.Bold)
                    Text("${g.laden} · gekauft ${LocalDate.parse(g.datum).format(TAG)}" + if (g.preis > 0) " · ${geld(g.preis)}" else "", color = GEDIMMT)
                    Text(if (tage < 0) "abgelaufen am ${g.ende().format(TAG)}" else "bis ${g.ende().format(TAG)} · noch $tage Tage", color = farbe)
                }
            }
        }
        Row {
            TextButton(onClick = { bon = leer() }) { Text("ohne Bon eintragen", color = BLAU) }
            TextButton(onClick = {
                if (!Erinnerung.melden(activity, 1, "DingDong", "So meldet sich eine ablaufende Garantie.")) melden("Bitte Benachrichtigungen für VD Tank erlauben.")
            }) { Text("DingDong testen", color = ORANGE) }
        }
    }

    bon?.let { b ->
        val gespeichert = if (b.id.isEmpty()) emptyList() else seiten(ordner, b.id)
        fun uris() = ArrayList(gespeichert.map { FileProvider.getUriForFile(activity, "${activity.packageName}.dateien", it) })
        AlertDialog(
            onDismissRequest = { bon = null },
            title = { Text(if (b.id.isEmpty()) "Neuer Beleg" else "Beleg") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (b.hinweis.isNotEmpty()) Text(b.hinweis, color = ORANGE)
                    @Composable
                    fun feld(name: String, wert: String, neu: (String) -> Bon) =
                        OutlinedTextField(wert, { bon = neu(it) }, label = { Text(name) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    feld("Artikel", b.artikel) { b.copy(artikel = it) }
                    if (b.vorschlaege.size > 1) {
                        Text("Anderer Artikel? Antippen:", color = GEDIMMT)
                        b.vorschlaege.forEach { a ->
                            SuggestionChip(onClick = { bon = b.copy(artikel = a.name, preis = menge(a.preis)) }, label = { Text("${a.name} · ${geld(a.preis)}") })
                        }
                    }
                    feld("Laden", b.laden) { b.copy(laden = it) }
                    feld("Gekauft am", b.datum) { b.copy(datum = it) }
                    feld("Preis (€)", b.preis) { b.copy(preis = it) }
                    feld("Garantie in Monaten", b.monate) { b.copy(monate = it) }
                    feld("Notiz (z. B. Seriennummer)", b.notiz) { b.copy(notiz = it) }
                    (gespeichert.map { Uri.fromFile(it) } + b.bilder).forEach { Beleg(it) }
                    if (gespeichert.isNotEmpty()) {
                        TextButton(onClick = {
                            val u = uris()
                            val senden = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg")
                                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            senden.clipData = ClipData.newRawUri("Beleg", u.first()).apply { u.drop(1).forEach { addItem(ClipData.Item(it)) } }
                            activity.startActivity(Intent.createChooser(senden, "Beleg teilen"))
                        }) { Text("Beleg teilen / sichern", color = BLAU) }
                    }
                    if (b.id.isNotEmpty()) {
                        TextButton(onClick = {
                            liste.firstOrNull { it.id == b.id }?.let { g ->
                                val start = g.ende().minusDays(30).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
                                val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                                    .putExtra(CalendarContract.Events.TITLE, "Garantie läuft bald ab: ${g.artikel}")
                                    .putExtra(CalendarContract.Events.DESCRIPTION, "Ende: ${g.ende().format(TAG)} · ${g.laden}")
                                    .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 86_400_000)
                                runCatching { activity.startActivity(intent) }.onFailure { melden("Keine Kalender-App gefunden") }
                            }
                        }) { Text("Erinnerung in den Kalender (30 Tage vorher)", color = BLAU) }
                        TextButton(onClick = { loeschen = b.id }) { Text("Löschen", color = Color(0xFFF0716F)) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val datum = runCatching { LocalDate.parse(b.datum.trim(), TAG) }.getOrNull()
                    val monate = b.monate.trim().toIntOrNull()
                    if (b.artikel.isBlank() || datum == null || monate == null || monate !in 1..600) melden("Artikel, Datum (TT.MM.JJJJ) und Monate werden gebraucht.")
                    else {
                        val id = buch.setzen(Garantie(b.id, b.artikel.trim(), b.laden.trim(), datum.toString(), kommazahl(b.preis) ?: 0.0, monate, b.notiz.trim()))
                        val ok = runCatching {
                            b.bilder.forEachIndexed { i, u ->
                                activity.contentResolver.openInputStream(u)!!.use { rein -> File(ordner, "${id}_$i.jpg").outputStream().use { rein.copyTo(it) } }
                            }
                        }.isSuccess
                        if (!ok) melden("Achtung: das Bild wurde nicht gespeichert. Bon bitte noch einmal scannen!")
                        liste = buch.garantien(); bon = null
                    }
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { bon = null }) { Text("Abbrechen") } },
        )
    }

    loeschen?.let { id ->
        AlertDialog(
            onDismissRequest = { loeschen = null },
            title = { Text("Beleg löschen?") },
            text = { Text("Eintrag und Bild werden gelöscht. Das lässt sich nicht rückgängig machen.") },
            confirmButton = {
                Button(onClick = {
                    buch.loeschen(id); seiten(ordner, id).forEach { it.delete() }
                    liste = buch.garantien(); loeschen = null; bon = null
                }) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { loeschen = null }) { Text("Behalten") } },
        )
    }
}

@Composable
private fun Beleg(uri: Uri) {
    val context = LocalContext.current
    val bild = remember(uri) {
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 })
            }?.asImageBitmap()
        }.getOrNull()
    }
    bild?.let { Image(it, "Kassenbon", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
}
