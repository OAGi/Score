package org.oagi.score.gateway.http.api.oas_management.model;

/**
 * What an operation of a document is, as stored, of what its Request and its Response row each say: the name of its Tag
 * ({@code null} when it has none), its verb and its Operation ID.
 */
public record OasOperationProperties(String tagName, String verb, String operationId) {
}
