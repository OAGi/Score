package org.oagi.score.gateway.http.api.bie_management.service;

import org.oagi.score.gateway.http.api.abbreviation_management.service.AbbreviationDictionary;
import java.util.stream.Stream;
import org.oagi.score.gateway.http.common.model.SpellingCorrectedResult;
import org.oagi.score.gateway.http.common.filter.SpellingCorrectingSearch;
import org.oagi.score.gateway.http.api.application_management.service.ApplicationConfigurationQueryService;
import org.oagi.score.gateway.http.api.bie_management.model.BieListEntryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListFilterCriteria;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseCountRecord;
import org.oagi.score.gateway.http.api.tenant_management.model.TenantId;
import org.oagi.score.gateway.http.api.tenant_management.service.TenantQueryService;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static org.oagi.score.gateway.http.common.util.Utility.toLowerCamelCase;
import static org.springframework.util.StringUtils.hasLength;

@Service
@Transactional(readOnly = true)
public class BieQueryService {

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Autowired
    private ApplicationConfigurationQueryService configService;

    @Autowired
    private TenantQueryService tenantService;

    private final SpellingCorrectingSearch spellingCorrectingSearch = new SpellingCorrectingSearch();

    public ResultAndCount<BieListEntryRecord> getBieList(
            ScoreUser requester, BieListFilterCriteria filterCriteria, PageRequest pageRequest) {

        var bieQuery = repositoryFactory.bieQueryRepository(requester);
        return bieQuery.getBieList(filterCriteria, pageRequest);
    }

    /**
     * Like {@link #getBieList}, but when the DEN filter finds nothing, the list is searched again with its spelling
     * corrected, see {@link SpellingCorrectingSearch}.
     */
    public SpellingCorrectedResult<BieListEntryRecord> getBieListCorrectingSpelling(
            ScoreUser requester, BieListFilterCriteria filterCriteria, PageRequest pageRequest) {

        return spellingCorrectingSearch.search(
                getBieList(requester, filterCriteria, pageRequest), filterCriteria.den(),
                term -> getBieList(requester, filterCriteria.withDen(term), pageRequest),
                () -> getBieSearchNameList(requester), () -> null,
                filterCriteria.expandTerms()
                        ? repositoryFactory.abbreviationDictionaryOf(requester, filterCriteria.libraryId())
                        : AbbreviationDictionary.EMPTY);
    }

    /**
     * The names whose words a search of BIEs by DEN is corrected with. The DENs of the components are among them,
     * because a word of a component is a real word, even when no BIE has it.
     */
    public List<String> getBieSearchNameList(ScoreUser requester) {
        return Stream.concat(
                repositoryFactory.ccQueryRepository(requester).getDistinctDenList().stream(),
                repositoryFactory.bieQueryRepository(requester).getDistinctDisplayNameList().stream()
        ).toList();
    }

    /** @param criteria what the list of the screen always applies; the tenants of the requester are added here. */
    public List<ReleaseCountRecord> getBieCountList(ScoreUser requester, BieListFilterCriteria.Builder criteria) {
        return countBies(requester, criteria, false);
    }

    /** How many BIEs of each release of the library have a business term assigned. */
    public List<ReleaseCountRecord> getBieWithBusinessTermCountList(ScoreUser requester, LibraryId libraryId) {
        return countBies(requester, BieListFilterCriteria.builder(libraryId, Collections.emptySet()), true);
    }

    private List<ReleaseCountRecord> countBies(
            ScoreUser requester, BieListFilterCriteria.Builder criteria, boolean withBusinessTerm) {

        boolean tenantEnabled = configService.isTenantEnabled(requester);
        Collection<TenantId> userTenantIdList = (tenantEnabled && !requester.isAdministrator()) ?
                tenantService.getUserTenantsRoleByUser(requester) : Collections.emptyList();

        return repositoryFactory.bieQueryRepository(requester).getBieCountList(
                criteria.tenantEnabled(tenantEnabled).userTenantIdList(userTenantIdList).build(), withBusinessTerm);
    }

    public String generatePlantUmlText(ScoreUser requester, TopLevelAsbiepId topLevelAsbiepId, String topLevelAsbiepLinkTemplate) {

        StringBuilder sb = new StringBuilder();
        sb.append("@startuml\n");
        sb.append("!pragma layout smetana\n");
        sb.append("skinparam svgLinkTarget _blank\n");
        String styleName = "link_style";
        sb.append("<style>\n")
                .append("\t").append("classDiagram {\n")
                .append("\t\t").append("class {\n")
                .append("\t\t\t").append("header {\n")
                .append("\t\t\t\t").append(".").append(styleName).append(" {\n")
                .append("\t\t\t\t\t").append("FontColor blue\n")
                .append("\t\t\t\t}\n")
                .append("\t\t\t}\n")
                .append("\t\t}\n")
                .append("\t}\n")
                .append("</style>\n");
        sb.append("\n");

        Map<TopLevelAsbiepId, TopLevelAsbiepSummaryRecord> topLevelAsbiepMap = new HashMap<>();
        Map<TopLevelAsbiepSummaryRecord, Set<TopLevelAsbiepSummaryRecord>> reusesMap = new HashMap<>();
        Map<TopLevelAsbiepSummaryRecord, TopLevelAsbiepSummaryRecord> inheritsMap = new HashMap<>();

        findTopLevelAsbiepRecursively(requester, topLevelAsbiepId, topLevelAsbiepMap, reusesMap, inheritsMap);

        for (TopLevelAsbiepSummaryRecord topLevelAsbiep : topLevelAsbiepMap.values()) {
            sb.append(toClassDiagram(topLevelAsbiep, styleName, topLevelAsbiepLinkTemplate, reusesMap)).append("\n");
        }

        for (Map.Entry<TopLevelAsbiepSummaryRecord, Set<TopLevelAsbiepSummaryRecord>> reuses : reusesMap.entrySet()) {
            for (TopLevelAsbiepSummaryRecord reuse : reuses.getValue()) {
                sb.append(toAlias(reuses.getKey()) + " --> " + toAlias(reuse) + "\n");
            }
        }

        for (Map.Entry<TopLevelAsbiepSummaryRecord, TopLevelAsbiepSummaryRecord> inherits : inheritsMap.entrySet()) {
            sb.append(toAlias(inherits.getValue()) + " <|-- " + toAlias(inherits.getKey()) + "\n");
        }

        sb.append("\n");
        sb.append("hide circle\n");
        sb.append("hide empty members\n");
        sb.append("hide <<").append(styleName).append(">> stereotype\n");
        sb.append("@enduml");

        return sb.toString();
    }

