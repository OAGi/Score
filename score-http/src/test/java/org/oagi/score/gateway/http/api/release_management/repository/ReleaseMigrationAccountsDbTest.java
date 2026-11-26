package org.oagi.score.gateway.http.api.release_management.repository;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.impl.DataSourceConnectionProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseState;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.repository.flyway.FlywaySchemaMigrator;
import org.oagi.score.gateway.http.api.release_management.repository.jooq.JooqReleasePackageLoadCommandRepository;
import org.oagi.score.gateway.http.api.release_management.service.MigrationScriptGenerator;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.springframework.core.io.DefaultResourceLoader;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;

import java.io.File;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What of the accounts of the developers goes into a migration script, and what a load of a package does with the accounts that the
 * database has, against a MariaDB of the version the application runs on.
 */
@Testcontainers(disabledWithoutDocker = true)
class ReleaseMigrationAccountsDbTest {

    @Container
    static final MariaDBContainer MARIADB = new MariaDBContainer("mariadb:11.8").withUsername("root");

    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static final long DELTA = 100000000L;

    private static final org.flywaydb.core.api.configuration.Configuration APPLICATION_FLYWAY =
            org.flywaydb.core.Flyway.configure().locations("classpath:db/migration").load().getConfiguration();

    private final List<String> made = new ArrayList<>();
    private final List<HikariDataSource> pools = new ArrayList<>();
    private Connection root;

    @AfterEach
    void drop() throws Exception {
        for (HikariDataSource pool : pools) {
            pool.close();
        }
        for (String schema : made) {
            sql("DROP DATABASE IF EXISTS `" + schema + "`");
        }
        if (root != null) {
            root.close();
        }
    }

    private final class Schema {
        final String name;
        final HikariDataSource pool;
        final DSLContext dsl;
        final JooqReleasePackageLoadCommandRepository command;

        Schema(String prefix) throws Exception {
            name = prefix + "_" + SEQUENCE.incrementAndGet();
            made.add(name);
            sql("CREATE DATABASE `" + name + "`");
            HikariConfig config = new HikariConfig();
            config.setJdbcUrl("jdbc:mariadb://" + MARIADB.getHost() + ":" + MARIADB.getMappedPort(3306) + "/" + name);
            config.setUsername("root");
            config.setPassword(MARIADB.getPassword());
            config.setMaximumPoolSize(4);
            pool = new HikariDataSource(config);
            pools.add(pool);
            dsl = DSL.using(new DataSourceConnectionProvider(pool), SQLDialect.MARIADB);
            command = new JooqReleasePackageLoadCommandRepository(dsl, null, null, new FlywaySchemaMigrator(pool, APPLICATION_FLYWAY));
            command.migrateSchema(name, null);
        }

        /** Sets the account, with the other columns as they are in the call. */
        void account(long id, String loginId, String password, String email, boolean emailVerified, String organization,
                     boolean developer, boolean admin, boolean enabled) throws SQLException {
            sql("INSERT INTO `" + name + "`.`app_user` (`app_user_id`, `login_id`, `password`, `name`, `organization`, `email`, "
                    + "`email_verified`, `email_verified_timestamp`, `is_developer`, `is_admin`, `is_enabled`) VALUES ("
                    + id + ", '" + loginId + "', " + quoted(password) + ", 'Name of " + loginId + "', " + quoted(organization) + ", "
                    + quoted(email) + ", " + (emailVerified ? 1 : 0) + ", " + (emailVerified ? "'2025-01-02 03:04:05'" : "NULL") + ", "
                    + (developer ? 1 : 0) + ", " + (admin ? 1 : 0) + ", " + (enabled ? 1 : 0) + ") "
                    + "ON DUPLICATE KEY UPDATE `login_id` = VALUES(`login_id`), `password` = VALUES(`password`), `name` = VALUES(`name`), "
                    + "`organization` = VALUES(`organization`), `email` = VALUES(`email`), `email_verified` = VALUES(`email_verified`), "
                    + "`email_verified_timestamp` = VALUES(`email_verified_timestamp`), `is_developer` = VALUES(`is_developer`), "
                    + "`is_admin` = VALUES(`is_admin`), `is_enabled` = VALUES(`is_enabled`)");
        }

        String value(long id, String column) throws SQLException {
            return string("SELECT `" + column + "` FROM `" + name + "`.`app_user` WHERE `app_user_id` = " + id);
        }
    }

