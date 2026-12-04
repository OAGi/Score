package org.oagi.score.gateway.http.api.application_management.controller.payload;

/** What the provider sent back to the page: the code, and the state that the sign-in started with. */
public record SmtpOAuth2CallbackRequest(String code, String state) {
}
