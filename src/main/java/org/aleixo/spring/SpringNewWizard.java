package org.aleixo.spring;

import org.aleixo.cli.UsageException;
import org.aleixo.generate.ProjectDetector;
import org.aleixo.generate.SprintConfig;
import org.aleixo.ui.Ansi;
import org.aleixo.ui.Personality;
import org.aleixo.ui.Ui;
import org.aleixo.ui.Ui.Option;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Conduz (de forma interativa) a criação de um projeto Spring Boot. */
public final class SpringNewWizard {

    /** Respostas já dadas por flags; o que for nulo o Sprint pergunta. */
    public record Presets(String name, String group, String build, String language, String java,
                          String boot, String packaging, List<String> deps, Path parentDir, boolean yes) {}

    private static final Pattern NAME = Pattern.compile("[a-zA-Z][a-zA-Z0-9._-]*");
    private static final Pattern GROUP = Pattern.compile("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*");
    private static final Pattern PRERELEASE = Pattern.compile("(?i).*(SNAPSHOT|-M\\d+|-RC\\d+)$");
    private static final Map<String, String> BUILD_ALIASES = Map.of(
            "maven", "maven-project",
            "gradle", "gradle-project",
            "gradle-groovy", "gradle-project",
            "gradle-kotlin", "gradle-project-kotlin");

    private final Ui ui;
    private final InitializrClient client;

    public SpringNewWizard(Ui ui, InitializrClient client) {
        this.ui = ui;
        this.client = client;
    }

