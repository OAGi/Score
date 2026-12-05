package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt.DtUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt_sc.DtScUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.Definition;
import org.oagi.score.gateway.http.api.cc_management.model.dt.*;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.*;
import org.oagi.score.gateway.http.api.cc_management.repository.DtCommandRepository;
import org.oagi.score.gateway.http.api.cc_management.repository.DtQueryRepository;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseSummaryRecord;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Saving a base Data Type passes its change on to the Data Types that are based on it. The ones in WIP state take only what the
 * base changed. The ones that are not in WIP state are skipped, with the Data Types below them, when the change reaches only
 * what they can still decide themselves; when it reaches a value domain, a value constraint, a term or a cardinality, the save
 * of the base is refused.
 */
class CcCommandServiceDtPropagationTest {

    private static final NamespaceId NS_OLD = new NamespaceId(BigInteger.ONE);
    private static final NamespaceId NS_NEW = new NamespaceId(BigInteger.TWO);

    private static final DtManifestId BASE = new DtManifestId(BigInteger.valueOf(1));
    private static final DtManifestId WIP_DERIVED = new DtManifestId(BigInteger.valueOf(2));
    private static final DtManifestId DRAFT_DERIVED = new DtManifestId(BigInteger.valueOf(3));
    private static final DtManifestId BELOW_DRAFT = new DtManifestId(BigInteger.valueOf(4));

    private final UserId userId = new UserId(BigInteger.ONE);
    private final ScoreUser requester = new ScoreUser(userId, "dev", "Dev", null, true, List.of(ScoreRole.DEVELOPER));
    private final UserSummaryRecord owner = mock(UserSummaryRecord.class);
    private final ReleaseSummaryRecord release = mock(ReleaseSummaryRecord.class);
    private final DtQueryRepository query = mock(DtQueryRepository.class);
    private final DtCommandRepository command = mock(DtCommandRepository.class);
    private CcCommandService service;

    @BeforeEach
    void setUp() {
        service = new CcCommandService();
        RepositoryFactory repositories = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
        when(repositories.dtQueryRepository(any())).thenReturn(query);
        when(repositories.dtCommandRepository(any())).thenReturn(command);
        when(owner.userId()).thenReturn(userId);
        when(release.releaseId()).thenReturn(null);
    }

    private static BigInteger n(long value) {
        return BigInteger.valueOf(value);
    }

    private DtSummaryRecord dt(DtManifestId id, DtManifestId basedOn, CcState state, NamespaceId namespace) {
        return new DtSummaryRecord(null, release, id, new DtId(id.value()), null, basedOn,
                "DT " + id.value(), "Text", null, "Text", null, false, false, state, namespace,
                null, null, 1, owner, null, null);
    }

    private static DtAwdPriSummaryRecord pri(long id, boolean isDefault) {
        return new DtAwdPriSummaryRecord(new DtAwdPriId(n(id)), null, new DtId(n(id)), "String",
                new XbtManifestId(BigInteger.TEN), "string", null, null, null, null, isDefault);
    }

    private DtUpdateRequest request(NamespaceId namespace) {
        return DtUpdateRequest.builder(BASE).namespaceId(namespace).dtAwdPriList(List.of(pri(1, true))).build();
    }

    /** The base is read before and after the save; its derived Data Types are the given ones. */
    private void baseChangesNamespace(NamespaceId from, NamespaceId to, DtSummaryRecord... derived) {
        when(query.getDtSummary(BASE)).thenReturn(dt(BASE, null, CcState.WIP, from), dt(BASE, null, CcState.WIP, to));
        when(query.getDtAwdPriSummaryList(BASE)).thenReturn(List.of(pri(1, true)));
        when(query.getInheritedDtSummaryList(BASE)).thenReturn(List.of(derived));
        for (DtSummaryRecord d : derived) {
            when(query.getDtSummary(d.dtManifestId())).thenReturn(d);
            when(query.getDtAwdPriSummaryList(d.dtManifestId())).thenReturn(List.of(pri(d.dtManifestId().value().longValue() * 10, true)));
            when(query.getInheritedDtSummaryList(d.dtManifestId())).thenReturn(List.of());
        }
        when(command.update(eq(BASE), any(), any(), any(), any(), any(), any())).thenReturn(true);
        when(command.update(argThatIsNot(BASE), any(), any(), any(), any(), any(), any())).thenReturn(true);
    }

