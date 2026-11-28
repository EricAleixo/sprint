package org.aleixo.generate;

import org.aleixo.cli.UsageException;
import org.aleixo.ui.Ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.aleixo.generate.JavaSource.fill;

/** Gera o código (controllers, services, entidades, DTOs, exceptions, migrations) de um projeto Spring. */
public final class SpringGenerator {
    private static final Map<Integer, String> STATUS = Map.of(
            400, "BAD_REQUEST", 401, "UNAUTHORIZED", 403, "FORBIDDEN", 404, "NOT_FOUND",
            409, "CONFLICT", 422, "UNPROCESSABLE_ENTITY", 500, "INTERNAL_SERVER_ERROR");

    private final ProjectContext ctx;
    private final Output out;
    private final Ui ui;

    public SpringGenerator(ProjectContext ctx, Output out, Ui ui) {
        this.ctx = ctx;
        this.out = out;
        this.ui = ui;
    }

    /** Já existe a entidade com esse nome? (para o DTO poder gerar o `from`). */
    public boolean hasModel(Names n) {
        return Files.exists(ctx.javaFile("model", n.pascal()));
    }

    // ================================================================== model

    public void model(Names n, List<Field> fields) throws IOException {
        ctx.require("jpa");
        String cls = n.pascal();
        boolean lombok = ctx.features().lombok();

        JavaSource src = new JavaSource(ctx.pkg("model")).imp(
                "jakarta.persistence.Entity", "jakarta.persistence.Table", "jakarta.persistence.Id",
                "jakarta.persistence.GeneratedValue", "jakarta.persistence.GenerationType");
        if (!fields.isEmpty()) src.imp("jakarta.persistence.Column");
        fields.forEach(f -> src.imp(f.type().importName()));
        if (lombok) src.imp("lombok.Getter", "lombok.Setter", "lombok.NoArgsConstructor");

        StringBuilder b = new StringBuilder();
        if (lombok) b.append("@Getter\n@Setter\n@NoArgsConstructor\n");
        b.append("@Entity\n@Table(name = \"").append(n.plural().snake()).append("\")\n");
        b.append("public class ").append(cls).append(" {\n\n");
        b.append("    @Id\n    @GeneratedValue(strategy = GenerationType.IDENTITY)\n    private Long id;\n");
        for (Field f : fields) {
            b.append("\n    ").append(columnAnnotation(f)).append('\n');
            b.append("    private ").append(f.type().javaType()).append(' ').append(f.name()).append(";\n");
        }
        if (!lombok) {
            b.append("\n    public ").append(cls).append("() {\n    }\n");
            b.append("\n    public Long getId() {\n        return id;\n    }\n");
            for (Field f : fields) {
                String t = f.type().javaType();
                b.append("\n    public ").append(t).append(" get").append(f.pascal()).append("() {\n        return ").append(f.name()).append(";\n    }\n");
                b.append("\n    public void set").append(f.pascal()).append('(').append(t).append(' ').append(f.name())
                        .append(") {\n        this.").append(f.name()).append(" = ").append(f.name()).append(";\n    }\n");
            }
        }
        b.append("}\n");
        out.write(ctx.javaFile("model", cls), src.render(b.toString()));
    }

    private static String columnAnnotation(Field f) {
        List<String> a = new ArrayList<>();
        a.add("name = \"" + f.column() + "\"");
        if (f.required()) a.add("nullable = false");
        if (f.unique()) a.add("unique = true");
        if (f.type() == FieldType.DECIMAL) {
            a.add("precision = 19");
            a.add("scale = 2");
        }
        if (f.type() == FieldType.TEXT) a.add("columnDefinition = \"TEXT\"");
        return "@Column(" + String.join(", ", a) + ")";
    }

    // ================================================================== repository

    public void repository(Names n) throws IOException {
        ctx.require("jpa");
        String cls = n.pascal();
        JavaSource src = new JavaSource(ctx.pkg("repository"))
                .imp("org.springframework.data.jpa.repository.JpaRepository", ctx.pkg("model") + "." + cls);
        String body = fill("""
                public interface {{cls}}Repository extends JpaRepository<{{cls}}, Long> {
                }
                """, Map.of("cls", cls));
        out.write(ctx.javaFile("repository", cls + "Repository"), src.render(body));
    }

