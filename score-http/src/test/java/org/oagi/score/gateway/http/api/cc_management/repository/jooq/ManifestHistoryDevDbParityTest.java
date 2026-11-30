package org.oagi.score.gateway.http.api.cc_management.repository.jooq;

import org.jooq.DSLContext;
import org.jooq.Record4;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListDetailsRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccDetailsRecord;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpDetailsRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpDetailsRecord;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtDetailsRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListDetailsRecord;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.common.TestDataSource;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Read-only verification against the development database comparing {@code since} and {@code lastChanged} returned by
 * the Code List, Agency ID List, ACC, ASCCP, BCCP, and DT query repositories against an independent chain traversal
 * of each manifest table in the database.
 * <pre>
 *   ./mvnw test -Dtest=ManifestHistoryDevDbParityTest -DargLine=-Dscore.manifestHistory=true
 * </pre>
 */
@EnabledIfSystemProperty(named = "score.manifestHistory", matches = "true")
class ManifestHistoryDevDbParityTest {

    private static final ScoreUser REQUESTER = new ScoreUser(
            new UserId(BigInteger.ZERO), "sysadm", "sysadm", "sysadm@example.com", true, List.of(ScoreRole.ADMINISTRATOR));

    private static TestDataSource dataSource;
    private static DSLContext dsl;
    private static RepositoryFactory factory;

    @BeforeAll
    static void connect() {
        dataSource = TestDataSource.open(2);
        dsl = DSL.using(dataSource, SQLDialect.MARIADB);
        factory = new RepositoryFactory(dsl);
    }

    @AfterAll
    static void disconnect() {
        if (dataSource != null) {
            dataSource.close();
        }
    }

    private record Node(BigInteger id, BigInteger recordId, BigInteger prevId, String releaseNum) {
    }

    private record ExpectedHistory(BigInteger sinceId, String sinceRelease,
                                   BigInteger lastChangedId, String lastChangedRelease) {
    }

    private static Map<BigInteger, Node> loadManifestGraph(String table, String pk, String prev, String recordCol) {
        String sql = "select m.`" + pk + "`, m.`" + recordCol + "`, m.`" + prev + "`, r.release_num "
                + "from `" + table + "` m join `release` r on m.release_id = r.release_id";
        Map<BigInteger, Node> graph = new HashMap<>();
        for (var row : dsl.fetch(sql)) {
            BigInteger id = new BigInteger(String.valueOf(row.get(0)));
            BigInteger recordId = new BigInteger(String.valueOf(row.get(1)));
            BigInteger prevId = row.get(2) == null ? null : new BigInteger(String.valueOf(row.get(2)));
            String releaseNum = String.valueOf(row.get(3));
            graph.put(id, new Node(id, recordId, prevId, releaseNum));
        }
        return graph;
    }

    private static ExpectedHistory walkHistory(Map<BigInteger, Node> graph, BigInteger startId) {
        Node current = graph.get(startId);
        assertNotNull(current, "Manifest not found in DB: " + startId);
        BigInteger targetRecordId = current.recordId();

        Node sinceNode = current;
        Node lastChangedNode = null;
        Set<BigInteger> visited = new HashSet<>();
        Node cursor = current;
        while (cursor != null && visited.add(cursor.id())) {
            sinceNode = cursor;
            Node prev = cursor.prevId() == null ? null : graph.get(cursor.prevId());
            if (lastChangedNode == null && prev != null && !prev.recordId().equals(targetRecordId)) {
                lastChangedNode = prev;
            }
            cursor = prev;
        }
        return new ExpectedHistory(
                sinceNode.id(), sinceNode.releaseNum(),
                lastChangedNode == null ? null : lastChangedNode.id(),
                lastChangedNode == null ? null : lastChangedNode.releaseNum()
        );
    }

