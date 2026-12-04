package com.paeffgen.vdtank

import com.google.mlkit.vision.text.Text

/** Zeilen des Bons aus der Texterkennung. */
fun bonZeilen(t: Text): String = BonLeser.zeilen(t.textBlocks.flatMap { it.lines }.mapNotNull { z ->
    val p = z.cornerPoints
    if (p != null) Stueck(z.text, (p[0].x + p[3].x) / 2, (p[0].y + p[3].y) / 2, (p[1].x + p[2].x) / 2, (p[1].y + p[2].y) / 2,
        (p[3].y - p[0].y + p[2].y - p[1].y) / 2)
    else z.boundingBox?.let { Stueck(z.text, it.left, it.centerY(), it.right, it.centerY(), it.height()) }
})
