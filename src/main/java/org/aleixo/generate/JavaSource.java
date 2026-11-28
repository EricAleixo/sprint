package org.aleixo.generate;

import java.util.Map;
import java.util.TreeSet;

/** Monta o texto de um arquivo .java: package, imports ordenados e corpo. */
final class JavaSource {
    private final String pkg;
    private final TreeSet<String> imports = new TreeSet<>();

    JavaSource(String pkg) {
        this.pkg = pkg;
    }

    JavaSource imp(String... names) {
        for (String n : names) {
            if (n != null) imports.add(n);
        }
        return this;
    }

    String render(String body) {
        StringBuilder sb = new StringBuilder("package ").append(pkg).append(";\n\n");
        if (!imports.isEmpty()) {
            String prev = null;
            for (String i : imports) {
                String group = i.startsWith("java.") ? "java" : i.startsWith("jakarta.") || i.startsWith("javax.") ? "jakarta" : "other";
                if (prev != null && !prev.equals(group)) sb.append('\n');
                sb.append("import ").append(i).append(";\n");
                prev = group;
            }
            sb.append('\n');
        }
        return sb.append(body.strip()).append('\n').toString();
    }

    /** Substitui {{chave}} no template. */
    static String fill(String template, Map<String, String> values) {
        String out = template;
        for (var e : values.entrySet()) out = out.replace("{{" + e.getKey() + "}}", e.getValue());
        return out;
    }
}
