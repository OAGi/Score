package org.oagi.score.gateway.http.configuration.initializer;

import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.jooq.types.ULong;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.TAG;

/**
 * The start-up repair of the 'Confirm' ASCCP that was tagged as a 'Noun' must leave every other tag alone,
 * and must not attach the 'Verb' tag twice. The statements are captured, not run.
 */
class FixDatabaseRecordInitializerIssue1476Test {

    private static final ULong VERB = ULong.valueOf(1);
    private static final ULong NOUN = ULong.valueOf(2);

    /** The statements that change records, each with its bound values appended. */
    private final List<String> changes = new ArrayList<>();

    private void repair(ULong verbTagId, List<ULong> nounManifestIds, List<ULong> alreadyVerbManifestIds) {
        DSLContext create = DSL.using(SQLDialect.MYSQL);
        DSLContext dslContext = DSL.using(new MockConnection(ctx -> {
            String sql = ctx.sql().toLowerCase(Locale.ROOT);
            if (!sql.startsWith("select")) {
                changes.add(sql + " " + Arrays.toString(ctx.bindings()));
                return new MockResult[]{new MockResult(1, null)};
            }
            List<ULong> ids;
            if (sql.contains("`tag`.`name` = ?")) {
                ULong tagId = "Verb".equals(ctx.bindings()[0]) ? verbTagId : NOUN;
                ids = tagId == null ? List.of() : List.of(tagId);
            } else if (sql.contains("`property_term`")) {
                ids = nounManifestIds;
            } else {
                ids = alreadyVerbManifestIds;
            }
            Field<ULong> field = TAG.TAG_ID;
            var result = create.newResult(field);
            ids.forEach(id -> {
                var record = create.newRecord(field);
                record.set(field, id);
                result.add(record);
            });
            return new MockResult[]{new MockResult(ids.size(), result)};
        }), SQLDialect.MYSQL);

        FixDatabaseRecordInitializer initializer = new FixDatabaseRecordInitializer();
        ReflectionTestUtils.setField(initializer, "dslContext", dslContext);
        ReflectionTestUtils.invokeMethod(initializer, "issue1476");
    }

    @Test
    void changesNothingWhenNoConfirmIsTaggedAsANoun() {
        repair(VERB, List.of(), List.of());

        assertEquals(List.of(), changes);
    }

    @Test
    void changesNothingWithoutAVerbTag() {
        repair(null, List.of(ULong.valueOf(10)), List.of());

        assertEquals(List.of(), changes);
    }

    @Test
    void changesOnlyTheNounAssociation() {
        repair(VERB, List.of(ULong.valueOf(10)), List.of());

        assertEquals(1, changes.size(), changes.toString());
        assertTrue(changes.get(0).startsWith("update"), changes.toString());
        assertTrue(changes.get(0).contains("`asccp_manifest_tag`.`tag_id` = ? and"), changes.toString());
        assertTrue(changes.get(0).endsWith("[1, 2, 10]"), changes.toString());
    }

    @Test
    void removesTheNounAssociationOfAManifestThatIsAlreadyAVerb() {
        repair(VERB, List.of(ULong.valueOf(10), ULong.valueOf(11)), List.of(ULong.valueOf(10)));

        assertEquals(2, changes.size(), changes.toString());
        assertTrue(changes.get(0).startsWith("delete"), changes.toString());
        assertTrue(changes.get(0).endsWith("[2, 10]"), changes.toString());
        assertTrue(changes.get(1).startsWith("update"), changes.toString());
    }
}
