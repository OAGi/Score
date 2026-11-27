package org.oagi.score.gateway.http.api.oas_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.oas_management.controller.payload.UpdateBieForOasDocRequest;
import org.oagi.score.gateway.http.api.oas_management.controller.payload.UpdateBieForOasDocResponse;
import org.oagi.score.gateway.http.api.oas_management.model.BieForOasDoc;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocId;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocViolation;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocViolationException;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationEndpoint;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationId;
import org.oagi.score.gateway.http.api.oas_management.repository.BieForOasDocCommandRepository;
import org.oagi.score.gateway.http.api.oas_management.repository.OasDocCommandRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * A change of the verb or of the Resource Name must not make two operations of a document share a path and a verb, while a
 * document that already has such operations can still be saved.
 */
class OpenAPIDocServiceNewSplitTest {

    private static final OasDocId OAS_DOC_ID = new OasDocId(BigInteger.ONE);
    private static final OasOperationId POST_REQUEST = new OasOperationId(BigInteger.valueOf(11));
    private static final OasOperationId GET_RESPONSE = new OasOperationId(BigInteger.valueOf(12));

    private static OasOperationEndpoint stored(OasOperationId id, String path, String verb) {
        return new OasOperationEndpoint(id.value(), path, verb, "op" + id.value(), true, false);
    }

    private static BieForOasDoc row(OasOperationId id, String messageBody, String path, String verb) {
        BieForOasDoc row = new BieForOasDoc();
        row.setOasOperationId(id);
        row.setMessageBody(messageBody);
        row.setResourceName(path);
        row.setVerb(verb);
        return row;
    }

    private final List<OasOperationEndpoint> endpoints = List.of(
            stored(POST_REQUEST, "/orders", "POST"), stored(GET_RESPONSE, "/orders", "GET"));

    @Test
    void aVerbChangeOntoTheVerbOfAnotherOperationOfTheResourceIsRefused() {
        List<OasDocViolation> violations = OpenAPIDocService.newSplitViolations(endpoints,
                List.of(row(GET_RESPONSE, "Response", "/orders", "POST")));
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0).oasOperationId()).isEqualTo(GET_RESPONSE.value());
        assertThat(violations.get(0).field()).isEqualTo("verb");
        assertThat(violations.get(0).message()).contains("already has a POST operation");
    }

    @Test
    void anOperationWithARequestRowAndAResponseRowIsRefusedOnce() {
        List<OasOperationEndpoint> operations = List.of(
                stored(POST_REQUEST, "/orders", "POST"), stored(GET_RESPONSE, "/orders", "GET"));
        List<OasDocViolation> violations = OpenAPIDocService.newSplitViolations(operations, List.of(
                row(GET_RESPONSE, "Request", "/orders", "POST"), row(GET_RESPONSE, "Response", "/orders", "POST")));
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0).messageBody()).isNull();
    }

    @Test
    void aResourceNameChangeOntoAnEndpointThatHasTheVerbIsRefused() {
        List<OasOperationEndpoint> operations = List.of(
                stored(POST_REQUEST, "/orders", "POST"), stored(GET_RESPONSE, "/items", "POST"));
        List<OasDocViolation> violations = OpenAPIDocService.newSplitViolations(operations,
                List.of(row(GET_RESPONSE, "Response", "/orders", "POST")));
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0).field()).isEqualTo("resourceName");
    }

    @Test
    void aChangeToAFreeEndpointIsAllowed() {
        assertThat(OpenAPIDocService.newSplitViolations(endpoints,
                List.of(row(GET_RESPONSE, "Response", "/orders", "PUT")))).isEmpty();
        assertThat(OpenAPIDocService.newSplitViolations(endpoints,
                List.of(row(GET_RESPONSE, "Response", "/items", "POST")))).isEmpty();
    }

    @Test
    void operationsThatSwapTheirVerbsAreAllowed() {
        assertThat(OpenAPIDocService.newSplitViolations(endpoints, List.of(
                row(POST_REQUEST, "Request", "/orders", "GET"),
                row(GET_RESPONSE, "Response", "/orders", "POST")))).isEmpty();
    }

    @Test
    void aDocumentThatAlreadyHasTwoOperationsOnAnEndpointCanBeSavedAsLongAsTheyStay() {
        List<OasOperationEndpoint> split = List.of(
                stored(POST_REQUEST, "/orders", "POST"), stored(GET_RESPONSE, "/orders", "POST"));
        assertThat(OpenAPIDocService.newSplitViolations(split, List.of(
                row(POST_REQUEST, "Request", "/orders", "POST"),
                row(GET_RESPONSE, "Response", "/orders", "POST")))).isEmpty();
    }

    @Test
    void anOperationThatIsNotStoredIsLeftToTheOtherChecks() {
        assertThat(OpenAPIDocService.newSplitViolations(endpoints,
                List.of(row(new OasOperationId(BigInteger.valueOf(99)), "Response", "/orders", "POST")))).isEmpty();
        assertThat(OpenAPIDocService.newSplitViolations(List.of(), List.of(row(GET_RESPONSE, "Response", "/orders", "POST")))).isEmpty();
    }

    @Test
    void updateDetailsRefusesItAndSavesNothing() {
        OpenAPIDocService service = new OpenAPIDocService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        OasDocCommandRepository command = mock(OasDocCommandRepository.class);
        BieForOasDocCommandRepository bieForOasDocCommand = mock(BieForOasDocCommandRepository.class);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        when(repositoryFactory.oasDocCommandRepository(any())).thenReturn(command);
        when(repositoryFactory.bieForOasDocCommandRepository(any())).thenReturn(bieForOasDocCommand);
        when(command.findOperationIdsInOasDoc(any(), any(), any())).thenReturn(Set.of());
        when(command.findOperationEndpoints(OAS_DOC_ID)).thenReturn(endpoints);
        when(bieForOasDocCommand.updateBieForOasDoc(any())).thenReturn(new UpdateBieForOasDocResponse(OAS_DOC_ID, true));

        ScoreUser requester = new ScoreUser(new UserId(BigInteger.valueOf(42)), "tester", "Tester",
                "tester@example.com", true, List.of(ScoreRole.DEVELOPER));
        UpdateBieForOasDocRequest request = new UpdateBieForOasDocRequest(requester);
        request.setOasDocId(OAS_DOC_ID);
        BieForOasDoc changed = row(GET_RESPONSE, "Response", "/orders", "POST");
        changed.setOperationId("getOrder");
        request.setBieForOasDocList(List.of(changed));

        assertThatThrownBy(() -> service.updateDetails(requester, request)).isInstanceOf(OasDocViolationException.class);
        verify(bieForOasDocCommand, never()).updateBieForOasDoc(any());
    }
}
