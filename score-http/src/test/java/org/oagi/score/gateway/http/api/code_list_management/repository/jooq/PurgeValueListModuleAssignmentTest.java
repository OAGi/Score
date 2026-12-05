package org.oagi.score.gateway.http.api.code_list_management.repository.jooq;

import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListDetailsRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.agency_id_management.repository.AgencyIdListQueryRepository;
import org.oagi.score.gateway.http.api.agency_id_management.repository.jooq.JooqAgencyIdListCommandRepository;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListDetailsRecord;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListId;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.code_list_management.repository.CodeListQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A purged Code List or Agency ID List takes its module assignments with it, which refer to its manifest. */
class PurgeValueListModuleAssignmentTest {

    private final List<String> statements = new ArrayList<>();

    private final DSLContext dslContext = DSL.using(new MockConnection(context -> {
        statements.add(context.sql().toLowerCase());
        return new MockResult[]{new MockResult(1, null)};
    }), SQLDialect.MARIADB);

    private final ScoreUser requester = mock(ScoreUser.class);
    private final RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);

    @Test
    void deletesTheModuleAssignmentsOfACodeListBeforeItsManifest() {
        CodeListManifestId manifestId = new CodeListManifestId(BigInteger.ONE);
        CodeListDetailsRecord details = mock(CodeListDetailsRecord.class);
        when(details.codeListManifestId()).thenReturn(manifestId);
        when(details.codeListId()).thenReturn(new CodeListId(BigInteger.TWO));
        when(details.valueList()).thenReturn(List.of());
        CodeListQueryRepository query = mock(CodeListQueryRepository.class);
        when(query.getCodeListDetails(manifestId)).thenReturn(details);
        when(repositoryFactory.codeListQueryRepository(requester)).thenReturn(query);

        new JooqCodeListCommandRepository(dslContext, requester, repositoryFactory).delete(manifestId);

        assertDeletedBefore("module_code_list_manifest", "code_list_manifest");
    }

    @Test
    void deletesTheModuleAssignmentsOfAnAgencyIdListBeforeItsManifest() {
        AgencyIdListManifestId manifestId = new AgencyIdListManifestId(BigInteger.ONE);
        AgencyIdListDetailsRecord details = mock(AgencyIdListDetailsRecord.class);
        when(details.agencyIdListManifestId()).thenReturn(manifestId);
        when(details.agencyIdListId()).thenReturn(new AgencyIdListId(BigInteger.TWO));
        when(details.valueList()).thenReturn(List.of());
        AgencyIdListQueryRepository query = mock(AgencyIdListQueryRepository.class);
        when(query.getAgencyIdListDetails(manifestId)).thenReturn(details);
        when(repositoryFactory.agencyIdListQueryRepository(requester)).thenReturn(query);

        new JooqAgencyIdListCommandRepository(dslContext, requester, repositoryFactory).delete(manifestId);

        assertDeletedBefore("module_agency_id_list_manifest", "agency_id_list_manifest");
    }

    private void assertDeletedBefore(String moduleTable, String manifestTable) {
        int assignments = deletionOf(moduleTable);
        int manifest = deletionOf(manifestTable);
        assertTrue(assignments >= 0 && assignments < manifest, () -> String.join(" | ", statements));
    }

    /** The position of the statement that deletes from the table, which is named with or without its schema. */
    private int deletionOf(String table) {
        for (int i = 0; i < statements.size(); i++) {
            String sql = statements.get(i);
            if (sql.startsWith("delete from") && sql.split(" ")[2].replace("`", "").replaceAll(".*[.]", "").equals(table)) {
                return i;
            }
        }
        return -1;
    }
}
