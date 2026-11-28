package org.aleixo.generate;

import org.aleixo.cli.UsageException;
import org.aleixo.ui.Ansi;
import org.aleixo.ui.Ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Projeto Spring alvo da geração: raiz, config (sprint.json) e dependências detectadas. */
public record ProjectContext(Path root, SprintConfig config, Features features) {

    /**
     * Acha o projeto subindo a partir de {@code start}. Se não houver sprint.json mas for um projeto Spring,
     * oferece criar um (ou cria automaticamente com {@code autoInit}).
     */
    public static ProjectContext load(Ui ui, Path start, boolean autoInit) throws IOException {
        Path root = findRoot(start);
        Path configFile = root.resolve(SprintConfig.FILE_NAME);
        Features features = ProjectDetector.detect(root);

        if (!features.spring()) {
            throw new UsageException("Isso não parece um projeto Spring Boot (não achei 'spring-boot' no pom.xml/build.gradle em "
                    + root + "). Por enquanto o Sprint só gera código para Spring — rode dentro de um projeto criado com `sprint new spring`.");
        }

        SprintConfig config;
        if (Files.isRegularFile(configFile)) {
            config = SprintConfig.load(configFile);
            if (!"spring".equals(config.framework())) {
                throw new UsageException("O sprint.json diz framework '" + config.framework() + "', que ainda não é suportado.");
            }
        } else {
            ui.say("Hmm, esse projeto Spring ainda não tem um " + Ansi.bold(SprintConfig.FILE_NAME) + ".");
            if (!autoInit && !(ui.isInteractive() && ui.confirm("Quer que eu crie um agora, detectando tudo sozinho?", true))) {
                throw new UsageException("Sem " + SprintConfig.FILE_NAME + " eu não sei onde colocar as coisas. Rode `sprint init`.");
            }
            config = init(ui, root);
        }
        if (!"java".equals(config.language()) || "kotlin".equals(features.language())) {
            throw new UsageException("Por enquanto o gerador só escreve código Java (projeto detectado: " + features.language() + ").");
        }
        return new ProjectContext(root, config, features);
    }

    /** Cria o sprint.json a partir do que há no projeto. */
    public static SprintConfig init(Ui ui, Path root) throws IOException {
        SprintConfig config = ProjectDetector.initialConfig(root).orElseGet(() -> {
            String pkg = ui.ask("Não achei a classe @SpringBootApplication. Qual o pacote base?", "com.example",
                    s -> s.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*"), "Use um pacote Java válido.");
            return SprintConfig.defaults(pkg, ProjectDetector.detect(root).language());
        });
        config.save(root.resolve(SprintConfig.FILE_NAME));
        return config;
    }

    public static Path findRoot(Path start) {
        Path dir = start.toAbsolutePath().normalize();
        for (Path d = dir; d != null; d = d.getParent()) {
            if (Files.isRegularFile(d.resolve(SprintConfig.FILE_NAME))) return d;
        }
        for (Path d = dir; d != null; d = d.getParent()) {
            if (ProjectDetector.hasBuildFile(d)) return d;
        }
        throw new UsageException("Não achei um projeto aqui (sem sprint.json, pom.xml ou build.gradle). Entre na pasta do projeto primeiro.");
    }

    // ------------------------------------------------------------------ pré-requisitos

    public void require(String what) {
        switch (what) {
            case "jpa" -> need(features.jpa(), "Spring Data JPA", "spring-boot-starter-data-jpa");
            case "web" -> need(features.web(), "Spring Web", "spring-boot-starter-web (ou -webmvc)");
            case "migrations" -> need(features.migrationTool() != null, "uma ferramenta de migração", "flyway-core ou liquibase-core");
            default -> throw new IllegalArgumentException(what);
        }
    }

    private void need(boolean ok, String name, String artifact) {
        if (!ok) {
            throw new UsageException("Esse gerador precisa de " + name + ", mas não achei '" + artifact + "' no seu "
                    + (features.build().equals("maven") ? "pom.xml" : "build.gradle")
                    + ". Adicione a dependência (dica: https://start.spring.io) e tente de novo.");
        }
    }

    // ------------------------------------------------------------------ caminhos

    public String basePackage() {
        return config.basePackage();
    }

    public String pkg(String kind) {
        return config.basePackage() + "." + config.packages().of(kind);
    }

    public Path javaFile(String kind, String className) {
        return root.resolve(config.sourceDir()).resolve(pkg(kind).replace('.', '/')).resolve(className + ".java");
    }

    public Dialect dialect() {
        String db = "auto".equals(config.database()) ? features.database() : config.database();
        return Dialect.fromName(db);
    }
}