    public int run(Presets p) throws Exception {
        long start = System.currentTimeMillis();
        Personality.banner(ui);
        ui.say(Personality.greeting());
        ui.println();

        Metadata meta = ui.spin("Consultando o start.spring.io pra ver as novidades", client::metadata);
        ui.println();

        // 1. nome
        String name = p.name();
        if (name == null) {
            if (p.yes()) throw new UsageException("Sem nome não tem corrida! Use: sprint new spring <nome-do-projeto>");
            name = ui.ask("Como vai se chamar o projeto?", null, s -> NAME.matcher(s).matches(),
                    "Use letras, números, '-', '_' ou '.' (começando com letra).");
        } else if (!NAME.matcher(name).matches()) {
            throw new UsageException("Nome inválido: '" + name + "'. Use letras, números, '-', '_' ou '.'.");
        }

        // 2. pasta de destino
        Path parent = p.parentDir() != null ? p.parentDir() : Path.of("").toAbsolutePath();
        Path target = parent.resolve(name).toAbsolutePath().normalize();
        if (!isEmptyOrMissing(target)) {
            if (p.yes()) throw new UsageException("A pasta " + target + " já existe e não está vazia.");
            ui.say("Opa, já existe uma pasta " + Ansi.bold(target.toString()) + " com coisas dentro.");
            if (!ui.confirm("Quer mesmo gerar o projeto por cima dela?", false)) {
                ui.say("Beleza, deixei tudo como estava.");
                return 1;
            }
        }

        // 3. grupo
        String group = p.group();
        if (group == null) {
            group = p.yes() ? "com.example"
                    : ui.ask("Qual o groupId?", "com.example", s -> GROUP.matcher(s).matches(),
                            "Use pacotes em minúsculas separados por ponto (ex.: br.com.empresa).");
        } else if (!GROUP.matcher(group).matches()) {
            throw new UsageException("groupId inválido: '" + group + "'.");
        }

        // 4. build e linguagem
        String type = resolveBuild(meta, p.build(), p.yes());
        String language = resolveChoice(meta.languages(), p.language(), "linguagem", "Em que linguagem você vai correr?", "java", p.yes(),
                Map.of("java", "Java", "kotlin", "Kotlin", "groovy", "Groovy"));

        // 5. extras (Java / Boot / empacotamento) com padrões inteligentes
        String java = defaultJava(meta);
        String boot = defaultBoot(meta);
        String packaging = "jar";
        boolean flagsGiven = p.java() != null || p.boot() != null || p.packaging() != null;
        boolean customize = false;
        if (!p.yes() && !flagsGiven) {
            ui.println();
            customize = ui.confirm("Padrão: Java " + java + ", Spring Boot " + boot + ", empacotado em jar. Quer mexer nisso?", false);
        }
        if (p.java() != null) java = resolveChoice(meta.javaVersions(), p.java(), "versão do Java", null, java, true, Map.of());
        if (p.boot() != null) boot = resolveChoice(meta.bootVersions(), p.boot(), "versão do Spring Boot", null, boot, true, Map.of());
        if (p.packaging() != null) packaging = resolveChoice(meta.packagings(), p.packaging(), "empacotamento", null, packaging, true, Map.of());
        if (customize) {
            java = resolveChoice(meta.javaVersions(), null, "versão do Java", "Qual versão do Java?", java, false, Map.of());
            List<Metadata.Choice> stable = meta.bootVersions().stream().filter(c -> !PRERELEASE.matcher(c.id()).matches()).toList();
            boot = pickChoice(stable, "Qual versão do Spring Boot?", boot, Map.of());
            packaging = pickChoice(meta.packagings(), "Como empacotar?", packaging, Map.of("jar", "jar (executável)", "war", "war (servidor de aplicação)"));
        }

        // 6. dependências
        List<String> deps = chooseDependencies(meta, p);

        // 7. resumo + confirmação
        ProjectSpec spec = new ProjectSpec(name, group, type, language, boot, java, packaging, deps);
        ui.println();
        printSummary(meta, spec, target);
        if (!p.yes()) {
            ui.println();
            if (!ui.confirm("Tudo certo? Posso dar a largada?", true)) {
                ui.say("Sem pressa! Rode o comando de novo quando estiver pronto.");
                return 1;
            }
        }

        // 8. gerar
        ui.println();
        byte[] zip = ui.spin(Personality.downloading(), () -> client.generate(spec));
        int files = ui.spin("Desempacotando em " + target, () -> ProjectExtractor.extract(zip, target));

        boolean configured = false;
        if (language.equals("java")) {
            var config = ProjectDetector.initialConfig(target);
            if (config.isPresent()) {
                config.get().save(target.resolve(SprintConfig.FILE_NAME));
                configured = true;
            }
        }

        ui.println();
        ui.say(Personality.finish(name, System.currentTimeMillis() - start) + Ansi.dim(" (" + files + " arquivos)"));
        ui.println();
        if (configured) {
            ui.println("  " + Ansi.dim("📝 criei o sprint.json — agora você pode usar ") + Ansi.cyan("sprint g scaffold Product name:string price:decimal"));
            ui.println();
        }
        ui.println("  " + Ansi.bold("Próximos passos:"));
        ui.println("    " + Ansi.cyan("cd " + name));
        ui.println("    " + Ansi.cyan(spec.isGradle() ? "./gradlew bootRun" : "./mvnw spring-boot:run"));
        ui.println();
        ui.println(Ansi.dim("  Boa corrida! 🏃💨"));
        return 0;
    }

    // ------------------------------------------------------------------ dependências

    private List<String> chooseDependencies(Metadata meta, Presets p) {
        Map<String, Metadata.Dependency> byId = new java.util.LinkedHashMap<>();
        meta.dependencies().forEach(d -> byId.put(d.id(), d));

        Set<String> preselected = new LinkedHashSet<>();
        if (p.deps() != null) {
            for (String raw : p.deps()) {
                String id = raw.strip().toLowerCase(Locale.ROOT);
                if (id.isEmpty()) continue;
                if (byId.containsKey(id)) {
                    preselected.add(id);
                } else {
                    String near = byId.keySet().stream().filter(k -> k.contains(id) || id.contains(k)).findFirst().orElse(null);
                    throw new UsageException("Não conheço a dependência '" + id + "'."
                            + (near != null ? " Quis dizer '" + near + "'?" : " Use --list-deps para ver as opções."));
                }
            }
        }
        if (p.yes()) return new ArrayList<>(preselected);

        ui.println();
        ui.say("Agora o melhor: monte o seu time de dependências! 🧩");
        List<Option<String>> options = new ArrayList<>();
        for (Metadata.Dependency d : meta.dependencies()) {
            options.add(new Option<>(d.id(), d.id(), d.name(), d.description(), d.group()));
        }
        List<String> chosen = ui.multiSelect("Quais dependências vão no projeto?", options, preselected);
        ui.say(Personality.depsComment(chosen.size()));
        return chosen;
    }

