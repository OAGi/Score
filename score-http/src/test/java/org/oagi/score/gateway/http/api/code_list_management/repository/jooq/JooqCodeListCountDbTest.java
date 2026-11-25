package org.oagi.score.gateway.http.api.code_list_management.repository.jooq;

import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseCountRecord;
import org.oagi.score.gateway.http.common.TestDataSource;
import org.oagi.score.gateway.http.common.model.AccessPrivilege;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * How many code lists each release has ({@code getCodeListCountList}, which decides the branches that Uplift Code List offers): all of them, or only
 * those that a screen's list always keeps (what the requester can view, of end users).
 * Against the development database, inside a transaction that is rolled back:
 * <pre>
 *   mvn test -Drevision=$(cat VERSION) -Dtest=JooqCodeListCountDbTest -DargLine=-Dscore.codeListCount=true
 * </pre>
 */
@EnabledIfSystemProperty(named = "score.codeListCount", matches = "true")
class JooqCodeListCountDbTest {

    private static TestDataSource dataSource;
    private static Connection connection;
    private static DSLContext dsl;

    private long endUser;
    private long developer;
    private long release;
    private String releaseNum;
    private LibraryId library;

    @BeforeAll
    static void connect() throws SQLException {
        dataSource = TestDataSource.open(2);
        connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        dsl = DSL.using(connection, SQLDialect.MARIADB);
    }

    @AfterAll
    static void disconnect() throws SQLException {
        connection.rollback();
        connection.close();
        dataSource.close();
    }

    @BeforeEach
    void prepare() throws SQLException {
        connection.rollback();
        dsl.execute("SET FOREIGN_KEY_CHECKS = 0");
        List<Long> users = dsl.fetch("select app_user_id from app_user order by app_user_id limit 2").getValues(0, Long.class);
        var firstRelease = dsl.fetchOne("select release_id, library_id from `release` order by release_id limit 1");
        assumeTrue(users.size() == 2 && firstRelease != null, "the database needs two users and a release");
        endUser = users.get(0);
        developer = users.get(1);
        dsl.execute("update app_user set is_developer = 0 where app_user_id = ?", endUser);
        dsl.execute("update app_user set is_developer = 1 where app_user_id = ?", developer);
        release = firstRelease.get(0, Long.class);
        releaseNum = dsl.fetchOne("select release_num from `release` where release_id = ?", release).get(0, String.class);
        library = LibraryId.from(BigInteger.valueOf(firstRelease.get(1, Long.class)));
    }

    @AfterEach
    void discard() throws SQLException {
        connection.rollback();
        dsl.execute("SET FOREIGN_KEY_CHECKS = 1");
    }

    private void insertCodeList(long owner, String state) {
        dsl.execute("insert into code_list (guid, name, list_id, version_id, extensible_indicator, created_by, owner_user_id, "
                + "last_updated_by, creation_timestamp, last_update_timestamp, state) values (?, 'cl', 'id', '1', 0, ?, ?, ?, now(6), now(6), ?)",
                UUID.randomUUID().toString().replace("-", ""), owner, owner, owner, state);
        long codeList = dsl.fetchOne("select last_insert_id()").get(0, Long.class);
        dsl.execute("insert into code_list_manifest (release_id, code_list_id) values (?, ?)", release, codeList);
    }

    private int count(AccessPrivilege access, Boolean ownedByDeveloper) {
        var requester = new ScoreUser(new UserId(BigInteger.valueOf(developer)), "tester", "Tester", "tester@example.com", true,
                List.of(ScoreRole.END_USER));
        return new JooqCodeListQueryRepository(dsl, requester, new RepositoryFactory(dsl))
                .getCodeListCountList(library, access, ownedByDeveloper).stream()
                .filter(c -> c.releaseNum().equals(releaseNum))
                .mapToInt(ReleaseCountRecord::count).sum();
    }

    @Test
    void countsWhatTheListOfTheScreenAlwaysKeeps() {
        int all = count(null, null);
        int viewableOfEndUsers = count(AccessPrivilege.CanView, false);
        insertCodeList(endUser, "Production");
        insertCodeList(endUser, "QA");
        insertCodeList(endUser, "WIP");
        insertCodeList(developer, "Production");

        assertEquals(all + 4, count(null, null));
        assertEquals(viewableOfEndUsers + 2, count(AccessPrivilege.CanView, false),
                "an end user's WIP code list is not viewable by another user, and the developer's is not an end user's");
    }
}
