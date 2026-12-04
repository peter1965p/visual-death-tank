package com.paeffgen.vdtank

import kotlin.math.abs
import kotlin.math.roundToLong

/** Was aus dem erkannten Text einer Tankquittung gelesen wurde. geprueft = Liter × Preis ergibt den Betrag. */
data class Quittung(
    val datum: String? = null, val liter: Double? = null, val preis: Double? = null,
    val betrag: Double? = null, val sorte: String = "", val ort: String = "", val geprueft: Boolean = false,
)

object Leser {
    private val zahl = Regex("""(?<![\d.,])(\d{1,3})\s?[,.]\s?(\d{2,3})(?![\d]|[.,]\d)""")
    private val datum = Regex("""(?<!\d)(\d{1,2})\s?[./-]\s?(\d{1,2})\s?[./-]\s?(20\d{2}|\d{2})(?!\d)""")
    private val sorten = listOf(
        "Super E10" to "e ?10", "Super E5" to """super ?(e ?5|95)|sans plomb ?95|\bsp ?95|\be ?5\b""",
        "Super Plus" to """super ?plus|sans plomb ?98|\b98\b ?(okt|ron)""", "Diesel" to "diesel|gazole", "Super E5" to "super|benzin",
    )

    private data class Wert(val v: Double, val stellen: Int, val danach: String, val davor: String)

    private fun werte(text: String): List<Wert> = text.lines().flatMap { z ->
        // Datum und Uhrzeit sind keine Beträge
        val rein = z.replace(datum, " ")
        zahl.findAll(rein).map { m ->
            Wert("${m.groupValues[1]}.${m.groupValues[2]}".toDouble(), m.groupValues[2].length,
                rein.substring(m.range.last + 1).lowercase().trim(), rein.substring(0, m.range.first).lowercase())
        }.toList()
    }

    private fun istLiterpreis(w: Wert) = Regex("""^(€|eur)?\s?/\s?(l|ltr|liter)\b""").containsMatchIn(w.danach)
    private fun istLiter(w: Wert) = Regex("""^(l|ltr|liter|litres?)\b""").containsMatchIn(w.danach)

    /** Liest die Texterkennung etwas Ähnliches wie einen gespeicherten Namen, gilt der gespeicherte. */
    fun bekannterOrt(gelesen: String, bekannt: List<String>): String {
        fun rein(s: String) = s.lowercase().filter(Char::isLetterOrDigit)
        val g = rein(gelesen)
        if (g.length < 3) return gelesen
        return bekannt.filter { rein(it).isNotEmpty() }
            .map { it to 1.0 - abstand(g, rein(it)).toDouble() / maxOf(g.length, rein(it).length) }
            .filter { it.second >= 0.7 }.maxByOrNull { it.second }?.first ?: gelesen
    }

    /** Levenshtein: wie viele Zeichen muss man ändern, einfügen oder löschen? */
    private fun abstand(a: String, b: String): Int {
        var vor = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val neu = IntArray(b.length + 1)
            neu[0] = i
            for (j in 1..b.length) neu[j] = minOf(neu[j - 1] + 1, vor[j] + 1, vor[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            vor = neu
        }
        return vor[b.length]
    }

    /** Zu zahlender Betrag eines Kassenbons: neben „Summe" & Co., sonst der größte Betrag. */
    fun endbetrag(text: String): Double? {
        val geld = werte(text).filter { it.stellen == 2 && "zwischen" !in it.davor }
        return geld.firstOrNull { Regex("summe|s u m m e|total|zu zahlen|gesamt|betrag").containsMatchIn(it.davor) }?.v ?: geld.maxOfOrNull { it.v }
    }

    fun lesen(text: String): Quittung {
        val alle = werte(text)
        val preise = alle.filter { it.stellen == 3 && it.v in 0.8..3.5 }
        var liter: Double? = null
        var preis: Double? = null
        var betrag: Double? = null
        var besteNote = -1
        // Die sicherste Probe: eine Menge und ein Literpreis, deren Produkt ebenfalls auf dem Zettel steht
        for (p in preise) for (l in alle) {
            if (l === p || l.v < 2.0 || l.v > 200.0) continue
            val soll = l.v * p.v
            val t = alle.firstOrNull { it !== l && it !== p && it.stellen == 2 && abs(it.v - soll) <= 0.015 } ?: continue
            val note = (if (istLiter(l)) 4 else 0) + (if (istLiterpreis(p)) 2 else 0) + (if (l.stellen == 2) 1 else 0)
            if (note > besteNote) {
                besteNote = note; liter = l.v; preis = p.v; betrag = t.v
            }
        }
        val geprueft = besteNote >= 0
        if (!geprueft) {
            preis = (preise.firstOrNull(::istLiterpreis) ?: preise.firstOrNull())?.v
            liter = alle.firstOrNull(::istLiter)?.v
            betrag = alle.filter { it.stellen == 2 && Regex("summe|total|betrag|gesamt|zu zahlen|montant").containsMatchIn(it.davor) }
                .maxOfOrNull { it.v }
                ?: if (liter != null && preis != null) (liter * preis * 100).roundToLong() / 100.0 else null
        }
        val klein = text.lowercase()
        val tag = datum.findAll(text).mapNotNull { m ->
            val (t, mo, j) = m.destructured
            val jahr = if (j.length == 2) 2000 + j.toInt() else j.toInt()
            if (t.toInt() in 1..31 && mo.toInt() in 1..12 && jahr in 2000..2099) "%04d-%02d-%02d".format(jahr, mo.toInt(), t.toInt()) else null
        }.firstOrNull()
        val ort = text.lines().map { it.trim() }.firstOrNull { it.count(Char::isLetter) >= 3 } ?: ""
        return Quittung(tag, liter, preis, betrag, sorten.firstOrNull { Regex(it.second).containsMatchIn(klein) }?.first ?: "", ort.take(40), geprueft)
    }
}
