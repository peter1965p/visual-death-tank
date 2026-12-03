package com.paeffgen.vdtank

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Test

class AbgleichTest {
    private fun e(art: String, stand: Double, name: String, weg: Boolean = false) =
        JSONObject().put("art", art).put("daten", JSONObject().put("ort", name)).put("geaendert", stand).put("geloescht", weg)

    /** Läuft nur mit Wegwerf-Datenbank: VDT_TESTPORT=… (siehe scripts/test-db.sh). */
    @Test fun gegenEchtePostgres() {
        val port = System.getenv("VDT_TESTPORT")?.toInt()
        assumeNotNull(port)
        val z = Zugang("127.0.0.1", port!!, "deathroute", "vdtank", System.getenv("VDT_TESTPW") ?: "")
        val lokal = JSONObject().put("tankung-handy", e("tankung", 10.0, "Handy")).put("tankung-beide", e("tankung", 5.0, "alt vom Handy"))
        val fern = Abgleich.fern(lokal, z, ssl = "disable")
        assertEquals(listOf("tankung-beide"), fern.keys().asSequence().toList()) // das Ziel des Desktops bleibt unsichtbar
        val nochmal = Abgleich.fern(JSONObject(), z, ssl = "disable")
        assertEquals("Handy", nochmal.getJSONObject("tankung-handy").getJSONObject("daten").getString("ort"))
        assertEquals("neu vom Desktop", nochmal.getJSONObject("tankung-beide").getJSONObject("daten").getString("ort"))
        val ordner = java.nio.file.Files.createTempDirectory("fotos").toFile()
        java.io.File(ordner, "einkauf-ab12_0.jpg").writeBytes(byteArrayOf(1, 2, 3))
        assertEquals(1 to 0, Abgleich.fotos(ordner, setOf("einkauf-ab12"), z, ssl = "disable"))
        java.io.File(ordner, "einkauf-ab12_0.jpg").delete()
        assertEquals(0 to 1, Abgleich.fotos(ordner, setOf("einkauf-ab12"), z, ssl = "disable"))
        assertArrayEquals(byteArrayOf(1, 2, 3), java.io.File(ordner, "einkauf-ab12_0.jpg").readBytes())
        Abgleich.fern(JSONObject().put("tankung-handy", e("tankung", 20.0, "Handy", weg = true)), z, ssl = "disable")
        assertTrue(Abgleich.fern(JSONObject(), z, ssl = "disable").getJSONObject("tankung-handy").getBoolean("geloescht"))
    }
}
