package org.oagi.score.gateway.http.api.oas_management.service;

import org.oagi.score.gateway.http.api.oas_management.model.BieForOasDoc;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocViolation;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationId;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * An operation is shown as two rows, one for its Request body and one for its Response body, but its Tag, its verb and
 * its Operation ID are one each: the operation has them, and each row carries a copy. When both rows are saved together,
 * the one that is saved last would win, and the edit that the user made on the other would be written back to what it was.
 * <p>
 * So the rows of an operation are made to agree before anything is checked or saved. The value that a row says and that
 * is not the stored one is the edit (the same rule as for the path of an operation); every row of the operation then says
 * it. Two different edits cannot both be kept, so they are refused, naming the field.
 */
final class OasOperationRowAgreement {

    private OasOperationRowAgreement() {
    }

    /** A field that an operation has once and each of its rows says. A row that says nothing ({@code null}) is not asked. */
    private record Field(String name, String label, Function<BieForOasDoc, String> get,
                         BiConsumer<BieForOasDoc, String> set, Function<OasOperationProperties, String> stored) {
    }

    private static final List<Field> FIELDS = List.of(
            new Field("tagName", "Tag", BieForOasDoc::getTagName, BieForOasDoc::setTagName,
                    stored -> Objects.toString(stored.tagName(), "")),
            new Field("verb", "Verb", BieForOasDoc::getVerb, BieForOasDoc::setVerb, OasOperationProperties::verb),
            new Field("operationId", "Operation ID", BieForOasDoc::getOperationId, BieForOasDoc::setOperationId,
                    OasOperationProperties::operationId));

    /** The operations that more than one of the rows belong to. */
    static Set<OasOperationId> operationsWithSeveralRows(List<BieForOasDoc> rows) {
        Map<OasOperationId, Integer> counts = new LinkedHashMap<>();
        for (BieForOasDoc row : rows) {
            if (row != null && row.getOasOperationId() != null) {
                counts.merge(row.getOasOperationId(), 1, Integer::sum);
            }
        }
        Set<OasOperationId> several = new LinkedHashSet<>();
        counts.forEach((oasOperationId, count) -> {
            if (count > 1) {
                several.add(oasOperationId);
            }
        });
        return several;
    }

    /**
     * Makes the rows of each operation agree, as {@code stored} says the operations are, and says what cannot be made to
     * agree. An operation that is not in {@code stored} is left as it is.
     */
    static List<OasDocViolation> reconcile(List<BieForOasDoc> rows, Map<OasOperationId, OasOperationProperties> stored) {
        Map<OasOperationId, List<BieForOasDoc>> rowsOfOperation = new LinkedHashMap<>();
        for (BieForOasDoc row : rows) {
            if (row != null && row.getOasOperationId() != null) {
                rowsOfOperation.computeIfAbsent(row.getOasOperationId(), k -> new ArrayList<>()).add(row);
            }
        }

        List<OasDocViolation> violations = new ArrayList<>();
        rowsOfOperation.forEach((oasOperationId, rowsOfOne) -> {
            OasOperationProperties properties = stored.get(oasOperationId);
            if (rowsOfOne.size() < 2 || properties == null) {
                return;
            }
            for (Field field : FIELDS) {
                String storedValue = field.stored().apply(properties);
                Set<String> edits = new LinkedHashSet<>();
                for (BieForOasDoc row : rowsOfOne) {
                    String said = field.get().apply(row);
                    if (said != null && !said.equals(storedValue)) {
                        edits.add(said);
                    }
                }
                if (edits.size() == 1) {
                    String edit = edits.iterator().next();
                    rowsOfOne.forEach(row -> field.set().accept(row, edit));
                } else if (edits.size() > 1) {
                    String said = String.join(" and ", edits.stream().map(OasOperationRowAgreement::quoted).toList());
                    violations.add(new OasDocViolation(OasDocViolation.Scope.OPERATION, oasOperationId.value(), null,
                            field.name(), "The Request and the Response of this operation say different "
                            + field.label() + "s: " + said + ". An operation has one " + field.label()
                            + ", so make them the same."));
                }
            }
        });
        return violations;
    }

    private static String quoted(String value) {
        return value.isEmpty() ? "(none)" : "'" + value + "'";
    }
}
