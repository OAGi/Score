package org.oagi.score.gateway.http.api.oas_management.repository.jooq;

import org.jooq.DSLContext;
import org.jooq.Result;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockDataProvider;
import org.jooq.tools.jdbc.MockExecuteContext;
import org.jooq.tools.jdbc.MockResult;
import org.jooq.types.ULong;
import org.junit.jupiter.api.Test;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.oas_management.controller.payload.UpdateOasDocRequest;
import org.oagi.score.gateway.http.api.oas_management.model.OasDocId;
import org.oagi.score.gateway.http.api.oas_management.model.OasOAuthFlow;
import org.oagi.score.gateway.http.api.oas_management.model.OasOAuthScope;
import org.oagi.score.gateway.http.api.oas_management.model.OasSecurityScheme;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.OasDocRecord;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.OasOauthFlowRecord;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.OasSecuritySchemeRecord;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.*;

/**
 * When an existing Security Scheme is updated via {@link JooqOasDocCommandRepository#updateOasDoc},
 * stored operation-level security requirement scopes ({@code oas_operation_security_scope}) referencing that
 * scheme must be cleaned up within the same transaction:
 * <ul>
 *   <li>{@code oauth2}: delete scopes not declared in any flow of the updated scheme (or all scopes if none declared).</li>
 *   <li>Non-{@code oauth2} / non-{@code openIdConnect} (e.g. {@code apiKey}, {@code http}): delete all scopes.</li>
 *   <li>{@code openIdConnect}: keep existing scopes.</li>
 *   <li>Newly inserted schemes: no scope cleanup needed.</li>
 * </ul>
 */
class OasDocSecuritySchemeScopeCleanupTest {

    private static final ULong DOC_ID = ULong.valueOf(7L);
    private static final ULong SCHEME_ID = ULong.valueOf(101L);
    private static final ULong FLOW_ID = ULong.valueOf(201L);

    private final ScoreUser requester = new ScoreUser(new UserId(BigInteger.valueOf(42)), "tester", "Tester",
            "tester@example.com", true, List.of(ScoreRole.DEVELOPER));

    private record RecordedQuery(String sql, List<Object> bindings) {
    }

    private static final class RecordingProvider implements MockDataProvider {
        final List<RecordedQuery> queries = new ArrayList<>();
        private final boolean existingScheme;

        RecordingProvider(boolean existingScheme) {
            this.existingScheme = existingScheme;
        }

        @Override
        public MockResult[] execute(MockExecuteContext ctx) {
            String s = ctx.sql().toLowerCase(Locale.ROOT);
            List<Object> bindings = ctx.bindings() == null ? List.of() : Arrays.asList(ctx.bindings());
            queries.add(new RecordedQuery(s, bindings));

            DSLContext create = DSL.using(SQLDialect.MYSQL);

            if (s.startsWith("select") && s.contains("from `oas_doc`")) {
                Result<OasDocRecord> result = create.newResult(OAS_DOC);
                OasDocRecord doc = create.newRecord(OAS_DOC);
                doc.setOasDocId(DOC_ID);
                doc.setTitle("Test API");
                doc.setOpenApiVersion("3.1");
                doc.setVersion("1.0");
                result.add(doc);
                return new MockResult[] { new MockResult(1, result) };
            }

            if (s.startsWith("select") && s.contains("from `oas_security_scheme`") && s.contains("`guid`")) {
                Result<OasSecuritySchemeRecord> result = create.newResult(OAS_SECURITY_SCHEME);
                if (existingScheme) {
                    OasSecuritySchemeRecord rec = create.newRecord(OAS_SECURITY_SCHEME);
                    rec.setOasSecuritySchemeId(SCHEME_ID);
                    rec.setGuid("existing-guid");
                    rec.setOasDocId(DOC_ID);
                    rec.setSchemeName("OAuth2");
                    rec.setType("oauth2");
                    result.add(rec);
                }
                return new MockResult[] { new MockResult(result.size(), result) };
            }

            if (s.startsWith("select") && s.contains("from `oas_security_scheme`")) {
                return new MockResult[] { new MockResult(0,
                        create.newResult(OAS_SECURITY_SCHEME.SCHEME_NAME, OAS_SECURITY_SCHEME.OAS_SECURITY_SCHEME_ID)) };
            }

            if (s.startsWith("select") && s.contains("from `oas_oauth_flow`")) {
                return new MockResult[] { new MockResult(0, create.newResult(OAS_OAUTH_FLOW)) };
            }

            if (s.startsWith("select") && s.contains("from `oas_oauth_scope`")) {
                return new MockResult[] { new MockResult(0, create.newResult(OAS_OAUTH_SCOPE)) };
            }

            if (s.startsWith("select") && s.contains("from `oas_doc_security`")) {
                return new MockResult[] { new MockResult(0, create.newResult(
                        OAS_DOC_SECURITY.OAS_DOC_SECURITY_ID,
                        OAS_DOC_SECURITY.REQUIREMENT_GROUP,
                        OAS_DOC_SECURITY.OAS_SECURITY_SCHEME_ID)) };
            }

            if (s.startsWith("insert into `oas_security_scheme`")) {
                Result<OasSecuritySchemeRecord> result = create.newResult(OAS_SECURITY_SCHEME);
                OasSecuritySchemeRecord rec = create.newRecord(OAS_SECURITY_SCHEME);
                rec.setOasSecuritySchemeId(ULong.valueOf(999L));
                result.add(rec);
                return new MockResult[] { new MockResult(1, result) };
            }

            if (s.startsWith("insert into `oas_oauth_flow`")) {
                Result<OasOauthFlowRecord> result = create.newResult(OAS_OAUTH_FLOW);
                OasOauthFlowRecord rec = create.newRecord(OAS_OAUTH_FLOW);
                rec.setOasOauthFlowId(FLOW_ID);
                result.add(rec);
                return new MockResult[] { new MockResult(1, result) };
            }

            return new MockResult[] { new MockResult(0, null) };
        }

