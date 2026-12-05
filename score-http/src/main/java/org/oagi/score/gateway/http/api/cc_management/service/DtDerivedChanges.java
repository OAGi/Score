package org.oagi.score.gateway.http.api.cc_management.service;

import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt.DtUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.controller.payload.dt_sc.DtScUpdateRequest;
import org.oagi.score.gateway.http.api.cc_management.model.Cardinality;
import org.oagi.score.gateway.http.api.cc_management.model.ValueConstraint;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScAwdPriSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.DtScSummaryRecord;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.springframework.util.StringUtils.hasLength;

/**
 * What a Data Type, or a supplementary component, that is based on another one takes over when its base is saved.
 * <p>
 * Only what the base changed is passed on, found by comparing the base before and after the save. A value of the derived
 * one that differs from the old value of its base is its own customization and stays, and every field that is not passed on
 * is given as the current value of the derived one, never as {@code null}, which the repository reads as "clear it".
 */
final class DtDerivedChanges {

    private DtDerivedChanges() {
    }

    /** The request that brings a derived Data Type up to the change of its base, or empty when nothing changes. */
    static Optional<DtUpdateRequest> forDt(DtSummaryRecord before, List<DtAwdPriSummaryRecord> beforePris,
                                           DtSummaryRecord after, List<DtAwdPriSummaryRecord> afterPris,
                                           DtSummaryRecord derived, List<DtAwdPriSummaryRecord> derivedPris,
                                           ListIdentity lists) {

        boolean deprecated = (before.deprecated() != after.deprecated() && !derived.deprecated())
                ? after.deprecated() : derived.deprecated();
        var namespaceId = follow(before.namespaceId(), after.namespaceId(), derived.namespaceId());
        String contentComponentDefinition = follow(
                normalize(before.contentComponentDefinition()), normalize(after.contentComponentDefinition()),
                normalize(derived.contentComponentDefinition()));
        // The content and the source of the Definition are each decided by their own comparison.
        String definition = follow(
                content(before), content(after), content(derived));
        String definitionSource = follow(
                source(before), source(after), source(derived));
        List<DtAwdPriSummaryRecord> pris = dtPris(beforePris, afterPris, derivedPris, lists);

        boolean changed = deprecated != derived.deprecated()
                || !Objects.equals(namespaceId, derived.namespaceId())
                || !Objects.equals(contentComponentDefinition, normalize(derived.contentComponentDefinition()))
                || !Objects.equals(definition, content(derived))
                || !Objects.equals(definitionSource, source(derived))
                || !sameValues(pris, derivedPris, dtPriKey(lists), DtAwdPriSummaryRecord::isDefault);
        if (!changed) {
            return Optional.empty();
        }
        return Optional.of(DtUpdateRequest.builder(derived.dtManifestId())
                .qualifier(derived.qualifier())
                .sixDigitId(derived.sixDigitId())
                .deprecated(deprecated)
                .namespaceId(namespaceId)
                .contentComponentDefinition(contentComponentDefinition != null ? contentComponentDefinition
                        : derived.contentComponentDefinition())
                .definition(definition)
                .definitionSource(definitionSource)
                .dtAwdPriList(pris)
                .build());
    }

