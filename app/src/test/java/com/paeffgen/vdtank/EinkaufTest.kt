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
        // Preise rechts liegen eine halbe Zeile höher als die Namen links
        val schief = listOf(Stueck("Brot", 100, 140, 0), Stueck("Milch", 150, 190, 0), Stueck("2,00", 55, 95, 1000), Stueck("1,00", 105, 145, 1000))
        assertEquals("Brot 2,00\nMilch 1,00", BonLeser.zeilen(gerade(schief, -0.045)))
    }
}
