package org.oagi.score.gateway.http.api.bie_management.service;

import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A BIE is known by the GUID of its top-level ASBIEP, so the Reuse Report must show that GUID, as the BIE list does.
 * The statements are captured, not run: mapping rows is not under test.
 */
class BieReuseReportGuidTest {

    @Test
    void theGuidsAreThoseOfTheTopLevelAsbieps() {
        List<String> sql = new ArrayList<>();
        BieRepository repository = new BieRepository();
        ReflectionTestUtils.setField(repository, "dslContext", DSL.using(new MockConnection(ctx -> {
            sql.add(ctx.sql().toLowerCase(Locale.ROOT));
            return new MockResult[]{new MockResult(0, DSL.using(SQLDialect.MYSQL).newResult())};
        }), SQLDialect.MYSQL));

        repository.getBieReuseReport(null);

        String report = sql.get(sql.size() - 1);
        assertTrue(report.contains("`reusing_asbiep`.`guid` as `reusingguid`"), report);
        assertTrue(report.contains(" `oagi`.`asbiep`.`guid` as `reusedguid`") || report.contains(" `asbiep`.`guid` as `reusedguid`"), report);
    }
}
