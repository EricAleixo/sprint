package org.aleixo.spring;

import java.util.List;

/** O que o start.spring.io oferece hoje (versões, linguagens, dependências...). */
public record Metadata(
        List<Choice> buildTypes,
        List<Choice> languages,
        List<Choice> javaVersions,
        List<Choice> bootVersions,
        List<Choice> packagings,
        String defaultJava,
        String defaultBoot,
        List<Dependency> dependencies) {

    public record Choice(String id, String name) {}

    public record Dependency(String id, String name, String description, String group) {}
}
