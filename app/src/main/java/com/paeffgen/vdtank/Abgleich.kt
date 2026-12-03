package com.paeffgen.vdtank

import org.json.JSONObject
import java.sql.DriverManager
import java.util.Properties

data class Zugang(val host: String, val port: Int, val datenbank: String, val benutzer: String, val passwort: String)

/** Abgleich mit der PostgreSQL von Visual Death Route (Tabelle „eintraege"): je Eintrag gewinnt der neuere Stand. */
object Abgleich {
    private const val ARTEN = "('tankung', 'garantie')"

    /** Läuft im Hintergrund. Schreibt Neueres zum Server und gibt den Serverstand zurück. */
    fun fern(lokal: JSONObject, z: Zugang, ssl: String = "require"): JSONObject {
        Class.forName("org.postgresql.Driver")
        val p = Properties().apply {
            setProperty("user", z.benutzer); setProperty("password", z.passwort); setProperty("sslmode", ssl)
            setProperty("connectTimeout", "6"); setProperty("socketTimeout", "20")
            // Verschlüsseln ohne Zertifikatsprüfung (wie "require"); die Standardfabrik des Treibers braucht Java-Teile, die Android fehlen
            if (ssl == "require") setProperty("sslfactory", "org.postgresql.ssl.NonValidatingFactory")
        }
        DriverManager.getConnection("jdbc:postgresql://${z.host}:${z.port}/${z.datenbank}", p).use { c ->
            val fern = JSONObject()
            c.createStatement().use { s ->
                s.executeQuery("select id, art, daten::text, geaendert, geloescht from eintraege where art in $ARTEN").use { r ->
                    while (r.next()) fern.put(r.getString(1), JSONObject().put("art", r.getString(2)).put("daten", JSONObject(r.getString(3)))
                        .put("geaendert", r.getDouble(4)).put("geloescht", r.getBoolean(5)))
                }
            }
            c.prepareStatement(
                "insert into eintraege (id, art, daten, geaendert, geloescht) values (?, ?, ?::jsonb, ?, ?) on conflict (id) do update set " +
                    "art = excluded.art, daten = excluded.daten, geaendert = excluded.geaendert, geloescht = excluded.geloescht " +
                    "where excluded.geaendert > eintraege.geaendert",
            ).use { s ->
                for (k in neuer(lokal, fern)) {
                    val e = lokal.getJSONObject(k)
                    s.setString(1, k); s.setString(2, e.getString("art")); s.setString(3, e.getJSONObject("daten").toString())
                    s.setDouble(4, e.getDouble("geaendert")); s.setBoolean(5, e.getBoolean("geloescht"))
                    s.executeUpdate()
                }
            }
            return fern
        }
    }

    /** Fehlermeldung samt eigentlicher Ursache; enthält nie das Passwort. */
    fun grund(e: Throwable): String = generateSequence(e) { it.cause }.take(4)
        .map { "${it.javaClass.simpleName}: ${it.message?.lineSequence()?.first() ?: ""}" }.joinToString(" ← ")

    /** Kennungen, deren Stand in [a] neuer ist als in [b] (oder dort fehlt). */
    fun neuer(a: JSONObject, b: JSONObject): List<String> = a.keys().asSequence()
        .filter { !b.has(it) || a.getJSONObject(it).getDouble("geaendert") > b.getJSONObject(it).getDouble("geaendert") }.toList()
}
