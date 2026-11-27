package org.oagi.score.gateway.http.api.oas_management.service;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.impl.DataSourceConnectionProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.oas_management.controller.payload.UpdateBieForOasDocRequest;
import org.oagi.score.gateway.http.api.oas_management.model.BieForOasDoc;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocId;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocViolationException;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationId;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationProperties;
import org.oagi.score.gateway.http.api.oas_management.model.OasResourceId;
import org.oagi.score.gateway.http.api.release_management.repository.flyway.FlywaySchemaMigrator;
import org.oagi.score.gateway.http.api.release_management.repository.jooq.JooqReleasePackageLoadCommandRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;

import java.math.BigInteger;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Saving the two rows of an operation together, with the real service and repositories against a MariaDB of the version the
 * application runs on: what is stored of the Tag, the verb and the Operation ID is what the user changed on one of the rows,
 * not what the other row still said. The rows of the tables hold only what the save reads.
 */
@Testcontainers(disabledWithoutDocker = true)
class OpenAPIDocServiceOperationRowsDbTest {

    @Container
    static final MariaDBContainer MARIADB = new MariaDBContainer("mariadb:11.8").withUsername("root");

    private static final String SCHEMA = "oas_rows";

    private static HikariDataSource pool;
    private static DSLContext dsl;
    private static RepositoryFactory factory;
    private static OpenAPIDocService service;
    private static final ScoreUser DEVELOPER = new ScoreUser(new UserId(BigInteger.valueOf(900)), "dev", "Developer",
            null, false, List.of(ScoreRole.DEVELOPER));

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

