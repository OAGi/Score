package org.oagi.score.gateway.http.api.business_term_management.repository.jooq;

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
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieId;
import org.oagi.score.gateway.http.api.bie_management.repository.jooq.JooqBieQueryRepository;
import org.oagi.score.gateway.http.api.business_term_management.model.BusinessTermId;
import org.oagi.score.gateway.http.api.business_term_management.model.BusinessTermUsageNodeRecord;
import org.oagi.score.gateway.http.api.business_term_management.model.BusinessTermUsageRecord;
import org.oagi.score.gateway.http.common.TestDataSource;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The BIEs a business term is assigned to ({@code getBusinessTermUsageList}, the data of the Where Used dialog of the business
 * term list): which BIEs, how many nodes and assignments each has, the Preferred flag and Type Code of each assignment, the
 * owner, the state and the time of the last update of each BIE, and that the most recently updated BIE comes first.
 * Against the development database, with the rows that the test needs made inside a transaction that is rolled back:
 * <pre>
 *   mvn test -Drevision=$(cat VERSION) -Dtest=JooqBusinessTermUsageDbTest -DargLine=-Dscore.businessTermUsage=true
 * </pre>
 * The development database needs three top-level BIEs (with their ASBIEP, ASCCP and release) and two users; the foreign keys
 * are not checked while the test runs, as the rows it makes stand for the nodes of a BIE and not for a whole one.
 */
@EnabledIfSystemProperty(named = "score.businessTermUsage", matches = "true")
class JooqBusinessTermUsageDbTest {

    private static final ZoneId ZONE = ZoneId.systemDefault();

    private static TestDataSource dataSource;
    private static Connection connection;
    private static DSLContext dsl;

    private long ownerA;
    private long ownerB;
    private long oldest;
    private long middle;
    private long newest;
    private long businessTerm;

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
        ownerA = users.get(0);
        ownerB = users.get(1);
        oldest = topLevels.get(0);
        middle = topLevels.get(1);
        newest = topLevels.get(2);

        dsl.execute("delete from asbie_bizterm");
        dsl.execute("delete from bbie_bizterm");
        dsl.execute("delete from ascc_bizterm");
        dsl.execute("delete from bcc_bizterm");
        dsl.execute("delete from bbie");
        dsl.execute("delete from asbie");
        dsl.execute("delete from biz_ctx_assignment");
        businessTerm = insertBusinessTerm("where-used-a");

