package org.oagi.score.gateway.http.api.release_management.repository.jooq;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadQueryRepository.SchemaGrant;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JooqReleasePackageLoadGrantStatementsTest {

    @Test
    void followTheNameOfTheServedSchemaAndTheAccountTheServerLetTheApplicationInAs() {
        List<String> statements = JooqReleasePackageLoadQueryRepository.mariaDbGrantStatements("app@10.0.%", List.of(
                new SchemaGrant("score_prod_load_", "Staging."), new SchemaGrant("score_prod_backup_", "Backup.")));

        assertEquals(List.of(
                "-- Staging.\nGRANT ALL PRIVILEGES ON `score\\_prod\\_load\\_%`.* TO 'app'@'10.0.%';",
                "-- Backup.\nGRANT ALL PRIVILEGES ON `score\\_prod\\_backup\\_%`.* TO 'app'@'10.0.%';"), statements);
    }

    @Test
    void escapeWhatTheAccountAndTheSchemaHaveThatWouldEndTheirQuotes() {
        List<String> statements = JooqReleasePackageLoadQueryRepository.mariaDbGrantStatements("o'brien@h@st", List.of(
                new SchemaGrant("a`b_load_", "Staging.")));

        assertEquals(List.of("-- Staging.\nGRANT ALL PRIVILEGES ON `a``b\\_load\\_%`.* TO 'o''brien@h'@'st';"), statements);
    }
}
