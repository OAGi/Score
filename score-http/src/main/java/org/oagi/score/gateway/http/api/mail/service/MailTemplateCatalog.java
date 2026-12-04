package org.oagi.score.gateway.http.api.mail.service;

import org.oagi.score.gateway.http.api.mail.model.MailTemplatePlaceholder;

import java.util.List;
import java.util.Optional;

/**
 * The mail templates that the application sends, and the placeholders each one can use. A template is stored in the
 * database and an administrator edits it, but a placeholder is filled by the code that sends the mail, so only the ones
 * listed here have a value.
 */
public final class MailTemplateCatalog {

    public static final String TEST = "test";
    public static final String EMAIL_VALIDATION = "email-validation";
    public static final String BIE_OWNERSHIP_TRANSFER_REQUEST = "bie-ownership-transfer-request";
    public static final String BIE_OWNERSHIP_TRANSFER_ACCEPTANCE = "bie-ownership-transfer-acceptance";
    public static final String BIE_PACKAGE_OWNERSHIP_TRANSFER_REQUEST = "bie-package-ownership-transfer-request";
    public static final String BIE_PACKAGE_OWNERSHIP_TRANSFER_ACCEPTANCE = "bie-package-ownership-transfer-acceptance";
    public static final String CC_OWNERSHIP_TRANSFER_REQUEST = "cc-ownership-transfer-request";
    public static final String CC_OWNERSHIP_TRANSFER_ACCEPTANCE = "cc-ownership-transfer-acceptance";

    /** @param placeholders the ones of every mail, then the ones of this mail */
    public record Definition(String name, String title, List<MailTemplatePlaceholder> placeholders) {
        public boolean has(String placeholder) {
            return placeholders.stream().anyMatch(p -> p.name().equals(placeholder));
        }
    }

    /** Sent by every mail: the one who sends it (the administrator who asked, or the user who made the request) and the one who gets it. */
    private static final List<MailTemplatePlaceholder> COMMON = List.of(
            new MailTemplatePlaceholder("sender", "The user who sends the mail: the login ID, and the first name in parentheses when the user has a name",
                    "alice (Alice)"),
            new MailTemplatePlaceholder("senderLoginId", "Login ID of the user who sends the mail", "alice"),
            new MailTemplatePlaceholder("senderName", "Name of the user who sends the mail, empty when there is none", "Alice Kim"),
            new MailTemplatePlaceholder("senderEmail", "E-mail address of the user who sends the mail", "alice@example.com"),
            new MailTemplatePlaceholder("recipient", "The user who gets the mail: the login ID, and the first name in parentheses when the user has a name",
                    "bob (Bob)"),
            new MailTemplatePlaceholder("recipientLoginId", "Login ID of the user who gets the mail", "bob"),
            new MailTemplatePlaceholder("recipientName", "Name of the user who gets the mail, empty when there is none", "Bob Lee"),
            new MailTemplatePlaceholder("recipientEmail", "E-mail address of the user who gets the mail", "bob@example.com"));

    private static final String SAMPLE_ADDRESS = "https://connectcenter.example.com";