        factory = new RepositoryFactory(dsl);
        service = new OpenAPIDocService();
        ReflectionTestUtils.setField(service, "repositoryFactory", factory);
    }

    @AfterAll
    static void close() throws Exception {
        pool.close();
        try (Connection root = DriverManager.getConnection(MARIADB.getJdbcUrl(), "root", MARIADB.getPassword());
             Statement statement = root.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS `" + SCHEMA + "`");
        }
    }

    /**
     * Document 1 has the endpoint POST /orders (operation 100: Tag 'Orders', Operation ID createOrder) and GET /orders/{id}
     * (operation 101, no Tag); document 2 has an operation 200 of its own with the Tag 'Billing'.
     */
    @BeforeEach
    void rows() {
        for (String table : List.of("oas_resource_tag", "oas_tag", "oas_operation_security", "oas_request", "oas_response",
                "oas_message_body", "oas_operation", "oas_resource", "oas_doc")) {
            dsl.execute("DELETE FROM " + table);
        }
        for (String sql : List.of(
                "INSERT INTO oas_doc (oas_doc_id, title) VALUES (1, 'Doc One'), (2, 'Doc Two')",
                "INSERT INTO oas_resource (oas_resource_id, oas_doc_id, path) VALUES "
                        + "(10, 1, '/orders'), (11, 1, '/orders/{id}'), (20, 2, '/bills')",
                "INSERT INTO oas_operation (oas_operation_id, oas_resource_id, verb, operation_id) VALUES "
                        + "(100, 10, 'POST', 'createOrder'), (101, 11, 'GET', 'getOrder'), (200, 20, 'GET', 'getBill')",
                "INSERT INTO oas_tag (oas_tag_id, name) VALUES (7, 'Orders'), (8, 'Billing')",
                "INSERT INTO oas_resource_tag (oas_operation_id, oas_tag_id) VALUES (100, 7), (200, 8)")) {
            dsl.execute(sql);
        }
    }

    private static BieForOasDoc row(long operation, long resource, String path, String messageBody, long topLevelAsbiep,
                                    String tag, String verb, String operationId) {
        BieForOasDoc row = new BieForOasDoc();
        row.setOasDocId(new OasDocId(BigInteger.ONE));
        row.setOasResourceId(new OasResourceId(BigInteger.valueOf(resource)));
        row.setOasOperationId(new OasOperationId(BigInteger.valueOf(operation)));
        row.setTopLevelAsbiepId(new TopLevelAsbiepId(BigInteger.valueOf(topLevelAsbiep)));
        row.setMessageBody(messageBody);
        row.setResourceName(path);
        row.setTagName(tag);
        row.setVerb(verb);
        row.setOperationId(operationId);
        return row;
    }

    private static void save(BieForOasDoc... rows) {
        UpdateBieForOasDocRequest request = new UpdateBieForOasDocRequest(DEVELOPER);
        request.setOasDocId(new OasDocId(BigInteger.ONE));
        request.setBieForOasDocList(List.of(rows));
        service.updateDetails(DEVELOPER, request);
    }

    private static List<String> tagsOf(long operation) {
        return dsl.fetch("SELECT t.name FROM oas_resource_tag r JOIN oas_tag t ON r.oas_tag_id = t.oas_tag_id "
                + "WHERE r.oas_operation_id = ? ORDER BY t.name", operation).getValues(0, String.class);
    }

    private static String column(long operation, String column) {
        return dsl.fetchValue("SELECT " + column + " FROM oas_operation WHERE oas_operation_id = ?", operation).toString();
    }

    @Test
    void theTagThatTheRequestRowChangedIsNotWrittenBackByTheResponseRow() {
        save(row(100, 10, "/orders", "Request", 5, "Sales", "POST", "createOrder"),
                row(100, 10, "/orders", "Response", 6, "Orders", "POST", "createOrder"));

        assertEquals(List.of("Sales"), tagsOf(100));
    }

    @Test
    void theTagThatTheResponseRowChangedIsNotWrittenBackEither() {
        save(row(100, 10, "/orders", "Response", 6, "Sales", "POST", "createOrder"),
                row(100, 10, "/orders", "Request", 5, "Orders", "POST", "createOrder"));

        assertEquals(List.of("Sales"), tagsOf(100));
    }

    @Test
    void aTagAddedToAnOperationWithoutOneStays() {
        save(row(101, 11, "/orders/{id}", "Request", 5, "Sales", "GET", "getOrder"),
                row(101, 11, "/orders/{id}", "Response", 6, "", "GET", "getOrder"));

        assertEquals(List.of("Sales"), tagsOf(101));
    }

    @Test
    void aTagThatARowClearedIsGoneAndTheOtherRowDoesNotBringItBack() {
        save(row(100, 10, "/orders", "Request", 5, "", "POST", "createOrder"),
                row(100, 10, "/orders", "Response", 6, "Orders", "POST", "createOrder"));

        assertEquals(List.of(), tagsOf(100));
    }

    @Test
    void theOperationIdThatTheRequestRowChangedIsTheStoredOne() {
        save(row(100, 10, "/orders", "Response", 6, "Orders", "POST", "createOrder"),
                row(100, 10, "/orders", "Request", 5, "Orders", "POST", "submitOrder"));

        assertEquals("submitOrder", column(100, "operation_id"));
    }

    @Test
    void twoDifferentTagsAreRefusedAndTheStoredTagIsKept() {
        assertThrows(OasDocViolationException.class, () -> save(
                row(100, 10, "/orders", "Request", 5, "Sales", "POST", "createOrder"),
                row(100, 10, "/orders", "Response", 6, "Admin", "POST", "createOrder")));

        assertEquals(List.of("Orders"), tagsOf(100));
    }

    @Test
    void theOtherOperationsKeepTheirOwnTags() {
        save(row(100, 10, "/orders", "Request", 5, "Sales", "POST", "createOrder"),
                row(100, 10, "/orders", "Response", 6, "Orders", "POST", "createOrder"),
                row(101, 11, "/orders/{id}", "Response", 7, "Admin", "GET", "getOrder"));

        assertEquals(List.of("Sales"), tagsOf(100));
        assertEquals(List.of("Admin"), tagsOf(101));
    }

    @Test
    void whatTheOperationsAreIsReadForTheOperationsOfTheDocumentOnly() {
        var repository = factory.oasDocCommandRepository(DEVELOPER);
        Map<OasOperationId, OasOperationProperties> found = repository.findOperationProperties(
                new OasDocId(BigInteger.ONE), Set.of(new OasOperationId(BigInteger.valueOf(100)),
                        new OasOperationId(BigInteger.valueOf(101)), new OasOperationId(BigInteger.valueOf(200))));

        assertEquals(2, found.size());
        assertEquals(new OasOperationProperties("Orders", "POST", "createOrder"),
                found.get(new OasOperationId(BigInteger.valueOf(100))));
        assertEquals(new OasOperationProperties(null, "GET", "getOrder"),
                found.get(new OasOperationId(BigInteger.valueOf(101))));
        assertTrue(repository.findOperationProperties(new OasDocId(BigInteger.ONE), Set.of()).isEmpty());
    }
}
