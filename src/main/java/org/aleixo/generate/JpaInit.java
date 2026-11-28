package org.aleixo.generate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/** Gera a configuração de datasource + JPA do application.properties conforme o driver do banco. */
public final class JpaInit {
    private JpaInit() {}

    /** Um banco suportado. */
    public record Driver(String id, String label, int port, String defaultUser, String defaultPassword, boolean embedded) {}

    /** Respostas que moldam a configuração. */
    public record Params(String host, int port, String database, String username, String password,
                         String ddlAuto, boolean showSql) {}

    private static final List<Driver> DRIVERS = List.of(
            new Driver("postgresql", "PostgreSQL", 5432, "postgres", "postgres", false),
            new Driver("mysql", "MySQL", 3306, "root", "root", false),
            new Driver("mariadb", "MariaDB", 3306, "root", "root", false),
            new Driver("sqlserver", "SQL Server", 1433, "sa", "YourStrong!Passw0rd", false),
            new Driver("oracle", "Oracle", 1521, "system", "oracle", false),
            new Driver("h2", "H2 (em memória)", 0, "sa", "", true));

    public static Optional<Driver> driver(String id) {
        return DRIVERS.stream().filter(d -> d.id().equals(id)).findFirst();
    }

    /** Valor padrão para o ddl-auto: com migrations o schema é delas (validate). */
    public static String defaultDdlAuto(Driver d, boolean hasMigrations) {
        if (hasMigrations) return "validate";
        return d.embedded() ? "create-drop" : "update";
    }

    /** Propriedades na ordem em que serão escritas. Valores usam ${VAR:padrão} para poderem ser sobrescritos por ambiente. */
    public static Map<String, String> properties(Driver d, Params p) {
        Map<String, String> m = new LinkedHashMap<>();
        String host = "${DB_HOST:" + p.host() + "}";
        String port = "${DB_PORT:" + p.port() + "}";
        String db = "${DB_NAME:" + p.database() + "}";
        String url = switch (d.id()) {
            case "postgresql" -> "jdbc:postgresql://" + host + ":" + port + "/" + db;
            case "mysql" -> "jdbc:mysql://" + host + ":" + port + "/" + db;
            case "mariadb" -> "jdbc:mariadb://" + host + ":" + port + "/" + db;
            case "sqlserver" -> "jdbc:sqlserver://" + host + ":" + port + ";databaseName=" + db + ";encrypt=false";
            case "oracle" -> "jdbc:oracle:thin:@//" + host + ":" + port + "/" + db;
            default -> "jdbc:h2:mem:" + db + ";DB_CLOSE_DELAY=-1";
        };
        m.put("spring.datasource.url", url);
        m.put("spring.datasource.username", "${DB_USERNAME:" + p.username() + "}");
        m.put("spring.datasource.password", "${DB_PASSWORD:" + p.password() + "}");
        m.put("spring.jpa.hibernate.ddl-auto", p.ddlAuto());
        m.put("spring.jpa.open-in-view", "false");
        m.put("spring.jpa.show-sql", String.valueOf(p.showSql()));
        m.put("spring.jpa.properties.hibernate.format_sql", "true");
        if (d.embedded()) {
            m.put("spring.h2.console.enabled", "true");
            m.put("spring.h2.console.path", "/h2-console");
        }
        return m;
    }

    /** Resultado da escrita no arquivo. */
    public record Result(boolean created, List<String> added, List<String> replaced, List<String> kept) {}

    /**
     * Aplica as propriedades no arquivo. Chaves já existentes são preservadas, a não ser com {@code force}
     * (aí o valor é trocado no mesmo lugar). O que é novo vai num bloco no fim do arquivo.
     */
    public static Result apply(Path file, Map<String, String> props, boolean force, boolean dryRun) throws IOException {
        boolean exists = Files.exists(file);
        List<String> lines = exists ? new ArrayList<>(Files.readAllLines(file)) : new ArrayList<>();
        Set<String> present = new TreeSet<>();
        List<String> added = new ArrayList<>(), replaced = new ArrayList<>(), kept = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            String key = keyOf(lines.get(i));
            if (key == null || !props.containsKey(key)) continue;
            present.add(key);
            if (force) {
                lines.set(i, key + "=" + props.get(key));
                replaced.add(key);
            } else {
                kept.add(key);
            }
        }
        List<String> block = new ArrayList<>();
        for (var e : props.entrySet()) {
            if (!present.contains(e.getKey())) {
                block.add(e.getKey() + "=" + e.getValue());
                added.add(e.getKey());
            }
        }
        if (!block.isEmpty()) {
            if (!lines.isEmpty() && !lines.get(lines.size() - 1).isBlank()) lines.add("");
            lines.add("# --- sprint jpa:init: datasource + JPA (sobrescreva via DB_HOST, DB_PORT, DB_NAME, DB_USERNAME, DB_PASSWORD) ---");
            lines.addAll(block);
        }
        if (!dryRun && (!block.isEmpty() || !replaced.isEmpty())) {
            Files.createDirectories(file.getParent());
            Files.write(file, lines);
        }
        return new Result(!exists, added, replaced, kept);
    }

    private static String keyOf(String line) {
        String t = line.strip();
        if (t.isEmpty() || t.startsWith("#") || t.startsWith("!")) return null;
        int eq = t.indexOf('=');
        return eq < 0 ? null : t.substring(0, eq).strip();
    }

    /** Comando docker para subir o banco localmente, quando faz sentido. */
    public static Optional<String> dockerHint(Driver d, Params p, String containerName) {
        return switch (d.id()) {
            case "postgresql" -> Optional.of("docker run --name " + containerName + " -e POSTGRES_USER=" + p.username()
                    + " -e POSTGRES_PASSWORD=" + p.password() + " -e POSTGRES_DB=" + p.database() + " -p " + p.port() + ":5432 -d postgres:17");
            case "mysql" -> Optional.of("docker run --name " + containerName + " -e MYSQL_ROOT_PASSWORD=" + p.password()
                    + " -e MYSQL_DATABASE=" + p.database() + " -p " + p.port() + ":3306 -d mysql:8");
            case "mariadb" -> Optional.of("docker run --name " + containerName + " -e MARIADB_ROOT_PASSWORD=" + p.password()
                    + " -e MARIADB_DATABASE=" + p.database() + " -p " + p.port() + ":3306 -d mariadb:11");
            default -> Optional.empty();
        };
    }
}
