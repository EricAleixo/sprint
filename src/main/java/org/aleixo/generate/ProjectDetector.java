package org.aleixo.generate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Lê o build do projeto para descobrir framework, dependências e pacote base. */
public final class ProjectDetector {
    private static final List<String> BUILD_FILES = List.of("pom.xml", "build.gradle", "build.gradle.kts");
    private static final Pattern PACKAGE = Pattern.compile("^\\s*package\\s+([\\w.]+)\\s*;?", Pattern.MULTILINE);

    private ProjectDetector() {}

    public static boolean hasBuildFile(Path dir) {
        return BUILD_FILES.stream().anyMatch(f -> Files.isRegularFile(dir.resolve(f)));
    }

    public static Features detect(Path root) {
        String build = "unknown";
        StringBuilder text = new StringBuilder();
        for (String f : BUILD_FILES) {
            Path p = root.resolve(f);
            if (Files.isRegularFile(p)) {
                build = f.equals("pom.xml") ? "maven" : f.endsWith(".kts") ? "gradle-kotlin" : "gradle";
                try {
                    text.append(Files.readString(p)).append('\n');
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
        String t = text.toString().toLowerCase();
        boolean spring = t.contains("spring-boot");
        boolean web = t.contains("starter-web") || t.contains("starter-webmvc") || t.contains("starter-webflux");
        boolean jpa = t.contains("data-jpa");
        boolean validation = t.contains("starter-validation");
        boolean lombok = t.contains("lombok");
        boolean flyway = t.contains("flyway");
        boolean liquibase = t.contains("liquibase");
        String db = t.contains("postgresql") ? "postgresql"
                : t.contains("mysql") ? "mysql"
                : t.contains("mariadb") ? "mariadb"
                : t.contains("mssql") || t.contains("sqlserver") ? "sqlserver"
                : t.contains("ojdbc") || t.contains("oracle") ? "oracle"
                : t.contains("h2") ? "h2" : "unknown";
        String language = (t.contains("kotlin") && !Files.isDirectory(root.resolve("src/main/java"))) ? "kotlin" : "java";
        return new Features(spring, web, jpa, validation, lombok, flyway, liquibase, db, build, language);
    }

    /** Pacote da classe com @SpringBootApplication. */
    public static Optional<String> detectBasePackage(Path root, String sourceDir) {
        Path src = root.resolve(sourceDir);
        if (!Files.isDirectory(src)) return Optional.empty();
        try (Stream<Path> files = Files.walk(src)) {
            for (Path f : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                String content = Files.readString(f);
                if (content.contains("@SpringBootApplication")) {
                    Matcher m = PACKAGE.matcher(content);
                    if (m.find()) return Optional.of(m.group(1));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Optional.empty();
    }

    /** Cria uma config inicial a partir do que foi detectado. */
    public static Optional<SprintConfig> initialConfig(Path root) {
        Features f = detect(root);
        return detectBasePackage(root, "src/main/java").map(pkg -> SprintConfig.defaults(pkg, f.language()));
    }
}
