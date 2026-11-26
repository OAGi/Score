package org.oagi.score.gateway.http.api.comment_management.repository;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.impl.DataSourceConnectionProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.comment_management.model.CommentId;
import org.oagi.score.gateway.http.api.comment_management.model.CommentRecord;
import org.oagi.score.gateway.http.api.comment_management.repository.jooq.JooqCommentQueryRepository;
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
 * What the queries give of a comment that is hidden (deleted while it has replies): it is told as hidden, and its text,
 * which the table keeps, is not given out. Against a MariaDB of the version the application runs on.
 */
@Testcontainers(disabledWithoutDocker = true)
class JooqCommentQueryRepositoryDbTest {

    @Container
    static final MariaDBContainer MARIADB = new MariaDBContainer("mariadb:11.8").withUsername("root");

    private static final String SCHEMA = "comment_hidden";
    private static final String REFERENCE = "ACC-1";

    private static HikariDataSource pool;
    private static JooqCommentQueryRepository query;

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

        query = new JooqCommentQueryRepository(dsl, null, mock(RepositoryFactory.class));

        // Comment 1 is hidden and has the reply 2; comment 3 is plain; comment 4 is deleted.
        for (String sql : List.of(
                "INSERT INTO app_user (app_user_id, login_id, name, is_developer, is_admin, is_enabled) "
                        + "VALUES (900, 'writer', 'Writer', 0, 0, 1)",
                "INSERT INTO comment (comment_id, reference, comment, is_hidden, is_deleted, prev_comment_id, created_by, "
                        + "creation_timestamp, last_update_timestamp) VALUES "
                        + "(1, 'ACC-1', 'secret text', 1, 0, NULL, 900, NOW(), NOW()), "
                        + "(2, 'ACC-1', 'a reply', 0, 0, 1, 900, NOW(), NOW()), "
                        + "(3, 'ACC-1', 'plain text', 0, 0, NULL, 900, NOW(), NOW()), "
                        + "(4, 'ACC-1', 'removed', 0, 1, NULL, 900, NOW(), NOW())")) {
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

    private static String textOf(List<CommentRecord> comments, CommentId commentId) {
        return comments.stream().filter(c -> c.commentId().equals(commentId)).findFirst().orElseThrow().text();
    }

    private static CommentId id(long value) {
        return new CommentId(BigInteger.valueOf(value));
    }

    @Test
    void theListGivesNoTextOfAHiddenComment() {
        List<CommentRecord> comments = query.getCommentsByReference(REFERENCE);

        assertEquals(3, comments.size());
        CommentRecord hidden =
                comments.stream().filter(c -> c.commentId().equals(id(1))).findFirst().orElseThrow();
        assertTrue(hidden.hidden());
        assertNull(hidden.text());
        assertEquals("writer", hidden.created().who().loginId());
    }

    @Test
    void theOtherCommentsKeepTheirText() {
        List<CommentRecord> comments = query.getCommentsByReference(REFERENCE);

        assertEquals("a reply", textOf(comments, id(2)));
        assertEquals("plain text", textOf(comments, id(3)));
        assertTrue(comments.stream().noneMatch(c -> c.commentId().equals(id(4))));
    }

    @Test
    void theLookupByIdGivesNoTextOfAHiddenComment() {
        CommentRecord hidden = query.getCommentByCommentId(id(1));

        assertTrue(hidden.hidden());
        assertNull(hidden.text());
        assertEquals("plain text", query.getCommentByCommentId(id(3)).text());
    }

    @Test
    void theTableKeepsTheText() {
        DSLContext dsl = DSL.using(new DataSourceConnectionProvider(pool), SQLDialect.MARIADB);

        assertEquals("secret text", dsl.fetchValue("SELECT comment FROM comment WHERE comment_id = 1"));
    }
}
