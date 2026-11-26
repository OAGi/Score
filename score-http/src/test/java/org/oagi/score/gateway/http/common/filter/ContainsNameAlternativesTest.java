package org.oagi.score.gateway.http.common.filter;

import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.SQLDialect;
import org.jooq.conf.ParamType;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.abbreviation_management.model.AbbreviationEntry;
import org.oagi.score.gateway.http.api.abbreviation_management.service.AbbreviationDictionary;
import org.oagi.score.gateway.http.api.abbreviation_management.service.EntryAbbreviationDictionary;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every list of a library searches a name with the abbreviations of the library the same way, whichever column it is.
 */
class ContainsNameAlternativesTest {

    private static final Field<String> NAME = DSL.field(DSL.name("name"), String.class);
    private static final Field<String> OTHER_NAME = DSL.field(DSL.name("display_name"), String.class);

    private static final AbbreviationDictionary DICTIONARY = new EntryAbbreviationDictionary(
            "1", List.of(new AbbreviationEntry("BOM", "Bill of Material")));

    private static String sql(Collection<Condition> conditions) {
        return conditions.stream()
                .map(c -> DSL.using(SQLDialect.MARIADB).renderContext()
                        .paramType(ParamType.INLINED).visit(c).render().toLowerCase(Locale.ROOT))
                .reduce("", (a, b) -> a + " and " + b);
    }

    @Test
    void aNameFoundByTheAbbreviationOfTheQueryIsFoundToo() {
        Collection<Condition> conditions = ContainsFilterBuilder.withAlternatives(
                "bill of material", DICTIONARY, q -> ContainsFilterBuilder.containsName(q, NAME));

        // One condition: the query as written, or its abbreviation.
        assertEquals(1, conditions.size());
        assertTrue(sql(conditions).contains("'bom'"), sql(conditions));
        assertTrue(sql(conditions).contains("'bill'"), sql(conditions));
        assertTrue(sql(conditions).contains(" or "), sql(conditions));
    }

    @Test
    void theSameRulesApplyToARowThatHasTwoNames() {
        Collection<Condition> conditions = ContainsFilterBuilder.withAlternatives(
                "BOM", DICTIONARY, q -> ContainsFilterBuilder.containsName(q, NAME, OTHER_NAME));

        assertEquals(1, conditions.size());
        assertTrue(sql(conditions).contains("'bill'"), sql(conditions));
        assertTrue(sql(conditions).contains("display_name"), sql(conditions));
    }

    @Test
    void nothingIsAddedWithoutAbbreviationsOrForAQuotedQuery() {
        assertEquals(ContainsFilterBuilder.containsName("bill of material", NAME).size(),
                ContainsFilterBuilder.withAlternatives("bill of material", AbbreviationDictionary.EMPTY,
                        q -> ContainsFilterBuilder.containsName(q, NAME)).size());
        assertEquals(1, ContainsFilterBuilder.withAlternatives("\"bill of material\"", DICTIONARY,
                q -> ContainsFilterBuilder.containsName(q, NAME)).size());
        assertTrue(!sql(ContainsFilterBuilder.withAlternatives("\"bill of material\"", DICTIONARY,
                q -> ContainsFilterBuilder.containsName(q, NAME))).contains("'bom'"));
    }
}