    // ================================================================== dto

    public void dto(Names n, List<Field> fields, boolean withMapping) throws IOException {
        String cls = n.pascal();
        boolean validation = ctx.features().validation();

        // Request
        JavaSource req = new JavaSource(ctx.pkg("dto"));
        List<String> reqComponents = new ArrayList<>();
        for (Field f : fields) {
            req.imp(f.type().importName());
            String ann = "";
            if (validation && f.required()) {
                boolean text = f.type() == FieldType.STRING || f.type() == FieldType.TEXT;
                ann = text ? "@NotBlank " : "@NotNull ";
                req.imp(text ? "jakarta.validation.constraints.NotBlank" : "jakarta.validation.constraints.NotNull");
            }
            reqComponents.add("        " + ann + f.type().javaType() + " " + f.name());
        }
        out.write(ctx.javaFile("dto", cls + "Request"), req.render(record(cls + "Request", reqComponents, null)));

        // Response
        JavaSource res = new JavaSource(ctx.pkg("dto"));
        List<String> resComponents = new ArrayList<>(List.of("        Long id"));
        List<String> getters = new ArrayList<>(List.of("entity.getId()"));
        for (Field f : fields) {
            res.imp(f.type().importName());
            resComponents.add("        " + f.type().javaType() + " " + f.name());
            getters.add("entity.get" + f.pascal() + "()");
        }
        String extra = null;
        if (withMapping) {
            res.imp(ctx.pkg("model") + "." + cls);
            extra = "    public static " + cls + "Response from(" + cls + " entity) {\n"
                    + "        return new " + cls + "Response(\n"
                    + getters.stream().map(g -> "                " + g).collect(Collectors.joining(",\n")) + ");\n"
                    + "    }\n";
        }
        out.write(ctx.javaFile("dto", cls + "Response"), res.render(record(cls + "Response", resComponents, extra)));
    }

    private static String record(String name, List<String> components, String body) {
        StringBuilder b = new StringBuilder("public record ").append(name).append('(');
        if (!components.isEmpty()) b.append('\n').append(String.join(",\n", components)).append('\n');
        b.append(") {\n");
        if (body != null) b.append('\n').append(body);
        return b.append("}\n").toString();
    }

    // ================================================================== service

    public void service(Names n, boolean crud, List<Field> fields) throws IOException {
        String cls = n.pascal();
        JavaSource src = new JavaSource(ctx.pkg("service")).imp("org.springframework.stereotype.Service");
        if (!crud) {
            out.write(ctx.javaFile("service", cls + "Service"), src.render("@Service\npublic class " + cls + "Service {\n\n    // TODO: regras de negócio de " + cls + "\n}\n"));
            return;
        }
        ctx.require("jpa");
        notFoundException(n);
        src.imp("org.springframework.transaction.annotation.Transactional", "java.util.List",
                ctx.pkg("model") + "." + cls, ctx.pkg("repository") + "." + cls + "Repository",
                ctx.pkg("dto") + "." + cls + "Request", ctx.pkg("dto") + "." + cls + "Response",
                ctx.pkg("exception") + "." + cls + "NotFoundException");
        String applies = fields.isEmpty()
                ? "        // TODO: copie os campos do request para a entidade\n"
                : fields.stream().map(f -> "        entity.set" + f.pascal() + "(request." + f.name() + "());\n").collect(Collectors.joining());
        String body = fill("""
                @Service
                public class {{cls}}Service {

                    private final {{cls}}Repository repository;

                    public {{cls}}Service({{cls}}Repository repository) {
                        this.repository = repository;
                    }

                    @Transactional(readOnly = true)
                    public List<{{cls}}Response> findAll() {
                        return repository.findAll().stream().map({{cls}}Response::from).toList();
                    }

                    @Transactional(readOnly = true)
                    public {{cls}}Response findById(Long id) {
                        return {{cls}}Response.from(getOrThrow(id));
                    }

                    @Transactional
                    public {{cls}}Response create({{cls}}Request request) {
                        {{cls}} entity = new {{cls}}();
                        apply(entity, request);
                        return {{cls}}Response.from(repository.save(entity));
                    }

                    @Transactional
                    public {{cls}}Response update(Long id, {{cls}}Request request) {
                        {{cls}} entity = getOrThrow(id);
                        apply(entity, request);
                        return {{cls}}Response.from(repository.save(entity));
                    }

                    @Transactional
                    public void delete(Long id) {
                        repository.delete(getOrThrow(id));
                    }

                    private {{cls}} getOrThrow(Long id) {
                        return repository.findById(id)
                                .orElseThrow(() -> new {{cls}}NotFoundException(id));
                    }

                    private void apply({{cls}} entity, {{cls}}Request request) {
                {{applies}}    }
                }
                """, Map.of("cls", cls, "applies", applies));
        out.write(ctx.javaFile("service", cls + "Service"), src.render(body));
    }

