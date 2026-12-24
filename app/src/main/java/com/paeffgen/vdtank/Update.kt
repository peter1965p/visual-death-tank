package com.paeffgen.vdtank

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Neu(val version: String, val apk: String, val groesse: Long)

/** Sucht in den GitHub-Releases nach einer neueren Version. Android prüft beim Installieren selbst die Signatur. */
object Update {
    private const val REPO = "peter1965p/visual-death-tank"
    private const val MANIFEST = "https://vd-downloads.paeffgen.workers.dev/versionen.json"   // Versionsliste, die jedes Release mitschreibt

    fun einstellungen(context: Context) = context.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
    fun automatisch(context: Context) = einstellungen(context).getBoolean("update_auto", true)
    fun version(context: Context): String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.0.0"

    fun neuer(a: String, b: String): Boolean {
        fun teile(v: String) = v.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }.let { it + List(3) { 0 } }.take(3)
        val (x, y) = teile(a) to teile(b)
        for (i in 0..2) if (x[i] != y[i]) return x[i] > y[i]
        return false
    }

    private fun holen(adresse: String) = (URL(adresse).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "VisualDeathTank-Android")
        if (responseCode != 200) throw IOException("Fehler $responseCode")
    }

    /** Neueste Version über github.com/REPO/releases/latest (Weiterleitung auf …/tag/vX). Anders als die API
     *  (60 Anfragen pro Stunde und Netzadresse) ist das praktisch nicht begrenzt. Leer = unbekannt. */
    private fun tagPerWeiterleitung(): String = try {
        val c = URL("https://github.com/$REPO/releases/latest").openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.requestMethod = "HEAD"
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "VisualDeathTank-Android")
        val ziel = if (c.responseCode in 301..308) c.getHeaderField("Location").orEmpty() else ""
        c.disconnect()
        if ("/tag/" in ziel) ziel.substringAfterLast("/tag/") else ""
    } catch (e: IOException) {
        ""
    }

    /** Angaben zum neuesten Release (wie die API sie liefert): erst die Versionsliste, die API nur im Notfall. */
    private fun releaseAngaben(tag: String): JSONObject {
        try {
            val liste = JSONObject(holen(MANIFEST).inputStream.bufferedReader().readText())
            val eintrag = liste.optJSONObject(REPO)
            if (eintrag != null && (tag.isEmpty() || eintrag.optString("tag_name").removePrefix("v") == tag.removePrefix("v"))) return eintrag
        } catch (e: Exception) {
            // Versionsliste nicht erreichbar oder kaputt: weiter mit der API
        }
        return JSONObject(holen("https://api.github.com/repos/$REPO/releases/latest").inputStream.bufferedReader().readText())
    }

    /** Wählt aus den Release-Angaben die APK, wenn sie neuer als [jetzt] ist. */
    fun auswaehlen(json: JSONObject, jetzt: String): Neu? {
        val version = json.getString("tag_name").removePrefix("v")
        if (!neuer(version, jetzt)) return null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map(assets::getJSONObject).firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
        return Neu(version, apk.getString("browser_download_url"), apk.getLong("size"))
    }

    /** null = nichts Neues. Läuft nicht im Hauptthread aufrufen. Normalfall ohne GitHub-API. */
    fun suchen(jetzt: String): Neu? {
        val tag = tagPerWeiterleitung()
        if (tag.isNotEmpty() && !neuer(tag, jetzt)) return null      // aktuell – ohne einen Aufruf der API
        return auswaehlen(releaseAngaben(tag), jetzt)
    }

    fun laden(context: Context, neu: Neu): File {
        val ordner = File(context.cacheDir, "updates").apply { mkdirs() }
        ordner.listFiles()?.forEach { it.delete() }
        val ziel = File(ordner, "VisualDeathTank-${neu.version}.apk")
        holen(neu.apk).inputStream.use { rein -> ziel.outputStream().use { rein.copyTo(it) } }
        if (ziel.length() != neu.groesse) throw IOException("Download unvollständig")
        return ziel
    }

    fun installieren(context: Context, apk: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            // Einmalig erlauben, danach noch einmal auf „installieren" tippen
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.dateien", apk)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
