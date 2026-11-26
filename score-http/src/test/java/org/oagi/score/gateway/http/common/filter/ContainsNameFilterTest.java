package org.oagi.score.gateway.http.common.filter;

import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.SQLDialect;
import org.jooq.conf.ParamType;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainsNameFilterTest {

    private static final Field<String> NAME = DSL.field(DSL.name("den"), String.class);

    private static List<String> sql(Collection<Condition> conditions) {
        return conditions.stream()
                .map(c -> DSL.using(SQLDialect.MARIADB).renderContext()
                        .paramType(ParamType.INLINED).visit(c).render().toLowerCase(Locale.ROOT))
                .toList();
    }

    @Test
    void joinedWordIsAlsoComparedWithTheCompactForms() {
        List<String> sql = sql(ContainsFilterBuilder.containsName("GetBOM", NAME));

        assertEquals(1, sql.size());
        assertTrue(sql.get(0).contains("replace("), sql.toString());
        assertTrue(sql.get(0).contains("'identifier', 'id'"), sql.toString());
        assertTrue(sql.get(0).contains(" or "), sql.toString());
    }

    @Test
    void shortWordIsNotLookedForAcrossTheJoinedWordsOfAName() {
        // ASN is not in "Alias Name": the words that it would run across are two.
        String sql = sql(ContainsFilterBuilder.containsName("ASN", NAME)).get(0);

        assertFalse(sql.contains("' ', ''"), sql);
        assertFalse(sql.contains(" or "), sql);
    }

    @Test
    void everyWordMustStillMatch() {
        assertEquals(2, ContainsFilterBuilder.containsName("Get BOM", NAME).size());
    }

    @Test
    void eachWordMayBeInEitherOfTwoNames() {
        Field<String> otherName = DSL.field(DSL.name("display_name"), String.class);
        List<String> sql = sql(ContainsFilterBuilder.containsName("Get BOM", NAME, otherName));

        assertEquals(2, sql.size());
        assertTrue(sql.stream().allMatch(s -> s.contains("`den`") && s.contains("`display_name`")), sql.toString());
    }

    @Test
    void pluralWordAlsoFindsTheSingular() {
        String sql = sql(ContainsFilterBuilder.containsName("Items", NAME)).get(0);

        assertTrue(sql.contains("'items'"), sql);
        assertTrue(sql.contains("'item'"), sql);
    }

    @Test
    void exceptionFormsMatchOnlyAtTheStartOfAWord() {
        String sql = sql(ContainsFilterBuilder.containsName("Axis", NAME)).get(0);

        assertTrue(sql.contains("' axes'"), sql);
        assertFalse(sql.contains("'axes'"), sql);
    }

    @Test
    void quotedQueryIsMatchedAsWritten() {
        assertEquals(sql(ContainsFilterBuilder.contains("\"GetBOM\"", NAME)),
                sql(ContainsFilterBuilder.containsName("\"GetBOM\"", NAME)));
    }

    @Test
    void wordOfSeparatorsOnlyDoesNotMatchEveryName() {
        assertEquals(sql(ContainsFilterBuilder.contains("_-", NAME)),
                sql(ContainsFilterBuilder.containsName("_-", NAME)));
    }

    @Test
    void separatorsAreIgnoredButTheDenPartSeparatorIsKept() {
        assertEquals("GetBOM.GetBOM", ContainsFilterBuilder.compact("Get_B-OM. Get BOM"));
    }
}
