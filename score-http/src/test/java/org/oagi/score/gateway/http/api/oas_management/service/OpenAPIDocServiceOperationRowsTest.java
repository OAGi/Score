package org.oagi.score.gateway.http.api.oas_management.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.oas_management.controller.payload.UpdateBieForOasDocRequest;
import org.oagi.score.gateway.http.api.oas_management.controller.payload.UpdateBieForOasDocResponse;
import org.oagi.score.gateway.http.api.oas_management.model.BieForOasDoc;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocId;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocViolation;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocViolationException;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationId;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationProperties;
import org.oagi.score.gateway.http.api.oas_management.repository.BieForOasDocCommandRepository;
import org.oagi.score.gateway.http.api.oas_management.repository.OasDocCommandRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** What {@code updateDetails} does with the two rows of an operation: they agree before they are checked and saved. */
class OpenAPIDocServiceOperationRowsTest {

    private static final OasDocId OAS_DOC_ID = new OasDocId(BigInteger.valueOf(1));
    private static final OasOperationId POST_ORDERS = new OasOperationId(BigInteger.valueOf(11));
    private static final OasOperationId GET_ORDER = new OasOperationId(BigInteger.valueOf(12));

    private OpenAPIDocService service;
    private OasDocCommandRepository command;
    private BieForOasDocCommandRepository bieForOasDocCommand;
    private ScoreUser requester;

    @BeforeEach
    void setUp() {
        service = new OpenAPIDocService();
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        command = mock(OasDocCommandRepository.class);
        bieForOasDocCommand = mock(BieForOasDocCommandRepository.class);
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        requester = new ScoreUser(new UserId(BigInteger.valueOf(42)), "tester", "Tester",
                "tester@example.com", true, List.of(ScoreRole.DEVELOPER));
        when(repositoryFactory.oasDocCommandRepository(any())).thenReturn(command);
        when(repositoryFactory.bieForOasDocCommandRepository(any())).thenReturn(bieForOasDocCommand);
        when(command.findOperationIdsInOasDoc(any(), any(), any())).thenReturn(Set.of());
        when(command.findOperationProperties(any(), any())).thenReturn(Map.of(
                POST_ORDERS, new OasOperationProperties("Orders", "POST", "createOrder"),
                GET_ORDER, new OasOperationProperties("Orders", "GET", "getOrder")));
        when(bieForOasDocCommand.updateBieForOasDoc(any()))
                .thenReturn(new UpdateBieForOasDocResponse(OAS_DOC_ID, true));
    }

    private static BieForOasDoc row(OasOperationId operation, String messageBody, String tag, String verb,
                                    String operationId) {
        BieForOasDoc row = new BieForOasDoc();
        row.setOasOperationId(operation);
        row.setMessageBody(messageBody);
        row.setTagName(tag);
        row.setVerb(verb);
        row.setResourceName("/orders");
        row.setOperationId(operationId);
        return row;
    }

    private UpdateBieForOasDocRequest request(BieForOasDoc... rows) {
        UpdateBieForOasDocRequest request = new UpdateBieForOasDocRequest(requester);
        request.setOasDocId(OAS_DOC_ID);
        request.setBieForOasDocList(List.of(rows));
        return request;
    }

    private List<BieForOasDoc> saved() {
        ArgumentCaptor<UpdateBieForOasDocRequest> captor = ArgumentCaptor.forClass(UpdateBieForOasDocRequest.class);
        verify(bieForOasDocCommand).updateBieForOasDoc(captor.capture());
        return captor.getValue().getBieForOasDocList();
    }

    @Test
    void theRowsAreSavedSayingTheTagThatOneOfThemChanged() {
        service.updateDetails(requester, request(
                row(POST_ORDERS, "Request", "Sales", "POST", "createOrder"),
                row(POST_ORDERS, "Response", "Orders", "POST", "createOrder")));

        assertThat(saved()).extracting(BieForOasDoc::getTagName).containsExactly("Sales", "Sales");
    }

    @Test
    void theOperationIdThatIsCheckedIsTheOneThatIsSaved() {
        // the Response row comes first and still says the stored Operation ID; the Request row is the edit
        when(command.findOperationIdsInOasDoc(OAS_DOC_ID, Set.of("submitOrder"), Set.of(POST_ORDERS)))
                .thenReturn(Set.of("submitOrder"));

        assertThatThrownBy(() -> service.updateDetails(requester, request(
                row(POST_ORDERS, "Response", "Orders", "POST", "createOrder"),
                row(POST_ORDERS, "Request", "Orders", "POST", "submitOrder"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Operation ID must be unique");
        verify(bieForOasDocCommand, never()).updateBieForOasDoc(any());
    }

    @Test
    void twoDifferentEditsAreRefusedWithTheFieldAndNothingIsSaved() {
        assertThatThrownBy(() -> service.updateDetails(requester, request(
                row(POST_ORDERS, "Request", "Sales", "POST", "createOrder"),
                row(POST_ORDERS, "Response", "Billing", "POST", "createOrder"))))
                .isInstanceOfSatisfying(OasDocViolationException.class, e -> {
                    assertThat(e.violations()).hasSize(1);
                    OasDocViolation violation = e.violations().get(0);
                    assertThat(violation.field()).isEqualTo("tagName");
                    assertThat(violation.oasOperationId()).isEqualTo(POST_ORDERS.value());
                    assertThat(violation.message()).contains("'Sales'", "'Billing'");
                });
        verify(bieForOasDocCommand, never()).updateBieForOasDoc(any());
    }

    @Test
    void theOtherRulesAreSaidAtTheSameTime() {
        when(command.findOperationIdsInOasDoc(any(), any(), any())).thenReturn(Set.of("getOrder"));

        assertThatThrownBy(() -> service.updateDetails(requester, request(
                row(POST_ORDERS, "Request", "Sales", "POST", "getOrder"),
                row(POST_ORDERS, "Response", "Billing", "POST", "getOrder"))))
                .isInstanceOfSatisfying(OasDocViolationException.class, e ->
                        assertThat(e.violations()).extracting(OasDocViolation::field).contains("tagName", "operationId"));
    }

    @Test
    void onlyTheOperationsWithTwoRowsAreLookedUp() {
        service.updateDetails(requester, request(
                row(POST_ORDERS, "Request", "Sales", "POST", "createOrder"),
                row(POST_ORDERS, "Response", "Orders", "POST", "createOrder"),
                row(GET_ORDER, "Response", "Admin", "GET", "getOrder")));

        verify(command).findOperationProperties(OAS_DOC_ID, Set.of(POST_ORDERS));
        assertThat(saved()).extracting(BieForOasDoc::getTagName).containsExactly("Sales", "Sales", "Admin");
    }

    @Test
    void nothingIsLookedUpForRowsOfDifferentOperations() {
        service.updateDetails(requester, request(
                row(POST_ORDERS, "Request", "Sales", "POST", "createOrder"),
                row(GET_ORDER, "Response", "Admin", "GET", "getOrder")));

        verify(command, never()).findOperationProperties(any(), any());
        assertThat(saved()).extracting(BieForOasDoc::getTagName).containsExactly("Sales", "Admin");
    }
}
