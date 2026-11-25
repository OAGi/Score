package org.oagi.score.gateway.http.api.bie_management.service;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.jooq.types.ULong;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.springframework.objenesis.ObjenesisStd;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.BBIE;

/**
 * A developer's copy leaves out the content of the end-user extension group. The supplementary component rows of
 * such a BBIE must be removed before the BBIE, which they refer to. The statements are captured, not run.
 */
class BieCopyServiceEndUserExtensionTest {

    @Test
    void theSupplementaryComponentsGoBeforeTheirBbie() throws Exception {
        List<String> sql = new ArrayList<>();
        var create = DSL.using(SQLDialect.MYSQL);
        BieCopyService service = new BieCopyService();
        ReflectionTestUtils.setField(service, "dslContext", DSL.using(new MockConnection(ctx -> {
            String statement = ctx.sql().toLowerCase(Locale.ROOT);
            sql.add(statement + " " + Arrays.toString(ctx.bindings()));
            if (!statement.startsWith("select")) {
                return new MockResult[]{new MockResult(1, null)};
            }
            var result = create.newResult(BBIE.BBIE_ID);
            if (statement.contains("join `oagi`.`bcc_manifest`") || statement.contains("join `bcc_manifest`")) {
                var record = create.newRecord(BBIE.BBIE_ID);
                record.set(BBIE.BBIE_ID, ULong.valueOf(77));
                result.add(record);
            }
            return new MockResult[]{new MockResult(result.size(), result)};
        }), SQLDialect.MYSQL));

        Class<?> type = Class.forName(BieCopyService.class.getName() + "$BieCopyContext");
        Object context = new ObjenesisStd().newInstance(type);
        ReflectionTestUtils.setField(context, "this$0", service);
        ReflectionTestUtils.setField(context, "copiedTopLevelAsbiepId", new TopLevelAsbiepId(BigInteger.valueOf(11)));

        ReflectionTestUtils.invokeMethod(context, "removeBIEofEUEG");

        int supplementaryComponents = indexOfDelete(sql, "`bbie_sc`");
        int bbie = indexOfDelete(sql, "`bbie`");
        assertTrue(supplementaryComponents >= 0 && supplementaryComponents < bbie, sql.toString());
        assertTrue(sql.get(supplementaryComponents).endsWith("[77]"), sql.toString());
        assertTrue(sql.get(bbie).endsWith("[77]"), sql.toString());
    }

    private static int indexOfDelete(List<String> sql, String table) {
        for (int i = 0; i < sql.size(); i++) {
            String statement = sql.get(i);
            if (statement.startsWith("delete from") && statement.substring(0, statement.indexOf(" where")).endsWith(table)) {
                return i;
            }
        }
        return -1;
    }
}
