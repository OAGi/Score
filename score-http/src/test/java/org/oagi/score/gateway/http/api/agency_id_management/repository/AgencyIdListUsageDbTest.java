package org.oagi.score.gateway.http.api.agency_id_management.repository;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.impl.DataSourceConnectionProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListValueManifestId;
import org.oagi.score.gateway.http.api.agency_id_management.repository.jooq.JooqAgencyIdListQueryRepository;
import org.oagi.score.gateway.http.api.code_list_management.repository.jooq.JooqCodeListQueryRepository;
import org.oagi.score.gateway.http.api.release_management.repository.flyway.FlywaySchemaMigrator;
import org.oagi.score.gateway.http.api.release_management.repository.jooq.JooqReleasePackageLoadCommandRepository;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;

import java.math.BigInteger;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * Which components use a value of an Agency ID List and are not in WIP, and whether the Agency ID List of a value is
 * deleted, against a MariaDB of the version the application runs on. The rows hold only what the queries read.
 */
@Testcontainers(disabledWithoutDocker = true)
class AgencyIdListUsageDbTest {

    @Container
    static final MariaDBContainer MARIADB = new MariaDBContainer("mariadb:11.8").withUsername("root");

    private static final String SCHEMA = "agency_usage";

    private static HikariDataSource pool;
    private static JooqAgencyIdListQueryRepository agencyQuery;
    private static JooqCodeListQueryRepository codeListQuery;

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
        DSLContext dsl = DSL.using(new DataSourceConnectionProvider(pool), SQLDialect.MARIADB);
        var flyway = org.flywaydb.core.Flyway.configure().locations("classpath:db/migration").load().getConfiguration();
        new JooqReleasePackageLoadCommandRepository(dsl, null, null, new FlywaySchemaMigrator(pool, flyway))
                .migrateSchema(SCHEMA, null);

        RepositoryFactory factory = mock(RepositoryFactory.class);
        org.mockito.Mockito.when(factory.agencyIdListQueryRepository(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new JooqAgencyIdListQueryRepository(dsl, null, factory));
        agencyQuery = new JooqAgencyIdListQueryRepository(dsl, null, factory);
        codeListQuery = new JooqCodeListQueryRepository(dsl, null, factory);

        // Agency ID List 1 (WIP) with the value manifest 11; 2 (Deleted) with 21.
        // Code Lists: 101 WIP, 102 Draft, 103 Deleted use 11; 104 Published uses 21.
        // Agency ID Lists based on a value of 1: 3 WIP and 4 Published (through the value manifest of the list).
        for (String sql : List.of(
                "INSERT INTO agency_id_list (agency_id_list_id, name, state) VALUES "
                        + "(1, 'List One', 'WIP'), (2, 'List Two', 'Deleted'), "
                        + "(3, 'List Three', 'WIP'), (4, 'List Four', 'Published')",
                "INSERT INTO agency_id_list_manifest "
                        + "(agency_id_list_manifest_id, agency_id_list_id, agency_id_list_value_manifest_id) VALUES "
                        + "(1, 1, NULL), (2, 2, NULL), (3, 3, 11), (4, 4, 11)",
                "INSERT INTO agency_id_list_value (agency_id_list_value_id, value) VALUES (1, 'A'), (2, 'B')",
                "INSERT INTO agency_id_list_value_manifest "
                        + "(agency_id_list_value_manifest_id, agency_id_list_value_id, agency_id_list_manifest_id) VALUES "
                        + "(11, 1, 1), (21, 2, 2)",
                "INSERT INTO code_list (code_list_id, name, state) VALUES "
                        + "(101, 'Wip Code List', 'WIP'), (102, 'Draft Code List', 'Draft'), "
                        + "(103, 'Deleted Code List', 'Deleted'), (104, 'Published Code List', 'Published')",
                "INSERT INTO code_list_manifest (code_list_manifest_id, code_list_id, agency_id_list_value_manifest_id) VALUES "
                        + "(101, 101, 11), (102, 102, 11), (103, 103, 11), (104, 104, 21)")) {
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
    void everyUserOfTheValuesIsFound() {
        assertEquals(List.of("Code List 'Deleted Code List'", "Code List 'Draft Code List'",
                        "Code List 'Wip Code List'", "Agency ID List 'List Four'", "Agency ID List 'List Three'"),
                agencyQuery.getComponentsUsingValuesOf(new AgencyIdListManifestId(BigInteger.ONE)));
    }

    @Test
    void onlyTheUsersBeyondWipAreFoundForADeletion() {
        assertEquals(List.of("Code List 'Draft Code List'", "Agency ID List 'List Four'"),
                agencyQuery.getComponentsBeyondWipUsingValuesOf(new AgencyIdListManifestId(BigInteger.ONE)));
    }

    @Test
    void aListThatNothingUsesHasNoUsers() {
        var listThree = new AgencyIdListManifestId(BigInteger.valueOf(3));

        assertTrue(agencyQuery.getComponentsBeyondWipUsingValuesOf(listThree).isEmpty());
    }

    @Test
    void theNameOfTheListIsGivenOnlyWhenItIsDeleted() {
        var valueOfDeletedList = new AgencyIdListValueManifestId(BigInteger.valueOf(21));
        var valueOfWipList = new AgencyIdListValueManifestId(BigInteger.valueOf(11));

        assertEquals("List Two", codeListQuery.getDeletedAgencyIdListName(valueOfDeletedList));
        assertNull(codeListQuery.getDeletedAgencyIdListName(valueOfWipList));
        assertNull(codeListQuery.getDeletedAgencyIdListName(null));
    }
}
