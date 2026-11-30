package org.oagi.score.gateway.http.api.cc_management.repository.jooq;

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
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListDetailsRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.agency_id_management.repository.jooq.JooqAgencyIdListQueryRepository;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListDetailsRecord;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.code_list_management.repository.jooq.JooqCodeListQueryRepository;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies {@link ManifestHistory#since} and {@link ManifestHistory#lastChanged} parity across ACC, ASCCP, BCCP, DT,
 * Code List, and Agency ID List, and verifies {@link JooqCodeListQueryRepository#getCodeListDetails} and
 * {@link JooqAgencyIdListQueryRepository#getAgencyIdListDetails} return the expected {@code since} and
 * {@code lastChanged} release references against a MariaDB instance with the Flyway schema.
 */
@Testcontainers(disabledWithoutDocker = true)
class ManifestHistoryDbTest {

    @Container
    static final MariaDBContainer MARIADB = new MariaDBContainer("mariadb:11.8").withUsername("root");

    private static final String SCHEMA = "manifest_history_test";
    private static final ScoreUser REQUESTER = new ScoreUser(
            new UserId(BigInteger.ONE), "dev", "Developer", "dev@example.com", true, List.of(ScoreRole.DEVELOPER));

    private static HikariDataSource pool;
    private static DSLContext dsl;
    private static JooqCodeListQueryRepository codeListQuery;
    private static JooqAgencyIdListQueryRepository agencyIdListQuery;

    @BeforeAll
    static void setUp() throws Exception {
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

        RepositoryFactory factory = new RepositoryFactory(dsl);
        codeListQuery = (JooqCodeListQueryRepository) factory.codeListQueryRepository(REQUESTER);
        agencyIdListQuery = (JooqAgencyIdListQueryRepository) factory.agencyIdListQueryRepository(REQUESTER);

        for (String sql : List.of(
                "INSERT INTO app_user (app_user_id, login_id, name, is_developer, is_enabled) VALUES "
                        + "(9001, 'mh_dev', 'Developer', 1, 1)",
                "INSERT INTO library (library_id, name, is_default) VALUES (9001, 'connectSpec', 0)",
                "INSERT INTO `release` (release_id, library_id, guid, release_num, state) VALUES "
                        + "(9001, 9001, 'rel-1', '10.6', 'Published'), "
                        + "(9002, 9001, 'rel-2', '10.7', 'Published'), "
                        + "(9003, 9001, 'rel-3', '10.8', 'Published'), "
                        + "(9004, 9001, 'rel-4', '10.9', 'Published')",
                // Code List records: rec 10 (initial), rec 20 (revised in 10.8), rec 30 (revised in 10.9)
                "INSERT INTO code_list (code_list_id, guid, name, list_id, version_id, state, is_deprecated, extensible_indicator, owner_user_id, created_by, last_updated_by, creation_timestamp, last_update_timestamp) VALUES "
                        + "(10, '11111111111111111111111111111111', 'TestCodeList', 'CL1', '1', 'Published', 0, 0, 9001, 9001, 9001, NOW(), NOW()), "
                        + "(20, '11111111111111111111111111111111', 'TestCodeList', 'CL1', '2', 'Published', 0, 0, 9001, 9001, 9001, NOW(), NOW()), "
                        + "(30, '11111111111111111111111111111111', 'TestCodeList', 'CL1', '3', 'Published', 0, 0, 9001, 9001, 9001, NOW(), NOW())",
                // Chain A (101->102->103->104): r1(rec10) -> r2(rec10, unchanged) -> r3(rec20, changed) -> r4(rec20, unchanged)
                // Chain B (201->202->203->204): r1(rec10) -> r2(rec20, changed) -> r3(rec30, changed) -> r4(rec30, unchanged)
                "INSERT INTO code_list_manifest (code_list_manifest_id, release_id, code_list_id, prev_code_list_manifest_id, next_code_list_manifest_id) VALUES "
                        + "(101, 9001, 10, NULL, 102), (102, 9002, 10, 101, 103), (103, 9003, 20, 102, 104), (104, 9004, 20, 103, NULL), "
                        + "(201, 9001, 10, NULL, 202), (202, 9002, 20, 201, 203), (203, 9003, 30, 202, 204), (204, 9004, 30, 203, NULL)",
                // Agency ID List records: rec 10, rec 20, rec 30
                "INSERT INTO agency_id_list (agency_id_list_id, guid, name, list_id, version_id, state, is_deprecated, owner_user_id, created_by, last_updated_by, creation_timestamp, last_update_timestamp) VALUES "
                        + "(10, '22222222222222222222222222222222', 'TestAgencyIdList', '3055', '1', 'Published', 0, 9001, 9001, 9001, NOW(), NOW()), "
                        + "(20, '22222222222222222222222222222222', 'TestAgencyIdList', '3055', '2', 'Published', 0, 9001, 9001, 9001, NOW(), NOW()), "
                        + "(30, '22222222222222222222222222222222', 'TestAgencyIdList', '3055', '3', 'Published', 0, 9001, 9001, 9001, NOW(), NOW())",
                "INSERT INTO agency_id_list_manifest (agency_id_list_manifest_id, release_id, agency_id_list_id, prev_agency_id_list_manifest_id, next_agency_id_list_manifest_id) VALUES "
                        + "(101, 9001, 10, NULL, 102), (102, 9002, 10, 101, 103), (103, 9003, 20, 102, 104), (104, 9004, 20, 103, NULL), "
                        + "(201, 9001, 10, NULL, 202), (202, 9002, 20, 201, 203), (203, 9003, 30, 202, 204), (204, 9004, 30, 203, NULL)",
                // Identical chains for ACC, ASCCP, BCCP, DT to verify parity
                "INSERT INTO acc_manifest (acc_manifest_id, release_id, acc_id, prev_acc_manifest_id, next_acc_manifest_id) VALUES "
                        + "(101, 9001, 10, NULL, 102), (102, 9002, 10, 101, 103), (103, 9003, 20, 102, 104), (104, 9004, 20, 103, NULL), "
                        + "(201, 9001, 10, NULL, 202), (202, 9002, 20, 201, 203), (203, 9003, 30, 202, 204), (204, 9004, 30, 203, NULL)",
                "INSERT INTO asccp_manifest (asccp_manifest_id, release_id, asccp_id, prev_asccp_manifest_id, next_asccp_manifest_id) VALUES "
                        + "(101, 9001, 10, NULL, 102), (102, 9002, 10, 101, 103), (103, 9003, 20, 102, 104), (104, 9004, 20, 103, NULL), "
                        + "(201, 9001, 10, NULL, 202), (202, 9002, 20, 201, 203), (203, 9003, 30, 202, 204), (204, 9004, 30, 203, NULL)",
                "INSERT INTO bccp_manifest (bccp_manifest_id, release_id, bccp_id, prev_bccp_manifest_id, next_bccp_manifest_id) VALUES "
                        + "(101, 9001, 10, NULL, 102), (102, 9002, 10, 101, 103), (103, 9003, 20, 102, 104), (104, 9004, 20, 103, NULL), "
                        + "(201, 9001, 10, NULL, 202), (202, 9002, 20, 201, 203), (203, 9003, 30, 202, 204), (204, 9004, 30, 203, NULL)",
                "INSERT INTO dt_manifest (dt_manifest_id, release_id, dt_id, prev_dt_manifest_id, next_dt_manifest_id) VALUES "
                        + "(101, 9001, 10, NULL, 102), (102, 9002, 10, 101, 103), (103, 9003, 20, 102, 104), (104, 9004, 20, 103, NULL), "
                        + "(201, 9001, 10, NULL, 202), (202, 9002, 20, 201, 203), (203, 9003, 30, 202, 204), (204, 9004, 30, 203, NULL)"
        )) {
            dsl.execute(sql);
        }
    }

    @AfterAll
    static void tearDown() {
        if (pool != null) {
            pool.close();
        }
    }

    private record ManifestTableSpec(String table, String pk, String prev, String record) {
    }

    private static final List<ManifestTableSpec> ALL_TABLES = List.of(
            new ManifestTableSpec("acc_manifest", "acc_manifest_id", "prev_acc_manifest_id", "acc_id"),
            new ManifestTableSpec("asccp_manifest", "asccp_manifest_id", "prev_asccp_manifest_id", "asccp_id"),
            new ManifestTableSpec("bccp_manifest", "bccp_manifest_id", "prev_bccp_manifest_id", "bccp_id"),
            new ManifestTableSpec("dt_manifest", "dt_manifest_id", "prev_dt_manifest_id", "dt_id"),
            new ManifestTableSpec("code_list_manifest", "code_list_manifest_id", "prev_code_list_manifest_id", "code_list_id"),
            new ManifestTableSpec("agency_id_list_manifest", "agency_id_list_manifest_id", "prev_agency_id_list_manifest_id", "agency_id_list_id")
    );

    @Test
    void sinceAndLastChangedMatchIdenticallyAcrossAllComponentTypes() {
        for (ManifestTableSpec spec : ALL_TABLES) {
            // Chain A: 101(rec10) -> 102(rec10) -> 103(rec20) -> 104(rec20)
            assertEquals(BigInteger.valueOf(101), ManifestHistory.since(dsl, spec.table, spec.pk, spec.prev, BigInteger.valueOf(101)), spec.table);
            assertNull(ManifestHistory.lastChanged(dsl, spec.table, spec.pk, spec.prev, spec.record, BigInteger.valueOf(101)), spec.table);

            assertEquals(BigInteger.valueOf(101), ManifestHistory.since(dsl, spec.table, spec.pk, spec.prev, BigInteger.valueOf(102)), spec.table);
            assertNull(ManifestHistory.lastChanged(dsl, spec.table, spec.pk, spec.prev, spec.record, BigInteger.valueOf(102)), spec.table);

            assertEquals(BigInteger.valueOf(101), ManifestHistory.since(dsl, spec.table, spec.pk, spec.prev, BigInteger.valueOf(103)), spec.table);
            assertEquals(BigInteger.valueOf(102), ManifestHistory.lastChanged(dsl, spec.table, spec.pk, spec.prev, spec.record, BigInteger.valueOf(103)), spec.table);

            assertEquals(BigInteger.valueOf(101), ManifestHistory.since(dsl, spec.table, spec.pk, spec.prev, BigInteger.valueOf(104)), spec.table);
            assertEquals(BigInteger.valueOf(102), ManifestHistory.lastChanged(dsl, spec.table, spec.pk, spec.prev, spec.record, BigInteger.valueOf(104)), spec.table);

            // Chain B: 201(rec10) -> 202(rec20) -> 203(rec30) -> 204(rec30)
            assertEquals(BigInteger.valueOf(201), ManifestHistory.since(dsl, spec.table, spec.pk, spec.prev, BigInteger.valueOf(204)), spec.table);
            assertEquals(BigInteger.valueOf(202), ManifestHistory.lastChanged(dsl, spec.table, spec.pk, spec.prev, spec.record, BigInteger.valueOf(204)), spec.table);

            // Non-existent / null manifest IDs
            assertNull(ManifestHistory.since(dsl, spec.table, spec.pk, spec.prev, null), spec.table);
            assertNull(ManifestHistory.lastChanged(dsl, spec.table, spec.pk, spec.prev, spec.record, null), spec.table);
            assertNull(ManifestHistory.since(dsl, spec.table, spec.pk, spec.prev, BigInteger.valueOf(9999)), spec.table);
            assertNull(ManifestHistory.lastChanged(dsl, spec.table, spec.pk, spec.prev, spec.record, BigInteger.valueOf(9999)), spec.table);
        }
    }

    @Test
    void codeListDetailsReturnsMatchingSinceAndLastChangedReleaseRefs() {
        CodeListDetailsRecord r1 = codeListQuery.getCodeListDetails(new CodeListManifestId(BigInteger.valueOf(101)));
        assertNotNull(r1.since());
        assertEquals(new CodeListManifestId(BigInteger.valueOf(101)), r1.since().codeListManifestId());
        assertEquals("10.6", r1.since().release().releaseNum());
        assertNull(r1.lastChanged());

        CodeListDetailsRecord r2 = codeListQuery.getCodeListDetails(new CodeListManifestId(BigInteger.valueOf(102)));
        assertEquals(new CodeListManifestId(BigInteger.valueOf(101)), r2.since().codeListManifestId());
        assertEquals("10.6", r2.since().release().releaseNum());
        assertNull(r2.lastChanged());

        CodeListDetailsRecord r3 = codeListQuery.getCodeListDetails(new CodeListManifestId(BigInteger.valueOf(103)));
        assertEquals(new CodeListManifestId(BigInteger.valueOf(101)), r3.since().codeListManifestId());
        assertEquals("10.6", r3.since().release().releaseNum());
        assertNotNull(r3.lastChanged());
        assertEquals(new CodeListManifestId(BigInteger.valueOf(102)), r3.lastChanged().codeListManifestId());
        assertEquals("10.7", r3.lastChanged().release().releaseNum());

        CodeListDetailsRecord r4 = codeListQuery.getCodeListDetails(new CodeListManifestId(BigInteger.valueOf(104)));
        assertEquals(new CodeListManifestId(BigInteger.valueOf(101)), r4.since().codeListManifestId());
        assertEquals("10.6", r4.since().release().releaseNum());
        assertNotNull(r4.lastChanged());
        assertEquals(new CodeListManifestId(BigInteger.valueOf(102)), r4.lastChanged().codeListManifestId());
        assertEquals("10.7", r4.lastChanged().release().releaseNum());

        CodeListDetailsRecord b4 = codeListQuery.getCodeListDetails(new CodeListManifestId(BigInteger.valueOf(204)));
        assertEquals(new CodeListManifestId(BigInteger.valueOf(201)), b4.since().codeListManifestId());
        assertEquals("10.6", b4.since().release().releaseNum());
        assertNotNull(b4.lastChanged());
        assertEquals(new CodeListManifestId(BigInteger.valueOf(202)), b4.lastChanged().codeListManifestId());
        assertEquals("10.7", b4.lastChanged().release().releaseNum());
    }

    @Test
    void agencyIdListDetailsReturnsMatchingSinceAndLastChangedReleaseRefs() {
        AgencyIdListDetailsRecord r1 = agencyIdListQuery.getAgencyIdListDetails(new AgencyIdListManifestId(BigInteger.valueOf(101)));
        assertNotNull(r1.since());
        assertEquals(new AgencyIdListManifestId(BigInteger.valueOf(101)), r1.since().agencyIdListManifestId());
        assertEquals("10.6", r1.since().release().releaseNum());
        assertNull(r1.lastChanged());

        AgencyIdListDetailsRecord r2 = agencyIdListQuery.getAgencyIdListDetails(new AgencyIdListManifestId(BigInteger.valueOf(102)));
        assertEquals(new AgencyIdListManifestId(BigInteger.valueOf(101)), r2.since().agencyIdListManifestId());
        assertEquals("10.6", r2.since().release().releaseNum());
        assertNull(r2.lastChanged());

        AgencyIdListDetailsRecord r3 = agencyIdListQuery.getAgencyIdListDetails(new AgencyIdListManifestId(BigInteger.valueOf(103)));
        assertEquals(new AgencyIdListManifestId(BigInteger.valueOf(101)), r3.since().agencyIdListManifestId());
        assertEquals("10.6", r3.since().release().releaseNum());
        assertNotNull(r3.lastChanged());
        assertEquals(new AgencyIdListManifestId(BigInteger.valueOf(102)), r3.lastChanged().agencyIdListManifestId());
        assertEquals("10.7", r3.lastChanged().release().releaseNum());

        AgencyIdListDetailsRecord r4 = agencyIdListQuery.getAgencyIdListDetails(new AgencyIdListManifestId(BigInteger.valueOf(104)));
        assertEquals(new AgencyIdListManifestId(BigInteger.valueOf(101)), r4.since().agencyIdListManifestId());
        assertEquals("10.6", r4.since().release().releaseNum());
        assertNotNull(r4.lastChanged());
        assertEquals(new AgencyIdListManifestId(BigInteger.valueOf(102)), r4.lastChanged().agencyIdListManifestId());
        assertEquals("10.7", r4.lastChanged().release().releaseNum());

        AgencyIdListDetailsRecord b4 = agencyIdListQuery.getAgencyIdListDetails(new AgencyIdListManifestId(BigInteger.valueOf(204)));
        assertEquals(new AgencyIdListManifestId(BigInteger.valueOf(201)), b4.since().agencyIdListManifestId());
        assertEquals("10.6", b4.since().release().releaseNum());
        assertNotNull(b4.lastChanged());
        assertEquals(new AgencyIdListManifestId(BigInteger.valueOf(202)), b4.lastChanged().agencyIdListManifestId());
        assertEquals("10.7", b4.lastChanged().release().releaseNum());
    }
}
