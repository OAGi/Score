package org.oagi.score.gateway.http.api.bie_management.repository.jooq;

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
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListFilterCriteria;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseCountRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.TestDataSource;
import org.oagi.score.gateway.http.common.model.AccessPrivilege;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * How many BIEs each release has ({@code getBieCountList}), which decides the branches that the screens that choose among
 * existing BIEs offer: what a screen's list always applies counts as it does in the list (what the requester can view, the
 * property terms and the BIEs left out), and, for Assign Business Term, only the BIEs that have a business term.
 * Against the development database, inside a transaction that is rolled back:
 * <pre>
 *   mvn test -Drevision=$(cat VERSION) -Dtest=JooqBieCountDbTest -DargLine=-Dscore.bieCount=true
 * </pre>
 * The development database needs three top-level BIEs and the Meta Header and Pagination Response components; the foreign
 * keys are not checked while the test runs. A BIE list shows only the BIEs that have a business context, so only the three
 * BIEs of the test have one, and the numbers are exactly theirs.
 */
@EnabledIfSystemProperty(named = "score.bieCount", matches = "true")
class JooqBieCountDbTest {

    private static TestDataSource dataSource;
    private static Connection connection;
    private static DSLContext dsl;

    private long requester;
    private long otherUser;
    private long first;
    private long second;
    private long third;
    private long context;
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
        List<Long> topLevels = dsl.fetch("select top_level_asbiep_id from top_level_asbiep order by top_level_asbiep_id limit 3")
                .getValues(0, Long.class);
        assumeTrue(users.size() == 2 && topLevels.size() == 3, "the database needs two users and three top-level BIEs");
        requester = users.get(0);
        otherUser = users.get(1);
        first = topLevels.get(0);
        second = topLevels.get(1);
        third = topLevels.get(2);

        release = one("select release_id from top_level_asbiep where top_level_asbiep_id = " + first);
        releaseNum = dsl.fetchOne("select release_num from `release` where release_id = ?", release).get(0, String.class);
        library = LibraryId.from(BigInteger.valueOf(one("select library_id from `release` where release_id = " + release)));
        dsl.execute("update top_level_asbiep set release_id = ? where top_level_asbiep_id in (?, ?)", release, second, third);

        dsl.execute("delete from asbie_bizterm");
        dsl.execute("delete from bbie_bizterm");
        dsl.execute("delete from asbie");
        dsl.execute("delete from bbie");
        dsl.execute("delete from biz_ctx_assignment");
        context = insertBusinessContext("Counted");
        assignContext(first, context);
        assignContext(second, context);
        assignContext(third, context);

        setPropertyTerm(first, "Meta Header");
        setPropertyTerm(second, "Pagination Response");
        setPropertyTerm(third, null);

