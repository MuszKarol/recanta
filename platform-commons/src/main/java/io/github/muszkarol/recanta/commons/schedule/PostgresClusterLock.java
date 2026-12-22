package io.github.muszkarol.recanta.commons.schedule;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;

/**
 * Session-level advisory lock on a connection of its own. Postgres releases it when the replica dies, so a crash
 * never leaves the job blocked. Needs a direct connection: a pooler in transaction mode would drop the lock.
 */
public class PostgresClusterLock implements ClusterLock {

    private static final Logger log = LoggerFactory.getLogger(PostgresClusterLock.class);

    private final DataSource dataSource;

    public PostgresClusterLock(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public boolean run(String name, Runnable job) {
        try (Connection connection = dataSource.getConnection()) {
            if (!call(connection, "SELECT pg_try_advisory_lock(hashtextextended(?, 0))", name)) {
                log.debug("Job {} runs on another replica", name);
                return false;
            }
            try {
                job.run();
            } finally {
                call(connection, "SELECT pg_advisory_unlock(hashtextextended(?, 0))", name);
            }
            return true;
        } catch (SQLException e) {
            throw new DataAccessResourceFailureException("Cannot use the lock of job " + name, e);
        }
    }

    private static boolean call(Connection connection, String sql, String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getBoolean(1);
            }
        }
    }
}
