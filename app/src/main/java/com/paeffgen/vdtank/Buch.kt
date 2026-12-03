package com.paeffgen.vdtank

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.roundToLong

data class Tankung(
    val id: String, val datum: String, val liter: Double, val km: Double, val preis: Double,
    val betrag: Double, val ort: String, val sorte: String,
)

data class Garantie(
    val id: String, val artikel: String, val laden: String, val datum: String, val preis: Double, val monate: Int, val notiz: String,
) {
    fun ende(): java.time.LocalDate = java.time.LocalDate.parse(datum).plusMonths(monate.toLong())
}

data class Summe(val anzahl: Int, val liter: Double, val betrag: Double)

fun summe(l: List<Tankung>) = Summe(l.size, l.sumOf { it.liter }, l.sumOf { (it.betrag * 100).roundToLong() } / 100.0)

/** Gleiches Format wie daten.json von Visual Death Route, damit der Abgleich später ohne Umrechnen geht. */
class Buch(context: Context) {
    private val datei = File(context.filesDir, "daten.json")
    private val alle: JSONObject = if (datei.exists()) JSONObject(datei.readText()) else JSONObject()

    fun tankungen(): List<Tankung> = alle.keys().asSequence().mapNotNull { k ->
        val e = alle.getJSONObject(k)
        if (e.optString("art") != "tankung" || e.optBoolean("geloescht")) return@mapNotNull null
        val d = e.getJSONObject("daten")
        Tankung(k, d.getString("datum"), d.optDouble("liter", 0.0), d.optDouble("km", 0.0), d.optDouble("preis", 0.0),
            d.optDouble("betrag", 0.0), d.optString("ort"), d.optString("sorte"))
    }.sortedByDescending { it.datum }.toList()

    fun setzen(t: Tankung): String {
        val id = t.id.ifEmpty { "tankung-" + UUID.randomUUID().toString().replace("-", "") }
        val d = JSONObject().put("datum", t.datum).put("liter", t.liter).put("km", t.km).put("preis", t.preis)
            .put("betrag", t.betrag).put("ort", t.ort).put("sorte", t.sorte)
        alle.put(id, JSONObject().put("art", "tankung").put("daten", d).put("geaendert", System.currentTimeMillis() / 1000.0).put("geloescht", false))
        sichern()
        return id
    }

    fun garantien(): List<Garantie> = alle.keys().asSequence().mapNotNull { k ->
        val e = alle.getJSONObject(k)
        if (e.optString("art") != "garantie" || e.optBoolean("geloescht")) return@mapNotNull null
        val d = e.getJSONObject("daten")
        Garantie(k, d.optString("artikel"), d.optString("laden"), d.getString("datum"), d.optDouble("preis", 0.0), d.optInt("monate", 24), d.optString("notiz"))
    }.toList()

    fun setzen(g: Garantie): String {
        val id = g.id.ifEmpty { "garantie-" + UUID.randomUUID().toString().replace("-", "") }
        val d = JSONObject().put("artikel", g.artikel).put("laden", g.laden).put("datum", g.datum).put("preis", g.preis)
            .put("monate", g.monate).put("notiz", g.notiz)
        alle.put(id, JSONObject().put("art", "garantie").put("daten", d).put("geaendert", System.currentTimeMillis() / 1000.0).put("geloescht", false))
        sichern()
        return id
    }

    fun einkaeufe(): List<Einkauf> = alle.keys().asSequence().mapNotNull { k ->
        val e = alle.getJSONObject(k)
        if (e.optString("art") != "einkauf" || e.optBoolean("geloescht")) return@mapNotNull null
        val d = e.getJSONObject("daten")
        val p = d.optJSONArray("positionen") ?: org.json.JSONArray()
        Einkauf(k, d.getString("datum"), d.optString("laden"),
            (0 until p.length()).map { p.getJSONObject(it).let { x -> Position(x.optString("name"), x.optDouble("preis", 0.0), x.optString("kat", "Sonstiges")) } },
            d.optDouble("summe", 0.0), d.optString("notiz"))
    }.sortedByDescending { it.datum }.toList()

    fun setzen(e: Einkauf): String {
        val id = e.id.ifEmpty { "einkauf-" + UUID.randomUUID().toString().replace("-", "") }
        val p = org.json.JSONArray()
        e.positionen.forEach { p.put(JSONObject().put("name", it.name).put("preis", it.preis).put("kat", it.kat)) }
        val d = JSONObject().put("datum", e.datum).put("laden", e.laden).put("positionen", p).put("summe", e.summe).put("notiz", e.notiz)
        alle.put(id, JSONObject().put("art", "einkauf").put("daten", d).put("geaendert", System.currentTimeMillis() / 1000.0).put("geloescht", false))
        sichern()
        return id
    }

    /** Was bisher je Artikelname zugeordnet wurde; der neueste Einkauf gewinnt. */
    fun gelernt(): Map<String, String> = einkaeufe().asReversed().flatMap { it.positionen }.associate { Kategorien.schluessel(it.name) to it.kat }

    /** Kennungen aller nicht gelöschten Einträge mit Belegfotos. */
    fun mitFotos(): Set<String> = alle.keys().asSequence()
        .filter { alle.getJSONObject(it).let { e -> !e.optBoolean("geloescht") && e.optString("art") in listOf("garantie", "einkauf") } }.toSet()

    fun loeschen(id: String) {
        alle.optJSONObject(id)?.put("geloescht", true)?.put("geaendert", System.currentTimeMillis() / 1000.0)
        sichern()
    }

    /** Kopie von Tankungen und Garantien für den Abgleich. */
    fun stand(): JSONObject = JSONObject(alle.toString())

    fun uebernehmen(fern: JSONObject): Int {
        val neu = Abgleich.neuer(fern, alle)
        neu.forEach { alle.put(it, fern.getJSONObject(it)) }
        if (neu.isNotEmpty()) sichern()
        return neu.size
    }

    private fun sichern() {
        val neu = File(datei.path + ".neu")
        neu.writeText(alle.toString())
        neu.renameTo(datei)
    }
}
