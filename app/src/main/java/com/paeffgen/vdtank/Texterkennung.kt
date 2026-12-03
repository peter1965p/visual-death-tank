package com.paeffgen.vdtank

import com.google.mlkit.vision.text.Text

/** Zeilen des Bons aus der Texterkennung, Schräglage nach dem mittleren Winkel der längeren Textstellen ausgeglichen. */
fun bonZeilen(t: Text): String {
    val zeilen = t.textBlocks.flatMap { it.lines }
    val steigungen = zeilen.mapNotNull { z ->
        val p = z.cornerPoints ?: return@mapNotNull null
        val breite = p[1].x - p[0].x
        if (z.text.length >= 8 && breite > 0) (p[1].y - p[0].y).toDouble() / breite else null
    }.sorted()
    val neigung = steigungen.getOrElse(steigungen.size / 2) { 0.0 }
    val stuecke = zeilen.mapNotNull { z ->
        val r = z.boundingBox ?: return@mapNotNull null
        val p = z.cornerPoints
        // Höhe der Zeile selbst, nicht des umschließenden Rechtecks: das wird bei Schräglage zu hoch
        if (p == null) Stueck(z.text, r.top, r.bottom, r.left)
        else {
            val mitte = p.sumOf { it.y } / 4
            val hoehe = (p[3].y - p[0].y + p[2].y - p[1].y) / 2
            val x = p.sumOf { it.x } / 4
            Stueck(z.text, mitte - hoehe / 2, mitte + hoehe / 2, x)
        }
    }
    return BonLeser.zeilen(gerade(stuecke, neigung))
}