        // Every BIE can be viewed until a test says otherwise.
        for (long topLevel : List.of(first, second, third)) {
            setOwnerAndState(topLevel, otherUser, "Production");
        }
    }

    @AfterEach
    void discard() throws SQLException {
        connection.rollback();
        dsl.execute("SET FOREIGN_KEY_CHECKS = 1");
    }

    @Test
    void aBieCountsOnceHoweverManyBusinessContextsItHas() {
        assignContext(first, insertBusinessContext("Another"));

        assertCount(3, criteria -> criteria);
    }

    @Test
    void whatTheRequesterCanViewIsInQaOrProductionOrTheRequestersOwn() {
        setOwnerAndState(first, otherUser, "WIP");
        setOwnerAndState(second, otherUser, "QA");
        setOwnerAndState(third, requester, "WIP");

        assertCount(3, criteria -> criteria);
        assertCount(2, criteria -> criteria.access(AccessPrivilege.CanView));

        // A BIE that is still being made is not there to view, not even for its owner.
        setOwnerAndState(third, requester, "Initiating");

        assertCount(1, criteria -> criteria.access(AccessPrivilege.CanView));
    }

    @Test
    void theBiesOfThePropertyTermsLeftOutAreNotCounted() {
        assertCount(2, criteria -> criteria.excludePropertyTermList(List.of("Meta Header")));
        assertCount(1, criteria -> criteria.excludePropertyTermList(List.of("Meta Header", "Pagination Response")));
    }

    @Test
    void theBiesLeftOutAreNotCounted() {
        assertCount(2, criteria -> criteria.excludeTopLevelAsbiepIdList(List.of(topLevelId(second))));
    }

    @Test
    void aReleaseWithNothingToCountIsLeftOut() {
        var counts = bies().getBieCountList(criteria(List.of()).excludeTopLevelAsbiepIdList(
                List.of(topLevelId(first), topLevelId(second), topLevelId(third))).build(), false);

        assertEquals(List.of(), counts);
    }

    @Test
    void onlyTheBiesWithABusinessTermAreCountedEachOnce() {
        assertEquals(0, countOfRelease(criteria(List.of()).build(), true));

        // A term on a BBIE alone, then one on an ASBIE alone of another BIE; the third BIE has a node without a term.
        insertNode("bbie", third, "ASCCP-1>ACC-1>BCC-1");
        assignToBbie(insertNode("bbie", first, "ASCCP-1>ACC-1>BCC-1"));
        assertEquals(1, countOfRelease(criteria(List.of()).build(), true), "a term on a BBIE counts");

        assignToAsbie(insertNode("asbie", second, "ASCCP-1>ACC-1>ASCC-1"));
        assertEquals(2, countOfRelease(criteria(List.of()).build(), true), "a term on an ASBIE counts");

        assignToAsbie(insertNode("asbie", first, "ASCCP-1>ACC-1>ASCC-1"));
        assertEquals(2, countOfRelease(criteria(List.of()).build(), true), "a BIE counts once, however many terms it has");
    }

    // ----- what is counted -----

    /** The number is the expected one, and it is the total of the list with the same criteria in that release. */
    private void assertCount(int expected, UnaryOperator<BieListFilterCriteria.Builder> fixed) {
        var ofRelease = List.of(ReleaseId.from(BigInteger.valueOf(release)));

        assertEquals(expected, countOfRelease(fixed.apply(criteria(List.of())).build(), false), "the number");
        assertEquals(expected,
                bies().getBieList(fixed.apply(criteria(ofRelease)).build(), new PageRequest(0, 1, List.of())).count(),
                "the total of the list");
    }

    private int countOfRelease(BieListFilterCriteria criteria, boolean withBusinessTerm) {
        return bies().getBieCountList(criteria, withBusinessTerm).stream()
                .filter(c -> c.releaseNum().equals(releaseNum))
                .mapToInt(ReleaseCountRecord::count).sum();
    }

    private BieListFilterCriteria.Builder criteria(List<ReleaseId> releases) {
        return BieListFilterCriteria.builder(library, releases);
    }

    private JooqBieQueryRepository bies() {
        var user = new ScoreUser(new UserId(BigInteger.valueOf(requester)), "tester", "Tester", "tester@example.com", true,
                List.of(ScoreRole.END_USER));
        return new JooqBieQueryRepository(dsl, user, new RepositoryFactory(dsl));
    }

    private static TopLevelAsbiepId topLevelId(long topLevel) {
        return TopLevelAsbiepId.from(BigInteger.valueOf(topLevel));
    }

    // ----- rows -----

    private void setOwnerAndState(long topLevel, long owner, String state) {
        dsl.execute("update top_level_asbiep set owner_user_id = ?, state = ? where top_level_asbiep_id = ?",
                owner, state, topLevel);
    }

    /** Bases the BIE on a component of the property term; {@code null} for one that no screen leaves out. */
    private void setPropertyTerm(long topLevel, String propertyTerm) {
        String condition = (propertyTerm != null) ?
                "a.property_term = '" + propertyTerm + "'" :
                "a.property_term not in ('Meta Header', 'Pagination Response')";
        var manifest = dsl.fetchOne("select m.asccp_manifest_id from asccp_manifest m join asccp a on a.asccp_id = m.asccp_id "
                + "where " + condition + " order by m.asccp_manifest_id limit 1");
        assumeTrue(manifest != null, "the database needs a component of the property term " + propertyTerm);
        dsl.execute("update asbiep set based_asccp_manifest_id = ? where asbiep_id = "
                + "(select asbiep_id from top_level_asbiep where top_level_asbiep_id = ?)", manifest.get(0, Long.class), topLevel);
    }

    private long insertBusinessContext(String name) {
        dsl.execute("insert into biz_ctx (guid, name, created_by, last_updated_by, creation_timestamp, last_update_timestamp) "
                + "values (?, ?, ?, ?, now(6), now(6))", guid(), name, requester, requester);
        return one("select last_insert_id()");
    }

    private void assignContext(long topLevel, long businessContext) {
        dsl.execute("insert into biz_ctx_assignment (biz_ctx_id, top_level_asbiep_id) values (?, ?)", businessContext, topLevel);
    }

    /** An ASBIE or a BBIE ({@code table}) of the BIE; it stands for a node, and not for a whole one. */
    private long insertNode(String table, long topLevel, String path) {
        boolean asbie = table.equals("asbie");
        dsl.execute("insert into " + table + " (guid, " + (asbie ? "based_ascc_manifest_id" : "based_bcc_manifest_id")
                        + ", path, hash_path, from_abie_id, " + (asbie ? "to_asbiep_id" : "to_bbiep_id")
                        + ", cardinality_min, cardinality_max, is_nillable, is_used, created_by, last_updated_by, "
                        + "creation_timestamp, last_update_timestamp, seq_key, owner_top_level_asbiep_id) "
                        + "values (?, 1, ?, ?, 1, 1, 0, 1, 0, 1, ?, ?, now(6), now(6), 1, ?)",
                guid(), path, String.format("%064x", new BigInteger(1, path.getBytes())), requester, requester, topLevel);
        return one("select last_insert_id()");
    }

    private void assignToBbie(long bbieId) {
        assign("bcc_bizterm", "bcc_id", "bbie_bizterm", "bbie_id", bbieId);
    }

    private void assignToAsbie(long asbieId) {
        assign("ascc_bizterm", "ascc_id", "asbie_bizterm", "asbie_id", asbieId);
    }

    /** A new business term on the node: the link of the term to the component, then the assignment on the node. */
    private void assign(String linkTable, String componentColumn, String assignmentTable, String nodeColumn, long nodeId) {
        dsl.execute("insert into business_term (guid, business_term, external_ref_uri, created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) values (?, ?, 'http://example.com/bt', ?, ?, now(6), now(6))",
                guid(), "counted-" + UUID.randomUUID(), requester, requester);
        long term = one("select last_insert_id()");
        dsl.execute("insert into " + linkTable + " (business_term_id, " + componentColumn + ", created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) values (?, 1, ?, ?, now(6), now(6))", term, requester, requester);
        long link = one("select last_insert_id()");
        dsl.execute("insert into " + assignmentTable + " (" + linkTable + "_id, " + nodeColumn + ", primary_indicator, "
                + "created_by, last_updated_by, creation_timestamp, last_update_timestamp) "
                + "values (?, ?, 0, ?, ?, now(6), now(6))", link, nodeId, requester, requester);
    }

    private static long one(String sql) {
        return dsl.fetchOne(sql).get(0, Long.class);
    }

    private static String guid() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
