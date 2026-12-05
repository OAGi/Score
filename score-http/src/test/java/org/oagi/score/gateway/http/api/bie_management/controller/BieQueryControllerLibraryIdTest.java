package org.oagi.score.gateway.http.api.bie_management.controller;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The BIE list may be asked for without a library only when it is asked for specific BIEs.
 */
class BieQueryControllerLibraryIdTest {

    @Test
    void requiresALibraryWhenNoBieIsNamed() {
        Method getBieList = Arrays.stream(BieQueryController.class.getMethods())
                .filter(method -> method.getName().equals("getBieList"))
                .findFirst().orElseThrow();

        InvocationTargetException e = assertThrows(InvocationTargetException.class,
                () -> getBieList.invoke(new BieQueryController(), new Object[getBieList.getParameterCount()]));

        assertEquals("'libraryId' is required unless 'topLevelAsbiepIds' is given.", e.getCause().getMessage());
    }
}