    private static DtManifestId argThatIsNot(DtManifestId id) {
        return org.mockito.ArgumentMatchers.argThat(arg -> !id.equals(arg));
    }

    @Test
    void skipsAnInheritedDtThatIsNotInWipStateAndTheDtsBelowIt() {
        DtSummaryRecord wip = dt(WIP_DERIVED, BASE, CcState.WIP, NS_OLD);
        DtSummaryRecord draft = dt(DRAFT_DERIVED, BASE, CcState.Draft, NS_OLD);
        baseChangesNamespace(NS_OLD, NS_NEW, draft, wip);
        when(query.getInheritedDtSummaryList(DRAFT_DERIVED)).thenReturn(List.of(dt(BELOW_DRAFT, DRAFT_DERIVED, CcState.WIP, NS_OLD)));

        assertEquals(List.of(BASE), service.updateDtList(requester, List.of(request(NS_NEW))));

        // the WIP sibling takes the new namespace, the Draft one and the one below it are not touched
        verify(command).update(eq(WIP_DERIVED), any(), any(), any(), eq(NS_NEW), any(), any());
        verify(command, never()).update(eq(DRAFT_DERIVED), any(), any(), any(), any(), any(), any());
        verify(command, never()).update(eq(BELOW_DRAFT), any(), any(), any(), any(), any(), any());
        verify(query, never()).getInheritedDtSummaryList(DRAFT_DERIVED);
    }

    @Test
    void skipsEveryStateButWip() {
        for (CcState state : CcState.values()) {
            if (state == CcState.WIP) {
                continue;
            }
            reset(command, query);
            baseChangesNamespace(NS_OLD, NS_NEW, dt(DRAFT_DERIVED, BASE, state, NS_OLD));

            service.updateDtList(requester, List.of(request(NS_NEW)));

            verify(command, never()).update(eq(DRAFT_DERIVED), any(), any(), any(), any(), any(), any());
        }
    }

