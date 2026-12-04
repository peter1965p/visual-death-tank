package com.paeffgen.vdtank

import kotlin.math.roundToLong

data class Position(val name: String, val preis: Double, val kat: String)
data class Einkauf(val id: String, val datum: String, val laden: String, val positionen: List<Position>, val summe: Double, val notiz: String)

fun cent(v: Double) = (v * 100).roundToLong()

/** Summen je Schlüssel, größte zuerst. Gerechnet wird in Cent. */
fun <T> aufteilen(l: List<T>, schluessel: (T) -> String, betrag: (T) -> Double): List<Pair<String, Double>> =
    l.groupBy(schluessel).map { (k, v) -> k to v.sumOf { cent(betrag(it)) } / 100.0 }.sortedByDescending { it.second }

object Kategorien {
    val ALLE = listOf("Lebensmittel", "Getränke", "Drogerie", "Gesundheit", "Haushalt", "Technik", "Kleidung", "Baumarkt & Auto", "Tier", "Pfand", "Sonstiges")

    // Reihenfolge zählt: der erste Treffer gewinnt. "|" trennt Wortteile, die irgendwo im Namen stehen dürfen.
    private val regeln = listOf(
        "Pfand" to "pfand|leergut|einweg ",
        "Tier" to "katzen|hunde|whiskas|felix|sheba|pedigree|frolic|tierfutter|katzenstreu",
        "Drogerie" to "shampoo|dusch|deo\\b|deoroller|zahn|seife|creme(?!fraiche)|lotion|windel|tampon|binden|rasier|taschent|toilettenp|klopapier|waschmitt|weichsp|persil|ariel|lenor|spülmitt|spuelmitt|spülmasch|reiniger|nivea|balea|isana|pflaster|sanft ?& ?sicher|aspirin|ibuprofen|vitamin",
        "Haushalt" to "müllb|muellb|led-|alufolie|frischhalte|backpapier|serviette|küchenrolle|kuechenrolle|zewa|kerze|schwamm|lappen|pfanne|topf\\b|teller|besteck|handtuch|bettwäsche|glühbirne|leuchtmittel",
        "Technik" to "batterie|akku|kabel|ladeger|ladekabel|usb|hdmi|kopfh|headset|fernseh|\\btv\\b|monitor|drucker|toner|patrone|maus\\b|tastatur|router|handy|smartphone|laptop|notebook|ssd|festplatte|wasserkocher|toaster|staubsaug|mixer|mikrowelle|kaffeemasch|kühlschrank|waschmaschine",
        "Kleidung" to "shirt|hose|jeans|socken|jacke|pullover|pulli|schuh|stiefel|unterw|\\bbh\\b|mütze|handschuh",
        "Baumarkt & Auto" to "schraube|dübel|duebel|bohr|hammer|farbe|lack|pinsel|silikon|werkzeug|zange|säge|motoröl|motoroel|scheibenfrost|frostschutz|wischblatt|blumenerde|pflanz|dünger",
        "Getränke" to "wasser|saft|cola|fanta|sprite|limo|schorle|bier|pils|radler|weizen\\b|wein\\b|sekt|kaffee|espresso|\\btee\\b|eistee|energy|red ?bull|sprudel|mineral|nektar|likör|vodka|wodka|whisk",
        "Lebensmittel" to "milch|butter|käse|kaese|joghurt|jogurt|quark|sahne|\\beier\\b|brot|brötchen|broetchen|toast|nudel|pasta|reis\\b|mehl|zucker|salz|öl\\b|essig|wurst|salami|schinken|fleisch|hähnchen|haehnchen|hack|rind|schwein|fisch|lachs|apfel|äpfel|banane|tomate|gurke|kartoffel|zwiebel|salat|möhre|moehre|paprika|obst|gemüse|gemuese|pizza|suppe|soße|sosse|ketchup|senf|mayo|müsli|muesli|schoko|keks|chips|gummi|eis\\b|marmelade|honig|margarine|frischkäse|mozzarella|croissant|kuchen|dm ?b ?io",
    ).map { (kat, muster) -> kat to Regex(muster, RegexOption.IGNORE_CASE) }

    fun schluessel(name: String) = name.lowercase().replace(Regex("""[^a-zäöüß]+"""), " ").trim()

    /** [gelernt]: was früher von Hand zugeordnet wurde, geht vor. [laden] hilft, wenn der Name nichts verrät. */
    fun erkennen(name: String, laden: String = "", gelernt: Map<String, String> = emptyMap()): String {
        gelernt[schluessel(name)]?.let { return it }
        if (laden.contains("apotheke", true) && !name.contains("pfand", true)) return "Gesundheit"
        regeln.firstOrNull { it.second.containsMatchIn(name) }?.let { return it.first }
        val l = laden.lowercase()
        return when {
            Regex("aldi|lidl|rewe|edeka|netto|penny|kaufland|norma|bäckerei|metzger").containsMatchIn(l) -> "Lebensmittel"
            Regex("\\bdm\\b|dm-|rossmann|müller").containsMatchIn(l) -> "Drogerie"
            Regex("media ?markt|saturn|expert|euronics|conrad").containsMatchIn(l) -> "Technik"
            Regex("obi|bauhaus|hornbach|toom|hagebau|a\\.?t\\.?u").containsMatchIn(l) -> "Baumarkt & Auto"
            else -> "Sonstiges"
        }
    }

    /** Lohnt sich ein Garantie-Eintrag? */
    fun garantiefall(p: Position) = p.preis >= 15 && p.kat in listOf("Technik", "Baumarkt & Auto", "Haushalt", "Kleidung")

