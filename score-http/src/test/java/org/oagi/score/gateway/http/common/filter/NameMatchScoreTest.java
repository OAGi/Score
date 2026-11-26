package org.oagi.score.gateway.http.common.filter;

import org.jooq.Field;
import org.jooq.SQLDialect;
import org.jooq.conf.ParamType;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.common.filter.NameMatchScore.MatchType;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NameMatchScoreTest {

    private static final Field<String> NAME = DSL.field(DSL.name("den"), String.class);

    private static String scoreSql(String query) {
        return DSL.using(SQLDialect.MARIADB).renderContext().paramType(ParamType.INLINED)
                .visit(NameMatchScore.of(query, NAME, NAME).toField()).render().toLowerCase(Locale.ROOT);
    }

    @Test
    void matchTypesAreRankedFromTheBest() {
        assertEquals(List.of("TEXT_EQUALS", "NAME_EQUALS", "NAME_EQUALS_IN_OTHER_NUMBER",
                        "NAME_STARTS_WITH", "NAME_HAS_WORDS",
                        "NAME_HAS_WORD_PREFIXES", "TEXT_HAS_WORDS", "TEXT_HAS_WORD_PREFIXES", "TEXT_CONTAINS",
                        "COMPACT_ONLY"),
                Arrays.stream(MatchType.values()).map(Enum::name).toList());
        assertEquals(0, MatchType.TEXT_EQUALS.rank());
    }

    @Test
    void identifierAndIdAreTheSameWord() {
        String sql = scoreSql("Identifier");

        assertTrue(sql.contains("' identifier ', ' id '"), sql);
        assertTrue(sql.contains("' id '"), sql);
    }

    @Test
    void joinedWordsMustEndWhereAWordOfTheNameEnds() {
        String sql = scoreSql("Get_BOM");

        assertTrue(sql.contains("^g[ _-]*e[ _-]*t[ _-]*b[ _-]*o[ _-]*m($|[ _-])"), sql);
    }

    @Test
    void scoreDoesNotUseLevenshtein() {
        assertFalse(scoreSql("GetBOM").contains("levenshtein"));
    }

    @Test
    void otherNameCountsOnlyWhenItMatches() {
        Field<String> otherName = DSL.field(DSL.name("display_name"), String.class);
        String sql = DSL.using(SQLDialect.MARIADB).renderContext().paramType(ParamType.INLINED)
                .visit(NameMatchScore.bestOf("BOM", NAME, NAME, otherName)).render().toLowerCase(Locale.ROOT);

        assertTrue(sql.startsWith("greatest("), sql);
        assertTrue(sql.contains("nullif(`display_name`, '')"), sql);
        assertTrue(sql.contains("else -10000000000"), sql);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "oacl_GenderCode, oacl_Gender Code",
            "clm542173A20090305_ISO3AlphaCurrencyCode, clm542173 A20090305_ISO3 Alpha Currency Code",
            "oacl_EMailFormatCode, oacl_E Mail Format Code",
            "GenderCodes, Gender Codes",
            "Get BOM, Get BOM",
            "gendercode, gendercode"})
    void joinedWordsAreSplitAtTheirCapitals(String name, String expected) {
        assertEquals(expected, NameMatchScore.splitJoinedWords(name));
    }

    @Test
    void namesOfJoinedWordsAreSplitInTheDatabaseToo() {
        String sql = DSL.using(SQLDialect.MARIADB).renderContext().paramType(ParamType.INLINED)
                .visit(NameMatchScore.ofJoinedWords("GenderCode", NAME).toField()).render();

        assertTrue(sql.contains("regexp_replace("), sql);
        assertTrue(sql.contains("(?-i)([a-z0-9])([A-Z])"), sql);
    }
}
