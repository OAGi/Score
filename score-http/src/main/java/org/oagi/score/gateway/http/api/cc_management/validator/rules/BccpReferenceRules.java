package org.oagi.score.gateway.http.api.cc_management.validator.rules;

import org.oagi.score.gateway.http.api.cc_management.validator.BccpValidationInput;
import org.oagi.score.gateway.http.api.validation.Location;
import org.oagi.score.gateway.http.api.validation.Severity;
import org.oagi.score.gateway.http.api.validation.ValidationRule;
import org.oagi.score.gateway.http.api.validation.Violation;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The rules about what a BCCP points at: its data type. */
public final class BccpReferenceRules {

    private BccpReferenceRules() {
    }

    public static List<ValidationRule<BccpValidationInput>> all() {
        return List.of(bdtIsNotDeprecated());
    }

    private static ValidationRule<BccpValidationInput> bdtIsNotDeprecated() {
        String id = "REF-001";
        return new FunctionRule<>(id, "REFERENCE-INTEGRITY", Severity.WARNING, input ->
                input.bdt() != null && input.bdt().deprecated() && !input.root().deprecated()
                        // The BCCP tree has no node for the data type: the root carries it.
                        ? Stream.of(new Violation(id, Severity.WARNING, "The data type of the BCCP is deprecated.", Map.of(),
                        List.of(new Location(input.bdt().den(), input.rootPath(), "problem"))))
                        : Stream.empty());
    }
}