    private val preisAmEnde = Regex("""^(.*?)\s*(?<![\d.,])(-\s?)?(\d{1,3}(?:\.\d{3})+|\d{1,5})\s?[,.]\s?(\d{2})\s*(-)?\s*(?:€|eur)?\s*[*]?\s*(?:\b[ab12]\b)?\s*$""", RegexOption.IGNORE_CASE)
    private val ende = Regex("""^\W*(summe|s u m m e|zu zahlen|total|gesamtbetrag|gesamt\b|zahlbetrag|betrag\b|k ?- ?u ?- ?n ?- ?d)""", RegexOption.IGNORE_CASE)
    private val keinArtikel = Regex("""zwischen|zahlung erfolgt|mwst|ust\b|steuer|netto-?betrag|brutto|gegeben|r(ü|ue)ckgeld|zur(ü|ue)ck|ec.?karte|kartenzahlung|girocard|visa|mastercard|datum|uhr\b|beleg|bon.?nr|iban|terminal""", RegexOption.IGNORE_CASE)
    private val mengenZeile = Regex("""^\s*\d+([,.]\d+)?\s*(x|stk|st\b|kg\b)|eur/kg|€/kg""", RegexOption.IGNORE_CASE)

    /** Der Laden an seinem Namen irgendwo auf dem Bon; Logos liest die Texterkennung oft falsch. */
    fun laden(zeilen: String): String? = when {
        Regex("""\baldi\b""", RegexOption.IGNORE_CASE).containsMatchIn(zeilen) -> "ALDI SÜD".takeIf { Regex("""s[üu]e?d""", RegexOption.IGNORE_CASE).containsMatchIn(zeilen) } ?: "ALDI"
        Regex("""\bdm\.de\b|\bdmbio\b|drogerie ?markt""", RegexOption.IGNORE_CASE).containsMatchIn(zeilen) -> "dm drogerie markt"
        else -> null
    }

    /** „3 Jahre Garantie" unter einem Artikel: Name (als [schluessel]) -> Monate. */
    fun garantieHinweise(zeilen: String): Map<String, Int> {
        val z = zeilen.lines().map { it.trim() }
        return z.indices.mapNotNull { i ->
            val jahre = Regex("""^(\d{1,2})\s*Jahre?\s+Garantie""", RegexOption.IGNORE_CASE).find(z[i])?.groupValues?.get(1)?.toInt()
            val name = z.getOrNull(i - 1)?.let(::schluessel)
            if (jahre == null || name.isNullOrEmpty()) null else name to jahre * 12
        }.toMap()
    }

    /** Apotheke: „Artikelnummer 1 * Preis" ist bei Rezepten der Kassenpreis; bezahlt ist nur, was mit EUR dahinter steht. */
    private val apothekenZeile = Regex("""^\d{6,}\s+\d+\s*[^\d\s]{1,2}\s*\d""", RegexOption.IGNORE_CASE)

    /** Alle Positionen eines Einkaufs in der Reihenfolge des Bons, bis zur Summenzeile. Rabatte und Leergut sind negativ. */
    fun positionen(zeilen: String, laden: String = "", gelernt: Map<String, String> = emptyMap()): List<Position> {
        val aus = mutableListOf<Position>()
        var vorher = ""
        for (zeile in zeilen.lines().map { it.trim() }) {
            if (ende.containsMatchIn(zeile)) { if (aus.isNotEmpty()) break else continue }
            if (apothekenZeile.containsMatchIn(zeile) && !zeile.contains("EUR", true)) continue
            val m = preisAmEnde.find(zeile)
            if (m == null) { vorher = if (mengenZeile.containsMatchIn(zeile) || apothekenZeile.containsMatchIn(zeile)) vorher else zeile; continue }
            if (keinArtikel.containsMatchIn(zeile)) { vorher = ""; continue }
            val (davor, minus, euro, centteil, minusHinten) = m.destructured
            val ohneMenge = davor.replace(Regex("""^\s*\d+\s?x\s*\d{1,4}[,.]\d{2}\s+(?=\p{L}{2})""", RegexOption.IGNORE_CASE), "")
            val vorherName = vorher
            var name = ohneMenge.replace(Regex("""\b\d{6,}\b|\b\d+\s?(x|stk\.?|st\.)(\s+(?=\d)|\s*$)|\d+[,.]\d{2}\s*(€|eur)?\s*$|\s[x*]\s*$""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ").trim(' ', '*', '-', ':', '.', ',')
            if (mengenZeile.containsMatchIn(ohneMenge) || name.count(Char::isLetter) < 3) {
                // Mengenzeile unter dem Artikel: nur zählen, wenn der Name darüber noch keinen Preis hatte
                name = vorher.takeIf { it.count(Char::isLetter) >= 3 && !keinArtikel.containsMatchIn(it) } ?: ""
            }
            vorher = ""
            if (name.equals("EUR", true) || apothekenZeile.containsMatchIn(zeile)) name = vorherName
            if (Regex("""^zu[a-z]{0,2}ahl""", RegexOption.IGNORE_CASE).containsMatchIn(name)) name = "Zuzahlung Rezept"
            name = name.replace(Regex("""\s*\bEUR$""", RegexOption.IGNORE_CASE), "").trim(' ', '*', '>')
            if (name.isEmpty()) continue
            var preis = "${euro.replace(".", "")}.$centteil".toDouble()
            if (minus.isNotEmpty() || minusHinten.isNotEmpty() || Regex("rabatt|leergut|gutschrift|ersparnis|coupon", RegexOption.IGNORE_CASE).containsMatchIn(name)) preis = -preis
            if (preis != 0.0) aus.add(Position(name.take(60), preis, erkennen(name, laden, gelernt)))
        }
        return aus
    }
}
