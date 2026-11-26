package org.oagi.score.gateway.http.common.filter;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.agency_id_management.repository.criteria.AgencyIdListListFilterCriteria;
import org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListFilterCriteria;
import org.oagi.score.gateway.http.api.cc_management.repository.criteria.CcListFilterCriteria;
import org.oagi.score.gateway.http.api.code_list_management.repository.criteria.CodeListListFilterCriteria;

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

/**
 * A corrected search has to keep every other filter of the requested one.
 */
class SearchTermReplacementTest {

    @SuppressWarnings({"deprecation", "removal"})
    private static Object distinctValue(Class<?> type, int i) {
        if (type == String.class) {
            return "value" + i;
        }
        if (type == Boolean.class) {
            // Not Boolean.TRUE, so that two flags that changed places are noticed.
            return new Boolean(true);
        }
        if (type == boolean.class) {
            // Not the default, so that a flag that is dropped is noticed.
            return true;
        }
        if (type == java.util.Collection.class) {
            return new ArrayList<>();
        }
        if (type.isEnum()) {
            return type.getEnumConstants()[0];
        }
        return mock(type);
    }

    private static <T extends Record> void assertOnlyReplaced(
            Class<T> type, String replacedComponent, UnaryOperator<T> replace) throws Exception {
        RecordComponent[] components = type.getRecordComponents();
        Object[] values = new Object[components.length];
        for (int i = 0; i < components.length; ++i) {
            values[i] = distinctValue(components[i].getType(), i);
        }
        Constructor<T> constructor = type.getDeclaredConstructor(
                Arrays.stream(components).map(RecordComponent::getType).toArray(Class[]::new));

        T replaced = replace.apply(constructor.newInstance(values));

        for (int i = 0; i < components.length; ++i) {
            Object actual = components[i].getAccessor().invoke(replaced);
            if (components[i].getName().equals(replacedComponent)) {
                assertEquals("corrected", actual, replacedComponent);
            } else {
                assertSame(values[i], actual, components[i].getName());
            }
        }
    }

    @Test
    void componentCriteriaReplaceTheDenFilterWhenTheySearchByDen() throws Exception {
        assertOnlyReplaced(CcListFilterCriteria.class, "den", c -> c.withSearchTerm("corrected"));
    }

    @Test
    void bieCriteriaReplaceOnlyTheDenFilter() throws Exception {
        assertOnlyReplaced(BieListFilterCriteria.class, "den", c -> c.withDen("corrected"));
    }

    @Test
    void codeListCriteriaReplaceOnlyTheNameFilter() throws Exception {
        assertOnlyReplaced(CodeListListFilterCriteria.class, "name", c -> c.withName("corrected"));
    }

    @Test
    void agencyIdListCriteriaReplaceOnlyTheNameFilter() throws Exception {
        assertOnlyReplaced(AgencyIdListListFilterCriteria.class, "name", c -> c.withName("corrected"));
    }
}
