package org.aleixo.cli.command;

import org.aleixo.cli.CommandRunner;
import org.aleixo.cli.UsageException;
import org.aleixo.generate.JpaInit;
import org.aleixo.generate.Names;
import org.aleixo.generate.ProjectContext;
import org.aleixo.ui.Ansi;
import org.aleixo.ui.Ui;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/** `sprint jpa:init` — escreve datasource + JPA no application.properties conforme o driver do projeto. */
@Command(name = "jpa:init", mixinStandardHelpOptions = true,
        description = "Configura o banco (datasource + JPA) no application.properties, de acordo com o driver detectado.")
public class JpaInitCommand implements Callable<Integer> {

    @Option(names = "--host", description = "Host do banco (padrão: localhost).")
    private String host;

    @Option(names = "--port", description = "Porta (padrão: a do driver).")
    private Integer port;

    @Option(names = {"-n", "--database"}, description = "Nome do banco (padrão: nome do projeto).")
    private String database;

    @Option(names = {"-u", "--username"}, description = "Usuário (padrão: o do driver).")
    private String username;

    @Option(names = {"-p", "--password"}, description = "Senha (padrão: a do driver — só para dev!).")
    private String password;

    @Option(names = "--ddl-auto", description = "validate | update | create-drop | none.")
    private String ddlAuto;

    @Option(names = "--show-sql", negatable = true, defaultValue = "true", fallbackValue = "true",
            description = "Loga o SQL do Hibernate (padrão: ${DEFAULT-VALUE}).")
    private boolean showSql;

    @Option(names = {"-y", "--yes"}, description = "Não pergunta nada: usa flags e padrões.")
    private boolean yes;

    @Option(names = {"-f", "--force"}, description = "Troca valores de chaves que já existem no arquivo.")
    private boolean force;

    @Option(names = "--dry-run", description = "Mostra o resultado sem escrever.")
    private boolean dryRun;

    @Override
    public Integer call() {
        return CommandRunner.run(this::execute);
    }

    private int execute(Ui ui) throws Exception {
        ProjectContext ctx = ProjectContext.load(ui, Path.of(""), false);
        ctx.require("jpa");

        String dbId = "auto".equals(ctx.config().database()) ? ctx.features().database() : ctx.config().database();
        JpaInit.Driver driver = JpaInit.driver(dbId).orElseThrow(() -> new UsageException(
                "Não achei um driver de banco no seu build. Adicione um (postgresql, mysql, mariadb, sqlserver, oracle ou h2) e rode de novo."));

        Path resources = ctx.root().resolve(ctx.config().resourcesDir());
        Path props = resources.resolve("application.properties");
        if (!Files.exists(props) && (Files.exists(resources.resolve("application.yml")) || Files.exists(resources.resolve("application.yaml")))) {
            throw new UsageException("Seu projeto usa application.yml, e por enquanto eu só escrevo application.properties. "
                    + "Converta (ou apague o yml) e rode de novo.");
        }

        ui.say("Banco detectado: " + Ansi.bold(driver.label()) + ". Vamos deixar o JPA pronto pra conversar com ele! 🔌");
        ui.println();

        boolean hasMigrations = ctx.features().migrationTool() != null;
        String defaultDb = Names.of(ctx.root().getFileName().toString()).snake();
        String h = host != null ? host : "localhost";
        int pt = port != null ? port : driver.port();
        String db = database != null ? database : defaultDb;
        String user = username != null ? username : driver.defaultUser();
        String pass = password != null ? password : driver.defaultPassword();
        String ddl = ddlAuto != null ? ddlAuto : JpaInit.defaultDdlAuto(driver, hasMigrations);
        if (!List.of("validate", "update", "create", "create-drop", "none").contains(ddl)) {
            throw new UsageException("ddl-auto inválido: '" + ddl + "'. Use validate, update, create-drop ou none.");
        }

        if (!yes) {
            if (!driver.embedded()) {
                if (host == null) h = ui.ask("Host do banco?", h, s -> !s.isBlank(), "Informe um host.");
                if (port == null) pt = Integer.parseInt(ui.ask("Porta?", String.valueOf(pt), s -> s.matches("\\d{2,5}"), "Use só números."));
            }
            if (database == null) db = ui.ask("Nome do banco?", db, s -> !s.isBlank(), "Informe um nome.");
            if (!driver.embedded()) {
                if (username == null) user = ui.ask("Usuário?", user, s -> !s.isBlank(), "Informe um usuário.");
                if (password == null) pass = ui.ask("Senha? (vai como padrão de dev; em produção use DB_PASSWORD)", pass, s -> true, "");
            }
            if (ddlAuto == null) {
                String suggested = ddl;
                List<Ui.Option<String>> opts = List.of(
                        Ui.Option.of("validate", "validate", "validate", "só confere o schema (ideal com migrations)"),
                        Ui.Option.of("update", "update", "update", "Hibernate ajusta o schema sozinho (bom p/ começar)"),
                        Ui.Option.of("create-drop", "create-drop", "create-drop", "recria tudo a cada execução"),
                        Ui.Option.of("none", "none", "none", "não mexe em nada"));
                int def = 0;
                for (int i = 0; i < opts.size(); i++) if (opts.get(i).value().equals(suggested)) def = i;
                ddl = ui.select("Como o Hibernate cuida do schema?", opts, def);
            }
        }

        var params = new JpaInit.Params(h, pt, db, user, pass, ddl, showSql);
        Map<String, String> properties = JpaInit.properties(driver, params);

        ui.println();
        String rel = ctx.root().relativize(props).toString();
        JpaInit.Result result = JpaInit.apply(props, properties, force, dryRun);
        if (!result.added().isEmpty() || !result.replaced().isEmpty()) {
            String label = result.created() ? "create" : "update";
            ui.println("  " + Ansi.green(String.format("%-10s", label)) + rel + (dryRun ? Ansi.dim("  (dry-run)") : ""));
            result.added().forEach(k -> ui.println("      " + Ansi.green("+ ") + k + "=" + properties.get(k)));
            result.replaced().forEach(k -> ui.println("      " + Ansi.magenta("~ ") + k + "=" + properties.get(k)));
        }
        result.kept().forEach(k -> ui.println("      " + Ansi.yellow("= ") + k + Ansi.dim("  (já existe — use --force para trocar)")));
        if (result.added().isEmpty() && result.replaced().isEmpty()) {
            ui.say("Tudo isso já estava configurado — não mexi em nada.");
            return 0;
        }

        ui.println();
        ui.say(dryRun ? "Modo ensaio: nada foi escrito." : "Banco configurado! Agora o JPA sabe onde morar. 🏠");
        JpaInit.dockerHint(driver, params, db + "-db").ifPresent(cmd -> {
            ui.println();
            ui.println("  " + Ansi.dim("Sem banco rodando ainda? Suba um local com:"));
            ui.println("    " + Ansi.cyan(cmd));
        });
        return 0;
    }
}