    /** The request that brings a derived supplementary component up to the change of its base, or empty when nothing changes. */
    static Optional<DtScUpdateRequest> forDtSc(DtScSummaryRecord before, List<DtScAwdPriSummaryRecord> beforePris,
                                               DtScSummaryRecord after, List<DtScAwdPriSummaryRecord> afterPris,
                                               DtScSummaryRecord derived, List<DtScAwdPriSummaryRecord> derivedPris,
                                               ListIdentity lists) {

        String propertyTerm = follow(before.propertyTerm(), after.propertyTerm(), derived.propertyTerm());
        String representationTerm = follow(before.representationTerm(), after.representationTerm(), derived.representationTerm());
        Cardinality cardinality = cardinality(before.cardinality(), after.cardinality(), derived.cardinality());
        ValueConstraint valueConstraint = follow(before.valueConstraint(), after.valueConstraint(), derived.valueConstraint());
        String definition = follow(content(before), content(after), content(derived));
        String definitionSource = follow(source(before), source(after), source(derived));
        List<DtScAwdPriSummaryRecord> pris = dtScPris(beforePris, afterPris, derivedPris, lists);

        boolean changed = !Objects.equals(propertyTerm, derived.propertyTerm())
                || !Objects.equals(representationTerm, derived.representationTerm())
                || !Objects.equals(cardinality, derived.cardinality())
                || !Objects.equals(valueConstraint, derived.valueConstraint())
                || !Objects.equals(definition, content(derived))
                || !Objects.equals(definitionSource, source(derived))
                || !sameValues(pris, derivedPris, dtScPriKey(lists), DtScAwdPriSummaryRecord::isDefault);
        if (!changed) {
            return Optional.empty();
        }
        return Optional.of(DtScUpdateRequest.builder(derived.dtScManifestId())
                .objectClassTerm(derived.objectClassTerm())
                .propertyTerm(propertyTerm)
                .representationTerm(representationTerm)
                .cardinalityMin(cardinality.min())
                .cardinalityMax(cardinality.max())
                .definition(definition)
                .definitionSource(definitionSource)
                .deprecated(derived.deprecated())
                .defaultValue(valueConstraint != null ? valueConstraint.defaultValue() : null)
                .fixedValue(valueConstraint != null ? valueConstraint.fixedValue() : null)
                .dtScAwdPriList(pris)
                .build());
    }

    /**
     * What the base changed on a derived Data Type that the derived one cannot decide by itself: its value domains. These must
     * be passed on even when the derived one cannot be saved. The rest (Namespace, Deprecated, the definitions) the derived one
     * can still change itself. Empty when the derived one is not affected.
     */
    static List<String> blockingForDt(List<DtAwdPriSummaryRecord> beforePris, List<DtAwdPriSummaryRecord> afterPris,
                                      List<DtAwdPriSummaryRecord> derivedPris, ListIdentity lists) {
        List<String> fields = new ArrayList<>();
        if (!sameValues(dtPris(beforePris, afterPris, derivedPris, lists), derivedPris, dtPriKey(lists),
                DtAwdPriSummaryRecord::isDefault)) {
            fields.add("Value Domain");
        }
        return fields;
    }

    /**
     * Likewise for a derived supplementary component: its value domains, Value Constraint, Property Term, Representation Term and
     * Cardinality, which also reach what is below it. Only the definitions are left to the derived one.
     */
    static List<String> blockingForDtSc(DtScSummaryRecord before, List<DtScAwdPriSummaryRecord> beforePris,
                                        DtScSummaryRecord after, List<DtScAwdPriSummaryRecord> afterPris,
                                        DtScSummaryRecord derived, List<DtScAwdPriSummaryRecord> derivedPris,
                                        ListIdentity lists) {
        List<String> fields = new ArrayList<>();
        if (!Objects.equals(follow(before.propertyTerm(), after.propertyTerm(), derived.propertyTerm()), derived.propertyTerm())) {
            fields.add("Property Term");
        }
        if (!Objects.equals(follow(before.representationTerm(), after.representationTerm(), derived.representationTerm()),
                derived.representationTerm())) {
            fields.add("Representation Term");
        }
        if (!Objects.equals(cardinality(before.cardinality(), after.cardinality(), derived.cardinality()), derived.cardinality())) {
            fields.add("Cardinality");
        }
        if (!Objects.equals(follow(before.valueConstraint(), after.valueConstraint(), derived.valueConstraint()),
                derived.valueConstraint())) {
            fields.add("Value Constraint");
        }
        if (!sameValues(dtScPris(beforePris, afterPris, derivedPris, lists), derivedPris, dtScPriKey(lists),
                DtScAwdPriSummaryRecord::isDefault)) {
            fields.add("Value Domain");
        }
        return fields;
    }

