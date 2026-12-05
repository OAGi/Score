package org.oagi.score.gateway.http.api.oas_management.service.generate_openapi_expression;

import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.openapi.BieOpenApi31Dialect;
import org.oagi.score.gateway.http.api.oas_management.model.*;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.File;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Generated OpenAPI security requirements must not emit undeclared OAuth2 scopes or
 * scopes on non-scoped schemes (apiKey/http), while preserving arbitrary scopes for openIdConnect.
 */
class OpenAPIGenerateExpressionSecurityScopeTest {

    private static OasSecurityRequirement requirement(String schemeName, String... scopes) {
        OasSecurityRequirementScheme entry = new OasSecurityRequirementScheme();
        entry.setSchemeName(schemeName);
        entry.setScopes(List.of(scopes));
        OasSecurityRequirement req = new OasSecurityRequirement();
        req.setAnonymous(false);
        req.setSchemes(List.of(entry));
        return req;
    }

    @Test
    @SuppressWarnings("unchecked")
    void buildSecurityRequirements_filtersUndeclaredOAuth2Scopes_clearsApiKey_keepsOidc() throws Exception {
        OasOAuthScope read = new OasOAuthScope();
        read.setScopeName("read");
        read.setDescription("Read");
        OasOAuthFlow flow = new OasOAuthFlow();
        flow.setFlowType("authorizationCode");
        flow.setAuthorizationUrl("https://example.com/auth");
        flow.setTokenUrl("https://example.com/token");
        flow.setScopes(List.of(read));

        OasSecurityScheme oauth = new OasSecurityScheme();
        oauth.setSchemeName("OAuth2");
        oauth.setType("oauth2");
        oauth.setFlows(List.of(flow));

        OasSecurityScheme apiKey = new OasSecurityScheme();
        apiKey.setSchemeName("ApiKeyAuth");
        apiKey.setType("apiKey");
        apiKey.setApiKeyIn("header");
        apiKey.setApiKeyName("X-API-Key");

        OasSecurityScheme oidc = new OasSecurityScheme();
        oidc.setSchemeName("OpenID");
        oidc.setType("openIdConnect");
        oidc.setOpenIdConnectUrl("https://example.com/.well-known/openid-configuration");

        OasDoc oasDoc = new OasDoc();
        oasDoc.setTitle("Security Scope Filter Test");
        oasDoc.setVersion("1.0");
        oasDoc.setOpenAPIVersion("3.1");
        oasDoc.setSecuritySchemes(List.of(oauth, apiKey, oidc));
        oasDoc.setSecurityRequirements(List.of(
                requirement("OAuth2", "read", "stale_write"),
                requirement("ApiKeyAuth", "stale_scope"),
                requirement("OpenID", "openid", "custom:scope")));

        OpenAPITemplateForVerbOption template = new OpenAPITemplateForVerbOption(Operation.GET);
        template.setResourceName("/items");
        template.setOperationId("getItems");
        template.setOasOperationId(new OasOperationId(BigInteger.ONE));
        template.setErrorResponseBodyType("NONE");
        template.setSecurityOverridden(true);
        template.setSecurityRequirements(List.of(
                requirement("OAuth2", "read", "removed_admin")));

        OpenAPIGenerateExpressionOption option = new OpenAPIGenerateExpressionOption();
        option.setOasDoc(oasDoc);
        option.setOpenAPIExpressionFormat(OpenAPIExpressionFormat.JSON);
        option.addTemplate(template);

        OpenAPIGenerateExpression expression = new OpenAPIGenerateExpression(null, option, new BieOpenApi31Dialect());
        expression.afterPropertiesSet();
        expression.generate(template);
        expression.generateErrorResponses();
        expression.generateHttpHeaders();

        File out = expression.asFile("security-scope-filter-test");
        try {
            ObjectMapper mapper = JsonMapper.builder().build();
            Map<String, Object> root = mapper.readValue(out, Map.class);

            List<Map<String, List<String>>> docSecurity = (List<Map<String, List<String>>>) root.get("security");
            assertEquals(List.of(
                    Map.of("OAuth2", List.of("read")),
                    Map.of("ApiKeyAuth", List.of()),
                    Map.of("OpenID", List.of("openid", "custom:scope"))
            ), docSecurity);

            Map<String, Object> paths = (Map<String, Object>) root.get("paths");
            Map<String, Object> itemsPath = (Map<String, Object>) paths.get("/items");
            Map<String, Object> getOp = (Map<String, Object>) itemsPath.get("get");
            List<Map<String, List<String>>> opSecurity = (List<Map<String, List<String>>>) getOp.get("security");
            assertEquals(List.of(Map.of("OAuth2", List.of("read"))), opSecurity);
        } finally {
            Files.deleteIfExists(out.toPath());
        }
    }
}
