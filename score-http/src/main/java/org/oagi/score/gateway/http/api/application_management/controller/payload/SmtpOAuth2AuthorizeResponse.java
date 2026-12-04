package org.oagi.score.gateway.http.api.application_management.controller.payload;

/** @param authorizationUrl the sign-in page of the provider, which the administrator is sent to */
public record SmtpOAuth2AuthorizeResponse(String authorizationUrl) {
}