    // ------------------------------------------------------------------ escolhas

    private String resolveBuild(Metadata meta, String wanted, boolean yes) {
        Map<String, String> labels = Map.of(
                "maven-project", "Maven",
                "gradle-project", "Gradle (Groovy)",
                "gradle-project-kotlin", "Gradle (Kotlin DSL)");
        if (wanted != null) {
            String id = BUILD_ALIASES.getOrDefault(wanted.toLowerCase(Locale.ROOT), wanted);
            if (meta.buildTypes().stream().noneMatch(c -> c.id().equals(id))) {
                throw new UsageException("Não conheço o build '" + wanted + "'. Use: maven, gradle ou gradle-kotlin.");
            }
            return id;
        }
        if (yes) return "maven-project";
        return pickChoice(meta.buildTypes(), "Qual ferramenta de build?", "maven-project", labels);
    }

    /** Resolve uma escolha vinda de flag, ou pergunta se {@code question} não for nulo e não estivermos no modo -y. */
    private String resolveChoice(List<Metadata.Choice> choices, String wanted, String what, String question,
                                 String def, boolean noAsk, Map<String, String> labels) {
        if (wanted != null) {
            return choices.stream().map(Metadata.Choice::id)
                    .filter(id -> id.equalsIgnoreCase(wanted)).findFirst()
                    .orElseThrow(() -> new UsageException("Não conheço " + what + " '" + wanted + "'. Opções: "
                            + String.join(", ", choices.stream().map(Metadata.Choice::id).toList())));
        }
        if (noAsk || question == null) return def;
        return pickChoice(choices, question, def, labels);
    }

    private String pickChoice(List<Metadata.Choice> choices, String question, String def, Map<String, String> labels) {
        List<Option<String>> options = new ArrayList<>();
        int defIdx = 0;
        for (int i = 0; i < choices.size(); i++) {
            Metadata.Choice c = choices.get(i);
            if (c.id().equals(def)) defIdx = i;
            String label = labels.getOrDefault(c.id(), c.name());
            options.add(Option.of(c.id(), c.id(), label, c.id().equals(def) ? "padrão" : null));
        }
        return ui.select(question, options, defIdx);
    }

    private static String defaultJava(Metadata meta) {
        String current = String.valueOf(Runtime.version().feature());
        boolean supported = meta.javaVersions().stream().anyMatch(c -> c.id().equals(current));
        return supported ? current : meta.defaultJava();
    }

    private static String defaultBoot(Metadata meta) {
        if (!PRERELEASE.matcher(meta.defaultBoot()).matches()) return meta.defaultBoot();
        return meta.bootVersions().stream().map(Metadata.Choice::id)
                .filter(id -> !PRERELEASE.matcher(id).matches()).findFirst().orElse(meta.defaultBoot());
    }

    // ------------------------------------------------------------------ apresentação

    private void printSummary(Metadata meta, ProjectSpec s, Path target) {
        Map<String, String> names = new java.util.HashMap<>();
        meta.dependencies().forEach(d -> names.put(d.id(), d.name()));
        String build = switch (s.type()) {
            case "maven-project" -> "Maven";
            case "gradle-project" -> "Gradle (Groovy)";
            default -> "Gradle (Kotlin DSL)";
        };
        String deps = s.dependencies().isEmpty() ? Ansi.dim("nenhuma")
                : String.join(", ", s.dependencies().stream().map(id -> names.getOrDefault(id, id)).toList());
        ui.println(Ansi.bold("  Resumo da corrida"));
        row("projeto", s.name());
        row("grupo", s.group());
        row("build", build);
        row("linguagem", capitalize(s.language()) + " " + s.javaVersion());
        row("spring boot", s.bootVersion() + " (" + s.packaging() + ")");
        row("dependências", deps);
        row("destino", target.toString());
    }

    private void row(String label, String value) {
        ui.println("  " + Ansi.dim(String.format("%-13s", label)) + value);
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static boolean isEmptyOrMissing(Path dir) throws IOException {
        if (!Files.exists(dir)) return true;
        if (!Files.isDirectory(dir)) return false;
        try (Stream<Path> s = Files.list(dir)) {
            return s.findAny().isEmpty();
        }
    }
}
