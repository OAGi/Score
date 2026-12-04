package org.oagi.score.gateway.http.api.application_management.controller.payload;

/** @param redirectUri the address of the page the provider sends the administrator back to after the sign-in */
public record SmtpOAuth2AuthorizeRequest(String redirectUri) {
}