    /**
     * What tells the Code Lists and the Agency ID Lists apart, such as their GUIDs. Their names cannot, because two lists can
     * have the same one.
     */
    record ListIdentity(Function<CodeListManifestId, Object> codeLists,
                        Function<AgencyIdListManifestId, Object> agencyIdLists) {

        private Object codeList(CodeListManifestId id) {
            return (id != null) ? codeLists.apply(id) : null;
        }

        private Object agencyIdList(AgencyIdListManifestId id) {
            return (id != null) ? agencyIdLists.apply(id) : null;
        }
    }

    // A value domain is not told by its manifest: the same XBT, Code List or Agency ID List has a manifest in each release that
    // has it, and a base and a derived one may point to the manifests of different releases. An XBT is told by its name.
    private static Function<DtAwdPriSummaryRecord, Object> dtPriKey(ListIdentity lists) {
        return e -> Arrays.asList(e.cdtPriName(), e.xbtName(),
                lists.codeList(e.codeListManifestId()), lists.agencyIdList(e.agencyIdListManifestId()));
    }

    private static Function<DtScAwdPriSummaryRecord, Object> dtScPriKey(ListIdentity lists) {
        return e -> Arrays.asList(e.cdtPriName(), e.xbtName(),
                lists.codeList(e.codeListManifestId()), lists.agencyIdList(e.agencyIdListManifestId()));
    }

    private static List<DtAwdPriSummaryRecord> dtPris(List<DtAwdPriSummaryRecord> before, List<DtAwdPriSummaryRecord> after,
                                                      List<DtAwdPriSummaryRecord> derived, ListIdentity lists) {
        return derive(before, after, derived, dtPriKey(lists), DtAwdPriSummaryRecord::isDefault,
                (e, isDefault) -> new DtAwdPriSummaryRecord(e.dtAwdPriId(), e.releaseId(), e.dtId(), e.cdtPriName(),
                        e.xbtManifestId(), e.xbtName(), e.codeListManifestId(), e.codeListName(),
                        e.agencyIdListManifestId(), e.agencyIdListName(), isDefault));
    }

    private static List<DtScAwdPriSummaryRecord> dtScPris(List<DtScAwdPriSummaryRecord> before, List<DtScAwdPriSummaryRecord> after,
                                                          List<DtScAwdPriSummaryRecord> derived, ListIdentity lists) {
        return derive(before, after, derived, dtScPriKey(lists), DtScAwdPriSummaryRecord::isDefault,
                (e, isDefault) -> new DtScAwdPriSummaryRecord(e.dtScAwdPriId(), e.releaseId(), e.dtScId(), e.cdtPriName(),
                        e.xbtManifestId(), e.xbtName(), e.codeListManifestId(), e.codeListName(),
                        e.agencyIdListManifestId(), e.agencyIdListName(), isDefault));
    }

    /** The value of the derived one, unless it is still the old value of its base: then it follows the base. */
    static <T> T follow(T oldBase, T newBase, T derived) {
        return Objects.equals(derived, oldBase) ? newBase : derived;
    }

    /**
     * The cardinality follows the base where the derived one has the old value of its base. Otherwise the derived values stay
     * while they are within the new range of the base, and each side that is outside of it is narrowed to the base; when that
     * leaves a minimum above the maximum, both values come from the base. A maximum below zero is unbounded.
     */
    static Cardinality cardinality(Cardinality oldBase, Cardinality newBase, Cardinality derived) {
        if (Objects.equals(derived, oldBase)) {
            return newBase;
        }
        int min = Math.max(derived.min(), newBase.min());
        int max = unbounded(derived.max()) ? newBase.max()
                : (unbounded(newBase.max()) ? derived.max() : Math.min(derived.max(), newBase.max()));
        if (!unbounded(max) && min > max) {
            return newBase;
        }
        return new Cardinality(min, max);
    }

    private static boolean unbounded(Integer max) {
        return max == null || max < 0;
    }

