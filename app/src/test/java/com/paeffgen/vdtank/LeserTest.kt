package com.paeffgen.vdtank

import org.junit.Assert.*
import org.junit.Test

class LeserTest {
    @Test fun deutscheQuittung() {
        val q = Leser.lesen("ARAL Tankstelle\nMusterstadt\n*000123 Säule 3\nSuper E5      45,23 l\n1,759 EUR/l     79,56 EUR A\nSumme EUR      79,56\nMwSt 19,00%  12,70  66,86\n03.12.2026 11:42")
        assertEquals("2026-12-03", q.datum)
        assertEquals(45.23, q.liter!!, 1e-9); assertEquals(1.759, q.preis!!, 1e-9); assertEquals(79.56, q.betrag!!, 1e-9)
        assertEquals("Super E5", q.sorte); assertEquals("ARAL Tankstelle", q.ort); assertTrue(q.geprueft)
    }

    @Test fun korrigierterNameWirdWiedererkannt() {
        val bekannt = listOf("Raiffeisen Energie Köln GmbH", "JET")
        assertEquals(bekannt[0], Leser.bekannterOrt("Raiffeiso Fnergie Köln GabH", bekannt))
        assertEquals("Shell Station", Leser.bekannterOrt("Shell Station", bekannt))
    }

    @Test fun kassenbonUndGarantieende() {
        assertEquals(499.0, Leser.endbetrag("MediaMarkt\nTV 499,00\nGegeben 500,00\nSUMME EUR 499,00")!!, 1e-9)
        assertEquals("2028-12-03", Garantie("", "TV", "", "2026-12-03", 499.0, 24, "").ende().toString())
    }

    @Test fun versionsvergleich() {
        assertTrue(Update.neuer("v0.10.0", "0.9.9")); assertFalse(Update.neuer("0.2.0", "0.2.0")); assertFalse(Update.neuer("0.1.9", "0.2.0"))
    }

    @Test fun luxemburgMitEinkauf() {
        val q = Leser.lesen("Aral Wasserbillig\n27/11/26\nSans Plomb 95\n51,32 L x 1,489 €/L\n76,42\nKaffee 2,50\nTOTAL 78,92")
        assertEquals("2026-11-27", q.datum)
        assertEquals(51.32, q.liter!!, 1e-9); assertEquals(76.42, q.betrag!!, 1e-9); assertTrue(q.geprueft)
    }

    @Test fun getrennteSpaltenOhneEinheiten() {
        val q = Leser.lesen("JET\nDiesel\n1,659\n40,00\n66,36")
        assertEquals(40.0, q.liter!!, 1e-9); assertEquals(66.36, q.betrag!!, 1e-9); assertEquals("Diesel", q.sorte)
    }

    @Test fun unleserlichWirdNichtGeraten() {
        val q = Leser.lesen("Shell\nSumme 50,00")
        assertFalse(q.geprueft); assertNull(q.liter); assertEquals(50.0, q.betrag!!, 1e-9)
    }
}
