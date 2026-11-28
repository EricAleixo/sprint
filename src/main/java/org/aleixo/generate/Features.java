package org.aleixo.generate;

/** O que o projeto realmente tem, lido do pom.xml / build.gradle. */
public record Features(
        boolean spring,
        boolean web,
        boolean jpa,
        boolean validation,
        boolean lombok,
        boolean flyway,
        boolean liquibase,
        String database,
        String build,
        String language) {

    public String migrationTool() {
        return flyway ? "flyway" : liquibase ? "liquibase" : null;
    }
}
