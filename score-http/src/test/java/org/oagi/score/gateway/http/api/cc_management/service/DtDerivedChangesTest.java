package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt.DtUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt_sc.DtScUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.CcState;
import org.oagi.score.gateway.http.api.cc_management.model.Definition;
import org.oagi.score.gateway.http.api.cc_management.model.ValueConstraint;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScSummaryRecord;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;

import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A derived Data Type takes over only the change that its base made, and keeps what it customized.
 */
class DtDerivedChangesTest {

    private static final NamespaceId NS_OLD = new NamespaceId(BigInteger.ONE);
    private static final NamespaceId NS_NEW = new NamespaceId(BigInteger.TWO);
    private static final NamespaceId NS_OWN = new NamespaceId(BigInteger.TEN);

    private static BigInteger n(long value) {
        return BigInteger.valueOf(value);
    }

    private static XbtManifestId xbt(long id) {
        return new XbtManifestId(n(id));
    }

    /** Each manifest ID below 100 is a list of its own; 101 and 102 are the manifests of lists 1 and 2 in another release. */
    private static final DtDerivedChanges.ListIdentity LISTS = new DtDerivedChanges.ListIdentity(
            id -> "code list " + id.value().intValue() % 100, id -> "agency ID list " + id.value().intValue() % 100);

    // ---- value domains of a Data Type --------------------------------------------------------------------------

    private static DtAwdPriSummaryRecord pri(long id, String primitive, long xbt, boolean isDefault) {
        return new DtAwdPriSummaryRecord(new DtAwdPriId(n(id)), null, new DtId(n(1)), primitive,
                xbt(xbt), null, null, null, null, null, isDefault);
    }

    private static List<String> keysOf(List<DtAwdPriSummaryRecord> pris) {
        return pris.stream().map(e -> e.cdtPriName() + ":" + e.xbtManifestId().value() + (e.isDefault() ? "*" : "")).sorted().toList();
    }

    private static List<DtAwdPriSummaryRecord> derive(List<DtAwdPriSummaryRecord> before, List<DtAwdPriSummaryRecord> after,
                                                      List<DtAwdPriSummaryRecord> derived) {
        return DtDerivedChanges.derive(before, after, derived,
                e -> java.util.Arrays.asList(e.cdtPriName(), e.xbtManifestId(), e.codeListManifestId(), e.agencyIdListManifestId()),
                DtAwdPriSummaryRecord::isDefault,
                (e, isDefault) -> new DtAwdPriSummaryRecord(e.dtAwdPriId(), e.releaseId(), e.dtId(), e.cdtPriName(),
                        e.xbtManifestId(), e.xbtName(), e.codeListManifestId(), e.codeListName(),
                        e.agencyIdListManifestId(), e.agencyIdListName(), isDefault));
    }

