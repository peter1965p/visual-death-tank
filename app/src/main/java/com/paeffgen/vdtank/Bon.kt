package com.paeffgen.vdtank

/** Eine erkannte Textstelle mit ihrer Lage auf dem Bild. */
data class Stueck(val text: String, val oben: Int, val unten: Int, val links: Int)

data class Artikel(val name: String, val preis: Double)

/** Schiebt jede Stelle um die Schräglage zurück; [neigung] ist die Steigung der Textzeilen (Höhe je Breite). */
fun gerade(stuecke: List<Stueck>, neigung: Double) = stuecke.map {
    val weg = (neigung * it.links).toInt()
    it.copy(oben = it.oben - weg, unten = it.unten - weg)
}

object BonLeser {
    /** Die Texterkennung liefert Namen und Preise oft als getrennte Spalten; was auf gleicher Höhe steht, ist eine Zeile. */
    fun zeilen(stuecke: List<Stueck>): String {
        val reihen = mutableListOf<MutableList<Stueck>>()
        for (s in stuecke.sortedBy { it.oben + it.unten }) {
            val mitte = (s.oben + s.unten) / 2
            val r = reihen.lastOrNull()?.takeIf { it.first().let { e -> mitte in e.oben..e.unten } }
            if (r != null) r.add(s) else reihen.add(mutableListOf(s))
        }
        return reihen.joinToString("\n") { r -> r.sortedBy { it.links }.joinToString(" ") { it.text } }
    }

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
