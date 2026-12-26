package com.eduoliva.portfolioapi.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate crea la tabla {@code accounts} con un CHECK que enumera los tipos de cuenta que existian
 * entonces, y {@code ddl-auto=update} no lo actualiza al añadir tipos nuevos al enum (HOUSING, SHARED...):
 * guardarlos fallaria. Se elimina la restriccion al arrancar; el enum ya valida los valores.
 */
@Component
class AccountTypeConstraintFix implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AccountTypeConstraintFix.class);

    private final JdbcTemplate jdbc;
    private final String schema;

    AccountTypeConstraintFix(JdbcTemplate jdbc, @Value("${spring.jpa.properties.hibernate.default_schema:}") String schema) {
        this.jdbc = jdbc;
        this.schema = schema;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!schema.isBlank() && !schema.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            log.warn("Esquema '{}' no valido: no se revisa la restriccion accounts_type_check", schema);
            return;
        }
        String table = schema.isBlank() ? "accounts" : schema + ".accounts";
        try {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT IF EXISTS accounts_type_check");
        } catch (Exception e) {
            log.warn("No se pudo eliminar la restriccion accounts_type_check: {}", e.getMessage());
        }
    }
}
