package org.oagi.score.gateway.http.api.module_management.repository.jooq;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.impl.DataSourceConnectionProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleId;
import org.oagi.score.gateway.http.api.module_management.model.ModuleSetReleaseId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.release_management.repository.flyway.FlywaySchemaMigrator;
import org.oagi.score.gateway.http.api.release_management.repository.jooq.JooqReleasePackageLoadCommandRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;

import java.math.BigInteger;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * The module paths that copying the CC assignment of a Module Set Release takes the module of, and that the copy still puts
 * the module that the path is looked up to. The rows hold only what the queries read: the ACC kind stands for the others,
 * which are built the same way.
 */
@Testcontainers(disabledWithoutDocker = true)
class ModuleManifestCopyDbTest {

    @Container
    static final MariaDBContainer MARIADB = new MariaDBContainer("mariadb:11.8").withUsername("root");

    private static final String SCHEMA = "module_copy";

    private static HikariDataSource pool;
    private static DSLContext dsl;
    private static JooqModuleManifestCommandRepository manifests;

    private static ModuleSetReleaseId msr(long id) {
        return new ModuleSetReleaseId(BigInteger.valueOf(id));
    }

    private static ReleaseId release(long id) {
        return new ReleaseId(BigInteger.valueOf(id));
    }

    @BeforeAll
    static void migrate() throws Exception {
        try (Connection root = DriverManager.getConnection(MARIADB.getJdbcUrl(), "root", MARIADB.getPassword());
             Statement statement = root.createStatement()) {
            statement.execute("CREATE DATABASE `" + SCHEMA + "`");
        }
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:mariadb://" + MARIADB.getHost() + ":" + MARIADB.getMappedPort(3306) + "/" + SCHEMA
                + "?sessionVariables=foreign_key_checks=0,sql_mode=''");
        config.setUsername("root");
        config.setPassword(MARIADB.getPassword());
        config.setMaximumPoolSize(2);
        pool = new HikariDataSource(config);
        dsl = DSL.using(new DataSourceConnectionProvider(pool), SQLDialect.MARIADB);
        var flyway = org.flywaydb.core.Flyway.configure().locations("classpath:db/migration").load().getConfiguration();
        new JooqReleasePackageLoadCommandRepository(dsl, null, null, new FlywaySchemaMigrator(pool, flyway))
                .migrateSchema(SCHEMA, null);

        ScoreUser developer = new ScoreUser(new UserId(BigInteger.ONE), "dev", "Developer", null, false,
                List.of(ScoreRole.DEVELOPER));
        manifests = new JooqModuleManifestCommandRepository(dsl, developer, mock(RepositoryFactory.class));

        // Releases 1 (base) and 2 (target). Two ACCs of the same GUID, one in each release, and ACC 'Z' only in release 1.
        // The base Module Set Release 100 assigns them to the modules 500 (Model/A.xsd), 501 (Model/B.xsd), 502 (Model/Z.xsd).
        for (String sql : List.of(
                "INSERT INTO acc (acc_id, guid) VALUES (1, 'guid-a'), (2, 'guid-a'), (3, 'guid-b'), (4, 'guid-b'), (5, 'guid-z')",
                "INSERT INTO acc_manifest (acc_manifest_id, acc_id, release_id) VALUES "
                        + "(11, 1, 1), (22, 2, 2), (13, 3, 1), (24, 4, 2), (15, 5, 1)",
                "INSERT INTO module (module_id, module_set_id, path) VALUES "
                        + "(500, 1, 'Model/A.xsd'), (501, 1, 'Model/B.xsd'), (502, 1, 'Model/Z.xsd'), (600, 2, 'Model/A.xsd')",
                "INSERT INTO module_acc_manifest (module_set_release_id, acc_manifest_id, module_id) VALUES "
                        + "(100, 11, 500), (100, 13, 501), (100, 15, 502)")) {
            dsl.execute(sql);
        }
    }

    @AfterAll
    static void close() throws Exception {
        pool.close();
        try (Connection root = DriverManager.getConnection(MARIADB.getJdbcUrl(), "root", MARIADB.getPassword());
             Statement statement = root.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS `" + SCHEMA + "`");
        }
    }

    @Test
    void theModulePathsAreThoseOfTheAssignmentsTheReleaseHasAComponentFor() {
        // ACC 'Z' has no component in release 2, so its module is not copied and its path is not needed.
        assertEquals(List.of("Model/A.xsd", "Model/B.xsd"), manifests.getModulePathsToCopy(msr(100), release(2)));
    }

    @Test
    void aReleaseWithNoComponentOfTheAssignmentsNeedsNoPath() {
        assertTrue(manifests.getModulePathsToCopy(msr(100), release(9)).isEmpty());
        assertTrue(manifests.getModulePathsToCopy(msr(999), release(2)).isEmpty());
    }

    @Test
    void theCopyPutsTheModuleThatThePathIsLookedUpTo() {
        Map<String, ModuleId> target = Map.of(
                "Model/A.xsd", new ModuleId(BigInteger.valueOf(600)),
                "Model/B.xsd", new ModuleId(BigInteger.valueOf(601)));

        manifests.copyAccModuleManifest(msr(200), msr(100), release(2), target::get);

        assertEquals(
                List.of(List.of(22L, 600L), List.of(24L, 601L)),
                dsl.fetch("SELECT acc_manifest_id, module_id FROM module_acc_manifest "
                                + "WHERE module_set_release_id = 200 ORDER BY acc_manifest_id").stream()
                        .map(r -> List.of(r.get(0, Long.class), r.get(1, Long.class))).toList());
    }
}
