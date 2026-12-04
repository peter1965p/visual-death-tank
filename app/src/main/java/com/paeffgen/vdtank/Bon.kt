package com.paeffgen.vdtank

/** Eine erkannte Textstelle: Mitte ihres linken und rechten Rands auf dem Bild und die Zeilenhöhe. */
data class Stueck(val text: String, val x1: Int, val y1: Int, val x2: Int, val y2: Int, val hoehe: Int) {
    val neigung get() = if (x2 > x1) (y2 - y1).toDouble() / (x2 - x1) else 0.0
}

data class Artikel(val name: String, val preis: Double)

object BonLeser {
    /**
     * Die Texterkennung liefert Namen und Preise oft getrennt. Kassenzettel liegen schief und gewellt, deshalb wird jede
     * Stelle von ihrem rechten Ende aus mit der Neigung beider Stellen zur nächsten weitergeführt.
     */
    fun zeilen(stuecke: List<Stueck>): String {
        // Die Preisspalte ganz rechts wird eigens zugeordnet
        val nurPreis = stuecke.indices.filter { reinerPreis.matches(stuecke[it].text.trim()) }
        val mitte = nurPreis.map { stuecke[it].x1 }.sorted().let { it.getOrElse(it.size / 2) { 0 } }
        val spalte = nurPreis.filter { kotlin.math.abs(stuecke[it].x1 - mitte) <= stuecke[it].hoehe * 3 }
            .takeIf { it.size >= 3 }.orEmpty().toSet()
        // Einzeln erkannte Steuerkennzeichen hinter den Preisen stören nur
        val kennzeichen = stuecke.indices.filter { spalte.isNotEmpty() && stuecke[it].x1 > mitte && stuecke[it].text.trim().matches(Regex("[AB12]")) }.toSet()
        class Paar(val von: Int, val nach: Int, val guete: Double)
        val paare = mutableListOf<Paar>()
        for ((i, a) in stuecke.withIndex()) for ((j, b) in stuecke.withIndex()) {
            val hoehe = (a.hoehe + b.hoehe) / 2.0
            val abstand = b.x1 - a.x2
            if (i == j || i in spalte || j in spalte || i in kennzeichen || j in kennzeichen || b.x1 <= a.x1 || abstand < -hoehe) continue
            val erwartet = a.y2 + (a.neigung + b.neigung) / 2 * abstand
            val daneben = kotlin.math.abs(b.y1 - erwartet) / hoehe
            // nahe Stellen zuerst, damit keine übersprungen wird
            if (daneben < 0.65) paare.add(Paar(i, j, daneben + abstand / hoehe * 0.02))
        }
        val weiter = HashMap<Int, Int>()
        val vergeben = HashSet<Int>()
        for (p in paare.sortedBy { it.guete }) if (p.von !in weiter && p.nach !in vergeben) { weiter[p.von] = p.nach; vergeben.add(p.nach) }
        // Von oben nach unten: der Versatz zwischen Name und Preis ändert sich auf einem gewellten Zettel nur allmählich
        var versatz: Int? = null
        var letzter = 0
        for (j in spalte.sortedBy { stuecke[it].y1 }) {
            val p = stuecke[j]
            if (p.y1 - letzter > p.hoehe * 3) versatz = null
            fun daneben(i: Int): Double {
                val a = stuecke[i]
                val erwartet = a.y2 + (versatz?.toDouble() ?: ((a.neigung + p.neigung) / 2 * (p.x1 - a.x2)))
                return kotlin.math.abs(p.y1 - erwartet) / p.hoehe
            }
            val ende = stuecke.indices.filter { i ->
                i !in spalte && i !in kennzeichen && i !in weiter && stuecke[i].x2 <= p.x1 + p.hoehe && daneben(i) < 0.65 &&
                    generateSequence(i) { n -> weiter.entries.firstOrNull { it.value == n }?.key }.sumOf { stuecke[it].text.count(Char::isLetter) } >= 3
            }.minByOrNull(::daneben) ?: continue
            weiter[ende] = j
            vergeben.add(j)
            versatz = p.y1 - stuecke[ende].y2
            letzter = p.y1
        }
        val schraege = stuecke.filter { it.text.length >= 8 }.map { it.neigung }.sorted().let { it.getOrElse(it.size / 2) { 0.0 } }
        return stuecke.indices.filter { it !in vergeben && it !in kennzeichen }
            .sortedBy { stuecke[it].y1 - schraege * stuecke[it].x1 }
            .joinToString("\n") { start -> generateSequence(start) { weiter[it] }.joinToString(" ") { stuecke[it].text } }
    }

    private val reinerPreis = Regex("""-?\s?\d{1,4}\s?[,.]\s?\d{2}\s?-?\s*(?:€|[AB12])?\s*[*]?""")

    private val preisAmEnde = Regex("""^(.*?)\s*(?<![\d.,])(\d{1,3}(?:\.\d{3})+|\d{1,5})\s?[,.]\s?(\d{2})\s*(?:€|eur)?\s*[*]?\s*(?:\b[ab12]\b)?\s*$""", RegexOption.IGNORE_CASE)
    private val keinArtikel = Regex(
        """summe|total|zu zahlen|gesamt|betrag|mwst|ust\b|steuer|netto|brutto|\bbar\b|gegeben|r(ü|ue)ckgeld|zur(ü|ue)ck|ec.?karte|kartenzahlung|girocard|visa|master|zahlung|pfand|rabatt|ersparnis|coupon|gutschein|datum|uhr\b|beleg|bon.?nr|kasse|iban|terminal""",
        RegexOption.IGNORE_CASE,
    )

    /** Mögliche Artikel, der teuerste zuerst: dafür hebt man den Bon meistens auf. */
    fun artikel(zeilen: String): List<Artikel> {
        val aus = mutableListOf<Artikel>()
        var vorher = ""
        for (zeile in zeilen.lines().map { it.trim() }) {
            val m = preisAmEnde.find(zeile)
            if (m == null) { vorher = zeile; continue }
            if (keinArtikel.containsMatchIn(zeile)) { vorher = ""; continue }
            val (davor, euro, cent) = m.destructured
            // Mengenangaben, Artikelnummern und Steuerkennzeichen sind nicht Teil des Namens
            var name = davor.replace(Regex("""\b\d{6,}\b|\b\d+\s?(x|stk\.?|st\.)\s*(?=\d|$)|\d+[,.]\d{2}\s*(€|eur)?\s*$|\s[x*]\s*$""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ").trim(' ', '*', '-', ':', '.', ',')
            if (name.count(Char::isLetter) < 3) name = vorher.takeIf { it.count(Char::isLetter) >= 3 && !keinArtikel.containsMatchIn(it) } ?: ""
            vorher = ""
            val preis = "${euro.replace(".", "")}.$cent".toDouble()
            if (name.isNotEmpty() && preis > 0) aus.add(Artikel(name.take(60), preis))
        }
        return aus.sortedByDescending { it.preis }
    }

    /** Was heute zu melden ist: "bald" ab 30 Tagen vor Ablauf, "heute" am letzten Tag (bis eine Woche danach nachgeholt). */
    fun faellig(tageBisEnde: Long): String? = when (tageBisEnde) {
        in 1L..30L -> "bald"
        in -7L..0L -> "ende"
        else -> null
    }
}
