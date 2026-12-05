package org.oagi.score.gateway.http.api.mail.service;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The templates that the migration stores are the ones that the page lets an administrator save: each one is a template of the
 * catalog, and uses only the placeholders that its mail fills. A template that does not could not be saved again on the page.
 */
class MailTemplateMigrationTest {

    private static final Pattern UPDATE = Pattern.compile(
            "UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE\\('(.*?)', '@\\{',.*?WHERE `name` = '([a-z-]+)';",
            Pattern.DOTALL);
    private static final Pattern PLACEHOLDER = Pattern.compile("@\\{([^}:]*)}");

    private static String migration() throws Exception {
        try (InputStream in = MailTemplateMigrationTest.class.getResourceAsStream(
                "/db/migration/V3_6_2__upgrade_from_3_6_1.sql")) {
            assertNotNull(in, "The migration of 3.6.2 is not found.");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void theMigrationStoresEveryTemplateOfTheCatalogAndNothingElse() throws Exception {
        Set<String> stored = new LinkedHashSet<>();
        Matcher update = UPDATE.matcher(migration());
        while (update.find()) {
            stored.add(update.group(2));
        }

        assertEquals(MailTemplateCatalog.all().stream().map(MailTemplateCatalog.Definition::name).toList(),
                List.copyOf(stored));
    }

    @Test
    void eachStoredTemplateUsesOnlyThePlaceholdersItsMailFills() throws Exception {
        Matcher update = UPDATE.matcher(migration());
        int checked = 0;
        while (update.find()) {
            String name = update.group(2);
            MailTemplateCatalog.Definition definition = MailTemplateCatalog.find(name).orElseThrow();
            Matcher placeholder = PLACEHOLDER.matcher(update.group(1));
            while (placeholder.find()) {
                assertTrue(definition.has(placeholder.group(1)),
                        name + " uses ${" + placeholder.group(1) + "}, which its mail does not fill");
            }
            checked++;
        }
        assertEquals(MailTemplateCatalog.all().size(), checked);
    }

    @Test
    void theMigrationHasNoPlaceholderOfFlywayInIt() throws Exception {
        // Flyway replaces ${name} in a script, and fails when it has no value for it.
        assertFalse(migration().contains("${"));
    }

    @Test
    void theMailsThatHaveALinkTellHowLongAndUntilWhenItIsValid() throws Exception {
        Matcher update = UPDATE.matcher(migration());
        int checked = 0;
        while (update.find()) {
            String name = update.group(2);
            if (!List.of("email-validation", "bie-ownership-transfer-request", "bie-package-ownership-transfer-request",
                    "cc-ownership-transfer-request").contains(name)) {
                continue;
            }
            boolean verification = name.equals("email-validation");
            MailTemplateCatalog.Definition definition = MailTemplateCatalog.find(name).orElseThrow();
            java.util.Map<String, Object> values = new java.util.HashMap<>();
            definition.placeholders().forEach(p -> values.put(p.name(), p.sample()));
            String validity = verification ? "10 minutes" : "3 days";
            String until = verification ? "Dec 4, 2026, 12:10 PM EST" : "Dec 7, 2026, 12:00 PM EST";
            values.put(verification ? "emailValidationValidity" : "requestValidity", validity);
            values.put(verification ? "emailValidationValidUntil" : "requestValidUntil", until);

            String body = MailService.render(update.group(1).replace("@{", "${"), values, true);

            assertTrue(body.contains("valid for <b>" + validity + "</b>, until <b>" + until + "</b>."),
                    name + " does not tell how long and until when its link is valid");
            assertFalse(body.contains("${"), name + " has a placeholder that is not filled");
            checked++;
        }
        assertEquals(4, checked);
    }
}
