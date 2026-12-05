package org.oagi.score.gateway.http.api.tenant_management.service;

import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentWordDictionary;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId;
import org.oagi.score.gateway.http.api.tenant_management.controller.payload.TenantListRequest;
import org.oagi.score.gateway.http.api.tenant_management.model.Tenant;
import org.oagi.score.gateway.http.api.tenant_management.model.TenantId;
import org.oagi.score.gateway.http.api.tenant_management.model.TenantInfo;
import org.oagi.score.gateway.http.common.filter.SpellingCorrectingSearch;
import org.oagi.score.gateway.http.common.model.PageResponse;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.model.SpellingCorrectedResult;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TenantQueryService {

    private final SpellingCorrectingSearch spellingCorrectingSearch = new SpellingCorrectingSearch();

    @Autowired
    private ComponentWordDictionary componentWordDictionary;

    @Autowired
    private RepositoryFactory repositoryFactory;

    public PageResponse<Tenant> getAllTenantRoles(
            ScoreUser requester, TenantListRequest tenantRequest) {
        var query = repositoryFactory.tenantQueryRepository(requester);
        return query.getAllTenantsRole(tenantRequest);
    }

    /**
     * Like {@link #getAllTenantRoles}, but when the name search finds nothing, the list is searched again with its
     * spelling corrected, see {@link SpellingCorrectingSearch}.
     */
    public SpellingCorrectedResult<Tenant> getAllTenantRolesCorrectingSpelling(
            ScoreUser requester, TenantListRequest tenantRequest) {

        return spellingCorrectingSearch.search(
                tenantsOf(requester, tenantRequest), tenantRequest.getName(),
                term -> {
                    tenantRequest.setName(term);
                    return tenantsOf(requester, tenantRequest);
                },
                () -> repositoryFactory.tenantQueryRepository(requester).getDistinctTenantNameList(),
                () -> componentWordDictionary.get(requester));
    }

    private ResultAndCount<Tenant> tenantsOf(ScoreUser requester, TenantListRequest tenantRequest) {
        PageResponse<Tenant> page = getAllTenantRoles(requester, tenantRequest);
        return new ResultAndCount<>(page.getList(), page.getLength());
    }

    public TenantInfo getTenantById(
            ScoreUser requester, TenantId tenantId) {
        var query = repositoryFactory.tenantQueryRepository(requester);
        return query.getTenantById(tenantId);
    }

    public List<TenantId> getUserTenantsRoleByUser(ScoreUser requester) {
        return getUserTenantsRoleByUserId(requester, requester.userId());
    }

    public List<TenantId> getUserTenantsRoleByUserId(
            ScoreUser requester, UserId userId) {
        var query = repositoryFactory.tenantQueryRepository(requester);
        return query.getUserTenantsRoleByUserId(userId);
    }

    public List<String> getTenantNameByBusinessCtxId(
            ScoreUser requester, BusinessContextId businessCtxId) {
        var query = repositoryFactory.tenantQueryRepository(requester);
        return query.getTenantNameByBusinessCtxId(businessCtxId);
    }

}