    @Test
    void addsOnlyWhatTheBaseAddedAndKeepsWhatTheDerivedOneAdded() {
        var base = List.of(pri(1, "String", 10, true));
        var baseAfter = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false));
        // the derived one has its own entry that the base does not have, and its own row ids
        var derived = List.of(pri(11, "String", 10, true), pri(12, "Boolean", 30, false));

        assertEquals(List.of("Boolean:30", "Decimal:20", "String:10*"), keysOf(derive(base, baseAfter, derived)));
    }

    @Test
    void doesNotAddWhatTheDerivedOneAlreadyHas() {
        var base = List.of(pri(1, "String", 10, true));
        var baseAfter = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false));
        var derived = List.of(pri(11, "String", 10, true), pri(12, "Decimal", 20, false));

        List<DtAwdPriSummaryRecord> result = derive(base, baseAfter, derived);

        assertEquals(List.of("Decimal:20", "String:10*"), keysOf(result));
        // the rows of the derived one are kept, so they are updated and not recreated
        assertEquals(List.of(11L, 12L), result.stream().map(e -> e.dtAwdPriId().value().longValue()).sorted().toList());
    }

    @Test
    void doesNotAddWhatTheDerivedOneRemovedDeliberately() {
        var base = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false));
        var baseUnchanged = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false), pri(3, "Boolean", 30, false));
        var derived = List.of(pri(11, "String", 10, true));

        // Decimal was removed on the derived one; only Boolean is new on the base
        assertEquals(List.of("Boolean:30", "String:10*"), keysOf(derive(base, baseUnchanged, derived)));
    }

    @Test
    void removesWhatTheBaseRemoved() {
        var base = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false));
        var baseAfter = List.of(pri(1, "String", 10, true));
        var derived = List.of(pri(11, "String", 10, true), pri(12, "Decimal", 20, false), pri(13, "Boolean", 30, false));

        assertEquals(List.of("Boolean:30", "String:10*"), keysOf(derive(base, baseAfter, derived)));
    }

    @Test
    void matchesByPrimitiveAndNotByTheXbtAlone() {
        // The same XBT is allowed for two primitives
        var base = List.of(pri(1, "String", 10, true), pri(2, "Token", 10, false));
        var baseAfter = List.of(pri(1, "String", 10, true));
        var derived = List.of(pri(11, "String", 10, true), pri(12, "Token", 10, false));

        assertEquals(List.of("String:10*"), keysOf(derive(base, baseAfter, derived)));
    }

    @Test
    void leavesAnUnchangedBaseAloneWhateverTheDerivedOneHas() {
        var base = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false));
        var derived = List.of(pri(11, "Decimal", 20, true), pri(12, "Boolean", 30, false));

        assertEquals(List.of("Boolean:30", "Decimal:20*"), keysOf(derive(base, base, derived)));
    }

    @Test
    void theDerivedDefaultFollowsTheBaseDefaultOnlyWhileItIsTheOldBaseDefault() {
        var base = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false));
        var baseAfter = List.of(pri(1, "String", 10, false), pri(2, "Decimal", 20, true));

        var follows = List.of(pri(11, "String", 10, true), pri(12, "Decimal", 20, false));
        assertEquals(List.of("Decimal:20*", "String:10"), keysOf(derive(base, baseAfter, follows)));

        var ownDefault = List.of(pri(11, "String", 10, false), pri(12, "Decimal", 20, false), pri(13, "Boolean", 30, true));
        assertEquals(List.of("Boolean:30*", "Decimal:20", "String:10"), keysOf(derive(base, baseAfter, ownDefault)));
    }

    @Test
    void aDefaultThatTheBaseRemovedIsReplacedByTheNewBaseDefault() {
        var base = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false));
        var baseAfter = List.of(pri(1, "String", 10, true));
        var derived = List.of(pri(11, "String", 10, false), pri(12, "Decimal", 20, true));

        assertEquals(List.of("String:10*"), keysOf(derive(base, baseAfter, derived)));
    }

    @Test
    void theDefaultOfTheBaseIsAddedWhenTheDerivedOneMustFollowItAndLacksIt() {
        var base = List.of(pri(1, "String", 10, true), pri(2, "Decimal", 20, false));
        var baseAfter = List.of(pri(1, "String", 10, false), pri(2, "Decimal", 20, true));
        var derived = List.of(pri(11, "String", 10, true));

        assertEquals(List.of("Decimal:20*", "String:10"), keysOf(derive(base, baseAfter, derived)));
    }

    // ---- a Data Type -----------------------------------------------------------------------------------------------

    private static DtSummaryRecord dt(long id, NamespaceId namespace, String content, String source, boolean deprecated,
                                      String contentComponentDefinition) {
        return new DtSummaryRecord(null, null, new DtManifestId(n(id)), new DtId(n(id)), null, null,
                "Den " + id, "Text", "Q" + id, "Text", null, false, deprecated, CcState.WIP, namespace,
                contentComponentDefinition, (content != null || source != null) ? new Definition(content, source) : null,
                1, null, null, null);
    }

    private static final List<DtAwdPriSummaryRecord> SAME = List.of(pri(1, "String", 10, true));

    private static Optional<DtUpdateRequest> forDt(DtSummaryRecord before, DtSummaryRecord after, DtSummaryRecord derived) {
        return DtDerivedChanges.forDt(before, SAME, after, SAME, derived, List.of(pri(11, "String", 10, true)), LISTS);
    }

    @Test
    void changesNothingWhenTheBaseChangedNothing() {
        var base = dt(1, NS_OLD, "def", "src", false, "ccd");
        var derived = dt(2, NS_OWN, "own def", "own src", true, "own ccd");

        assertTrue(forDt(base, base, derived).isEmpty());
    }

    @Test
    void keepsTheNamespaceOfTheDerivedOneUnlessItIsTheOldNamespaceOfTheBase() {
        var before = dt(1, NS_OLD, null, null, false, null);
        var after = dt(1, NS_NEW, null, null, false, null);

        // changed on the base, derived has its own: kept, so nothing changes
        assertTrue(forDt(before, after, dt(2, NS_OWN, null, null, false, null)).isEmpty());
        // derived has the old namespace of the base: follows
        assertEquals(NS_NEW, forDt(before, after, dt(2, NS_OLD, null, null, false, null)).orElseThrow().namespaceId());
    }

    @Test
    void decidesTheDefinitionContentAndSourceEachOnItsOwn() {
        var before = dt(1, NS_OLD, "old content", "old source", false, null);
        var after = dt(1, NS_OLD, "new content", "new source", false, null);

        // the content is the derived one's own, the source is still the base's: only the source follows
        DtUpdateRequest onlySource = forDt(before, after, dt(2, NS_OLD, "own content", "old source", false, null)).orElseThrow();
        assertEquals("own content", onlySource.definition());
        assertEquals("new source", onlySource.definitionSource());

        // the other way round
        DtUpdateRequest onlyContent = forDt(before, after, dt(2, NS_OLD, "old content", "own source", false, null)).orElseThrow();
        assertEquals("new content", onlyContent.definition());
        assertEquals("own source", onlyContent.definitionSource());

        // both are the derived one's own
        assertTrue(forDt(before, after, dt(2, NS_OLD, "own content", "own source", false, null)).isEmpty());
    }

    @Test
    void neverSendsNullForAFieldThatItDoesNotPassOn() {
        var before = dt(1, NS_OLD, "old", "src", false, "old ccd");
        var after = dt(1, NS_OLD, "new", "src", false, "old ccd");
        var derived = dt(2, NS_OWN, "old", "own src", false, "own ccd");

        DtUpdateRequest request = forDt(before, after, derived).orElseThrow();

        assertEquals("new", request.definition());
        assertEquals("own src", request.definitionSource());
        assertEquals("own ccd", request.contentComponentDefinition());
        assertEquals(NS_OWN, request.namespaceId());
        assertEquals("Q2", request.qualifier());
        assertNotNull(request.deprecated());
        assertEquals(1, request.dtAwdPriList().size());
    }

    @Test
    void passesOnADeprecationOnlyToADerivedOneThatIsNotDeprecated() {
        var before = dt(1, NS_OLD, null, null, false, null);
        var after = dt(1, NS_OLD, null, null, true, null);

        assertTrue(forDt(before, after, dt(2, NS_OLD, null, null, false, null)).orElseThrow().deprecated());
        assertTrue(forDt(before, after, dt(2, NS_OLD, null, null, true, null)).isEmpty());
        // a base that was already deprecated does not deprecate a derived one that is not
        assertTrue(forDt(after, after, dt(2, NS_OLD, null, null, false, null)).isEmpty());
    }

    // ---- a supplementary component ---------------------------------------------------------------------------------

    private static DtScSummaryRecord sc(long id, int min, int max, String content, String source, ValueConstraint vc) {
        return new DtScSummaryRecord(null, null, new DtScManifestId(n(id)), new DtScId(n(id)), null,
                new DtManifestId(n(id)), null, "Den " + id, "Object", "Property", "Text", new Cardinality(min, max),
                false, CcState.WIP, vc, (content != null || source != null) ? new Definition(content, source) : null,
                1, null, null, null);
    }

    private static DtScAwdPriSummaryRecord scPri(long id, String primitive, long xbt, boolean isDefault) {
        return new DtScAwdPriSummaryRecord(new DtScAwdPriId(n(id)), null, new DtScId(n(1)), primitive,
                xbt(xbt), null, null, null, null, null, isDefault);
    }

    private static final List<DtScAwdPriSummaryRecord> SC_SAME = List.of(scPri(1, "String", 10, true));

    private static Optional<DtScUpdateRequest> forSc(DtScSummaryRecord before, DtScSummaryRecord after, DtScSummaryRecord derived) {
        return DtDerivedChanges.forDtSc(before, SC_SAME, after, SC_SAME, derived, List.of(scPri(11, "String", 10, true)), LISTS);
    }

    @Test
    void cardinalityFollowsTheBaseWhereTheDerivedOneHasTheOldValue() {
        Cardinality result = DtDerivedChanges.cardinality(new Cardinality(0, 1), new Cardinality(1, 1), new Cardinality(0, 1));
        assertEquals(new Cardinality(1, 1), result);
    }

    @Test
    void cardinalityKeepsTheDerivedValuesWithinTheNewBaseRange() {
        // base 0..5 became 0..3, derived 1..2 is within it
        assertEquals(new Cardinality(1, 2),
                DtDerivedChanges.cardinality(new Cardinality(0, 5), new Cardinality(0, 3), new Cardinality(1, 2)));
        // derived 1..-1 (unbounded) under a base 0..3
        assertEquals(new Cardinality(1, 3),
                DtDerivedChanges.cardinality(new Cardinality(0, -1), new Cardinality(0, 3), new Cardinality(1, -1)));
    }

    @Test
    void cardinalityNarrowsEachSideThatIsOutsideOfTheNewBaseRange() {
        // base 0..5 became 2..4; derived 1..6 is outside on both sides
        assertEquals(new Cardinality(2, 4),
                DtDerivedChanges.cardinality(new Cardinality(0, 5), new Cardinality(2, 4), new Cardinality(1, 6)));
        // only the maximum is outside
        assertEquals(new Cardinality(1, 3),
                DtDerivedChanges.cardinality(new Cardinality(0, 5), new Cardinality(0, 3), new Cardinality(1, 4)));
    }

    @Test
    void cardinalityTakesBothValuesFromTheBaseWhenTheMinimumWouldBeAboveTheMaximum() {
        // base 0..5 became 0..1; derived 3..4 is entirely above it
        assertEquals(new Cardinality(0, 1),
                DtDerivedChanges.cardinality(new Cardinality(0, 5), new Cardinality(0, 1), new Cardinality(3, 4)));
        // base became 5..6; derived 0..2 is entirely below it
        assertEquals(new Cardinality(5, 6),
                DtDerivedChanges.cardinality(new Cardinality(0, 6), new Cardinality(5, 6), new Cardinality(0, 2)));
    }

    @Test
    void valueConstraintAndDefinitionChangeOnlyWhereTheDerivedOneHasTheOldBaseValue() {
        var before = sc(1, 0, 1, "def", "src", new ValueConstraint("a", null));
        var after = sc(1, 0, 1, "new def", "src", new ValueConstraint("b", null));

        DtScUpdateRequest follows = forSc(before, after, sc(2, 0, 1, "def", "src", new ValueConstraint("a", null))).orElseThrow();
        assertEquals("b", follows.defaultValue());
        assertEquals("new def", follows.definition());

        // a derived value constraint of its own and a Definition content of its own stay
        assertTrue(forSc(before, after, sc(2, 0, 1, "own def", "src", new ValueConstraint("own", null))).isEmpty());
        DtScUpdateRequest keeps = forSc(before, after, sc(2, 0, 1, "def", "src", new ValueConstraint("own", null))).orElseThrow();
        assertEquals("own", keeps.defaultValue());
        assertEquals("new def", keeps.definition());
    }

    @Test
    void aFixedValueIsPassedOnAsAFixedValue() {
        var before = sc(1, 0, 1, null, null, null);
        var after = sc(1, 0, 1, null, null, new ValueConstraint(null, "fixed"));

        DtScUpdateRequest request = forSc(before, after, sc(2, 0, 1, null, null, null)).orElseThrow();

        assertEquals("fixed", request.fixedValue());
        assertNull(request.defaultValue());
    }

    @Test
    void aSupplementaryComponentOfABaseThatChangedNothingIsLeftAlone() {
        var base = sc(1, 0, 1, "def", "src", new ValueConstraint("a", null));

        assertTrue(forSc(base, base, sc(2, 0, 0, "own", "own", new ValueConstraint("own", null))).isEmpty());
    }

    @Test
    void theDefaultValueDomainOfASupplementaryComponentFollowsTheBaseWhenTheyPointToTheManifestsOfDifferentReleases() {
        // The same XBTs (by name) have a manifest in each release that has them: the base points to the ones of one release and
        // the derived one to the ones of another.
        var string = "String";
        var baseBefore = List.of(namedScPri(1, string, "string", 10, true), namedScPri(2, string, "token", 11, false));
        var baseAfter = List.of(namedScPri(1, string, "string", 10, false), namedScPri(2, string, "token", 11, true));
        var derived = List.of(namedScPri(21, string, "string", 910, true), namedScPri(22, string, "token", 911, false));

        var request = DtDerivedChanges.forDtSc(sc(1, 0, 1, null, null, null), baseBefore, sc(1, 0, 1, null, null, null), baseAfter,
                sc(2, 0, 1, null, null, null), derived, LISTS).orElseThrow();

        assertEquals(List.of("string:false", "token:true"), request.dtScAwdPriList().stream()
                .map(e -> e.xbtName() + ":" + e.isDefault()).sorted().toList());
    }

    private static DtScAwdPriSummaryRecord namedScPri(long id, String primitive, String xbtName, long xbt, boolean isDefault) {
        return new DtScAwdPriSummaryRecord(new DtScAwdPriId(n(id)), null, new DtScId(n(1)), primitive,
                xbt(xbt), xbtName, null, null, null, null, isDefault);
    }

    // ---- Code Lists that share a name --------------------------------------------------------------------------

    private static DtAwdPriSummaryRecord codeListPri(long id, long codeList, boolean isDefault) {
        return new DtAwdPriSummaryRecord(new DtAwdPriId(n(id)), null, new DtId(n(1)), "Token",
                null, null, new CodeListManifestId(n(codeList)), "oacl_SameName", null, null, isDefault);
    }

    private static List<Integer> codeListsOf(List<DtAwdPriSummaryRecord> pris) {
        return pris.stream().map(e -> e.codeListManifestId().value().intValue()).sorted().toList();
    }

    @Test
    void replacingACodeListWithASameNamedOneIsPassedOn() {
        var baseBefore = List.of(pri(1, "String", 10, true), codeListPri(2, 1, false));
        var baseAfter = List.of(pri(1, "String", 10, true), codeListPri(2, 2, false));
        var derived = List.of(pri(11, "String", 10, true), codeListPri(12, 101, false));

        var request = DtDerivedChanges.forDt(dt(1, NS_OLD, null, null, false, null), baseBefore,
                dt(1, NS_OLD, null, null, false, null), baseAfter, dt(2, NS_OLD, null, null, false, null),
                derived, LISTS).orElseThrow();

        assertEquals(List.of(2), codeListsOf(request.dtAwdPriList().stream()
                .filter(e -> e.codeListManifestId() != null).toList()));
        assertEquals(List.of("Value Domain"), DtDerivedChanges.blockingForDt(baseBefore, baseAfter, derived, LISTS));
    }

    @Test
    void sameNamedCodeListsAreBothKept() {
        var base = List.of(codeListPri(1, 1, true), codeListPri(2, 2, false));
        var derived = List.of(codeListPri(11, 101, true), codeListPri(12, 102, false));

        assertTrue(DtDerivedChanges.blockingForDt(base, base, derived, LISTS).isEmpty());
        var request = DtDerivedChanges.forDt(dt(1, NS_OLD, null, null, false, null), base,
                        dt(1, NS_NEW, null, null, false, null), base, dt(2, NS_OLD, null, null, false, null), derived, LISTS)
                .orElseThrow();
        assertEquals(List.of(101, 102), codeListsOf(request.dtAwdPriList()));
    }
}
