package org.oagi.score.gateway.http.api.oas_management.service;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.oas_management.model.BieForOasDoc;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocViolation;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationId;
import org.oagi.score.gateway.http.api.oas_management.model.OasOperationProperties;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The Request and the Response row of an operation say its Tag, verb and Operation ID once, so they have to agree. */
class OasOperationRowAgreementTest {

    private static final OasOperationId POST_ORDERS = new OasOperationId(BigInteger.valueOf(100));
    private static final OasOperationId GET_ORDER = new OasOperationId(BigInteger.valueOf(101));

    /** POST /orders is stored with the Tag 'Orders', the verb POST and the Operation ID createOrder. */
    private static final Map<OasOperationId, OasOperationProperties> STORED = Map.of(
            POST_ORDERS, new OasOperationProperties("Orders", "POST", "createOrder"),
            GET_ORDER, new OasOperationProperties("Orders", "GET", "getOrder"));

    private static BieForOasDoc row(OasOperationId operation, String messageBody, String tag, String verb,
                                    String operationId) {
        BieForOasDoc row = new BieForOasDoc();
        row.setOasOperationId(operation);
        row.setMessageBody(messageBody);
        row.setTagName(tag);
        row.setVerb(verb);
        row.setOperationId(operationId);
        return row;
    }

    private static BieForOasDoc request(String tag, String verb, String operationId) {
        return row(POST_ORDERS, "Request", tag, verb, operationId);
    }

    private static BieForOasDoc response(String tag, String verb, String operationId) {
        return row(POST_ORDERS, "Response", tag, verb, operationId);
    }

    private static List<OasDocViolation> reconcile(BieForOasDoc... rows) {
        return OasOperationRowAgreement.reconcile(List.of(rows), STORED);
    }

    @Test
    void theTagThatOneRowChangedIsTheTagOfBothRows() {
        BieForOasDoc request = request("Sales", "POST", "createOrder");
        BieForOasDoc response = response("Orders", "POST", "createOrder");

        assertThat(reconcile(request, response)).isEmpty();
        assertThat(request.getTagName()).isEqualTo("Sales");
        assertThat(response.getTagName()).isEqualTo("Sales");
    }

    @Test
    void itDoesNotMatterWhichRowComesFirst() {
        BieForOasDoc request = request("Sales", "POST", "createOrder");
        BieForOasDoc response = response("Orders", "POST", "createOrder");

        assertThat(reconcile(response, request)).isEmpty();
        assertThat(response.getTagName()).isEqualTo("Sales");
        assertThat(request.getTagName()).isEqualTo("Sales");
    }

    @Test
    void aTagThatOneRowClearedIsClearedForBothRows() {
        BieForOasDoc request = request("", "POST", "createOrder");
        BieForOasDoc response = response("Orders", "POST", "createOrder");

        assertThat(reconcile(request, response)).isEmpty();
        assertThat(response.getTagName()).isEmpty();
    }

    @Test
    void aTagAddedToAnOperationWithoutOneIsTheTagOfBothRows() {
        Map<OasOperationId, OasOperationProperties> untagged =
                Map.of(POST_ORDERS, new OasOperationProperties(null, "POST", "createOrder"));
        BieForOasDoc request = request("Sales", "POST", "createOrder");
        BieForOasDoc response = response("", "POST", "createOrder");

        assertThat(OasOperationRowAgreement.reconcile(List.of(request, response), untagged)).isEmpty();
        assertThat(response.getTagName()).isEqualTo("Sales");
    }

    @Test
    void anOperationWithoutATagThatNoRowGivesOneStaysWithout() {
        Map<OasOperationId, OasOperationProperties> untagged =
                Map.of(POST_ORDERS, new OasOperationProperties(null, "POST", "createOrder"));
        BieForOasDoc request = request("", "POST", "createOrder");
        BieForOasDoc response = response(null, "POST", "createOrder");

        assertThat(OasOperationRowAgreement.reconcile(List.of(request, response), untagged)).isEmpty();
        assertThat(request.getTagName()).isEmpty();
        assertThat(response.getTagName()).isNull();
    }

    @Test
    void theVerbAndTheOperationIdAgreeLikewise() {
        BieForOasDoc request = request("Orders", "PUT", "replaceOrder");
        BieForOasDoc response = response("Orders", "POST", "createOrder");

        assertThat(reconcile(response, request)).isEmpty();
        assertThat(response.getVerb()).isEqualTo("PUT");
        assertThat(response.getOperationId()).isEqualTo("replaceOrder");
        assertThat(request.getVerb()).isEqualTo("PUT");
    }

