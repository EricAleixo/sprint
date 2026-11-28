package org.aleixo.cli.command;

import org.aleixo.cli.UsageException;
import org.aleixo.spring.InitializrClient;
import org.aleixo.spring.Metadata;
import org.aleixo.spring.SpringNewWizard;
import org.aleixo.ui.Personality;
import org.aleixo.ui.Ui;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;

/** `sprint new spring [nome]` — assistente interativo para um projeto Spring Boot. */
@Command(
        name = "spring",
        mixinStandardHelpOptions = true,
        description = "Cria um projeto Spring Boot de forma interativa (via start.spring.io)."
)
public class SpringNewCommand implements Callable<Integer> {

    @Parameters(index = "0", arity = "0..1", paramLabel = "<nome-do-projeto>",
            description = "Nome do projeto (se omitido, o Sprint pergunta).")
    private String name;

    @Option(names = {"-g", "--group"}, description = "groupId (padrão: com.example).")
    private String group;

    @Option(names = {"-b", "--build"}, description = "maven | gradle | gradle-kotlin.")
    private String build;

    @Option(names = {"-l", "--language"}, description = "java | kotlin | groovy.")
    private String language;

    @Option(names = "--java", description = "Versão do Java (ex.: 21).")
    private String java;

    @Option(names = "--boot", description = "Versão do Spring Boot (ex.: 4.2.0).")
    private String boot;

    @Option(names = "--packaging", description = "jar | war.")
    private String packaging;

    @Option(names = {"-d", "--deps"}, split = ",", paramLabel = "<id>",
            description = "Dependências pré-selecionadas (ex.: web,data-jpa,lombok).")
    private List<String> deps;

    @Option(names = "--dir", description = "Pasta onde o projeto será criado (padrão: diretório atual).")
    private Path dir;

    @Option(names = {"-y", "--yes"}, description = "Não pergunta nada: usa flags e padrões.")
    private boolean yes;

    @Option(names = "--list-deps", description = "Lista os ids de dependências disponíveis e sai.")
    private boolean listDeps;

    @Override
    public Integer call() {
        try (Ui ui = new Ui()) {
            try {
                if (listDeps) {
                    return listDependencies(ui);
                }
                var presets = new SpringNewWizard.Presets(name, group, build, language, java, boot, packaging, deps, dir, yes);
                return new SpringNewWizard(ui, new InitializrClient()).run(presets);
            } catch (Ui.Cancelled e) {
                ui.println();
                ui.say(Personality.cancelled());
                return 130;
            } catch (UsageException e) {
                ui.error(e.getMessage());
                return 2;
            } catch (IOException e) {
                ui.error("Tropecei na rede: " + e.getMessage());
                ui.say("Confere sua conexão com o start.spring.io e tenta de novo?");
                return 1;
            } catch (Exception e) {
                ui.error("Algo deu errado: " + e);
                return 1;
            }
        }
    }

    private int listDependencies(Ui ui) throws IOException {
        Metadata meta = new InitializrClient().metadata();
        String last = null;
        for (Metadata.Dependency d : meta.dependencies()) {
            if (!d.group().equals(last)) {
                ui.println();
                ui.println(d.group());
                last = d.group();
            }
            ui.println(String.format("  %-28s %s", d.id(), d.name()));
        }
        return 0;
    }
}
