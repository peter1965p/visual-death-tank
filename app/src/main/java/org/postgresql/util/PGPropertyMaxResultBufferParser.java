package org.postgresql.util;

/**
 * Ersatz für die gleichnamige Klasse des PostgreSQL-Treibers: das Original fragt java.lang.management ab, das Android nicht hat,
 * und lässt damit jede Verbindung scheitern. Die App begrenzt den Ergebnispuffer nicht, also: keine Grenze.
 */
public class PGPropertyMaxResultBufferParser {
    public static long parseProperty(String value) throws PSQLException {
        return -1;
    }
}
