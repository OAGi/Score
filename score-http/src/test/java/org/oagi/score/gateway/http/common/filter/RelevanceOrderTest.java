package org.oagi.score.gateway.http.common.filter;

import org.jooq.Field;
import org.jooq.SQLDialect;
import org.jooq.SortOrder;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelevanceOrderTest {

    private static final Field<String> NAME = DSL.field(DSL.name("name"), String.class);

    @Test
    void searchIsOrderedByScoreAndThenByName() {
        var order = NameMatchScore.relevanceOrder("Item", NAME);

        assertEquals(2, order.size());
        assertEquals(SortOrder.DESC, order.get(0).getOrder());
        assertEquals(SortOrder.ASC, order.get(1).getOrder());
        assertTrue(DSL.using(SQLDialect.MARIADB).renderInlined(DSL.select(NAME).orderBy(order)).contains("order by"));
    }

    @Test
    void noSearchAndQuotedSearchHaveNoOrderOfTheirOwn() {
        assertEquals(List.of(), NameMatchScore.relevanceOrder(null, NAME));
        assertEquals(List.of(), NameMatchScore.relevanceOrder("  ", NAME));
        assertEquals(List.of(), NameMatchScore.relevanceOrder("\"Item\"", NAME));
    }
}
