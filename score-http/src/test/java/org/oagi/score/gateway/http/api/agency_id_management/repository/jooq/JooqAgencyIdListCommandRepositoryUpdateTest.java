package org.oagi.score.gateway.http.api.agency_id_management.repository.jooq;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListDetailsRecord;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.agency_id_management.repository.AgencyIdListQueryRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JooqAgencyIdListCommandRepositoryUpdateTest {

    @Test
    void anUpdateWithoutAnAgencyIdListValueClearsBothColumns() {
        List<String> statements = new ArrayList<>();
        List<List<Object>> bindings = new ArrayList<>();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        AgencyIdListQueryRepository query = mock(AgencyIdListQueryRepository.class);
        when(repositoryFactory.agencyIdListQueryRepository(any())).thenReturn(query);
        AgencyIdListManifestId manifestId = new AgencyIdListManifestId(BigInteger.ONE);
        AgencyIdListDetailsRecord details = mock(AgencyIdListDetailsRecord.class);
        when(details.agencyIdListId()).thenReturn(new AgencyIdListId(BigInteger.TWO));
        when(query.getAgencyIdListDetails(manifestId)).thenReturn(details);
        ScoreUser requester = mock(ScoreUser.class);
        when(requester.userId()).thenReturn(new UserId(BigInteger.TEN));
        var dslContext = DSL.using(new MockConnection(context -> {
            statements.add(context.sql().toLowerCase(Locale.ROOT).replace("`", "").replace("oagi.", ""));
            bindings.add(Arrays.asList(context.bindings()));
            return new MockResult[]{new MockResult(1, null)};
        }), SQLDialect.MYSQL);

        new JooqAgencyIdListCommandRepository(dslContext, requester, repositoryFactory)
                .update(manifestId, "Name", "1", "list", null, null, null, null, null);

        assertThat(statements).hasSize(2);
        assertThat(statements.get(0)).contains("agency_id_list_value_manifest_id = ?");
        assertThat(bindings.get(0).get(0)).isNull();
        assertThat(statements.get(1)).contains("agency_id_list_value_id = ?");
        assertThat(bindings.get(1).get(3)).isNull();
    }
}