    @Test
    void aBaseSaveWithoutAChangeLeavesTheInheritedDtsUntouched() {
        DtSummaryRecord wip = dt(WIP_DERIVED, BASE, CcState.WIP, NS_OLD);
        baseChangesNamespace(NS_NEW, NS_NEW, wip);

        service.updateDtList(requester, List.of(request(NS_NEW)));

        verify(command, never()).update(eq(WIP_DERIVED), any(), any(), any(), any(), any(), any());
        // the row of the inherited DT is 20 (see baseChangesNamespace): it is not rewritten, deleted or added to
        verify(command, never()).updateDtAwdPri(eq(new DtAwdPriId(n(20))), any(), any(), any(), any(), anyBoolean());
        verify(command, never()).deleteDtAwdPri(new DtAwdPriId(n(20)));
        verify(command, never()).createDtAwdPri(any(), eq(new DtId(WIP_DERIVED.value())), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void aDerivedDtThatIsBackInWipTakesOnlyTheNewChange() {
        // The first save of the base changed its namespace while the derived DT was in Draft state: it was skipped.
        DtSummaryRecord draft = dt(WIP_DERIVED, BASE, CcState.Draft, NS_OLD);
        baseChangesNamespace(NS_OLD, NS_NEW, draft);
        service.updateDtList(requester, List.of(request(NS_NEW)));
        verify(command, never()).update(eq(WIP_DERIVED), any(), any(), any(), any(), any(), any());

        // The derived DT is in WIP state again, and the next save of the base changes the deprecated flag only.
        reset(command, query);
        DtSummaryRecord wip = dt(WIP_DERIVED, BASE, CcState.WIP, NS_OLD);
        baseChangesNamespace(NS_NEW, NS_NEW, wip);
        service.updateDtList(requester, List.of(request(NS_NEW)));

        // the namespace of the skipped change is not applied later
        verify(command, never()).update(eq(WIP_DERIVED), any(), any(), any(), any(), any(), any());
    }

    @Test
    void refusesTheSaveWhenTheChangeOfTheValueDomainsReachesADtThatIsNotInWipState() {
        DtSummaryRecord draft = dt(DRAFT_DERIVED, BASE, CcState.Draft, NS_OLD);
        baseChangesNamespace(NS_OLD, NS_OLD, draft);
        // the base got a second value domain (another XBT) while it was saved
        var added = new DtAwdPriSummaryRecord(new DtAwdPriId(n(7)), null, new DtId(n(7)), "String",
                new XbtManifestId(BigInteger.valueOf(11)), "token", null, null, null, null, false);
        when(query.getDtAwdPriSummaryList(BASE)).thenReturn(List.of(pri(1, true)), List.of(pri(1, true), added));

        var thrown = assertThrows(IllegalArgumentException.class,
                () -> service.updateDtList(requester, List.of(request(NS_OLD))));

        assertEquals(true, thrown.getMessage().contains("Value Domain") && thrown.getMessage().contains("DT " + DRAFT_DERIVED.value()));
        verify(command, never()).update(eq(DRAFT_DERIVED), any(), any(), any(), any(), any(), any());
    }

    @Test
    void aDirectUpdateOfADtThatIsNotInWipStateIsStillRefused() {
        when(query.getDtSummary(BASE)).thenReturn(dt(BASE, null, CcState.Draft, NS_OLD));

        assertThrows(IllegalArgumentException.class, () -> service.updateDtList(requester, List.of(request(NS_NEW))));

        verify(command, never()).update(any(), any(), any(), any(), any(), any(), any());
    }

    // ---- supplementary components ---------------------------------------------------------------------------------

    private static final DtScManifestId BASE_SC = new DtScManifestId(BigInteger.valueOf(101));
    private static final DtScManifestId WIP_SC = new DtScManifestId(BigInteger.valueOf(102));
    private static final DtScManifestId DRAFT_SC = new DtScManifestId(BigInteger.valueOf(103));
    private static final DtManifestId WIP_OWNER = new DtManifestId(BigInteger.valueOf(202));
    private static final DtManifestId DRAFT_OWNER = new DtManifestId(BigInteger.valueOf(203));

    private DtScSummaryRecord sc(DtScManifestId id, DtManifestId owner, DtScManifestId basedOn, int max) {
        return sc(id, owner, basedOn, max, "Text", null);
    }

    private DtScSummaryRecord sc(DtScManifestId id, DtManifestId owner, DtScManifestId basedOn, int max,
                                 String representationTerm, Definition definition) {
        return new DtScSummaryRecord(null, release, id, new DtScId(id.value()), null, owner, basedOn,
                "SC " + id.value(), "Object", "Property", representationTerm, new Cardinality(0, max), false, CcState.WIP,
                null, definition, 1, this.owner, null, null);
    }

    private static DtScAwdPriSummaryRecord scPri(long id) {
        return new DtScAwdPriSummaryRecord(new DtScAwdPriId(n(id)), null, new DtScId(n(id)), "String",
                new XbtManifestId(BigInteger.TEN), "string", null, null, null, null, true);
    }

    /** The base component is read before and after its save; one derived component is in a WIP DT, the other in a Draft DT. */
    private void baseScChanges(DtScSummaryRecord baseBefore, DtScSummaryRecord baseAfter) {
        when(query.getDtSummary(any(DtManifestId.class))).thenReturn(dt(WIP_OWNER, null, CcState.WIP, NS_OLD));
        when(query.getDtSummary(DRAFT_OWNER)).thenReturn(dt(DRAFT_OWNER, null, CcState.Draft, NS_OLD));
        when(query.getDtScSummary(BASE_SC)).thenReturn(baseBefore, baseAfter);
        when(query.getDtScSummary(WIP_SC)).thenReturn(sc(WIP_SC, WIP_OWNER, BASE_SC, 5));
        when(query.getDtScSummary(DRAFT_SC)).thenReturn(sc(DRAFT_SC, DRAFT_OWNER, BASE_SC, 5));
        when(query.getDtScAwdPriSummaryList(any(DtScManifestId.class))).thenReturn(List.of(scPri(1)));
        when(query.getInheritedDtScSummaryList(BASE_SC)).thenReturn(List.of(
                sc(WIP_SC, WIP_OWNER, BASE_SC, 5), sc(DRAFT_SC, DRAFT_OWNER, BASE_SC, 5)));
        when(query.getInheritedDtScSummaryList(WIP_SC)).thenReturn(List.of());
        when(command.updateDtSc(any(), any(), any(), any(), any(), any(), any())).thenReturn(true);
    }

    private DtScUpdateRequest scRequest(int max, String representationTerm) {
        return DtScUpdateRequest.builder(BASE_SC).propertyTerm("Property").representationTerm(representationTerm)
                .cardinalityMin(0).cardinalityMax(max).dtScAwdPriList(List.of(scPri(1))).build();
    }

    @Test
    void refusesTheSaveWhenTheCardinalityReachesAComponentOfADtThatIsNotInWipState() {
        baseScChanges(sc(BASE_SC, WIP_OWNER, null, 5), sc(BASE_SC, WIP_OWNER, null, 3));

        var thrown = assertThrows(IllegalArgumentException.class,
                () -> service.updateDtScList(requester, List.of(scRequest(3, "Text"))));

        assertEquals(true, thrown.getMessage().contains("Cardinality"));
        verify(command, never()).updateDtSc(eq(DRAFT_SC), any(), any(), any(), any(), any(), any());
    }

    @Test
    void refusesTheSaveWhenTheRepresentationTermReachesAComponentOfADtThatIsNotInWipState() {
        baseScChanges(sc(BASE_SC, WIP_OWNER, null, 5, "Text", null), sc(BASE_SC, WIP_OWNER, null, 5, "Code", null));
        // the derived components have the old Representation Term of the base
        when(query.getDtScSummary(DRAFT_SC)).thenReturn(sc(DRAFT_SC, DRAFT_OWNER, BASE_SC, 5, "Text", null));
        when(query.getInheritedDtScSummaryList(BASE_SC)).thenReturn(List.of(sc(DRAFT_SC, DRAFT_OWNER, BASE_SC, 5, "Text", null)));

        var thrown = assertThrows(IllegalArgumentException.class,
                () -> service.updateDtScList(requester, List.of(scRequest(5, "Code"))));

        assertEquals(true, thrown.getMessage().contains("Representation Term"));
    }

    @Test
    void skipsAComponentOfADtThatIsNotInWipStateWhenOnlyTheDefinitionChangesAndUpdatesTheOthers() {
        baseScChanges(sc(BASE_SC, WIP_OWNER, null, 5, "Text", new Definition("old", null)),
                sc(BASE_SC, WIP_OWNER, null, 5, "Text", new Definition("new", null)));
        when(query.getInheritedDtScSummaryList(BASE_SC)).thenReturn(List.of(
                sc(DRAFT_SC, DRAFT_OWNER, BASE_SC, 5, "Text", new Definition("old", null)),
                sc(WIP_SC, WIP_OWNER, BASE_SC, 5, "Text", new Definition("old", null))));

        var baseRequest = DtScUpdateRequest.builder(BASE_SC).propertyTerm("Property").representationTerm("Text")
                .cardinalityMin(0).cardinalityMax(5).definition("new").dtScAwdPriList(List.of(scPri(1))).build();
        assertEquals(List.of(BASE_SC), service.updateDtScList(requester, List.of(baseRequest)));

        verify(command).updateDtSc(eq(WIP_SC), any(), any(), any(), any(), any(), any());
        verify(command, never()).updateDtSc(eq(DRAFT_SC), any(), any(), any(), any(), any(), any());
    }

    // ---- the Property Term check of a supplementary component (Issue #1240) ----

    /** The component 'Property' of the base is read for the save; another component of the Data Type has the same Property Term. */
    private void scSharesItsPropertyTermWithAnother() {
        baseScChanges(sc(BASE_SC, WIP_OWNER, null, 5, "Text", new Definition("old", null)),
                sc(BASE_SC, WIP_OWNER, null, 5, "Text", new Definition("new", null)));
        when(query.getInheritedDtScSummaryList(BASE_SC)).thenReturn(List.of());
        when(query.hasSamePropertyTerm(any(), any())).thenReturn(true);
    }

    @Test
    void savesAComponentWhoseDefinitionChangesWhileAnotherComponentSharesItsPropertyTerm() {
        scSharesItsPropertyTermWithAnother();

        var request = DtScUpdateRequest.builder(BASE_SC).propertyTerm("Property").representationTerm("Text")
                .cardinalityMin(0).cardinalityMax(5).definition("new").dtScAwdPriList(List.of(scPri(1))).build();

        assertEquals(List.of(BASE_SC), service.updateDtScList(requester, List.of(request)));
        verify(query, never()).hasSamePropertyTerm(any(), any());
        verify(command).updateDtSc(eq(BASE_SC), any(), any(), any(), any(), any(), any());
    }

    @Test
    void refusesAPropertyTermThatIsGivenToAComponentWhenAnotherComponentHasIt() {
        scSharesItsPropertyTermWithAnother();

        var request = DtScUpdateRequest.builder(BASE_SC).propertyTerm("List").representationTerm("Text")
                .cardinalityMin(0).cardinalityMax(5).dtScAwdPriList(List.of(scPri(1))).build();

        var thrown = assertThrows(IllegalArgumentException.class, () -> service.updateDtScList(requester, List.of(request)));

        assertEquals("There is an another supplementary component whose property term is same with the request: List",
                thrown.getMessage());
        verify(command, never()).updateDtSc(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void acceptsAPropertyTermThatIsGivenToAComponentWhenNoOtherComponentHasIt() {
        scSharesItsPropertyTermWithAnother();
        when(query.hasSamePropertyTerm(any(), any())).thenReturn(false);

        var request = DtScUpdateRequest.builder(BASE_SC).propertyTerm("Renamed").representationTerm("Text")
                .cardinalityMin(0).cardinalityMax(5).dtScAwdPriList(List.of(scPri(1))).build();

        assertEquals(List.of(BASE_SC), service.updateDtScList(requester, List.of(request)));
        verify(query).hasSamePropertyTerm(BASE_SC, "Renamed");
    }

    // ---- clearing the Definition ----

    @Test
    void aSupplementaryComponentWithoutDefinitionAndSourceIsUpdatedWithAnEmptyDefinition() {
        baseScChanges(sc(BASE_SC, WIP_OWNER, null, 5, "Text", new Definition("old", null)),
                sc(BASE_SC, WIP_OWNER, null, 5, "Text", null));
        when(query.getInheritedDtScSummaryList(BASE_SC)).thenReturn(List.of());

        service.updateDtScList(requester, List.of(scRequest(5, "Text")));

        verify(command).updateDtSc(eq(BASE_SC), any(), any(), any(), any(), any(), eq(new Definition(null, null)));
    }

    @Test
    void aDataTypeWithoutDefinitionAndSourceIsUpdatedWithAnEmptyDefinition() {
        baseChangesNamespace(NS_NEW, NS_NEW);

        service.updateDtList(requester, List.of(request(NS_NEW)));

        verify(command).update(eq(BASE), any(), any(), any(), any(), any(), eq(new Definition(null, null)));
    }
}