    private static List<BigInteger> pickRepresentativeIds(Map<BigInteger, Node> graph) {
        BigInteger noPrev = null;
        BigInteger unchangedChain = null;
        BigInteger changedChain = null;
        for (Node node : graph.values()) {
            ExpectedHistory h = walkHistory(graph, node.id());
            if (noPrev == null && node.prevId() == null) {
                noPrev = node.id();
            } else if (unchangedChain == null && node.prevId() != null && h.lastChangedId() == null) {
                unchangedChain = node.id();
            } else if (changedChain == null && h.lastChangedId() != null) {
                changedChain = node.id();
            }
            if (noPrev != null && unchangedChain != null && changedChain != null) {
                break;
            }
        }
        return java.util.stream.Stream.of(noPrev, unchangedChain, changedChain)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Test
    void codeListDetailsHistoryMatchesDatabase() {
        var graph = loadManifestGraph("code_list_manifest", "code_list_manifest_id", "prev_code_list_manifest_id", "code_list_id");
        assertFalse(graph.isEmpty(), "Expected code_list_manifest rows in dev DB");
        var repo = factory.codeListQueryRepository(REQUESTER);

        for (BigInteger id : pickRepresentativeIds(graph)) {
            ExpectedHistory expected = walkHistory(graph, id);
            CodeListDetailsRecord details = repo.getCodeListDetails(new CodeListManifestId(id));
            assertNotNull(details);
            assertEquals(expected.sinceId(), details.since().codeListManifestId().value(), "code_list since id for " + id);
            assertEquals(expected.sinceRelease(), details.since().release().releaseNum(), "code_list since release for " + id);
            if (expected.lastChangedId() == null) {
                assertNull(details.lastChanged(), "code_list lastChanged should be null for " + id);
            } else {
                assertNotNull(details.lastChanged(), "code_list lastChanged should not be null for " + id);
                assertEquals(expected.lastChangedId(), details.lastChanged().codeListManifestId().value(), "code_list lastChanged id for " + id);
                assertEquals(expected.lastChangedRelease(), details.lastChanged().release().releaseNum(), "code_list lastChanged release for " + id);
            }
        }
    }

    @Test
    void agencyIdListDetailsHistoryMatchesDatabase() {
        var graph = loadManifestGraph("agency_id_list_manifest", "agency_id_list_manifest_id", "prev_agency_id_list_manifest_id", "agency_id_list_id");
        assertFalse(graph.isEmpty(), "Expected agency_id_list_manifest rows in dev DB");
        var repo = factory.agencyIdListQueryRepository(REQUESTER);

        for (BigInteger id : pickRepresentativeIds(graph)) {
            ExpectedHistory expected = walkHistory(graph, id);
            AgencyIdListDetailsRecord details = repo.getAgencyIdListDetails(new AgencyIdListManifestId(id));
            assertNotNull(details);
            assertEquals(expected.sinceId(), details.since().agencyIdListManifestId().value(), "agency_id_list since id for " + id);
            assertEquals(expected.sinceRelease(), details.since().release().releaseNum(), "agency_id_list since release for " + id);
            if (expected.lastChangedId() == null) {
                assertNull(details.lastChanged(), "agency_id_list lastChanged should be null for " + id);
            } else {
                assertNotNull(details.lastChanged(), "agency_id_list lastChanged should not be null for " + id);
                assertEquals(expected.lastChangedId(), details.lastChanged().agencyIdListManifestId().value(), "agency_id_list lastChanged id for " + id);
                assertEquals(expected.lastChangedRelease(), details.lastChanged().release().releaseNum(), "agency_id_list lastChanged release for " + id);
            }
        }
    }

    @Test
    void ccAndDtDetailsHistoryMatchesSameOracle() {
        var accGraph = loadManifestGraph("acc_manifest", "acc_manifest_id", "prev_acc_manifest_id", "acc_id");
        var accRepo = factory.accQueryRepository(REQUESTER);
        for (BigInteger id : pickRepresentativeIds(accGraph)) {
            ExpectedHistory expected = walkHistory(accGraph, id);
            AccDetailsRecord details = accRepo.getAccDetails(new AccManifestId(id));
            assertEquals(expected.sinceId(), details.since().accManifestId().value(), "acc since for " + id);
            assertEquals(expected.lastChangedId(), details.lastChanged() == null ? null : details.lastChanged().accManifestId().value(), "acc lastChanged for " + id);
        }

        var asccpGraph = loadManifestGraph("asccp_manifest", "asccp_manifest_id", "prev_asccp_manifest_id", "asccp_id");
        var asccpRepo = factory.asccpQueryRepository(REQUESTER);
        for (BigInteger id : pickRepresentativeIds(asccpGraph)) {
            ExpectedHistory expected = walkHistory(asccpGraph, id);
            AsccpDetailsRecord details = asccpRepo.getAsccpDetails(new AsccpManifestId(id));
            assertEquals(expected.sinceId(), details.since().asccpManifestId().value(), "asccp since for " + id);
            assertEquals(expected.lastChangedId(), details.lastChanged() == null ? null : details.lastChanged().asccpManifestId().value(), "asccp lastChanged for " + id);
        }

        var bccpGraph = loadManifestGraph("bccp_manifest", "bccp_manifest_id", "prev_bccp_manifest_id", "bccp_id");
        var bccpRepo = factory.bccpQueryRepository(REQUESTER);
        for (BigInteger id : pickRepresentativeIds(bccpGraph)) {
            ExpectedHistory expected = walkHistory(bccpGraph, id);
            BccpDetailsRecord details = bccpRepo.getBccpDetails(new BccpManifestId(id));
            assertEquals(expected.sinceId(), details.since().bccpManifestId().value(), "bccp since for " + id);
            assertEquals(expected.lastChangedId(), details.lastChanged() == null ? null : details.lastChanged().bccpManifestId().value(), "bccp lastChanged for " + id);
        }

        var dtGraph = loadManifestGraph("dt_manifest", "dt_manifest_id", "prev_dt_manifest_id", "dt_id");
        var dtRepo = factory.dtQueryRepository(REQUESTER);
        for (BigInteger id : pickRepresentativeIds(dtGraph)) {
            ExpectedHistory expected = walkHistory(dtGraph, id);
            DtDetailsRecord details = dtRepo.getDtDetails(new DtManifestId(id));
            assertEquals(expected.sinceId(), details.since().dtManifestId().value(), "dt since for " + id);
            assertEquals(expected.lastChangedId(), details.lastChanged() == null ? null : details.lastChanged().dtManifestId().value(), "dt lastChanged for " + id);
        }
    }
}