    // ================================================================== controller

    public void controller(Names n, boolean crud, List<String> actions) throws IOException {
        ctx.require("web");
        String cls = n.pascal();
        String route = ctx.config().apiPrefix() + "/" + n.plural().kebab();
        JavaSource src = new JavaSource(ctx.pkg("controller"))
                .imp("org.springframework.web.bind.annotation.RestController", "org.springframework.web.bind.annotation.RequestMapping");
        String body;
        if (crud) {
            boolean validation = ctx.features().validation();
            src.imp("java.util.List", "org.springframework.http.HttpStatus", "org.springframework.http.ResponseEntity",
                    "org.springframework.web.bind.annotation.GetMapping", "org.springframework.web.bind.annotation.PostMapping",
                    "org.springframework.web.bind.annotation.PutMapping", "org.springframework.web.bind.annotation.DeleteMapping",
                    "org.springframework.web.bind.annotation.PathVariable", "org.springframework.web.bind.annotation.RequestBody",
                    "org.springframework.web.bind.annotation.ResponseStatus",
                    ctx.pkg("service") + "." + cls + "Service",
                    ctx.pkg("dto") + "." + cls + "Request", ctx.pkg("dto") + "." + cls + "Response");
            if (validation) src.imp("jakarta.validation.Valid");
            body = fill("""
                    @RestController
                    @RequestMapping("{{route}}")
                    public class {{cls}}Controller {

                        private final {{cls}}Service service;

                        public {{cls}}Controller({{cls}}Service service) {
                            this.service = service;
                        }

                        @GetMapping
                        public List<{{cls}}Response> index() {
                            return service.findAll();
                        }

                        @GetMapping("/{id}")
                        public {{cls}}Response show(@PathVariable Long id) {
                            return service.findById(id);
                        }

                        @PostMapping
                        public ResponseEntity<{{cls}}Response> create({{valid}}@RequestBody {{cls}}Request request) {
                            return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
                        }

                        @PutMapping("/{id}")
                        public {{cls}}Response update(@PathVariable Long id, {{valid}}@RequestBody {{cls}}Request request) {
                            return service.update(id, request);
                        }

                        @DeleteMapping("/{id}")
                        @ResponseStatus(HttpStatus.NO_CONTENT)
                        public void delete(@PathVariable Long id) {
                            service.delete(id);
                        }
                    }
                    """, Map.of("cls", cls, "route", route, "valid", validation ? "@Valid " : ""));
        } else {
            src.imp("org.springframework.http.ResponseEntity");
            List<String> acts = actions.isEmpty() ? List.of("index", "show", "create", "update", "destroy") : actions;
            StringBuilder methods = new StringBuilder();
            for (String raw : acts) {
                String a = Names.of(raw).camel();
                String[] spec = switch (a) {
                    case "index" -> new String[]{"GetMapping", "", ""};
                    case "show" -> new String[]{"GetMapping", "/{id}", "@PathVariable Long id"};
                    case "create" -> new String[]{"PostMapping", "", ""};
                    case "update" -> new String[]{"PutMapping", "/{id}", "@PathVariable Long id"};
                    case "destroy", "delete" -> new String[]{"DeleteMapping", "/{id}", "@PathVariable Long id"};
                    default -> new String[]{"GetMapping", "/" + Names.of(raw).kebab(), ""};
                };
                src.imp("org.springframework.web.bind.annotation." + spec[0]);
                if (!spec[2].isEmpty()) src.imp("org.springframework.web.bind.annotation.PathVariable");
                methods.append("\n    @").append(spec[0]).append(spec[1].isEmpty() ? "" : "(\"" + spec[1] + "\")").append('\n')
                        .append("    public ResponseEntity<Void> ").append(a).append('(').append(spec[2]).append(") {\n")
                        .append("        // TODO: implementar ").append(a).append('\n')
                        .append("        return ResponseEntity.ok().build();\n    }\n");
            }
            body = "@RestController\n@RequestMapping(\"" + route + "\")\npublic class " + cls + "Controller {\n" + methods + "}\n";
        }
        out.write(ctx.javaFile("controller", cls + "Controller"), src.render(body));
    }