    private void findTopLevelAsbiepRecursively(
            ScoreUser requester,
            TopLevelAsbiepId topLevelAsbiepId,
            Map<TopLevelAsbiepId, TopLevelAsbiepSummaryRecord> topLevelAsbiepMap,
            Map<TopLevelAsbiepSummaryRecord, Set<TopLevelAsbiepSummaryRecord>> reusesMap,
            Map<TopLevelAsbiepSummaryRecord, TopLevelAsbiepSummaryRecord> inheritsMap) {

        if (!topLevelAsbiepMap.containsKey(topLevelAsbiepId)) {
            var topLevelAsbiepQuery = repositoryFactory.topLevelAsbiepQueryRepository(requester);
            TopLevelAsbiepSummaryRecord topLevelAsbiep = topLevelAsbiepQuery.getTopLevelAsbiepSummary(topLevelAsbiepId);

            topLevelAsbiepMap.put(topLevelAsbiepId, topLevelAsbiep);

            List<TopLevelAsbiepSummaryRecord> reusingTopLevelAsbiepList =
                    topLevelAsbiepQuery.getReusingTopLevelAsbiepSummaryList(topLevelAsbiepId);
            for (TopLevelAsbiepSummaryRecord reusingTopLevelAsbiep : reusingTopLevelAsbiepList) {
                if (!reusesMap.containsKey(topLevelAsbiep)) {
                    reusesMap.put(topLevelAsbiep, new HashSet<>());
                }
                reusesMap.get(topLevelAsbiep).add(reusingTopLevelAsbiep);

                findTopLevelAsbiepRecursively(requester, reusingTopLevelAsbiep.topLevelAsbiepId(),
                        topLevelAsbiepMap, reusesMap, inheritsMap);
            }
            List<TopLevelAsbiepSummaryRecord> reusedTopLevelAsbiepList =
                    topLevelAsbiepQuery.getReusedTopLevelAsbiepSummaryList(topLevelAsbiepId);
            for (TopLevelAsbiepSummaryRecord reusedTopLevelAsbiep : reusedTopLevelAsbiepList) {
                if (!reusesMap.containsKey(reusedTopLevelAsbiep)) {
                    reusesMap.put(reusedTopLevelAsbiep, new HashSet<>());
                }
                reusesMap.get(reusedTopLevelAsbiep).add(topLevelAsbiep);

                findTopLevelAsbiepRecursively(requester, reusedTopLevelAsbiep.topLevelAsbiepId(),
                        topLevelAsbiepMap, reusesMap, inheritsMap);
            }
            List<TopLevelAsbiepSummaryRecord> derivedTopLevelAsbiepList =
                    topLevelAsbiepQuery.getDerivedTopLevelAsbiepSummaryList(topLevelAsbiepId);
            for (TopLevelAsbiepSummaryRecord derivedTopLevelAsbiep : derivedTopLevelAsbiepList) {
                if (!inheritsMap.containsKey(derivedTopLevelAsbiep)) {
                    inheritsMap.put(derivedTopLevelAsbiep, topLevelAsbiep);
                }

                findTopLevelAsbiepRecursively(requester, derivedTopLevelAsbiep.topLevelAsbiepId(),
                        topLevelAsbiepMap, reusesMap, inheritsMap);
            }
        }
    }

    private String toName(TopLevelAsbiepSummaryRecord topLevelAsbiep) {
        return hasLength(topLevelAsbiep.displayName()) ?
                topLevelAsbiep.displayName() :
                topLevelAsbiep.propertyTerm();
    }

    // Names are not unique (an inherited BIE usually has the name of its base), so classes are referred to by alias.
    private String toAlias(TopLevelAsbiepSummaryRecord topLevelAsbiep) {
        return "bie" + topLevelAsbiep.topLevelAsbiepId();
    }

    private String toClassDiagram(TopLevelAsbiepSummaryRecord topLevelAsbiep,
                                  String styleName, String topLevelAsbiepLinkTemplate,
                                  Map<TopLevelAsbiepSummaryRecord, Set<TopLevelAsbiepSummaryRecord>> reusesMap) {
        StringBuilder sb = new StringBuilder();

        sb.append("class \"" + toName(topLevelAsbiep) + "\" as " + toAlias(topLevelAsbiep) + " ")
                .append("<<").append(styleName).append(">> [[")
                .append(topLevelAsbiepLinkTemplate.replaceAll("\\{topLevelAsbiepId\\}", topLevelAsbiep.topLevelAsbiepId().toString()))
                .append("]] {\n");

        for (TopLevelAsbiepSummaryRecord reuse : reusesMap.getOrDefault(topLevelAsbiep, Collections.emptySet())) {
            sb.append("\t +" + toLowerCamelCase(reuse.propertyTerm()) + ": \"" + toName(reuse) + "\"\n");
        }

        sb.append("}").append("\n");

        return sb.toString();
    }

}