        List<RecordedQuery> opScopeDeletes() {
            return queries.stream()
                    .filter(q -> q.sql().startsWith("delete from `oas_operation_security_scope`"))
                    .toList();
        }
    }

    private UpdateOasDocRequest updateRequest(OasSecurityScheme scheme) {
        UpdateOasDocRequest request = new UpdateOasDocRequest(requester);
        request.setOasDocId(new OasDocId(DOC_ID.toBigInteger()));
        request.setTitle("Test API");
        request.setOpenAPIVersion("3.1");
        request.setVersion("1.0");
        request.setSecuritySchemes(List.of(scheme));
        request.setSecurityRequirements(List.of());
        return request;
    }

    private static OasOAuthFlow flow(String flowType, String... scopeNames) {
        OasOAuthFlow flow = new OasOAuthFlow();
        flow.setFlowType(flowType);
        flow.setAuthorizationUrl("https://example.com/auth");
        flow.setTokenUrl("https://example.com/token");
        List<OasOAuthScope> scopes = new ArrayList<>();
        for (String name : scopeNames) {
            OasOAuthScope s = new OasOAuthScope();
            s.setScopeName(name);
            s.setDescription(name);
            scopes.add(s);
        }
        flow.setScopes(scopes);
        return flow;
    }

    @Test
    void oauth2Update_prunesUndeclaredOperationScopesAcrossFlows() {
        RecordingProvider provider = new RecordingProvider(true);
        JooqOasDocCommandRepository repo = new JooqOasDocCommandRepository(
                DSL.using(new MockConnection(provider), SQLDialect.MYSQL), requester, null);

        OasSecurityScheme updated = new OasSecurityScheme();
        updated.setOasSecuritySchemeId(SCHEME_ID.toBigInteger());
        updated.setSchemeName("OAuth2");
        updated.setType("oauth2");
        updated.setFlows(List.of(
                flow("authorizationCode", "read"),
                flow("clientCredentials", "admin")));

        repo.updateOasDoc(updateRequest(updated));

        List<RecordedQuery> deletes = provider.opScopeDeletes();
        assertEquals(1, deletes.size(), "should issue one DELETE against oas_operation_security_scope");
        RecordedQuery delete = deletes.get(0);
        assertTrue(delete.sql().contains("`oas_operation_security`.`oas_security_scheme_id` = ?"),
                "DELETE must target the updated scheme: " + delete.sql());
        assertTrue(delete.sql().contains("`oas_operation_security_scope`.`scope_name` not in"),
                "oauth2 with declared scopes must delete only undeclared scopes: " + delete.sql());
        List<String> bindingStrings = delete.bindings().stream().map(String::valueOf).toList();
        assertTrue(bindingStrings.contains(SCHEME_ID.toString()));
        assertTrue(bindingStrings.contains("read"));
        assertTrue(bindingStrings.contains("admin"));
    }