    @Test
    void twoDifferentEditsOfOneFieldAreRefusedAndLeftAsTheyAre() {
        BieForOasDoc request = request("Sales", "POST", "createOrder");
        BieForOasDoc response = response("Billing", "POST", "createOrder");

        List<OasDocViolation> violations = reconcile(request, response);

        assertThat(violations).hasSize(1);
        OasDocViolation violation = violations.get(0);
        assertThat(violation.scope()).isEqualTo(OasDocViolation.Scope.OPERATION);
        assertThat(violation.oasOperationId()).isEqualTo(BigInteger.valueOf(100));
        assertThat(violation.field()).isEqualTo("tagName");
        assertThat(violation.messageBody()).isNull();
        assertThat(violation.message()).contains("different Tags", "'Sales'", "'Billing'");
        assertThat(request.getTagName()).isEqualTo("Sales");
        assertThat(response.getTagName()).isEqualTo("Billing");
    }

    @Test
    void aClearedTagAndAChangedTagAreTwoEdits() {
        List<OasDocViolation> violations = reconcile(request("", "POST", "createOrder"),
                response("Billing", "POST", "createOrder"));

        assertThat(violations).hasSize(1);
        assertThat(violations.get(0).message()).contains("(none)", "'Billing'");
    }

    @Test
    void everyFieldThatTheRowsDisagreeOnIsSaid() {
        List<OasDocViolation> violations = reconcile(request("Sales", "PUT", "a"), response("Billing", "PATCH", "b"));

        assertThat(violations).extracting(OasDocViolation::field).containsExactly("tagName", "verb", "operationId");
    }

    @Test
    void rowsThatSayTheStoredValueOrTheSameEditNeedNothing() {
        BieForOasDoc request = request("Orders", "POST", "createOrder");
        BieForOasDoc response = response("Orders", "POST", "createOrder");
        BieForOasDoc editedRequest = request("Sales", "POST", "createOrder");
        BieForOasDoc editedResponse = response("Sales", "POST", "createOrder");

        assertThat(reconcile(request, response)).isEmpty();
        assertThat(reconcile(editedRequest, editedResponse)).isEmpty();
        assertThat(request.getTagName()).isEqualTo("Orders");
        assertThat(editedResponse.getTagName()).isEqualTo("Sales");
    }

    @Test
    void aRowThatSaysNothingIsNotAnEditButTakesTheEditOfTheOther() {
        BieForOasDoc request = request("Sales", null, null);
        BieForOasDoc response = response("Orders", "PUT", "replaceOrder");

        assertThat(reconcile(request, response)).isEmpty();
        assertThat(request.getVerb()).isEqualTo("PUT");
        assertThat(request.getOperationId()).isEqualTo("replaceOrder");
        assertThat(response.getTagName()).isEqualTo("Sales");
    }

    @Test
    void aRowThatSaysNothingAndNoEditLeavesTheRowAsItIs() {
        BieForOasDoc request = request("Orders", null, null);
        BieForOasDoc response = response("Orders", "POST", "createOrder");

        assertThat(reconcile(request, response)).isEmpty();
        assertThat(request.getVerb()).isNull();
    }

    @Test
    void aSingleRowIsLeftAlone() {
        BieForOasDoc only = request("Sales", "PUT", "replaceOrder");

        assertThat(reconcile(only)).isEmpty();
        assertThat(only.getTagName()).isEqualTo("Sales");
        assertThat(only.getVerb()).isEqualTo("PUT");
    }

    @Test
    void operationsAreAgreedOnOneByOne() {
        BieForOasDoc postRequest = request("Sales", "POST", "createOrder");
        BieForOasDoc postResponse = response("Orders", "POST", "createOrder");
        BieForOasDoc getResponse = row(GET_ORDER, "Response", "Admin", "GET", "getOrder");

        assertThat(reconcile(postRequest, postResponse, getResponse)).isEmpty();
        assertThat(postResponse.getTagName()).isEqualTo("Sales");
        assertThat(getResponse.getTagName()).isEqualTo("Admin");
    }

    @Test
    void anOperationThatIsNotStoredIsLeftAlone() {
        BieForOasDoc request = request("Sales", "POST", "createOrder");
        BieForOasDoc response = response("Billing", "POST", "createOrder");

        assertThat(OasOperationRowAgreement.reconcile(List.of(request, response), Map.of())).isEmpty();
        assertThat(response.getTagName()).isEqualTo("Billing");
    }

    @Test
    void rowsWithoutAnOperationAreLeftAlone() {
        BieForOasDoc a = row(null, "Request", "Sales", "POST", "x");
        BieForOasDoc b = row(null, "Response", "Billing", "POST", "x");

        assertThat(OasOperationRowAgreement.reconcile(java.util.Arrays.asList(a, null, b), STORED)).isEmpty();
        assertThat(OasOperationRowAgreement.operationsWithSeveralRows(java.util.Arrays.asList(a, null, b))).isEmpty();
    }

    @Test
    void theOperationsWithMoreThanOneRowAreTheOnesToLookUp() {
        assertThat(OasOperationRowAgreement.operationsWithSeveralRows(List.of(
                request("a", "POST", "x"), response("a", "POST", "x"), row(GET_ORDER, "Response", "a", "GET", "y"))))
                .containsExactly(POST_ORDERS);
    }
}