    private static final List<Definition> DEFINITIONS = List.of(
            define(TEST, "Test Mail"),
            define(EMAIL_VALIDATION, "E-mail Verification",
                    new MailTemplatePlaceholder("emailValidationLink",
                            "Link that the user opens to verify the e-mail address",
                            SAMPLE_ADDRESS + "/settings/email_validation?q=sample-token"),
                    new MailTemplatePlaceholder("emailValidationValidity",
                            "How long the link is valid, for example 10 minutes", "10 minutes"),
                    new MailTemplatePlaceholder("emailValidationValidUntil",
                            "The date, the time and the time zone (of the server) at which the link is not valid any more",
                            "Dec 4, 2026, 12:10 PM EST")),
            define(BIE_OWNERSHIP_TRANSFER_REQUEST, "BIE Ownership Transfer Request",
                    new MailTemplatePlaceholder("bieLink", "Link to the BIE", SAMPLE_ADDRESS + "/profile_bie/123"),
                    new MailTemplatePlaceholder("bieDen", "Dictionary entry name (DEN) of the BIE", "Purchase Order. Purchase Order"),
                    new MailTemplatePlaceholder("biePropertyTerm", "Property term of the BIE", "Purchase Order"),
                    new MailTemplatePlaceholder("bieLibraryName", "Library of the BIE", "connectSpec"),
                    new MailTemplatePlaceholder("bieReleaseNum", "Release of the BIE", "10.12"),
                    new MailTemplatePlaceholder("requestToken", "Token of the request, which the link must carry as it is: the server keeps who asks for what", "sample-token"),
                    new MailTemplatePlaceholder("requestValidity", "How long the link of the request is valid, for example 3 days", "3 days"),
                    new MailTemplatePlaceholder("requestValidUntil", "The date, the time and the time zone (of the server) at which the link of the request is not valid any more",
                            "Dec 7, 2026, 12:00 PM EST")),
            define(BIE_OWNERSHIP_TRANSFER_ACCEPTANCE, "BIE Ownership Transfer Acceptance",
                    new MailTemplatePlaceholder("bieLink", "Link to the BIE", SAMPLE_ADDRESS + "/profile_bie/123"),
                    new MailTemplatePlaceholder("bieDen", "Dictionary entry name (DEN) of the BIE", "Purchase Order. Purchase Order"),
                    new MailTemplatePlaceholder("biePropertyTerm", "Property term of the BIE", "Purchase Order"),
                    new MailTemplatePlaceholder("bieLibraryName", "Library of the BIE", "connectSpec"),
                    new MailTemplatePlaceholder("bieReleaseNum", "Release of the BIE", "10.12")),
            define(BIE_PACKAGE_OWNERSHIP_TRANSFER_REQUEST, "BIE Package Ownership Transfer Request",
                    new MailTemplatePlaceholder("biePackageLink", "Link to the BIE Package", SAMPLE_ADDRESS + "/bie_package/45"),
                    new MailTemplatePlaceholder("biePackageName", "Name of the BIE Package", "Order Management"),
                    new MailTemplatePlaceholder("biePackageVersionName", "Version name of the BIE Package", "Spring Release"),
                    new MailTemplatePlaceholder("biePackageVersionId", "Version ID of the BIE Package", "2026.1"),
                    new MailTemplatePlaceholder("requestToken", "Token of the request, which the link must carry as it is: the server keeps who asks for what", "sample-token"),
                    new MailTemplatePlaceholder("requestValidity", "How long the link of the request is valid, for example 3 days", "3 days"),
                    new MailTemplatePlaceholder("requestValidUntil", "The date, the time and the time zone (of the server) at which the link of the request is not valid any more",
                            "Dec 7, 2026, 12:00 PM EST")),
            define(BIE_PACKAGE_OWNERSHIP_TRANSFER_ACCEPTANCE, "BIE Package Ownership Transfer Acceptance",
                    new MailTemplatePlaceholder("biePackageLink", "Link to the BIE Package", SAMPLE_ADDRESS + "/bie_package/45"),
                    new MailTemplatePlaceholder("biePackageName", "Name of the BIE Package", "Order Management"),
                    new MailTemplatePlaceholder("biePackageVersionName", "Version name of the BIE Package", "Spring Release"),
                    new MailTemplatePlaceholder("biePackageVersionId", "Version ID of the BIE Package", "2026.1")),
            define(CC_OWNERSHIP_TRANSFER_REQUEST, "Core Component Ownership Transfer Request",
                    new MailTemplatePlaceholder("ccLink", "Link to the core component", SAMPLE_ADDRESS + "/core_component/ascc/9"),
                    new MailTemplatePlaceholder("ccDen", "Dictionary entry name (DEN) of the core component", "Party. Details"),
                    new MailTemplatePlaceholder("ccLibraryName", "Library of the core component", "connectSpec"),
                    new MailTemplatePlaceholder("ccReleaseNum", "Release of the core component", "10.12"),
                    new MailTemplatePlaceholder("ccType", "Type of the core component: ACC, ASCCP, BCCP or DT", "ACC"),
                    new MailTemplatePlaceholder("requestToken", "Token of the request, which the link must carry as it is: the server keeps who asks for what", "sample-token"),
                    new MailTemplatePlaceholder("requestValidity", "How long the link of the request is valid, for example 3 days", "3 days"),
                    new MailTemplatePlaceholder("requestValidUntil", "The date, the time and the time zone (of the server) at which the link of the request is not valid any more",
                            "Dec 7, 2026, 12:00 PM EST")),
            define(CC_OWNERSHIP_TRANSFER_ACCEPTANCE, "Core Component Ownership Transfer Acceptance",
                    new MailTemplatePlaceholder("ccLink", "Link to the core component", SAMPLE_ADDRESS + "/core_component/acc/9"),
                    new MailTemplatePlaceholder("ccDen", "Dictionary entry name (DEN) of the core component", "Party. Details"),
                    new MailTemplatePlaceholder("ccLibraryName", "Library of the core component", "connectSpec"),
                    new MailTemplatePlaceholder("ccReleaseNum", "Release of the core component", "10.12"),
                    new MailTemplatePlaceholder("ccType", "Type of the core component: ACC, ASCCP, BCCP or DT", "ACC")));

    private MailTemplateCatalog() {
    }

    private static Definition define(String name, String title, MailTemplatePlaceholder... own) {
        List<MailTemplatePlaceholder> placeholders = new java.util.ArrayList<>(COMMON);
        placeholders.addAll(List.of(own));
        return new Definition(name, title, List.copyOf(placeholders));
    }

    public static List<Definition> all() {
        return DEFINITIONS;
    }

    public static Optional<Definition> find(String name) {
        return DEFINITIONS.stream().filter(d -> d.name().equals(name)).findFirst();
    }
}