    private static String quoted(String value) {
        return value == null ? "NULL" : "'" + value + "'";
    }

    private Connection root() throws SQLException {
        if (root == null) {
            root = DriverManager.getConnection("jdbc:mariadb://" + MARIADB.getHost() + ":" + MARIADB.getMappedPort(3306) + "/mysql",
                    "root", MARIADB.getPassword());
        }
        return root;
    }

    private void sql(String sql) throws SQLException {
        try (Statement statement = root().createStatement()) {
            statement.execute(sql);
        }
    }

    private String string(String sql) throws SQLException {
        try (Statement statement = root().createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The migration script
    // ---------------------------------------------------------------------------------------------------------------

    private String script(Schema live) throws Exception {
        ReleaseSummaryRecord release = new ReleaseSummaryRecord(new ReleaseId(BigInteger.valueOf(900)), new LibraryId(BigInteger.ONE), "10.0", ReleaseState.Published);
        ScoreUser user = new ScoreUser(new UserId(BigInteger.ONE), "dev", "Dev", null, false, List.of(ScoreRole.DEVELOPER));
        File zip = new MigrationScriptGenerator(live.dsl, new DefaultResourceLoader(), BigInteger.valueOf(DELTA), false).generate(user, release);
        try (ZipFile entries = new ZipFile(zip)) {
            ZipEntry entry = entries.stream().filter(e -> e.getName().endsWith(".sql")).findFirst().orElseThrow();
            return new String(entries.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            zip.delete();
        }
    }

    private static List<String> insertsInto(String script, String table) {
        String prefix = "INSERT INTO `" + table + "` (";
        return script.lines().filter(line -> line.startsWith(prefix)).toList();
    }

    @Test
    void exportsEveryAccountOfTheRangeWithoutWhatLetsAnyoneSignInAsIt() throws Exception {
        Schema live = new Schema("live");
        live.account(2, "dev.one", "$2a$10$secrethashsecrethashsecrethashsecrethashsecrethash", "dev.one@example.com", true, "Example Org", true, true, true);
        live.account(3, "end.user", "$2a$10$anotherhashanotherhashanotherhashanotherhashanother", "end@example.com", true, "Other Org", false, false, false);
        live.account(DELTA + 1, "new.user", "$2a$10$beyondthelimit", "new@example.com", true, null, false, false, true);

        String script = script(live);

        List<String> inserts = insertsInto(script, "app_user");
        assertEquals(1, inserts.size(), "one statement for the accounts");
        String insert = inserts.get(0);
        assertTrue(insert.startsWith("INSERT INTO `app_user` (`app_user_id`,`login_id`,`password`,`name`,`organization`,`email`,"
                + "`email_verified`,`email_verified_timestamp`,`is_developer`,`is_admin`,`is_enabled`) VALUES "), insert);
        // every account of the range is there, with what the table of the issue says
        assertTrue(insert.contains("(2,'dev.one','','Name of dev.one',NULL,NULL,0,NULL,1,0,1)"), insert);
        assertTrue(insert.contains("(3,'end.user','','Name of end.user',NULL,NULL,0,NULL,0,0,0)"), insert);
        assertFalse(insert.contains("new.user"), "an account of an end user above the limit is not exported");
        for (String secret : new String[]{"secrethash", "anotherhash", "dev.one@example.com", "end@example.com", "Example Org", "Other Org"}) {
            assertFalse(script.contains(secret), "the script has '" + secret + "'");
        }
        // it says that running it directly keeps no account value
        assertTrue(script.contains("Running this script directly against a"), "the header says what a direct run does");
    }

    @Test
    void readsTheColumnsOfTheSchemaInUseOnlyWhenAnotherSchemaHasTheSameTables() throws Exception {
        Schema live = new Schema("live");
        live.account(2, "dev.one", "hash", "dev.one@example.com", true, "Org", true, false, true);
        // A schema that was kept after a load (a backup) has tables of the same names.
        Schema backup = new Schema("backup");
        backup.account(2, "dev.one", "hash", "dev.one@example.com", true, "Org", true, false, true);

        String script = script(live);

        for (String table : new String[]{"acc", "app_user", "dt", "namespace"}) {
            String insert = insertsInto(script, table).stream().findFirst().orElse(null);
            if (insert == null) {
                continue;
            }
            String columns = insert.substring(insert.indexOf('(') + 1, insert.indexOf(") VALUES"));
            List<String> names = List.of(columns.split(","));
            assertEquals(names.size(), names.stream().distinct().count(), "a column is there twice in " + table + ": " + columns);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The load of a package
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    void anExistingDeveloperAccountKeepsTheValuesOfTheDatabaseWhenAPackageIsLoaded() throws Exception {
        Schema served = new Schema("served");
        Schema staging = new Schema("staging");

        // the system account (below 2) is not touched, whatever the two have
        served.account(1, "system", "served-system", null, false, null, true, true, true);
        staging.account(1, "system", "package-system", null, false, null, true, true, true);

        // a developer account that the database has: the package brings it without the secrets
        served.account(10, "dev.same", "$2a$served", "real@example.com", true, "Real Org", true, true, false);
        staging.account(10, "dev.same", "", null, false, null, true, false, true);
        // an older package still has the hash of its own database
        served.account(11, "dev.old", "$2a$served-11", "old@example.com", true, "Old Org", true, false, true);
        staging.account(11, "dev.old", "$2a$package-11", "package@example.com", true, "Package Org", true, true, true);
        // the same number with another login ID is not the same account
        served.account(12, "dev.a", "$2a$served-12", "a@example.com", true, "A", true, false, true);
        staging.account(12, "dev.b", "", null, false, null, true, false, true);
        // an account that is new to the database keeps what the package has
        staging.account(13, "dev.new", "", null, false, null, true, false, true);
        // an account that is not a developer's is not the load's
        served.account(14, "someone", "$2a$served-14", "s@example.com", true, "S", false, false, true);
        staging.account(14, "someone", "$2a$package-14", "p@example.com", true, "P", false, false, true);
        // a developer account that the package has as a developer's and the database does not
        served.account(15, "turned", "$2a$served-15", "t@example.com", true, "T", false, false, true);
        staging.account(15, "turned", "", null, false, null, true, false, true);

        int kept = served.command.keepAccountValues(served.name, staging.name, BigInteger.valueOf(DELTA));

        assertEquals(2, kept);
        assertEquals("$2a$served", staging.value(10, "password"));
        assertEquals("real@example.com", staging.value(10, "email"));
        assertEquals("1", staging.value(10, "email_verified"));
        assertEquals("2025-01-02 03:04:05.000000", staging.value(10, "email_verified_timestamp"));
        assertEquals("Real Org", staging.value(10, "organization"));
        assertEquals("1", staging.value(10, "is_admin"));
        assertEquals("0", staging.value(10, "is_enabled"));
        // what the package says of the account itself is kept
        assertEquals("Name of dev.same", staging.value(10, "name"));
        assertEquals("1", staging.value(10, "is_developer"));

        assertEquals("$2a$served-11", staging.value(11, "password"));
        assertEquals("old@example.com", staging.value(11, "email"));
        assertEquals("0", staging.value(11, "is_admin"));

        assertEquals("", staging.value(12, "password"));
        assertNull(staging.value(12, "email"));
        assertEquals("", staging.value(13, "password"));
        assertEquals("$2a$package-14", staging.value(14, "password"));
        assertEquals("", staging.value(15, "password"));
        assertEquals("package-system", staging.value(1, "password"));
    }

    @Test
    void anAccountWithAnEmptyPasswordCannotSignInWithAPasswordOrCountAsHavingOne() throws Exception {
        Schema staging = new Schema("staging");
        staging.account(10, "dev.same", "", null, false, null, true, false, true);

        // BCrypt does not match an empty stored value, and the application reads a blank value as "no password".
        org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
        assertFalse(encoder.matches("anything", staging.value(10, "password")));
        assertFalse(encoder.matches("", staging.value(10, "password")));
        assertTrue(staging.value(10, "password").isBlank());
        // so the last passkey of such an account cannot be removed: it would be left with no way to sign in
        var passkeys = new org.oagi.score.gateway.http.api.passkey_management.repository.jooq.JooqPasskeyQueryRepository(staging.dsl, null, null);
        assertFalse(passkeys.hasPassword(new UserId(BigInteger.valueOf(10))));
        staging.account(11, "dev.with.password", "$2a$10$something", null, false, null, true, false, true);
        assertTrue(passkeys.hasPassword(new UserId(BigInteger.valueOf(11))));
    }
}
