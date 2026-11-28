package org.aleixo.ui;

/** Cores ANSI. Só emite escapes quando o terminal suporta (veja {@link Ui}). */
public final class Ansi {
    private static boolean enabled;

    private Ansi() {}

    static void enable(boolean on) {
        enabled = on;
    }

    public static boolean enabled() {
        return enabled;
    }

    private static String wrap(String code, String s) {
        return enabled ? "\033[" + code + "m" + s + "\033[0m" : s;
    }

    public static String bold(String s)    { return wrap("1", s); }
    public static String dim(String s)     { return wrap("2", s); }
    public static String red(String s)     { return wrap("31", s); }
    public static String green(String s)   { return wrap("32", s); }
    public static String yellow(String s)  { return wrap("33", s); }
    public static String magenta(String s) { return wrap("35", s); }
    public static String cyan(String s)    { return wrap("36", s); }
    public static String color256(int n, String s) { return wrap("38;5;" + n, s); }
}
