package org.oagi.score.gateway.http.common;

import org.testcontainers.mariadb.MariaDBContainer;

/**
 * One MariaDB for all the tests of a run that need a server and make a schema of their own in it: starting a server takes
 * seconds, so they share it. It is started by the first test that asks and removed by Testcontainers when the JVM ends.
 * A test that changes the server itself, or needs it empty, starts a container of its own.
 */
public final class SharedMariaDb {

    private static MariaDBContainer instance;

    private SharedMariaDb() {
    }

    /** A database of the server, for a test that needs the name of the application's own; it is there until the JVM ends. */
    public static void createDatabase(String name) {
        MariaDBContainer container = get();
        try (java.sql.Connection root = java.sql.DriverManager.getConnection(container.getJdbcUrl(), "root", container.getPassword());
             java.sql.Statement statement = root.createStatement()) {
            statement.execute("CREATE DATABASE IF NOT EXISTS `" + name + "`");
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public static synchronized MariaDBContainer get() {
        if (instance == null) {
            MariaDBContainer container = new MariaDBContainer("mariadb:11.8").withUsername("root");
            container.start();
            instance = container;
        }
        return instance;
    }
}
