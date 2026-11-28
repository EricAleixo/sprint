package org.aleixo.generate;

import java.util.List;

/** Tipos de campo aceitos em `nome:tipo`. */
public enum FieldType {
    STRING("String", null, "VARCHAR(255)", null, List.of("string", "str")),
    TEXT("String", null, "TEXT", null, List.of("text")),
    INT("Integer", null, "INTEGER", null, List.of("int", "integer")),
    LONG("Long", null, "BIGINT", null, List.of("long", "bigint")),
    DECIMAL("BigDecimal", "java.math.BigDecimal", "NUMERIC(19, 2)", null, List.of("decimal", "money", "bigdecimal")),
    DOUBLE("Double", null, "DOUBLE PRECISION", "DOUBLE", List.of("double", "float")),
    BOOLEAN("Boolean", null, "BOOLEAN", null, List.of("boolean", "bool")),
    DATE("LocalDate", "java.time.LocalDate", "DATE", null, List.of("date")),
    DATETIME("LocalDateTime", "java.time.LocalDateTime", "TIMESTAMP", "DATETIME", List.of("datetime", "timestamp")),
    UUID("UUID", "java.util.UUID", "UUID", "CHAR(36)", List.of("uuid"));

    private final String javaType;
    private final String importName;
    private final String sql;
    private final String mysqlSql;
    private final List<String> aliases;

    FieldType(String javaType, String importName, String sql, String mysqlSql, List<String> aliases) {
        this.javaType = javaType;
        this.importName = importName;
        this.sql = sql;
        this.mysqlSql = mysqlSql;
        this.aliases = aliases;
    }

    public String javaType() {
        return javaType;
    }

    /** Import necessário (ou null para java.lang). */
    public String importName() {
        return importName;
    }

    public String sql(Dialect d) {
        return d == Dialect.MYSQL && mysqlSql != null ? mysqlSql : sql;
    }

    public static FieldType parse(String s) {
        String t = s.toLowerCase();
        for (FieldType f : values()) {
            if (f.aliases.contains(t)) return f;
        }
        return null;
    }

    public static String allNames() {
        return String.join(", ", java.util.Arrays.stream(values()).map(f -> f.aliases.get(0)).toList());
    }
}