    @Test
    void oauth2UpdateWithNoDeclaredScopes_deletesAllOperationScopesForScheme() {
        RecordingProvider provider = new RecordingProvider(true);
        JooqOasDocCommandRepository repo = new JooqOasDocCommandRepository(
                DSL.using(new MockConnection(provider), SQLDialect.MYSQL), requester, null);

        OasSecurityScheme updated = new OasSecurityScheme();
        updated.setOasSecuritySchemeId(SCHEME_ID.toBigInteger());
        updated.setSchemeName("OAuth2");
        updated.setType("oauth2");
        updated.setFlows(List.of(flow("authorizationCode")));

        repo.updateOasDoc(updateRequest(updated));

        List<RecordedQuery> deletes = provider.opScopeDeletes();
        assertEquals(1, deletes.size());
        RecordedQuery delete = deletes.get(0);
        assertFalse(delete.sql().contains("not in"),
                "oauth2 with no declared scopes must delete all stored operation scopes: " + delete.sql());
        assertEquals(List.of(SCHEME_ID.toString()), delete.bindings().stream().map(String::valueOf).toList());
    }

    @Test
    void typeChangeToApiKeyOrHttp_deletesAllOperationScopesForScheme() {
        for (String targetType : List.of("apiKey", "http")) {
            RecordingProvider provider = new RecordingProvider(true);
            JooqOasDocCommandRepository repo = new JooqOasDocCommandRepository(
                    DSL.using(new MockConnection(provider), SQLDialect.MYSQL), requester, null);

            OasSecurityScheme updated = new OasSecurityScheme();
            updated.setOasSecuritySchemeId(SCHEME_ID.toBigInteger());
            updated.setSchemeName("OAuth2");
            updated.setType(targetType);
            if ("apiKey".equals(targetType)) {
                updated.setApiKeyIn("header");
                updated.setApiKeyName("X-API-Key");
            } else {
                updated.setHttpScheme("bearer");
            }

            repo.updateOasDoc(updateRequest(updated));

            List<RecordedQuery> deletes = provider.opScopeDeletes();
            assertEquals(1, deletes.size(), "type=" + targetType);
            RecordedQuery delete = deletes.get(0);
            assertFalse(delete.sql().contains("not in"),
                    "non-scoped type " + targetType + " must delete all operation scopes: " + delete.sql());
            assertEquals(List.of(SCHEME_ID.toString()), delete.bindings().stream().map(String::valueOf).toList());
        }
    }

    @Test
    void typeChangeToOpenIdConnect_keepsExistingOperationScopes() {
        RecordingProvider provider = new RecordingProvider(true);
        JooqOasDocCommandRepository repo = new JooqOasDocCommandRepository(
                DSL.using(new MockConnection(provider), SQLDialect.MYSQL), requester, null);

        OasSecurityScheme updated = new OasSecurityScheme();
        updated.setOasSecuritySchemeId(SCHEME_ID.toBigInteger());
        updated.setSchemeName("OAuth2");
        updated.setType("openIdConnect");
        updated.setOpenIdConnectUrl("https://example.com/.well-known/openid-configuration");

        repo.updateOasDoc(updateRequest(updated));

        assertTrue(provider.opScopeDeletes().isEmpty(),
                "openIdConnect allows arbitrary scopes and must not delete stored operation scopes");
    }

    @Test
    void newSchemeInsert_doesNotIssueOperationScopeCleanup() {
        RecordingProvider provider = new RecordingProvider(false);
        JooqOasDocCommandRepository repo = new JooqOasDocCommandRepository(
                DSL.using(new MockConnection(provider), SQLDialect.MYSQL), requester, null);

        OasSecurityScheme brandNew = new OasSecurityScheme();
        brandNew.setSchemeName("FreshOAuth");
        brandNew.setType("oauth2");
        brandNew.setFlows(List.of(flow("authorizationCode", "read")));

        repo.updateOasDoc(updateRequest(brandNew));

        assertTrue(provider.opScopeDeletes().isEmpty(),
                "a newly inserted scheme has no existing operation security rows to clean up");
    }
}
