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

    fun loeschen(id: String) {
        alle.optJSONObject(id)?.put("geloescht", true)?.put("geaendert", System.currentTimeMillis() / 1000.0)
        sichern()
    }

    private fun sichern() {
        val neu = File(datei.path + ".neu")
        neu.writeText(alle.toString())
        neu.renameTo(datei)
    }
}
