package com.vitor.pizzaria.integration;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.Profiles;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.LinkedHashSet;
import java.util.Set;

public final class LocalPostgresSafetyInitializer
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String AUTHORIZED_DATABASE = "bocareu_test";
    private static final String AUTHORIZED_URL = "jdbc:postgresql://localhost:5432/bocareu_test";
    private static final String AUTHORIZED_USERNAME = "postgres";
    private static final String AUTHORIZED_PASSWORD = "0000";

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        ConfigurableEnvironment environment = context.getEnvironment();
        if (!environment.acceptsProfiles(Profiles.of("test-postgres-local"))) {
            throw new IllegalStateException("Local PostgreSQL safety initializer requires the test-postgres-local profile.");
        }
        String configuredUrl = required(environment.getProperty("spring.datasource.url"), "spring.datasource.url");
        String configuredUsername = required(environment.getProperty("spring.datasource.username"), "spring.datasource.username");
        String configuredPassword = required(environment.getProperty("spring.datasource.password"), "spring.datasource.password");
        String driverClass = required(environment.getProperty("spring.datasource.driver-class-name"), "spring.datasource.driver-class-name");
        String ddlMode = required(environment.getProperty("spring.jpa.hibernate.ddl-auto"), "spring.jpa.hibernate.ddl-auto");

        if (!configuredUrl.equals(AUTHORIZED_URL)) {
            throw new IllegalStateException("Effective spring.datasource.url must exactly match the authorized local test database URL.");
        }
        if (!configuredUsername.equals(AUTHORIZED_USERNAME) || !configuredPassword.equals(AUTHORIZED_PASSWORD)) {
            throw new IllegalStateException("Effective DataSource credentials must match the authorized local test database credentials.");
        }
        if (!"org.postgresql.Driver".equals(driverClass) || !"create-drop".equals(ddlMode)) {
            throw new IllegalStateException("Unexpected test DataSource driver or Hibernate schema mode; refusing initialization.");
        }
        rejectSchemaModeOverrides(environment);
        requireAuthorizedDatabase(configuredUrl);
        rejectAdditionalDataSourceUrls(environment);
    }

    private String required(String value, String propertyName) {
        if (value == null || value.isBlank() || value.startsWith("${")) {
            throw new IllegalStateException("Required PostgreSQL test configuration is missing: " + propertyName);
        }
        return value;
    }

    private void requireAuthorizedDatabase(String jdbcUrl) {
        String prefix = "jdbc:postgresql:";
        if (!jdbcUrl.startsWith(prefix)) {
            throw new IllegalStateException("Local PostgreSQL tests require a jdbc:postgresql URL.");
        }

        try {
            URI uri = new URI(jdbcUrl.substring("jdbc:".length()));
            String path = uri.getRawPath();
            if (!"postgresql".equals(uri.getScheme()) || uri.getRawUserInfo() != null
                    || path == null || path.length() < 2 || path.indexOf('/', 1) >= 0
                    || !AUTHORIZED_DATABASE.equals(path.substring(1))
                    || containsCredentialQueryParameter(uri.getRawQuery())) {
                throw new IllegalStateException("Local PostgreSQL tests are restricted to database bocareu_test.");
            }
        } catch (URISyntaxException exception) {
            throw new IllegalStateException("Invalid PostgreSQL JDBC URL; refusing schema initialization.", exception);
        }
    }

    private boolean containsCredentialQueryParameter(String query) {
        if (query == null) return false;
        for (String parameter : query.split("&")) {
            String name = parameter.split("=", 2)[0];
            if ("user".equalsIgnoreCase(name) || "password".equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private void rejectSchemaModeOverrides(ConfigurableEnvironment environment) {
        for (String propertyName : new String[]{
                "spring.jpa.properties.hibernate.hbm2ddl.auto",
                "spring.jpa.properties.jakarta.persistence.schema-generation.database.action",
                "spring.jpa.properties.javax.persistence.schema-generation.database.action",
                "jakarta.persistence.schema-generation.database.action",
                "javax.persistence.schema-generation.database.action"
        }) {
            if (environment.containsProperty(propertyName)) {
                throw new IllegalStateException("Conflicting schema-generation setting detected: " + propertyName);
            }
        }
        if (!"always".equalsIgnoreCase(environment.getProperty("spring.sql.init.mode", "never"))) {
            throw new IllegalStateException("SQL script initialization must be enabled for local PostgreSQL tests.");
        }
        if (Boolean.parseBoolean(environment.getProperty("spring.flyway.enabled", "false"))
                || Boolean.parseBoolean(environment.getProperty("spring.liquibase.enabled", "false"))) {
            throw new IllegalStateException("External schema migration tools are forbidden for local PostgreSQL tests.");
        }
    }

    private void rejectAdditionalDataSourceUrls(ConfigurableEnvironment environment) {
        String primaryUrl = environment.getProperty("spring.datasource.url");
        for (String propertyName : new String[]{"spring.datasource.hikari.jdbc-url", "spring.datasource.hikari.jdbcUrl"}) {
            String value = environment.getProperty(propertyName);
            if (value != null && !primaryUrl.equals(value)) {
                throw new IllegalStateException("Conflicting DataSource URL property detected: " + propertyName);
            }
        }
        Set<String> propertyNames = new LinkedHashSet<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (source instanceof EnumerablePropertySource<?> enumerableSource) {
                for (String propertyName : enumerableSource.getPropertyNames()) {
                    String normalizedName = propertyName.toLowerCase();
                    if (normalizedName.contains("datasource")
                            && (normalizedName.endsWith(".url") || normalizedName.endsWith(".jdbc-url")
                            || normalizedName.endsWith(".jdbcurl"))) {
                        propertyNames.add(propertyName);
                    }
                }
            }
        }
        for (String propertyName : propertyNames) {
            if ("spring.datasource.url".equals(propertyName)) continue;
            String value = environment.getProperty(propertyName);
            if (!primaryUrl.equals(value)) {
                throw new IllegalStateException("Conflicting DataSource URL property detected: " + propertyName);
            }
        }
        if (environment.containsProperty("spring.datasource.jndi-name")) {
            throw new IllegalStateException("JNDI DataSource configuration is forbidden for local PostgreSQL tests.");
        }
    }
}