    // ================================================================== exception

    public void exception(String rawName, Integer status) throws IOException {
        String cls = Names.of(rawName).pascal();
        if (!cls.endsWith("Exception")) cls += "Exception";
        JavaSource src = new JavaSource(ctx.pkg("exception"));
        String annotation = "";
        if (status != null) {
            ctx.require("web");
            String constant = STATUS.get(status);
            if (constant == null) {
                throw new UsageException("Status " + status + " não suportado. Use um de: " + STATUS.keySet().stream().sorted().toList());
            }
            src.imp("org.springframework.http.HttpStatus", "org.springframework.web.bind.annotation.ResponseStatus");
            annotation = "@ResponseStatus(HttpStatus." + constant + ")\n";
        }
        String body = annotation + fill("""
                public class {{cls}} extends RuntimeException {

                    public {{cls}}(String message) {
                        super(message);
                    }

                    public {{cls}}(String message, Throwable cause) {
                        super(message, cause);
                    }
                }
                """, Map.of("cls", cls));
        out.write(ctx.javaFile("exception", cls), src.render(body));
    }

    /**
     * Exception "não encontrado" da própria entidade: ProductNotFoundException, OrderItemNotFoundException...
     * Estende ResponseStatusException, então o Spring já responde 404 sem precisar de handler.
     */
    public void notFoundException(Names n) throws IOException {
        ctx.require("web");
        String cls = n.pascal();
        JavaSource src = new JavaSource(ctx.pkg("exception"))
                .imp("org.springframework.http.HttpStatus", "org.springframework.web.server.ResponseStatusException");
        out.write(ctx.javaFile("exception", cls + "NotFoundException"), src.render(fill("""
                public class {{cls}}NotFoundException extends ResponseStatusException {

                    public {{cls}}NotFoundException(Object id) {
                        super(HttpStatus.NOT_FOUND, "{{cls}} not found with id " + id);
                    }
                }
                """, Map.of("cls", cls))));
    }

    /** Handler global (compartilhado entre recursos): erros de validação em formato RFC 7807. Só se houver starter-validation. */
    public void errorHandling() throws IOException {
        if (!ctx.features().validation()) return;
        JavaSource h = new JavaSource(ctx.pkg("exception")).imp(
                "java.util.LinkedHashMap", "java.util.Map",
                "org.springframework.http.HttpStatus", "org.springframework.http.ProblemDetail",
                "org.springframework.web.bind.MethodArgumentNotValidException",
                "org.springframework.web.bind.annotation.ExceptionHandler",
                "org.springframework.web.bind.annotation.RestControllerAdvice");
        out.write(ctx.javaFile("exception", "GlobalExceptionHandler"), h.render("""
                @RestControllerAdvice
                public class GlobalExceptionHandler {

                    @ExceptionHandler(MethodArgumentNotValidException.class)
                    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
                        Map<String, String> errors = new LinkedHashMap<>();
                        ex.getBindingResult().getFieldErrors()
                                .forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
                        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
                        problem.setTitle("Invalid request");
                        problem.setProperty("errors", errors);
                        return problem;
                    }
                }
                """), true);
    }

    // ================================================================== migration

