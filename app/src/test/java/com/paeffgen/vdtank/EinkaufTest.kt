package com.paeffgen.vdtank

import org.junit.Assert.*
import org.junit.Test

class EinkaufTest {
    private val bon = """REWE Markt
        Musterstraße 1
        H-Milch 3,5% 1,58 A
        Bananen
        0,812 kg x 1,99 EUR/kg 1,62 A
        Mineralwasser 6x1,5l 2,34 B
        Pfand 1,50 B
        Leergut -3,25
        Nivea Dusche 1,99 B
        Rabatt 0,50-
        SUMME EUR 5,28
        Gegeben 10,00
        Rückgeld 4,72
        MwSt A 7% 0,21 3,20""".trimIndent()

    @Test fun positionenUndKategorien() {
        val p = Kategorien.positionen(bon, "REWE")
        assertEquals(listOf("H-Milch 3,5%", "Bananen", "Mineralwasser 6x1,5l", "Pfand", "Leergut", "Nivea Dusche", "Rabatt"), p.map { it.name })
        assertEquals(listOf("Lebensmittel", "Lebensmittel", "Getränke", "Pfand", "Pfand", "Drogerie", "Lebensmittel"), p.map { it.kat })
        assertEquals(528L, p.sumOf { cent(it.preis) })
    }

    @Test fun gelerntGehtVorUndGarantie() {
        val gelernt = mapOf(Kategorien.schluessel("Gartenzwerg XL") to "Haushalt")
        assertEquals("Haushalt", Kategorien.erkennen("GARTENZWERG  XL", "OBI", gelernt))
        assertEquals("Baumarkt & Auto", Kategorien.erkennen("Gartenzwerg", "OBI"))
        assertEquals("Technik", Kategorien.erkennen("Bosch Wasserkocher"))
        assertTrue(Kategorien.garantiefall(Position("Wasserkocher", 29.99, "Technik")))
        assertFalse(Kategorien.garantiefall(Position("Käse", 29.99, "Lebensmittel")))
    }

    @Test fun summenJeKategorie() {
        assertEquals(listOf("a" to 0.3, "b" to 0.1), aufteilen(listOf("a" to 0.1, "b" to 0.1, "a" to 0.2), { it.first }, { it.second }))
    }

    @Test fun mengeVorDemNamenUndSchraeglage() {
        val p = Kategorien.positionen("27.11.2026 16:07\n2x 0,45 Mivolis Pflasterstrips 0,90 1\n4x 0,45 Mivolis Pflasterstrips 1,80 1\nSUMME EUR 2,70\nKARTENZAHLUNG EUR -2,70", "dm drogerie markt")
        assertEquals(listOf(Position("Mivolis Pflasterstrips", 0.9, "Drogerie"), Position("Mivolis Pflasterstrips", 1.8, "Drogerie")), p)
        // Gewellter Zettel: Namen fallen nach rechts ab, die Preise stehen fast waagerecht und höher
        val schief = listOf(Stueck("Milch haltbar", 180, 520, 660, 578, 38), Stueck("Gemüse bunt", 180, 565, 735, 628, 38),
            Stueck("10,56", 855, 589, 1000, 578, 36), Stueck("0,79", 869, 631, 999, 626, 33))
        assertEquals("Milch haltbar 10,56\nGemüse bunt 0,79", BonLeser.zeilen(schief))
    }

    @Test fun apothekeNurBezahltes() {
        val text = "Beispiel Apotheke\nBonbons Zitrone 60g*\n12345678 1 * 2,75\nEUR 2,75\nZwischensumme 2,75 EUR\nMedikament 10X3ml\n" +
            "87654321 1 * 245,59\nZuzahlung EUR 10,00\nTeststreifen 50St\n11223344 4 * 24,93\nZuzahlung EUR 0,00\nSumme EUR 12,75"
        val p = Kategorien.positionen(text, "Beispiel Apotheke")
        assertEquals(listOf("Bonbons Zitrone 60g" to 2.75, "Zuzahlung Rezept" to 10.0), p.map { it.name to it.preis })
        assertEquals(setOf("Gesundheit"), p.map { it.kat }.toSet())
        assertEquals(12.75, Leser.endbetrag(text)!!, 0.001)
    }

    @Test fun garantieHinweisUndLaden() {
        val text = "ALDI SÜD\n764217 >LED-Sortiment 1,99 B\nBetrag 1,99 EUR\nGarantie\n764217 >LED-Sortiment:\n3 Jahre Garantie"
        assertEquals(36, Kategorien.garantieHinweise(text)[Kategorien.schluessel("LED-Sortiment")])
        assertEquals("ALDI SÜD", Kategorien.laden(text))
        assertEquals(listOf("LED-Sortiment"), Kategorien.positionen(text, "ALDI SÜD").map { it.name })
    }
}
