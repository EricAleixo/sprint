package org.aleixo.cli.command;

import org.aleixo.cli.CommandRunner;
import org.aleixo.cli.UsageException;
import org.aleixo.generate.Field;
import org.aleixo.generate.FieldType;
import org.aleixo.generate.Names;
import org.aleixo.generate.Output;
import org.aleixo.generate.ProjectContext;
import org.aleixo.generate.SpringGenerator;
import org.aleixo.ui.Ansi;
import org.aleixo.ui.Personality;
import org.aleixo.ui.Ui;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;
import picocli.CommandLine.Model.CommandSpec;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * `sprint generate` (atalho `g`) — gera controllers, services, models, DTOs, exceptions, migrations e scaffolds,
 * no estilo Rails/Nest, guiado pelo sprint.json.
 */
@Command(name = "generate", aliases = {"g"}, mixinStandardHelpOptions = true,
        description = "Gera código para o projeto Spring atual (controller, service, model, dto, exception, migration, scaffold).",
        footer = {"", "Campos: nome:tipo  (tipos: string, text, int, long, decimal, double, boolean, date, datetime, uuid)",
                "        tipo? = opcional · nome:string:unique = único.   Ex.: sprint g scaffold Product name:string price:decimal sku:string:unique"})
public class GenerateCommand implements Runnable {

    @Spec
    CommandSpec spec;

    /** Opções comuns a todos os geradores. */
    public static class Common {
        @Option(names = {"-f", "--force"}, description = "Sobrescreve arquivos que já existem.")
        boolean force;

        @Option(names = "--dry-run", description = "Mostra o que seria criado, sem escrever nada.")
        boolean dryRun;
    }

    @Override
    public void run() {
        spec.commandLine().usage(System.out);
    }

    // ------------------------------------------------------------------ subcomandos

    @Command(name = "scaffold", aliases = {"resource"}, mixinStandardHelpOptions = true,
            description = "Gera o CRUD completo: model, repository, DTOs, service, controller, exceptions e migration.")
    int scaffold(@Parameters(index = "0", arity = "0..1", paramLabel = "<Nome>") String name,
                 @Parameters(index = "1..*", arity = "0..*", paramLabel = "<campo:tipo>") List<String> fields,
                 @Mixin Common c) {
        return generate(c, "scaffold", name, fields, true, (g, n, f) -> g.scaffold(n, f));
    }

    @Command(name = "model", aliases = {"entity"}, mixinStandardHelpOptions = true,
            description = "Gera uma entidade JPA.")
    int model(@Parameters(index = "0", arity = "0..1", paramLabel = "<Nome>") String name,
              @Parameters(index = "1..*", arity = "0..*", paramLabel = "<campo:tipo>") List<String> fields,
              @Mixin Common c) {
        return generate(c, "model", name, fields, true, (g, n, f) -> g.model(n, f));
    }

    @Command(name = "repository", aliases = {"repo"}, mixinStandardHelpOptions = true,
            description = "Gera um repository Spring Data JPA.")
    int repository(@Parameters(index = "0", arity = "0..1", paramLabel = "<Nome>") String name,
                   @Mixin Common c) {
        return generate(c, "repository", name, List.of(), false, (g, n, f) -> g.repository(n));
    }

    @Command(name = "dto", mixinStandardHelpOptions = true,
            description = "Gera <Nome>Request (com validações) e <Nome>Response.")
    int dto(@Parameters(index = "0", arity = "0..1", paramLabel = "<Nome>") String name,
            @Parameters(index = "1..*", arity = "0..*", paramLabel = "<campo:tipo>") List<String> fields,
            @Mixin Common c) {
        return generate(c, "dto", name, fields, true, (g, n, f) -> g.dto(n, f, g.hasModel(n)));
    }

    @Command(name = "service", mixinStandardHelpOptions = true,
            description = "Gera um service (use --crud para ligá-lo ao repository e aos DTOs).")
    int service(@Parameters(index = "0", arity = "0..1", paramLabel = "<Nome>") String name,
                @Parameters(index = "1..*", arity = "0..*", paramLabel = "<campo:tipo>") List<String> fields,
                @Option(names = "--crud", description = "Gera findAll/findById/create/update/delete.") boolean crud,
                @Mixin Common c) {
        return generate(c, "service", name, fields, crud, (g, n, f) -> g.service(n, crud, f));
    }

    @Command(name = "controller", mixinStandardHelpOptions = true,
            description = "Gera um @RestController. Passe ações (index show create update destroy) ou use --crud.")
    int controller(@Parameters(index = "0", arity = "0..1", paramLabel = "<Nome>") String name,
                   @Parameters(index = "1..*", arity = "0..*", paramLabel = "<ação>") List<String> actions,
                   @Option(names = "--crud", description = "CRUD real, ligado a <Nome>Service e aos DTOs.") boolean crud,
                   @Mixin Common c) {
        return generate(c, "controller", name, List.of(), false, (g, n, f) -> g.controller(n, crud, actions == null ? List.of() : actions));
    }

