package org.oagi.score.gateway.http.api.module_management.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModuleNameRulesTest {

    @ParameterizedTest
    @ValueSource(strings = {"a/b", "a\\b", "..", ".", ". .", ". . ", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b",
            "a\u0000b", "a\nb", "a\tb", "..\\..\\etc", "/etc"})
    void rejectsNamesThatCanNameAnotherPathOrBeRefusedByAFileSystem(String name) {
        assertThrows(IllegalArgumentException.class, () -> ModuleNameRules.requireValidName(name, "module"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Name", "Name.xsd", "a b", "A_B-C", "BOD.1", "..a", "a..", "a.b.c", "Ünïcode", "OAGIS 10.12"})
    void acceptsOrdinaryNames(String name) {
        assertDoesNotThrow(() -> ModuleNameRules.requireValidName(name, "module"));
    }

    @Test
    void doesNotJudgeAnEmptyName() {
        assertDoesNotThrow(() -> ModuleNameRules.requireValidName(null, "module"));
        assertDoesNotThrow(() -> ModuleNameRules.requireValidName("", "module"));
    }

    @Test
    void namesTheKindAndTheNameInTheMessage() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ModuleNameRules.requireValidName("a/b", "Module Set"));
        org.junit.jupiter.api.Assertions.assertTrue(ex.getMessage().contains("Module Set name 'a/b'"), ex.getMessage());
    }
}
