package io.github.muszkarol.recanta.commons.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Runs the real migrations of every service as a non-superuser owner and checks the tenant isolation they get. */
@Tag("extended")
@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class ServiceSchemasRowSecurityIT {

    private static final Path SERVICES = Path.of("..", "services");

    /** Tables that hold no tenant data. */
    private static final Set<String> SHARED_TABLES = Set.of("flyway_schema_history", "outbox_event", "inbox_event");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg18").asCompatibleSubstituteFor("postgres"));

    @BeforeAll
    static void createRole() throws SQLException {
        try (Connection admin = admin(); Statement s = admin.createStatement()) {
            s.execute("CREATE ROLE app LOGIN PASSWORD 'app' NOSUPERUSER NOBYPASSRLS");
        }
    }

    static Stream<String> services() throws Exception {
        try (Stream<Path> dirs = Files.list(SERVICES)) {
            return dirs.filter(d -> Files.isDirectory(d.resolve("src/main/resources/db/migration")))
                    .map(d -> d.getFileName().toString()).sorted().toList().stream();
        }
    }

    @ParameterizedTest
    @MethodSource("services")
    void everyTenantTableIsIsolated(String service) throws SQLException {
        JdbcClient jdbc = migrate(service);

        List<String> unprotected = jdbc.sql("""
                SELECT c.relname FROM pg_class c
                JOIN pg_attribute a ON a.attrelid = c.oid AND a.attname = 'tenant_id' AND NOT a.attisdropped
                WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p')
                  AND NOT (c.relrowsecurity AND c.relforcerowsecurity AND EXISTS (
                      SELECT 1 FROM pg_policy p WHERE p.polrelid = c.oid AND p.polname = 'tenant_isolation'
                        AND pg_get_expr(p.polqual, p.polrelid) LIKE '%recanta.tenant_id%'
                        AND pg_get_expr(p.polwithcheck, p.polrelid) LIKE '%recanta.tenant_id%'))
                ORDER BY 1
                """).query(String.class).list();

        assertThat(unprotected).as(service).isEmpty();
    }

    /** A table without tenant_id must hang off a tenant table, so its rows are only reached through a checked parent. */
    @ParameterizedTest
    @MethodSource("services")
    void tablesWithoutATenantBelongToATenantTable(String service) throws SQLException {
        JdbcClient jdbc = migrate(service);

        List<String> orphans = jdbc.sql("""
                SELECT c.relname FROM pg_class c
                WHERE c.relnamespace = 'public'::regnamespace AND c.relkind IN ('r', 'p')
                  AND NOT EXISTS (SELECT 1 FROM pg_attribute a WHERE a.attrelid = c.oid
                                  AND a.attname = 'tenant_id' AND NOT a.attisdropped)
                  AND NOT EXISTS (SELECT 1 FROM pg_constraint fk
                                  JOIN pg_attribute pa ON pa.attrelid = fk.confrelid AND pa.attname = 'tenant_id'
                                  WHERE fk.conrelid = c.oid AND fk.contype = 'f')
                ORDER BY 1
                """).query(String.class).list();

        assertThat(orphans).as(service).allMatch(t -> SHARED_TABLES.contains(t) || t.startsWith("flyway_"));
    }

    @ParameterizedTest
    @MethodSource("services")
    void theServiceRoleCannotSkipThePolicies(String service) throws SQLException {
        JdbcClient jdbc = migrate(service);

        assertThat(jdbc.sql("SELECT rolsuper OR rolbypassrls FROM pg_roles WHERE rolname = current_user")
                .query(Boolean.class).single()).isFalse();
    }

    private static JdbcClient migrate(String service) throws SQLException {
        String database = service.replace('-', '_');
        try (Connection admin = admin(); Statement s = admin.createStatement()) {
            if (!s.executeQuery("SELECT 1 FROM pg_database WHERE datname = '" + database + "'").next()) {
                s.execute("CREATE DATABASE " + database + " OWNER app");
            }
        }
        // As in deploy/compose/postgres/init-databases.sh: pgvector needs a superuser to install.
        try (Connection admin = admin(database); Statement s = admin.createStatement()) {
            s.execute("CREATE EXTENSION IF NOT EXISTS vector");
        }
        var ds = new PGSimpleDataSource();
        ds.setUrl(url(database));
        ds.setUser("app");
        ds.setPassword("app");
        Flyway.configure().dataSource(ds)
                .locations("classpath:db/commons",
                        "filesystem:" + SERVICES.resolve(service).resolve("src/main/resources/db/migration"))
                .load().migrate();
        return JdbcClient.create(ds);
    }

    private static Connection admin() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static Connection admin(String database) throws SQLException {
        return DriverManager.getConnection(url(database), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static String url(String database) {
        return POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/" + database + "$1");
    }
}