    @Command(name = "exception", aliases = {"error"}, mixinStandardHelpOptions = true,
            description = "Gera uma exception (opcionalmente com @ResponseStatus).")
    int exception(@Parameters(index = "0", arity = "0..1", paramLabel = "<Nome>") String name,
                  @Option(names = {"-s", "--status"}, paramLabel = "<http>", description = "Status HTTP (400, 401, 403, 404, 409, 422, 500).") Integer status,
                  @Mixin Common c) {
        return generate(c, "exception", name, List.of(), false, (g, n, f) -> g.exception(n.pascal(), status));
    }

    @Command(name = "migration", mixinStandardHelpOptions = true,
            description = "Gera uma migration SQL (Flyway/Liquibase). Ex.: create_products_table name:string · add_price_to_products price:decimal")
    int migration(@Parameters(index = "0", arity = "0..1", paramLabel = "<nome_da_migration>") String name,
                  @Parameters(index = "1..*", arity = "0..*", paramLabel = "<campo:tipo>") List<String> fields,
                  @Mixin Common c) {
        return generate(c, "migration", name, fields, true, (g, n, f) -> g.migration(n.snake(), f));
    }

    // ------------------------------------------------------------------ infraestrutura

    @FunctionalInterface
    private interface Action {
        void apply(SpringGenerator g, Names name, List<Field> fields) throws IOException;
    }

    private int generate(Common c, String kind, String name, List<String> rawFields, boolean askFields, Action action) {
        return CommandRunner.run(ui -> {
            ProjectContext ctx = ProjectContext.load(ui, Path.of(""), false);
            String given = name != null ? name : ui.ask("Qual o nome? (ex.: Product)", null,
                    s -> !Names.of(s).isEmpty(), "Use letras e números (ex.: Product, order-item).");
            Names n = Names.of(given);
            if (n.isEmpty()) throw new UsageException("Nome inválido: '" + given + "'.");
            List<Field> fields = collectFields(ui, rawFields, askFields);

            ui.say(Personality.working(kind, n.pascal()));
            ui.println();
            Output out = new Output(ui, ctx.root(), c.force, c.dryRun);
            action.apply(new SpringGenerator(ctx, out, ui), n, fields);
            ui.println();
            if (out.dryRun()) {
                ui.say("Modo ensaio: nada foi escrito (" + out.created() + " arquivo(s) seriam criados).");
            } else if (out.created() == 0) {
                ui.say("Nada novo por aqui — tudo já existia. Use " + Ansi.bold("--force") + " para sobrescrever.");
            } else {
                ui.say(Personality.generated(kind, n.pascal(), out.created()));
            }
            return 0;
        });
    }

    /** Campos vindos da linha de comando; se não vierem e o terminal for interativo, pergunta um a um. */
    private static List<Field> collectFields(Ui ui, List<String> raw, boolean askIfMissing) {
        List<Field> fields = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (raw != null && !raw.isEmpty()) {
            for (String r : raw) addField(fields, seen, Field.parse(r));
            return fields;
        }
        if (!askIfMissing || !ui.isInteractive()) return fields;

        ui.say("Quais campos? Escreva " + Ansi.bold("nome:tipo") + " (ou só o nome, que eu pergunto o tipo). "
                + Ansi.dim("Enter em branco para terminar."));
        while (true) {
            String r = ui.ask("campo " + (fields.size() + 1), "", s -> s.isBlank() || valid(s),
                    "Use nome:tipo (ex.: price:decimal, bio:text?, email:string:unique).");
            if (r.isBlank()) break;
            if (!r.contains(":")) {
                List<Ui.Option<FieldType>> options = new ArrayList<>();
                for (FieldType t : FieldType.values()) {
                    options.add(Ui.Option.of(t, t.name().toLowerCase(), t.name().toLowerCase(), t.javaType()));
                }
                FieldType type = ui.select("Tipo de '" + r + "'?", options, 0);
                boolean required = ui.confirm("'" + r + "' é obrigatório?", true);
                r = r + ":" + type.name().toLowerCase() + (required ? "" : "?");
            }
            try {
                addField(fields, seen, Field.parse(r));
            } catch (UsageException e) {
                ui.error(e.getMessage());
            }
        }
        return fields;
    }

    private static void addField(List<Field> fields, Set<String> seen, Field f) {
        if (!seen.add(f.name())) throw new UsageException("Campo '" + f.name() + "' repetido.");
        fields.add(f);
    }

    private static boolean valid(String s) {
        try {
            Field.parse(s);
            return true;
        } catch (UsageException e) {
            return false;
        }
    }
}
