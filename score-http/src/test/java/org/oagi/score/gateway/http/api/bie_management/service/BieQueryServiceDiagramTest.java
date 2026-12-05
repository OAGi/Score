package org.oagi.score.gateway.http.api.bie_management.service;

import net.sourceforge.plantuml.FileFormat;
import net.sourceforge.plantuml.FileFormatOption;
import net.sourceforge.plantuml.SourceStringReader;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * BIEs with the same name, such as a BIE and the BIEs inherited from it, must stay separate classes.
 */
class BieQueryServiceDiagramTest {

    @Test
    void drawsEveryBieAsItsOwnClass() throws IOException {
        TopLevelAsbiepSummaryRecord base = bie(23);
        TopLevelAsbiepSummaryRecord first = bie(24);
        TopLevelAsbiepSummaryRecord second = bie(25);

        RepositoryFactory repositories = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        ScoreUser requester = mock(ScoreUser.class);
        var query = repositories.topLevelAsbiepQueryRepository(requester);
        for (TopLevelAsbiepSummaryRecord record : List.of(base, first, second)) {
            TopLevelAsbiepId id = record.topLevelAsbiepId();
            when(query.getTopLevelAsbiepSummary(id)).thenReturn(record);
        }
        when(query.getReusingTopLevelAsbiepSummaryList(any())).thenReturn(List.of());
        when(query.getReusedTopLevelAsbiepSummaryList(any())).thenReturn(List.of());
        when(query.getDerivedTopLevelAsbiepSummaryList(any())).thenReturn(List.of());
        TopLevelAsbiepId baseId = base.topLevelAsbiepId();
        when(query.getDerivedTopLevelAsbiepSummaryList(baseId)).thenReturn(List.of(first, second));

        BieQueryService service = new BieQueryService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);

        String text = service.generatePlantUmlText(requester, baseId, "/profile_bie/{topLevelAsbiepId}");

        assertTrue(text.contains("class \"Attachment\" as bie23 <<link_style>> [[/profile_bie/23]]"), text);
        assertTrue(text.contains("bie23 <|-- bie24\n"), text);
        assertTrue(text.contains("bie23 <|-- bie25\n"), text);

        ByteArrayOutputStream svg = new ByteArrayOutputStream();
        new SourceStringReader(text).outputImage(svg, new FileFormatOption(FileFormat.SVG));
        String rendered = svg.toString(StandardCharsets.UTF_8);
        for (String link : List.of("/profile_bie/23", "/profile_bie/24", "/profile_bie/25")) {
            assertTrue(rendered.contains(link), rendered);
        }
    }

    private static TopLevelAsbiepSummaryRecord bie(long id) {
        TopLevelAsbiepSummaryRecord record = mock(TopLevelAsbiepSummaryRecord.class);
        when(record.topLevelAsbiepId()).thenReturn(new TopLevelAsbiepId(BigInteger.valueOf(id)));
        when(record.propertyTerm()).thenReturn("Attachment");
        return record;
    }
}
