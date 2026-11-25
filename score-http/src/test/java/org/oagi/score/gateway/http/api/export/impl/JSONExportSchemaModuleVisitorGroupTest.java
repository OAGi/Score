package org.oagi.score.gateway.http.api.export.impl;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.cc_management.model.CcDocument;
import org.oagi.score.gateway.http.api.cc_management.model.acc.OagisComponentType;
import org.oagi.score.gateway.http.api.export.model.ACC;
import org.oagi.score.gateway.http.api.export.model.SchemaModule;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A group is a member of the 'allOf' of other types, so closing it would reject their other properties.
 */
class JSONExportSchemaModuleVisitorGroupTest {

    @Test
    void leavesAGroupOpen() {
        assertFalse(accSchema(true).containsKey("unevaluatedProperties"));
    }

    @Test
    void closesAnAccThatIsNeitherAGroupNorABase() {
        assertEquals(false, accSchema(false).get("unevaluatedProperties"));
    }

    private Map<String, Object> accSchema(boolean group) {
        ACC acc = mock(ACC.class);
        when(acc.getOagisComponentType()).thenReturn(
                group ? OagisComponentType.SemanticGroup : OagisComponentType.Semantics);
        when(acc.isGroup()).thenReturn(group);
        when(acc.getTypeName()).thenReturn("FreeFormTextType");

        JSONExportSchemaModuleVisitor visitor = new JSONExportSchemaModuleVisitor(mock(CcDocument.class));
        // The module path decides whether an ACC is one of the open extension types.
        SchemaModule module = mock(SchemaModule.class);
        when(module.getPath()).thenReturn("Model/Components");
        ReflectionTestUtils.setField(visitor, "schemaModule", module);
        return ReflectionTestUtils.invokeMethod(visitor, "buildAccSchema", acc);
    }
}