        // The most recently updated is the one made last, whatever the order of their ids.
        updateTopLevel(oldest, ownerA, "WIP", "2026-01-10 09:00:00", ownerA);
        updateTopLevel(middle, ownerB, "Production", "2026-03-05 13:45:00", ownerA);
        updateTopLevel(newest, ownerA, "QA", "2026-02-01 08:30:00", ownerB);
    }

    @AfterEach
    void discard() throws SQLException {
        connection.rollback();
        dsl.execute("SET FOREIGN_KEY_CHECKS = 1");
    }

    private BusinessTermUsageRecord usageOf(List<BusinessTermUsageRecord> usages, long topLevel) {
        return usages.stream().filter(u -> u.topLevelAsbiepId().value().longValue() == topLevel).findFirst().orElseThrow();
    }

    private List<BusinessTermUsageRecord> usages(long businessTermId) {
        var requester = new ScoreUser(new UserId(BigInteger.valueOf(ownerA)), "tester", "Tester", "tester@example.com", true,
                List.of(ScoreRole.END_USER));
        return new JooqBusinessTermQueryRepository(dsl, requester, new RepositoryFactory(dsl))
                .getBusinessTermUsageList(new BusinessTermId(BigInteger.valueOf(businessTermId)));
    }

    // ----- rows -----

    private void updateTopLevel(long topLevel, long owner, String state, String updated, long updatedBy) {
        dsl.execute("update top_level_asbiep set owner_user_id = ?, state = ?, last_update_timestamp = ?, last_updated_by = ? "
                + "where top_level_asbiep_id = ?", owner, state, updated, updatedBy, topLevel);
    }

    private long insertBusinessTerm(String name) {
        dsl.execute("insert into business_term (guid, business_term, external_ref_uri, created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) values (?, ?, 'http://example.com/bt', ?, ?, now(6), now(6))",
                guid(), name + "-" + UUID.randomUUID(), ownerA, ownerA);
        return one("select last_insert_id()");
    }

    private static long one(String sql) {
        return dsl.fetchOne(sql).get(0, Long.class);
    }

    private static String guid() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private long insertAsbie(long topLevel, String path) {
        dsl.execute("insert into asbie (guid, based_ascc_manifest_id, path, hash_path, from_abie_id, to_asbiep_id, cardinality_min, "
                + "cardinality_max, is_nillable, is_used, created_by, last_updated_by, creation_timestamp, last_update_timestamp, "
                + "seq_key, owner_top_level_asbiep_id) values (?, 1, ?, ?, 1, 1, 0, 1, 0, 1, ?, ?, now(6), now(6), 1, ?)",
                guid(), path, hashOf(path), ownerA, ownerA, topLevel);
        return one("select last_insert_id()");
    }

    private long insertBbie(long topLevel, String path) {
        dsl.execute("insert into bbie (guid, based_bcc_manifest_id, path, hash_path, from_abie_id, to_bbiep_id, cardinality_min, "
                + "cardinality_max, is_nillable, is_null, is_used, created_by, last_updated_by, creation_timestamp, "
                + "last_update_timestamp, owner_top_level_asbiep_id) values (?, 1, ?, ?, 1, 1, 0, 1, 0, 0, 1, ?, ?, now(6), now(6), ?)",
                guid(), path, hashOf(path), ownerA, ownerA, topLevel);
        return one("select last_insert_id()");
    }

    /** The hash path of a node stands for its path; the tests only need it to differ from node to node. */
    private static String hashOf(String path) {
        return String.format("%064x", new BigInteger(1, path.getBytes()));
    }

    /** Assigns the business term to a node: the BCC/ASCC link of the term, then the assignment on the BIE node. */
    private void assignBbie(long businessTermId, long bbieId, boolean preferred, String typeCode) {
        dsl.execute("insert into bcc_bizterm (business_term_id, bcc_id, created_by, last_updated_by, creation_timestamp, "
                + "last_update_timestamp) values (?, 1, ?, ?, now(6), now(6))", businessTermId, ownerA, ownerA);
        long link = one("select last_insert_id()");
        dsl.execute("insert into bbie_bizterm (bcc_bizterm_id, bbie_id, primary_indicator, type_code, created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) values (?, ?, ?, ?, ?, ?, now(6), now(6))",
                link, bbieId, preferred ? 1 : 0, typeCode, ownerA, ownerA);
    }

    private void assignAsbie(long businessTermId, long asbieId, boolean preferred, String typeCode) {
        dsl.execute("insert into ascc_bizterm (business_term_id, ascc_id, created_by, last_updated_by, creation_timestamp, "
                + "last_update_timestamp) values (?, 1, ?, ?, now(6), now(6))", businessTermId, ownerA, ownerA);
        long link = one("select last_insert_id()");
        dsl.execute("insert into asbie_bizterm (ascc_bizterm_id, asbie_id, primary_indicator, type_code, created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) values (?, ?, ?, ?, ?, ?, now(6), now(6))",
                link, asbieId, preferred ? 1 : 0, typeCode, ownerA, ownerA);
    }

    /** Three BIEs have the term; the one that was updated last is not the one with the greatest id. */
    private void assignInThreeBies() {
        assignBbie(businessTerm, insertBbie(oldest, "ASCCP-1>ACC-1>BCC-1"), true, "Synonym");
        assignAsbie(businessTerm, insertAsbie(middle, "ASCCP-1>ACC-1>ASCC-2"), false, null);
        assignBbie(businessTerm, insertBbie(newest, "ASCCP-1>ACC-1>BCC-3"), false, "Legal");
    }

    // ----- the BIEs of the list -----

    @Test
    void aTermThatIsNotAssignedHasNoBie() {
        assignInThreeBies();

        assertTrue(usages(insertBusinessTerm("unassigned")).isEmpty());
    }

    @Test
    void eachBieThatHasTheTermIsListedOnce() {
        assignInThreeBies();
        // Two more nodes of a BIE that is listed already: it does not make a second row for the BIE.
        assignBbie(businessTerm, insertBbie(oldest, "ASCCP-1>ACC-1>BCC-9"), false, null);
        assignAsbie(businessTerm, insertAsbie(oldest, "ASCCP-1>ACC-1>ASCC-9"), false, null);

        var usages = usages(businessTerm);

        assertEquals(3, usages.size(), "the number of BIEs the dialog counts in its title");
        assertEquals(3, usages.stream().map(u -> u.topLevelAsbiepId().value()).distinct().count());
    }

    @Test
    void aBieThatOnlyHasAnotherTermIsNotListed() {
        assignInThreeBies();
        long other = insertBusinessTerm("other");
        assignBbie(other, insertBbie(oldest, "ASCCP-1>ACC-1>BCC-7"), false, null);
        assignBbie(other, insertBbie(newest, "ASCCP-1>ACC-1>BCC-8"), false, null);

        var usages = usages(other);

        assertEquals(2, usages.size());
        assertEquals(List.of(1), usageOf(usages, oldest).nodes().stream().map(n -> 1).toList());
        assertFalse(usages.stream().anyMatch(u -> u.topLevelAsbiepId().value().longValue() == middle));
    }

    // ----- the order -----

    @Test
    void theMostRecentlyUpdatedBieComesFirst() {
        assignInThreeBies();

        var order = usages(businessTerm).stream().map(u -> u.topLevelAsbiepId().value().longValue()).toList();

        // 2026-03-05 (middle), 2026-02-01 (newest), 2026-01-10 (oldest)
        assertEquals(List.of(middle, newest, oldest), order);
    }

    @Test
    void theOrderFollowsTheTimeOfTheUpdateAndNotTheNodesOrTheIds() {
        assignInThreeBies();
        updateTopLevel(oldest, ownerA, "WIP", "2026-04-01 00:00:00", ownerA);

        var order = usages(businessTerm).stream().map(u -> u.topLevelAsbiepId().value().longValue()).toList();

        assertEquals(List.of(oldest, middle, newest), order);
    }

    // ----- what a BIE shows -----

    @Test
    void theOwnerTheStateAndTheTimeOfTheLastUpdateAreThoseOfTheBie() {
        assignInThreeBies();
        var usages = usages(businessTerm);

        var first = usageOf(usages, middle);
        assertEquals(ownerB, first.owner().userId().value().longValue());
        assertEquals(BieState.Production, first.state());
        assertEquals(ownerA, first.lastUpdated().who().userId().value().longValue(), "who updated it last");
        assertEquals(LocalDateTime.of(2026, 3, 5, 13, 45), first.lastUpdated().when().toInstant().atZone(ZONE).toLocalDateTime());

        var second = usageOf(usages, newest);
        assertEquals(ownerA, second.owner().userId().value().longValue());
        assertEquals(BieState.QA, second.state());
        assertEquals(ownerB, second.lastUpdated().who().userId().value().longValue());
        assertEquals(LocalDateTime.of(2026, 2, 1, 8, 30), second.lastUpdated().when().toInstant().atZone(ZONE).toLocalDateTime());

        var third = usageOf(usages, oldest);
        assertEquals(BieState.WIP, third.state());
        assertEquals(LocalDateTime.of(2026, 1, 10, 9, 0), third.lastUpdated().when().toInstant().atZone(ZONE).toLocalDateTime());
    }

    @Test
    void theOwnerAndTheUpdaterCarryTheirLoginIds() {
        assignInThreeBies();

        var usage = usageOf(usages(businessTerm), middle);

        assertEquals(dsl.fetchOne("select login_id from app_user where app_user_id = ?", ownerB).get(0, String.class), usage.owner().loginId());
        assertEquals(dsl.fetchOne("select login_id from app_user where app_user_id = ?", ownerA).get(0, String.class),
                usage.lastUpdated().who().loginId());
    }

    // ----- the nodes and the assignments -----

    @Test
    void theNodesAreTheAsbieAndBbieThatHaveTheTerm() {
        assignInThreeBies();
        long asbie = insertAsbie(oldest, "ASCCP-1>ACC-1>ASCC-5");
        long bbie = insertBbie(oldest, "ASCCP-1>ACC-1>BCC-6");
        assignAsbie(businessTerm, asbie, false, null);
        assignBbie(businessTerm, bbie, false, null);
        // A node that does not have the term is not a node of the list.
        insertBbie(oldest, "ASCCP-1>ACC-1>BCC-unassigned");

        var nodes = usageOf(usages(businessTerm), oldest).nodes();

        assertEquals(3, nodes.size(), "the nodes of the BIE that have the term, the number of the badges of the tree");
        assertEquals(2, nodes.stream().filter(n -> n.bieType().equals("BBIE")).count());
        assertEquals(1, nodes.stream().filter(n -> n.bieType().equals("ASBIE")).count());
        assertTrue(nodes.stream().anyMatch(n -> n.bieType().equals("ASBIE") && n.bieId().longValue() == asbie));
        assertTrue(nodes.stream().anyMatch(n -> n.bieType().equals("BBIE") && n.bieId().longValue() == bbie));
    }

    @Test
    void aNodeCarriesThePathAndTheHashPathThatTheTreeUsesToFindIt() {
        long asbie = insertAsbie(middle, "ASCCP-1>ACC-1>ASCC-2");
        assignAsbie(businessTerm, asbie, false, null);

        var node = usageOf(usages(businessTerm), middle).nodes().get(0);

        assertEquals("ASCCP-1>ACC-1>ASCC-2", node.path());
        assertEquals(dsl.fetchOne("select hash_path from asbie where asbie_id = ?", asbie).get(0, String.class), node.hashPath());
    }

    @Test
    void thePreferredFlagAndTheTypeCodeOfAnAssignmentAreKept() {
        assignInThreeBies();

        var oldestNode = usageOf(usages(businessTerm), oldest).nodes().get(0);
        var middleNode = usageOf(usages(businessTerm), middle).nodes().get(0);

        assertEquals(1, oldestNode.assignments().size());
        assertTrue(oldestNode.assignments().get(0).primaryIndicator(), "Preferred");
        assertEquals("Synonym", oldestNode.assignments().get(0).typeCode());
        assertFalse(middleNode.assignments().get(0).primaryIndicator(), "not Preferred");
        assertEquals(null, middleNode.assignments().get(0).typeCode(), "no Type Code");
    }

    @Test
    void theSameTermAssignedTwiceToANodeWithDifferentTypeCodesIsOneNodeWithTwoAssignments() {
        long bbie = insertBbie(newest, "ASCCP-1>ACC-1>BCC-3");
        assignBbie(businessTerm, bbie, true, "Synonym");
        assignBbie(businessTerm, bbie, false, "Legal");

        var nodes = usageOf(usages(businessTerm), newest).nodes();

        assertEquals(1, nodes.size());
        List<BusinessTermUsageNodeRecord.Assignment> assignments = nodes.get(0).assignments();
        assertEquals(2, assignments.size());
        assertEquals(1, assignments.stream().filter(BusinessTermUsageNodeRecord.Assignment::primaryIndicator).count(),
                "one preferred assignment");
        assertEquals(List.of("Legal", "Synonym"), assignments.stream().map(BusinessTermUsageNodeRecord.Assignment::typeCode).sorted().toList());
    }

    // ----- the terms of the same component (Used on this component) -----

    /** Two revisions of one BCC (two rows with the same GUID), as a release brings them: a BBIE of each, in different BIEs. */
    private long[] twoRevisionsOfOneBcc() {
        List<Long> bccs = dsl.fetch("select bcc_id from bcc order by bcc_id limit 3").getValues(0, Long.class);
        assumeTrue(bccs.size() == 3, "the database needs three BCCs");
        dsl.execute("update bcc set guid = ? where bcc_id in (?, ?)", guid(), bccs.get(0), bccs.get(1));
        dsl.execute("update bcc set guid = ? where bcc_id = ?", guid(), bccs.get(2));
        return new long[]{manifestOf(bccs.get(0)), manifestOf(bccs.get(1)), manifestOf(bccs.get(2)), bccs.get(0), bccs.get(1), bccs.get(2)};
    }

    private static long manifestOf(long bccId) {
        return dsl.fetchOne("select bcc_manifest_id from bcc_manifest where bcc_id = ? order by bcc_manifest_id limit 1", bccId)
                .get(0, Long.class);
    }

    private long insertBbieOf(long manifest, long topLevel, String path) {
        long bbie = insertBbie(topLevel, path);
        dsl.execute("update bbie set based_bcc_manifest_id = ? where bbie_id = ?", manifest, bbie);
        return bbie;
    }

    private void assignBbieOf(long bccId, long businessTermId, long bbieId, boolean preferred, String typeCode) {
        dsl.execute("insert into bcc_bizterm (business_term_id, bcc_id, created_by, last_updated_by, creation_timestamp, "
                + "last_update_timestamp) values (?, ?, ?, ?, now(6), now(6))", businessTermId, bccId, ownerA, ownerA);
        long link = one("select last_insert_id()");
        dsl.execute("insert into bbie_bizterm (bcc_bizterm_id, bbie_id, primary_indicator, type_code, created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) values (?, ?, ?, ?, ?, ?, now(6), now(6))",
                link, bbieId, preferred ? 1 : 0, typeCode, ownerA, ownerA);
    }

    /** The terms with how many BIEs have each on the component of the BBIE, the most used first. */
    private java.util.Map<Long, Integer> usedOnComponent(long bbieId) {
        var requester = new ScoreUser(new UserId(BigInteger.valueOf(ownerA)), "tester", "Tester", "tester@example.com", true,
                List.of(ScoreRole.END_USER));
        var criteria = criteria(null, new BbieId(BigInteger.valueOf(bbieId)), null);
        var page = new org.oagi.score.gateway.http.common.model.PageRequest(-1, -1, List.of(
                new org.oagi.score.gateway.http.common.model.Sort("usedOnComponentCount",
                        org.oagi.score.gateway.http.common.model.SortDirection.DESC)));
        var result = new JooqBusinessTermQueryRepository(dsl, requester, new RepositoryFactory(dsl))
                .getBusinessTermList(criteria, page).result();
        var counts = new java.util.LinkedHashMap<Long, Integer>();
        result.forEach(t -> counts.put(t.businessTermId().value().longValue(), t.usedOnComponentCount()));
        return counts;
    }

    private static org.oagi.score.gateway.http.api.business_term_management.repository.criteria.BusinessTermListFilterCriteria criteria(
            org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId usedOnAsbieId, BbieId usedOnBbieId,
            List<org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId> businessContexts) {
        return criteria(usedOnAsbieId, usedOnBbieId, businessContexts, null);
    }

    private static org.oagi.score.gateway.http.api.business_term_management.repository.criteria.BusinessTermListFilterCriteria criteria(
            org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId usedOnAsbieId, BbieId usedOnBbieId,
            List<org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId> businessContexts,
            List<org.oagi.score.gateway.http.api.release_management.model.ReleaseId> releases) {
        return new org.oagi.score.gateway.http.api.business_term_management.repository.criteria.BusinessTermListFilterCriteria(
                null, null, null, null, null, null, null, null, null, null, null, usedOnAsbieId, usedOnBbieId, businessContexts, releases);
    }

    private static org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId contextId(long id) {
        return new org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId(BigInteger.valueOf(id));
    }

    private long insertBusinessContext(String name) {
        dsl.execute("insert into biz_ctx (guid, name, created_by, last_updated_by, creation_timestamp, last_update_timestamp) "
                + "values (?, ?, ?, ?, now(6), now(6))", guid(), name, ownerA, ownerA);
        return one("select last_insert_id()");
    }

    private void assignContexts(long topLevel, long... contexts) {
        for (long context : contexts) {
            dsl.execute("insert into biz_ctx_assignment (biz_ctx_id, top_level_asbiep_id) values (?, ?)", context, topLevel);
        }
    }

    private List<org.oagi.score.gateway.http.api.business_term_management.model.BusinessTermListEntryRecord> list(
            org.oagi.score.gateway.http.api.business_term_management.repository.criteria.BusinessTermListFilterCriteria criteria,
            String sortField) {
        var requester = new ScoreUser(new UserId(BigInteger.valueOf(ownerA)), "tester", "Tester", "tester@example.com", true,
                List.of(ScoreRole.END_USER));
        var page = new org.oagi.score.gateway.http.common.model.PageRequest(-1, -1, List.of(
                new org.oagi.score.gateway.http.common.model.Sort(sortField,
                        org.oagi.score.gateway.http.common.model.SortDirection.DESC)));
        return new JooqBusinessTermQueryRepository(dsl, requester, new RepositoryFactory(dsl))
                .getBusinessTermList(criteria, page).result();
    }

    // ----- the business contexts -----

    @Test
    void whereUsedCarriesTheBusinessContextsOfEachBie() {
        long retail = insertBusinessContext("Retail");
        long eu = insertBusinessContext("EU");
        assignContexts(oldest, retail, eu);
        assignContexts(middle, retail);
        assignBbie(businessTerm, insertBbie(oldest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignBbie(businessTerm, insertBbie(middle, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignBbie(businessTerm, insertBbie(newest, "ASCCP-1>ACC-1>BCC-1"), false, null);

        var usages = usages(businessTerm);

        // In the order that they were assigned to the BIE, not by name: Retail was assigned before EU.
        assertEquals(List.of("Retail", "EU"), usageOf(usages, oldest).businessContexts().stream().map(c -> c.name()).toList());
        assertEquals(List.of("Retail"), usageOf(usages, middle).businessContexts().stream().map(c -> c.name()).toList());
        assertTrue(usageOf(usages, newest).businessContexts().isEmpty());
    }

    @Test
    void whereUsedTellsTheReleaseOfEachBie() {
        assignBbie(businessTerm, insertBbie(oldest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        long release = one("select release_id from top_level_asbiep where top_level_asbiep_id = " + oldest);

        var usage = usageOf(usages(businessTerm), oldest);

        assertEquals(release, usage.releaseId().value().longValue());
        assertEquals(dsl.fetchOne("select release_num from `release` where release_id = ?", release).get(0, String.class),
                usage.releaseNum());
    }

    @Test
    void theTermsCanBeKeptToThoseOfBiesWithABusinessContext() {
        long retail = insertBusinessContext("Retail");
        long eu = insertBusinessContext("EU");
        long other = insertBusinessTerm("other");
        long unassigned = insertBusinessTerm("unassigned");
        assignContexts(oldest, retail);
        assignContexts(middle, eu);
        assignBbie(businessTerm, insertBbie(oldest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignAsbie(other, insertAsbie(middle, "ASCCP-1>ACC-1>ASCC-1"), false, null);

        var retailOnly = list(criteria(null, null, List.of(contextId(retail))), "businessTerm");
        var either = list(criteria(null, null, List.of(contextId(retail), contextId(eu))), "businessTerm");

        assertEquals(List.of(businessTerm), retailOnly.stream().map(t -> t.businessTermId().value().longValue()).toList());
        assertEquals(2, either.size(), "a term of an ASBIE counts too, and one that is nowhere assigned does not");
        assertFalse(either.stream().anyMatch(t -> t.businessTermId().value().longValue() == unassigned));
    }

    @Test
    void theTermsCanBeKeptToThoseOfBiesOfABranchThatAlsoHaveTheBusinessContext() {
        long release = one("select release_id from top_level_asbiep where top_level_asbiep_id = " + oldest);
        long otherRelease = release + 1000;
        dsl.execute("update top_level_asbiep set release_id = ? where top_level_asbiep_id = ?", otherRelease, middle);
        long retail = insertBusinessContext("Retail");
        long eu = insertBusinessContext("EU");
        long other = insertBusinessTerm("other");
        assignContexts(oldest, retail);
        assignContexts(middle, eu);
        assignBbie(businessTerm, insertBbie(oldest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignAsbie(other, insertAsbie(middle, "ASCCP-1>ACC-1>ASCC-1"), false, null);
        var branch = List.of(org.oagi.score.gateway.http.api.release_management.model.ReleaseId.from(BigInteger.valueOf(release)));

        var ofBranch = list(criteria(null, null, null, branch), "businessTerm");
        var ofBranchWithRetail = list(criteria(null, null, List.of(contextId(retail)), branch), "businessTerm");
        var ofBranchWithEu = list(criteria(null, null, List.of(contextId(eu)), branch), "businessTerm");

        assertEquals(List.of(businessTerm), ofBranch.stream().map(t -> t.businessTermId().value().longValue()).toList());
        assertEquals(1, ofBranchWithRetail.size());
        assertEquals(0, ofBranchWithEu.size(), "the context is on a BIE of another branch: one BIE has to meet both");
    }

    @Test
    void eachBranchCountsItsBiesAllOfThemOrOnlyThoseWithABusinessTerm() {
        long release = one("select release_id from top_level_asbiep where top_level_asbiep_id = " + oldest);
        long library = one("select library_id from `release` where release_id = " + release);
        var releaseNum = dsl.fetchOne("select release_num from `release` where release_id = ?", release).get(0, String.class);
        var libraryId = org.oagi.score.gateway.http.api.library_management.model.LibraryId.from(BigInteger.valueOf(library));
        var requester = new ScoreUser(new UserId(BigInteger.valueOf(ownerB)), "tester", "Tester", "tester@example.com", true,
                List.of(ScoreRole.END_USER));
        var bies = new JooqBieQueryRepository(dsl, requester, new RepositoryFactory(dsl));
        var branch = List.of(org.oagi.score.gateway.http.api.release_management.model.ReleaseId.from(BigInteger.valueOf(release)));
        dsl.execute("update top_level_asbiep set release_id = ? where top_level_asbiep_id in (?, ?)", release, middle, newest);
        // The BIE list shows only the BIEs that have a business context.
        long context = insertBusinessContext("Counted");
        assignContexts(oldest, context);
        assignContexts(middle, context);
        assignContexts(newest, context);
        int withTermBefore = countIn(bies.getBieCountList(countCriteria(libraryId, null), true), releaseNum);

        // Two assignments in one BIE, of two terms, and one in another BIE.
        assignBbie(businessTerm, insertBbie(oldest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignAsbie(insertBusinessTerm("counted"), insertAsbie(oldest, "ASCCP-1>ACC-1>ASCC-1"), false, null);
        assignAsbie(businessTerm, insertAsbie(middle, "ASCCP-1>ACC-1>ASCC-1"), false, null);

        assertEquals(withTermBefore + 2, countIn(bies.getBieCountList(countCriteria(libraryId, null), true), releaseNum),
                "a BIE counts once, however many terms and assignments it has; one without a term does not count");

        // What a screen always applies counts as its list does: ownerB views not the WIP BIE of another user.
        dsl.execute("update top_level_asbiep set state = 'WIP', owner_user_id = ? where top_level_asbiep_id = " + oldest, ownerB + 1000);
        var pageOfOne = new org.oagi.score.gateway.http.common.model.PageRequest(0, 1, List.of());
        var canView = org.oagi.score.gateway.http.common.model.AccessPrivilege.CanView;
        for (var access : java.util.Arrays.asList(null, canView)) {
            var listCriteria = org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListFilterCriteria
                    .builder(libraryId, branch).access(access).build();
            assertEquals(bies.getBieList(listCriteria, pageOfOne).count(),
                    countIn(bies.getBieCountList(countCriteria(libraryId, access), false), releaseNum), "access " + access);
        }
    }

    private static org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListFilterCriteria countCriteria(
            org.oagi.score.gateway.http.api.library_management.model.LibraryId library,
            org.oagi.score.gateway.http.common.model.AccessPrivilege access) {
        return org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListFilterCriteria.builder(library, List.of())
                .access(access).build();
    }

    private static int countIn(List<org.oagi.score.gateway.http.api.release_management.model.ReleaseCountRecord> counts,
                               String releaseNum) {
        return counts.stream().filter(c -> c.releaseNum().equals(releaseNum)).mapToInt(c -> c.count()).sum();
    }

    @Test
    void theTermsOfBiesWithTheSameBusinessContextsComeFirstThenTheLessAlike() {
        long[] r = twoRevisionsOfOneBcc();
        long a = insertBusinessContext("A");
        long b = insertBusinessContext("B");
        long c = insertBusinessContext("C");
        long d = insertBusinessContext("D");
        // The BIE that asks has A and B; the BIEs that have the terms are made up (the keys are not checked).
        long asking = insertBbieOf(r[0], newest, "ASCCP-5>ACC-5>BCC-1");
        assignContexts(newest, a, b);
        long same = insertBusinessTerm("same-contexts");
        long some = insertBusinessTerm("some-contexts");
        long many = insertBusinessTerm("many-but-other-contexts");
        long few = insertBusinessTerm("few-and-other-contexts");
        assignBbieOf(r[4], same, insertBbieOf(r[1], 9001, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignContexts(9001, a, b);
        assignBbieOf(r[4], some, insertBbieOf(r[1], 9002, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignContexts(9002, a, c);
        for (long top = 9003; top < 9006; top++) {
            assignBbieOf(r[4], many, insertBbieOf(r[1], top, "ASCCP-1>ACC-1>BCC-1"), false, null);
            assignContexts(top, c);
        }
        for (long top = 9006; top < 9008; top++) {
            assignBbieOf(r[4], few, insertBbieOf(r[1], top, "ASCCP-1>ACC-1>BCC-1"), false, null);
            assignContexts(top, d);
        }

        var terms = list(criteria(null, new BbieId(BigInteger.valueOf(asking)), null), "relevance");
        var ids = terms.stream().map(t -> t.businessTermId().value().longValue()).toList();

        assertEquals(List.of(same, some, many, few), ids.subList(0, 4),
                "the same contexts, then the one shared, then the most BIEs among those with none shared");
        assertEquals(1, terms.get(0).sameContextCount());
        assertEquals(1, terms.get(0).sharedContextCount());
        assertEquals(0, terms.get(1).sameContextCount(), "A and C are not the contexts A and B");
        assertEquals(1, terms.get(1).sharedContextCount());
        assertEquals(0, terms.get(2).sharedContextCount());
        assertEquals(3, terms.get(2).usedOnComponentCount());
    }

    @Test
    void aTermOfAnotherRevisionOfTheSameComponentCountsTheBiesItIsIn() {
        long[] r = twoRevisionsOfOneBcc();
        // The term is on the revision of another release, in two other BIEs; the BBIE that asks is on the other revision.
        assignBbieOf(r[4], businessTerm, insertBbieOf(r[1], oldest, "ASCCP-1>ACC-1>BCC-1"), true, "SSN");
        assignBbieOf(r[4], businessTerm, insertBbieOf(r[1], newest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        long asking = insertBbieOf(r[0], middle, "ASCCP-1>ACC-1>BCC-1");

        assertEquals(2, usedOnComponent(asking).get(businessTerm));
    }

    @Test
    void aTermOnAnotherComponentIsNotCountedButOneOnTheBieItselfIs() {
        long[] r = twoRevisionsOfOneBcc();
        long other = insertBusinessTerm("other-component");
        assignBbieOf(r[5], other, insertBbieOf(r[2], oldest, "ASCCP-1>ACC-1>BCC-2"), false, null);
        long asking = insertBbieOf(r[0], middle, "ASCCP-1>ACC-1>BCC-1");
        assignBbieOf(r[3], businessTerm, asking, false, "Legal");

        var counts = usedOnComponent(asking);

        assertEquals(0, counts.get(other));
        assertEquals(1, counts.get(businessTerm), "the BIE itself is one of those Where Used lists");
    }

    @Test
    void theSameComponentIsCountedWhateverTheRootAndThePathOfTheBieAre() {
        long[] r = twoRevisionsOfOneBcc();
        // A BCC that an ACC inherits from its base is the same BCC under every ACC that inherits it: three BIEs of
        // different roots and paths have the term on it, and the one that asks is on yet another path.
        assignBbieOf(r[4], businessTerm, insertBbieOf(r[1], oldest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignBbieOf(r[4], businessTerm, insertBbieOf(r[1], middle, "ASCCP-7>ACC-7>ASCC-3>ACC-8>BCC-1"), false, "SSN");
        assignBbieOf(r[4], businessTerm, insertBbieOf(r[1], newest, "ASCCP-9>ACC-9>BCC-1"), true, null);
        long asking = insertBbieOf(r[0], newest, "ASCCP-5>ACC-5>BCC-1");

        assertEquals(3, usedOnComponent(asking).get(businessTerm));
    }

    // ----- the same for an ASBIE -----

    /** Two revisions of one ASCC (two rows with the same GUID), and a third ASCC of its own: their manifests and ids. */
    private long[] twoRevisionsOfOneAscc() {
        List<Long> asccs = dsl.fetch("select ascc_id from ascc order by ascc_id limit 3").getValues(0, Long.class);
        assumeTrue(asccs.size() == 3, "the database needs three ASCCs");
        dsl.execute("update ascc set guid = ? where ascc_id in (?, ?)", guid(), asccs.get(0), asccs.get(1));
        dsl.execute("update ascc set guid = ? where ascc_id = ?", guid(), asccs.get(2));
        return new long[]{asccManifestOf(asccs.get(0)), asccManifestOf(asccs.get(1)), asccManifestOf(asccs.get(2)),
                asccs.get(0), asccs.get(1), asccs.get(2)};
    }

    private static long asccManifestOf(long asccId) {
        return dsl.fetchOne("select ascc_manifest_id from ascc_manifest where ascc_id = ? order by ascc_manifest_id limit 1", asccId)
                .get(0, Long.class);
    }

    private long insertAsbieOf(long manifest, long topLevel, String path) {
        long asbie = insertAsbie(topLevel, path);
        dsl.execute("update asbie set based_ascc_manifest_id = ? where asbie_id = ?", manifest, asbie);
        return asbie;
    }

    private void assignAsbieOf(long asccId, long businessTermId, long asbieId) {
        dsl.execute("insert into ascc_bizterm (business_term_id, ascc_id, created_by, last_updated_by, creation_timestamp, "
                + "last_update_timestamp) values (?, ?, ?, ?, now(6), now(6))", businessTermId, asccId, ownerA, ownerA);
        long link = one("select last_insert_id()");
        dsl.execute("insert into asbie_bizterm (ascc_bizterm_id, asbie_id, primary_indicator, created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) values (?, ?, 0, ?, ?, now(6), now(6))", link, asbieId, ownerA, ownerA);
    }

    private java.util.Map<Long, Integer> usedOnComponentOfAsbie(long asbieId) {
        var requester = new ScoreUser(new UserId(BigInteger.valueOf(ownerA)), "tester", "Tester", "tester@example.com", true,
                List.of(ScoreRole.END_USER));
        var criteria = criteria(new org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId(BigInteger.valueOf(asbieId)), null, null);
        var page = new org.oagi.score.gateway.http.common.model.PageRequest(-1, -1, List.of(
                new org.oagi.score.gateway.http.common.model.Sort("usedOnComponentCount",
                        org.oagi.score.gateway.http.common.model.SortDirection.DESC)));
        var counts = new java.util.LinkedHashMap<Long, Integer>();
        new JooqBusinessTermQueryRepository(dsl, requester, new RepositoryFactory(dsl))
                .getBusinessTermList(criteria, page).result()
                .forEach(t -> counts.put(t.businessTermId().value().longValue(), t.usedOnComponentCount()));
        return counts;
    }

    @Test
    void anAsbieCountsTheBiesOfTheSameAssociationOfAnyRevisionAndNotThoseOfAnother() {
        long[] r = twoRevisionsOfOneAscc();
        long other = insertBusinessTerm("other-association");
        assignAsbieOf(r[4], businessTerm, insertAsbieOf(r[1], oldest, "ASCCP-1>ACC-1>ASCC-1"));
        assignAsbieOf(r[4], businessTerm, insertAsbieOf(r[1], newest, "ASCCP-9>ACC-9>ASCC-1"));
        assignAsbieOf(r[3], businessTerm, insertAsbieOf(r[0], oldest, "ASCCP-1>ACC-1>ASCC-1b"));
        assignAsbieOf(r[5], other, insertAsbieOf(r[2], oldest, "ASCCP-1>ACC-1>ASCC-2"));
        long asking = insertAsbieOf(r[0], middle, "ASCCP-5>ACC-5>ASCC-1");

        var counts = usedOnComponentOfAsbie(asking);

        assertEquals(2, counts.get(businessTerm), "two BIEs (the third assignment is in a BIE that is already counted)");
        assertEquals(0, counts.get(other));
        assertEquals(businessTerm, counts.keySet().iterator().next(), "the most used first");
    }

    /**
     * The cost of the count for many terms and BIEs: the numbers of terms and of BIEs per assignment are
     * -Dscore.perfTerms and -Dscore.perfBiesPerLink, and -Dscore.perfOnComponentPercent is the share of the terms that are on the component. Prints the times; run only on purpose with -Dscore.businessTermPerf=true.
     */
    @Test
    void theCountIsFastWithManyTermsAndBies() {
        assumeTrue(Boolean.getBoolean("score.businessTermPerf"), "a performance run");
        int terms = Integer.getInteger("score.perfTerms", 10000);
        int biesPerLink = Integer.getInteger("score.perfBiesPerLink", 20);
        int onComponentPercent = Integer.getInteger("score.perfOnComponentPercent", 1);

        long[] r = twoRevisionsOfOneBcc();                      // r[3], r[4]: BCCs of the component; r[5] another one
        List<Long> others = dsl.fetch("select bcc_id from bcc where guid not in (select guid from bcc where bcc_id in (?, ?, ?)) "
                + "order by bcc_id limit 2", r[3], r[4], r[5]).getValues(0, Long.class);
        long manifestOfOther = manifestOf(others.get(0));
        long[] componentBccs = {r[3], r[4]};

        dsl.execute("insert into business_term (guid, business_term, external_ref_uri, created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) select replace(uuid(), '-', ''), concat('perf-', seq), "
                + "'http://example.com/bt', ?, ?, now(6), now(6) from seq_1_to_" + terms, ownerA, ownerA);
        // A share of the terms is on the component (on both of its revisions), the others on another BCC.
        for (int k = 0; k < 2; k++) {
            dsl.execute("insert into bcc_bizterm (business_term_id, bcc_id, created_by, last_updated_by, creation_timestamp, "
                    + "last_update_timestamp) select business_term_id, case when mod(business_term_id, 100) < ? then ? else ? end, "
                    + "?, ?, now(6), now(6) from business_term where business_term like 'perf-%'",
                    onComponentPercent, componentBccs[k], others.get(0), ownerA, ownerA);
        }
        // The BIEs of each assignment; the from_abie_id of the BBIE carries the link until the assignment is made.
        dsl.execute("insert into bbie (guid, based_bcc_manifest_id, path, hash_path, from_abie_id, to_bbiep_id, cardinality_min, "
                + "cardinality_max, is_nillable, is_null, is_used, created_by, last_updated_by, creation_timestamp, "
                + "last_update_timestamp, owner_top_level_asbiep_id) select replace(uuid(), '-', ''), ?, "
                + "concat('perf-', cb.bcc_bizterm_id, '-', s.seq), sha2(concat('perf-', cb.bcc_bizterm_id, '-', s.seq), 256), "
                + "cb.bcc_bizterm_id, 1, 0, 1, 0, 0, 1, ?, ?, now(6), now(6), 1000000 + mod(cb.bcc_bizterm_id * 7 + s.seq, 5000) "
                + "from bcc_bizterm cb join seq_1_to_" + biesPerLink + " s", manifestOfOther, ownerA, ownerA);
        dsl.execute("insert into bbie_bizterm (bcc_bizterm_id, bbie_id, primary_indicator, created_by, last_updated_by, "
                + "creation_timestamp, last_update_timestamp) select b.from_abie_id, b.bbie_id, 0, ?, ?, now(6), now(6) "
                + "from bbie b where b.path like 'perf-%'", ownerA, ownerA);
        long asking = insertBbieOf(r[0], newest, "ASCCP-5>ACC-5>BCC-1");

        var requester = new ScoreUser(new UserId(BigInteger.valueOf(ownerA)), "tester", "Tester", "tester@example.com", true,
                List.of(ScoreRole.END_USER));
        var repository = new JooqBusinessTermQueryRepository(dsl, requester, new RepositoryFactory(dsl));
        var withCount = criteria(null, new BbieId(BigInteger.valueOf(asking)), null);
        var plain = criteria(null, null, null);
        var byCount = new org.oagi.score.gateway.http.common.model.PageRequest(0, 10, List.of(
                new org.oagi.score.gateway.http.common.model.Sort("relevance",
                        org.oagi.score.gateway.http.common.model.SortDirection.DESC)));
        var byName = new org.oagi.score.gateway.http.common.model.PageRequest(0, 10, List.of(
                new org.oagi.score.gateway.http.common.model.Sort("businessTerm",
                        org.oagi.score.gateway.http.common.model.SortDirection.ASC)));

        System.out.printf("PERF terms=%d biesPerLink=%d bbieBizterm=%d%n", terms, biesPerLink,
                one("select count(*) from bbie_bizterm"));
        for (int run = 1; run <= 2; run++) {
            long t0 = System.nanoTime();
            var counted = repository.getBusinessTermList(withCount, byCount);
            long t1 = System.nanoTime();
            repository.getBusinessTermList(withCount, byName);
            long t2 = System.nanoTime();
            repository.getBusinessTermList(plain, byName);
            long t3 = System.nanoTime();
            System.out.printf("PERF run %d: sorted by count %d ms, by name with count %d ms, list without count %d ms; top count=%d of %d terms%n",
                    run, (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (t3 - t2) / 1_000_000,
                    counted.result().get(0).usedOnComponentCount(), counted.count());
        }
    }

    @Test
    void theTermsAreSortedByTheNumberOfBiesTheMostFirst() {
        long[] r = twoRevisionsOfOneBcc();
        long one = insertBusinessTerm("a-one");
        long two = insertBusinessTerm("z-two");
        assignBbieOf(r[4], one, insertBbieOf(r[1], oldest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignBbieOf(r[4], two, insertBbieOf(r[1], middle, "ASCCP-1>ACC-1>BCC-1"), false, null);
        assignBbieOf(r[4], two, insertBbieOf(r[1], newest, "ASCCP-1>ACC-1>BCC-1"), false, null);
        long asking = insertBbieOf(r[0], newest, "ASCCP-1>ACC-1>BCC-5");

        var order = usedOnComponent(asking).keySet().stream().toList();

        assertEquals(two, order.get(0));
        assertEquals(one, order.get(1));
    }

    @Test
    void aBieThatDoesNotExistCountsNothing() {
        assertTrue(usedOnComponent(Long.MAX_VALUE / 2).values().stream().allMatch(c -> c == 0));
    }
}