    /**
     * The value domains of a derived one: what the base added is added unless the derived one has it, what the base removed is
     * removed, and the rest, including what the derived one added or deliberately removed, is kept. The default of the derived
     * one follows the default of the base only while it is still the old default of the base, and a default that was removed
     * is replaced by the new default of the base. A value domain is the same one by its primitive together with its XBT, Code
     * List or Agency ID List, not by its row.
     */
    static <T> List<T> derive(List<T> before, List<T> after, List<T> derived,
                              Function<T, Object> key, Predicate<T> isDefault, BiFunction<T, Boolean, T> withDefault) {
        Set<Object> beforeKeys = keys(before, key);
        Set<Object> afterKeys = keys(after, key);
        Set<Object> removed = new HashSet<>(beforeKeys);
        removed.removeAll(afterKeys);
        Set<Object> added = new HashSet<>(afterKeys);
        added.removeAll(beforeKeys);

        List<T> result = new ArrayList<>();
        Set<Object> present = new HashSet<>();
        for (T entry : derived) {
            if (!removed.contains(key.apply(entry)) && present.add(key.apply(entry))) {
                result.add(entry);
            }
        }
        for (T entry : after) {
            if (added.contains(key.apply(entry)) && present.add(key.apply(entry))) {
                result.add(entry);
            }
        }

        Object oldDefault = defaultKey(before, key, isDefault);
        Object newDefault = defaultKey(after, key, isDefault);
        Object derivedDefault = defaultKey(derived, key, isDefault);
        Object target;
        if (derivedDefault == null || removed.contains(derivedDefault)) {
            target = newDefault;
        } else if (!Objects.equals(oldDefault, newDefault) && derivedDefault.equals(oldDefault)) {
            target = newDefault;
        } else {
            target = derivedDefault;
        }
        if (target != null && !present.contains(target)) {
            for (T entry : after) {
                if (key.apply(entry).equals(target)) {
                    result.add(entry);
                    break;
                }
            }
        }

        List<T> flagged = new ArrayList<>();
        for (T entry : result) {
            boolean shouldBeDefault = key.apply(entry).equals(target);
            flagged.add(isDefault.test(entry) == shouldBeDefault ? entry : withDefault.apply(entry, shouldBeDefault));
        }
        return flagged;
    }

    private static <T> boolean sameValues(List<T> a, List<T> b, Function<T, Object> key, Predicate<T> isDefault) {
        return signature(a, key, isDefault).equals(signature(b, key, isDefault));
    }

    private static <T> Set<List<Object>> signature(List<T> list, Function<T, Object> key, Predicate<T> isDefault) {
        Set<List<Object>> signature = new HashSet<>();
        for (T entry : list) {
            signature.add(Arrays.asList(key.apply(entry), isDefault.test(entry)));
        }
        return signature;
    }

    private static <T> Set<Object> keys(List<T> list, Function<T, Object> key) {
        Set<Object> keys = new HashSet<>();
        for (T entry : list) {
            keys.add(key.apply(entry));
        }
        return keys;
    }

    private static <T> Object defaultKey(List<T> list, Function<T, Object> key, Predicate<T> isDefault) {
        for (T entry : list) {
            if (isDefault.test(entry)) {
                return key.apply(entry);
            }
        }
        return null;
    }

    private static String normalize(String text) {
        return hasLength(text) ? text : null;
    }

    private static String content(DtSummaryRecord dt) {
        return (dt.definition() != null) ? normalize(dt.definition().content()) : null;
    }

    private static String source(DtSummaryRecord dt) {
        return (dt.definition() != null) ? normalize(dt.definition().source()) : null;
    }

    private static String content(DtScSummaryRecord dtSc) {
        return (dtSc.definition() != null) ? normalize(dtSc.definition().content()) : null;
    }

    private static String source(DtScSummaryRecord dtSc) {
        return (dtSc.definition() != null) ? normalize(dtSc.definition().source()) : null;
    }
}
