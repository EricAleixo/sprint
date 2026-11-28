package org.aleixo.util;

/** Helpers de saída no terminal. */
public final class Console {
    private Console() {}

    public static void line(String label, String value) {
        System.out.printf("%-6s %s%n", label + ":", value);
    }
}
