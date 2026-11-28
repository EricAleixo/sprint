package org.aleixo.generate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Um nome em várias convenções: Product, product, product, product (e plurais). */
public record Names(List<String> words) {

    public static Names of(String raw) {
        List<String> words = new ArrayList<>();
        for (String chunk : raw.split("[^A-Za-z0-9]+")) {
            if (chunk.isEmpty()) continue;
            for (String w : chunk.split("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")) {
                if (!w.isEmpty()) words.add(w.toLowerCase(Locale.ROOT));
            }
        }
        return new Names(words);
    }

    public boolean isEmpty() {
        return words.isEmpty();
    }

    public String pascal() {
        return words.stream().map(Names::cap).collect(Collectors.joining());
    }

    public String camel() {
        String p = pascal();
        return p.isEmpty() ? p : Character.toLowerCase(p.charAt(0)) + p.substring(1);
    }

    public String snake() {
        return String.join("_", words);
    }

    public String kebab() {
        return String.join("-", words);
    }

    public Names plural() {
        if (words.isEmpty()) return this;
        List<String> copy = new ArrayList<>(words);
        int last = copy.size() - 1;
        copy.set(last, pluralize(copy.get(last)));
        return new Names(copy);
    }

    private static String cap(String w) {
        return Character.toUpperCase(w.charAt(0)) + w.substring(1);
    }

    static String pluralize(String w) {
        if (w.endsWith("y") && w.length() > 1 && "aeiou".indexOf(w.charAt(w.length() - 2)) < 0) {
            return w.substring(0, w.length() - 1) + "ies";
        }
        if (w.endsWith("s") || w.endsWith("x") || w.endsWith("z") || w.endsWith("ch") || w.endsWith("sh")) {
            return w + "es";
        }
        return w + "s";
    }
}
