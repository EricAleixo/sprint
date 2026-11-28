package org.aleixo.cli.command;

import org.aleixo.cli.CommandRunner;
import org.aleixo.cli.UsageException;
import org.aleixo.generate.Features;
import org.aleixo.generate.ProjectContext;
import org.aleixo.generate.ProjectDetector;
import org.aleixo.generate.SprintConfig;
import org.aleixo.ui.Ansi;
import org.aleixo.ui.Ui;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

/** `sprint init` — cria o sprint.json em um projeto Spring que já existe. */
@Command(name = "init", mixinStandardHelpOptions = true,
        description = "Detecta o projeto Spring atual e cria o sprint.json.")
public class InitCommand implements Callable<Integer> {

    @Option(names = {"-f", "--force"}, description = "Sobrescreve um sprint.json existente.")
    private boolean force;

    @Override
    public Integer call() {
        return CommandRunner.run(ui -> {
            Path root = ProjectContext.findRoot(Path.of(""));
            Features f = ProjectDetector.detect(root);
            if (!f.spring()) {
                throw new UsageException("Não achei Spring Boot no build de " + root + ". O `sprint init` só funciona em projetos Spring.");
            }
            ui.say("Dando uma espiada no seu projeto em " + Ansi.bold(root.toString()) + " …");
            ui.println();
            check(ui, "Spring Boot", f.spring(), null);
            check(ui, "Web", f.web(), "habilita controllers");
            check(ui, "Spring Data JPA", f.jpa(), "habilita model, repository e scaffold");
            check(ui, "Validation", f.validation(), "adiciona @NotBlank/@Valid nos DTOs");
            check(ui, "Lombok", f.lombok(), "entidades sem getters/setters manuais");
            check(ui, "Migrations", f.migrationTool() != null, f.migrationTool() == null ? "habilita `generate migration`" : f.migrationTool());
            ui.println("  " + Ansi.dim(String.format("%-18s", "Banco")) + f.database());
            ui.println();

            Path file = root.resolve(SprintConfig.FILE_NAME);
            if (Files.exists(file) && !force) {
                if (!ui.isInteractive() || !ui.confirm("Já existe um sprint.json. Sobrescrever?", false)) {
                    ui.say("Beleza, deixei o seu sprint.json como estava. (use --force para sobrescrever)");
                    return 0;
                }
            }
            SprintConfig config = ProjectContext.init(ui, root);
            ui.say("Criei o " + Ansi.bold(SprintConfig.FILE_NAME) + " (pacote base " + Ansi.cyan(config.basePackage()) + "). "
                    + "Pode editar à vontade; as dependências eu releio do build a cada comando.");
            ui.println();
            ui.println("  Experimente: " + Ansi.cyan("sprint g scaffold Product name:string price:decimal"));
            return 0;
        });
    }

    private static void check(Ui ui, String label, boolean ok, String note) {
        String mark = ok ? Ansi.green("✔") : Ansi.dim("✖");
        ui.println("  " + mark + " " + String.format("%-16s", label) + (note == null ? "" : Ansi.dim(note)));
    }
}
