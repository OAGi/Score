package org.oagi.score.gateway.http.api.release_management.service.package_load;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadQueryRepository;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReleasePackageLoadStructureCheckTest {

    private final ReleasePackageLoadQueryRepository query = mock(ReleasePackageLoadQueryRepository.class);

    @Test
    void anEmptyColumnOnlyTheServedSchemaHasDoesNotStopTheSwap() {
        when(query.hasValues("oagi", "xbt_manifest", "cdt_pri_id")).thenReturn(false);
        var result = ReleasePackageLoadStructureCheck.of(List.of(
                "only in oagi: column xbt_manifest|cdt_pri_id|bigint(20) unsigned|YES|NULL||",
                "only in oagi: index xbt_manifest|xbt_manifest_cdt_pri_id_fk|1|cdt_pri_id|1||BTREE",
                "only in oagi: foreign key xbt_manifest|xbt_manifest_cdt_pri_id_fk|1|cdt_pri_id||cdt_pri|cdt_pri_id|RESTRICT|RESTRICT",
                "only in oagi_load_1: check log|log_chk_1|json_valid(`snapshot`)"), "oagi", query);
        assertEquals(List.of(), result.blocking());
        assertEquals(4, result.tolerated().size());
    }

    @Test
    void aColumnWithValuesOnlyTheServedSchemaHasStopsTheSwap() {
        when(query.hasValues("oagi", "t", "c")).thenReturn(true);
        var result = ReleasePackageLoadStructureCheck.of(List.of("only in oagi: column t|c|int|YES|NULL||"), "oagi", query);
        assertEquals(1, result.blocking().size());
    }

    @Test
    void aTableWithRecordsOnlyTheServedSchemaHasStopsTheSwapAndAnEmptyOneDoesNot() {
        when(query.hasRows("oagi", "full")).thenReturn(true);
        when(query.hasRows("oagi", "empty")).thenReturn(false);
        var result = ReleasePackageLoadStructureCheck.of(List.of("only in oagi: table full", "only in oagi: table empty"), "oagi", query);
        assertEquals(List.of("only in oagi: table full"), result.blocking());
    }

    @Test
    void aTriggerOrRoutineThatDiffersStopsTheSwapWhicheverSchemaHasIt() {
        var result = ReleasePackageLoadStructureCheck.of(List.of(
                "only in oagi: trigger a|t|AFTER|INSERT|x", "only in oagi_load_1: routine r|FUNCTION|y"), "oagi", query);
        assertEquals(2, result.blocking().size());
    }

    private static List<String> changed(String from, String to) {
        return List.of("only in oagi: column t|c|" + from, "only in oagi_load_1: column t|c|" + to);
    }

    @ParameterizedTest
    @CsvSource(delimiterString = "=>", value = {
            "int(11)|YES|NULL|| => int(11)|YES|0||",
            "varchar(20)|NO|'a|b'||utf8mb3_general_ci => varchar(40)|NO|NULL||utf8mb3_general_ci",
            "int(10) unsigned|NO|NULL|| => bigint(20) unsigned|NO|NULL||",
            "int(11)|NO|NULL|| => int(10)|NO|NULL||",
            "text|NO|NULL||utf8mb4_general_ci => longtext|YES|NULL||utf8mb4_bin",
            "varchar(5)|YES|NULL||utf8_general_ci => varchar(5)|YES|NULL||utf8mb4_general_ci",
    })
    void aChangedColumnThatTakesEveryValueDoesNotStopTheSwap(String from, String to) {
        when(query.hasValues(anyString(), anyString(), anyString())).thenReturn(true);

        var result = ReleasePackageLoadStructureCheck.of(changed(from, to), "oagi", query);

        assertEquals(List.of(), result.blocking());
        assertEquals(2, result.tolerated().size());
    }

    @ParameterizedTest
    @CsvSource(delimiterString = "=>", value = {
            "varchar(20)|YES|NULL|| => varchar(5)|YES|NULL||",
            "varchar(20)|YES|NULL|| => char(20)|YES|NULL||",
            "int(11)|YES|NULL|| => smallint(6)|YES|NULL||",
            "int(11)|YES|NULL|| => bigint(20) unsigned|YES|NULL||",
            "int(11)|YES|NULL|| => int(11)|NO|NULL||",
            "decimal(10,4)|YES|NULL|| => decimal(10,1)|YES|NULL||",
            "datetime(6)|YES|NULL|| => datetime|YES|NULL||",
            "int(11)|YES|NULL|| => int(11)|YES|NULL|auto_increment|",
            "varchar(5)|YES|NULL||utf8mb4_general_ci => varchar(5)|YES|NULL||utf8mb3_general_ci",
            "enum('a|b')|YES|NULL|| => enum('a')|YES|NULL||",
    })
    void anyOtherChangeOfAColumnWithValuesStopsTheSwap(String from, String to) {
        when(query.hasValues("oagi", "t", "c")).thenReturn(true);

        var result = ReleasePackageLoadStructureCheck.of(changed(from, to), "oagi", query);

        assertEquals(1, result.blocking().size());
        assertTrue(result.blocking().get(0).startsWith(ReleasePackageLoadStructureCheck.CHANGED_COLUMN));
    }

    @Test
    void aChangedColumnWithoutValuesDoesNotStopTheSwap() {
        var result = ReleasePackageLoadStructureCheck.of(changed("varchar(20)|YES|NULL||", "varchar(5)|NO|NULL||"), "oagi", query);

        assertEquals(List.of(), result.blocking());
    }

    @Test
    void whatOnlyTheLoadedSchemaHasDoesNotStopTheSwap() {
        when(query.hasValues(anyString(), anyString(), anyString())).thenReturn(true);
        var result = ReleasePackageLoadStructureCheck.of(List.of(
                "only in oagi_load_1: column t|new|int|YES|NULL||", "only in oagi_load_1: table fresh"), "oagi", query);
        assertEquals(List.of(), result.blocking());
    }
}
