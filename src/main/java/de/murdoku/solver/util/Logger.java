package de.murdoku.solver.util;

/**
 * Einfaches Logger-Utility – keine externen Abhängigkeiten.
 */
public final class Logger {

    private static volatile boolean enabled = true;

    public static void info(String msg) {
        if (enabled) System.out.println("[INFO] " + msg);
    }

    public static void info(String format, Object... args) {
        if (enabled) System.out.printf("[INFO] %s%n", String.format(format, args));
    }

    public static void warn(String msg) {
        if (enabled) System.err.println("[WARN] " + msg);
    }

    public static void warn(String format, Object... args) {
        if (enabled) System.err.printf("[WARN] %s%n", String.format(format, args));
    }

    public static void error(String msg) {
        if (enabled) System.err.println("[ERROR] " + msg);
    }

    public static void error(String format, Object... args) {
        if (enabled) System.err.printf("[ERROR] %s%n", String.format(format, args));
    }

    public static void debug(String msg) {
        // Debug-Logs standardmäßig aus
    }

    /** Erzeugt einen Logger für eine Klasse. */
    public static Logger forClass(Class<?> clazz) {
        return new Logger();
    }

    private Logger() {}
}
