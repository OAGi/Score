package org.oagi.score.gateway.http.api.cc_management.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.model.ValueConstraint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * A BCC/BCCP update that carries neither a Default nor a Fixed Value must clear the stored values.
 */
class CcCommandServiceValueConstraintTest {

    @Test
    void noValueYieldsAnEmptyConstraintInsteadOfNull() {
        for (String empty : new String[]{null, ""}) {
            ValueConstraint vc = CcCommandService.valueConstraintOf(empty, empty);
            assertNotNull(vc);
            assertFalse(vc.hasDefaultValue());
            assertFalse(vc.hasFixedValue());
        }
    }

    @Test
    void fixedValueWins() {
        ValueConstraint vc = CcCommandService.valueConstraintOf("d", "f");
        assertEquals("f", vc.fixedValue());
        assertFalse(vc.hasDefaultValue());
    }

    @Test
    void defaultValueIsKept() {
        ValueConstraint vc = CcCommandService.valueConstraintOf("d", "");
        assertEquals("d", vc.defaultValue());
        assertFalse(vc.hasFixedValue());
    }
}
