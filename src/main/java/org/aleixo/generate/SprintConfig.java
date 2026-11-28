package org.aleixo.generate;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Conteúdo do {@code sprint.json}: onde e como o Sprint gera código neste projeto.
 * As <i>dependências</i> (JPA, web, Flyway...) NÃO ficam aqui: são lidas do pom/gradle a cada execução,
 * então adicionar uma dependência já libera os geradores correspondentes.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SprintConfig(
        int version,
        String framework,
        String language,
        String basePackage,
        String sourceDir,
        String resourcesDir,
        Packages packages,
        String apiPrefix,
        String database,
        String migrationVersioning) {

    public static final String FILE_NAME = "sprint.json";
    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Packages(String controller, String service, String model, String repository, String dto, String exception) {
        public Packages {
            controller = or(controller, "controller");
            service = or(service, "service");
            model = or(model, "model");
            repository = or(repository, "repository");
            dto = or(dto, "dto");
            exception = or(exception, "exception");
        }

        public String of(String kind) {
            return switch (kind) {
                case "controller" -> controller;
                case "service" -> service;
                case "model" -> model;
                case "repository" -> repository;
                case "dto" -> dto;
                case "exception" -> exception;
                default -> throw new IllegalArgumentException(kind);
            };
        }
    }

    public SprintConfig {
        version = version == 0 ? 1 : version;
        framework = or(framework, "spring");
        language = or(language, "java");
        sourceDir = or(sourceDir, "src/main/java");
        resourcesDir = or(resourcesDir, "src/main/resources");
        packages = packages == null ? new Packages(null, null, null, null, null, null) : packages;
        apiPrefix = apiPrefix == null ? "/api" : apiPrefix;
        database = or(database, "auto");
        migrationVersioning = or(migrationVersioning, "sequential");
    }

    public static SprintConfig defaults(String basePackage, String language) {
        return new SprintConfig(1, "spring", language, basePackage, null, null, null, null, null, null);
    }

    public static SprintConfig load(Path file) throws IOException {
        return MAPPER.readValue(file.toFile(), SprintConfig.class);
    }

    public void save(Path file) throws IOException {
        Files.writeString(file, MAPPER.writeValueAsString(this) + System.lineSeparator());
    }

    private static String or(String v, String def) {
        return v == null || v.isBlank() ? def : v;
    }
}
