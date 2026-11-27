package org.oagi.score.gateway.http.api.cc_management.repository.jooq;

import org.jooq.DSLContext;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.seq_key.SeqKeyId;
import org.oagi.score.gateway.http.api.cc_management.model.seq_key.SeqKeySummaryRecord;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigInteger;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class JooqSeqKeyCommandRepositoryMoveAfterTest {

    private static SeqKeyId seqKeyId(long id) {
        return new SeqKeyId(BigInteger.valueOf(id));
    }

    @Test
    void leavesTheOrderUnchangedWhenAnAssociationIsMovedAfterItself() {
        DSLContext dslContext = mock(DSLContext.class);
        JooqSeqKeyCommandRepository repository = new JooqSeqKeyCommandRepository(
                dslContext, mock(ScoreUser.class), mock(RepositoryFactory.class));
        SeqKeySummaryRecord seqKey = new SeqKeySummaryRecord(
                seqKeyId(2), new AccManifestId(BigInteger.ONE), null, null, null, seqKeyId(1), seqKeyId(3));

        repository.moveAfter(seqKey, seqKey);

        verifyNoInteractions(dslContext);
    }
}