    public void migration(String rawName, List<Field> fields) throws IOException {
        ctx.require("migrations");
        Names n = Names.of(rawName);
        if (n.isEmpty()) throw new UsageException("Dê um nome à migration (ex.: create_products_table, add_price_to_products).");
        String snake = n.snake();
        String sql = migrationSql(snake, fields);

        String tool = ctx.features().migrationTool();
        Path res = ctx.root().resolve(ctx.config().resourcesDir());
        Path existing = findMigration(res.resolve("flyway".equals(tool) ? "db/migration" : "db/changelog/changes"), snake);
        if (existing != null) {
            ui.println("  " + org.aleixo.ui.Ansi.yellow(String.format("%-10s", "skip")) + ctx.root().relativize(existing)
                    + org.aleixo.ui.Ansi.dim("  (migration já existe; crie uma nova com outro nome)"));
            return;
        }
        if ("flyway".equals(tool)) {
            Path dir = res.resolve("db/migration");
            out.write(dir.resolve("V" + nextVersion(dir) + "__" + snake + ".sql"), sql);
        } else {
            Path changelogs = res.resolve("db/changelog");
            String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
            String content = "--liquibase formatted sql\n--changeset sprint:" + ts + "-" + snake + "\n" + sql;
            out.write(changelogs.resolve("changes/" + ts + "-" + snake + ".sql"), content);
            out.write(changelogs.resolve("db.changelog-master.yaml"),
                    "databaseChangeLog:\n  - includeAll:\n      path: db/changelog/changes/\n", true);
        }
    }

    /** Migrations são imutáveis: se já existe uma com esse nome, não geramos outra. */
    private static Path findMigration(Path dir, String snake) throws IOException {
        if (!Files.isDirectory(dir)) return null;
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> {
                String n = f.getFileName().toString();
                return n.endsWith("__" + snake + ".sql") || n.endsWith("-" + snake + ".sql");
            }).findFirst().orElse(null);
        }
    }

    private String migrationSql(String snake, List<Field> fields) {
        Dialect d = ctx.dialect();
        Matcher create = Pattern.compile("^create_(.+?)(_table)?$").matcher(snake);
        Matcher add = Pattern.compile("^add_(.+)_to_(.+)$").matcher(snake);
        Matcher remove = Pattern.compile("^remove_(.+)_from_(.+)$").matcher(snake);
        StringBuilder sb = new StringBuilder();
        if (create.matches()) {
            String table = create.group(1);
            sb.append("CREATE TABLE ").append(table).append(" (\n    id ").append(d.idColumn());
            for (Field f : fields) sb.append(",\n    ").append(columnSql(f, d));
            sb.append("\n);\n");
        } else if (add.matches() && !fields.isEmpty()) {
            for (Field f : fields) {
                sb.append("ALTER TABLE ").append(add.group(2)).append(" ADD COLUMN ").append(columnSql(f, d)).append(";\n");
            }
        } else if (remove.matches() && (!fields.isEmpty() || !remove.group(1).isEmpty())) {
            List<String> cols = fields.isEmpty() ? List.of(remove.group(1)) : fields.stream().map(Field::column).toList();
            for (String c : cols) sb.append("ALTER TABLE ").append(remove.group(2)).append(" DROP COLUMN ").append(c).append(";\n");
        } else {
            sb.append("-- TODO: escreva o SQL desta migration\n");
        }
        return sb.toString();
    }

    private static String columnSql(Field f, Dialect d) {
        return f.column() + " " + f.type().sql(d) + (f.required() ? " NOT NULL" : "") + (f.unique() ? " UNIQUE" : "");
    }

    private String nextVersion(Path dir) throws IOException {
        long max = 0;
        if (Files.isDirectory(dir)) {
            Pattern p = Pattern.compile("^V(\\d+)__.*\\.sql$");
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : (Iterable<Path>) files::iterator) {
                    Matcher m = p.matcher(f.getFileName().toString());
                    if (m.matches()) max = Math.max(max, Long.parseLong(m.group(1)));
                }
            }
        }
        boolean timestamp = "timestamp".equals(ctx.config().migrationVersioning()) || max >= 100_000_000L;
        return timestamp ? LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) : String.valueOf(max + 1);
    }

    // ================================================================== scaffold

    public void scaffold(Names n, List<Field> fields) throws IOException {
        ctx.require("jpa");
        ctx.require("web");
        String plural = n.plural().snake();
        model(n, fields);
        repository(n);
        dto(n, fields, true);
        errorHandling();
        service(n, true, fields); // também cria <Nome>NotFoundException
        controller(n, true, List.of());
        if (ctx.features().migrationTool() != null) {
            migration("create_" + plural + "_table", fields);
        } else {
            ui.say("Sem Flyway/Liquibase no projeto, então pulei a migration. Adicione `flyway-core` se quiser que eu gere o SQL junto.");
        }
    }
}
