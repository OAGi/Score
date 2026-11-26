package org.oagi.score.gateway.http.api.bie_management.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The BIEs derived from an edited BIE take its changes level by level, each from the BIE it is directly based on. */
class BieEditServicePropagationTest {

    private static TopLevelAsbiepSummaryRecord bie(long id, BieState state) {
        TopLevelAsbiepSummaryRecord bie = mock(TopLevelAsbiepSummaryRecord.class);
        when(bie.topLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.valueOf(id)));
        when(bie.state()).thenReturn(state);
        return bie;
    }

    private static List<String> propagate(TopLevelAsbiepSummaryRecord saved,
                                          Map<TopLevelAsbiepId, List<TopLevelAsbiepSummaryRecord>> derivedOf) {
        List<String> calls = new ArrayList<>();
        BieEditService.propagateToDerivedBIEs(saved, id -> derivedOf.getOrDefault(id, List.of()),
                (inherited, base) -> calls.add(inherited.topLevelAsbiepId().value() + "<-" + base.topLevelAsbiepId().value()));
        return calls;
    }

    @Test
    void aBieTwoLevelsDownIsMergedWithItsDirectBase() {
        // C (3) is based on A (2), and A on the saved B (1)
        var b = bie(1, BieState.WIP);
        var a = bie(2, BieState.WIP);
        var c = bie(3, BieState.WIP);

        assertEquals(List.of("2<-1", "3<-2"), propagate(b, Map.of(
                b.topLevelAsbiepId(), List.of(a),
                a.topLevelAsbiepId(), List.of(c))));
    }

    @Test
    void everyBieDerivedFromTheSameBaseTakesItsChanges() {
        var b = bie(1, BieState.WIP);

        assertEquals(List.of("2<-1", "3<-1"), propagate(b, Map.of(
                b.topLevelAsbiepId(), List.of(bie(2, BieState.WIP), bie(3, BieState.WIP)))));
    }

    @Test
    void aDerivedBieThatIsNotInWipStateStopsThePropagation() {
        var b = bie(1, BieState.WIP);

        assertThrows(IllegalArgumentException.class, () -> propagate(b, Map.of(
                b.topLevelAsbiepId(), List.of(bie(2, BieState.QA)))));
    }
}
