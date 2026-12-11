package io.github.muszkarol.recanta.commons.tenancy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Hands out PostgreSQL connections carrying the bound tenant in {@value #SETTING}, which the row level security
 * policies from {@code db/commons/afterMigrate.sql} compare with each row. Set on every checkout, so a pooled
 * connection never keeps the tenant of its previous user.
 */
public class TenantAwareDataSource extends DelegatingDataSource {

    public static final String SETTING = "recanta.tenant_id";

    private static final String APPLY = "SELECT set_config('" + SETTING + "', ?, false)";

    public TenantAwareDataSource(DataSource target) {
        super(target);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return apply(obtainTargetDataSource().getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return apply(obtainTargetDataSource().getConnection(username, password));
    }

    private static Connection apply(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(APPLY)) {
            statement.setString(1, Objects.requireNonNullElse(TenantScope.current(), ""));
            statement.execute();
            return connection;
        } catch (SQLException | RuntimeException e) {
            try {
                connection.close();
            } catch (SQLException closing) {
                e.addSuppressed(closing);
            }
            throw e;
        }
    }
}
