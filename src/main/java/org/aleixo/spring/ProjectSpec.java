package org.aleixo.spring;

import java.util.List;

/** Tudo o que define o projeto a ser gerado. */
public record ProjectSpec(
        String name,
        String group,
        String type,
        String language,
        String bootVersion,
        String javaVersion,
        String packaging,
        List<String> dependencies) {

    public boolean isGradle() {
        return type.startsWith("gradle");
    }
}
