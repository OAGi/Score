package org.oagi.score.gateway.http.api.release_management.service;

import org.oagi.score.gateway.http.common.model.SpellingCorrectedResult;
import org.oagi.score.gateway.http.common.filter.SpellingCorrectingSearch;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentWordDictionary;
import org.oagi.score.gateway.http.common.util.TempFiles;
import org.apache.commons.io.FileUtils;
import org.jooq.DSLContext;
import org.oagi.score.gateway.http.api.cc_management.model.CcDocument;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.export.ExportContext;
import org.oagi.score.gateway.http.api.export.impl.ExportSchemaModuleVisitor;
import org.oagi.score.gateway.http.api.export.impl.JSONExportSchemaModuleVisitor;
import org.oagi.score.gateway.http.api.export.impl.StandaloneExportContextBuilder;
import org.oagi.score.gateway.http.api.export.impl.XMLExportSchemaModuleVisitor;
import org.oagi.score.gateway.http.api.export.model.JsonSchemaNamingStrategy;
import org.oagi.score.gateway.http.api.export.model.SchemaNamingStrategy;
import org.oagi.score.gateway.http.api.export.model.SchemaModule;
import org.oagi.score.gateway.http.api.export.model.XmlSchemaNamingStrategy;
import org.oagi.score.gateway.http.api.library_management.model.LibraryDetailsRecord;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.library_management.repository.LibraryQueryRepository;
import org.oagi.score.gateway.http.api.release_management.controller.payload.GenerateMigrationScriptResponse;
import org.oagi.score.gateway.http.api.release_management.model.*;
import org.oagi.score.gateway.http.api.release_management.repository.ReleaseQueryRepository;
import org.oagi.score.gateway.http.api.release_management.repository.criteria.ReleaseListFilterCriteria;
import org.oagi.score.gateway.http.common.model.AccessControl;
import org.oagi.score.gateway.http.common.model.ExportStandaloneSchemaResponse;
import org.oagi.score.gateway.http.common.model.NotFoundException;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.util.Zip;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static org.oagi.score.gateway.http.common.model.ScoreRole.DEVELOPER;

/**
 * Service class for querying release-related data.
 */
@Service
@Transactional(readOnly = true)
public class ReleaseQueryService {

    private final SpellingCorrectingSearch spellingCorrectingSearch = new SpellingCorrectingSearch();

    @Autowired
    private ComponentWordDictionary componentWordDictionary;

    private final Logger logger = LoggerFactory.getLogger(getClass());

    @Autowired
    private RepositoryFactory repositoryFactory;

    private ReleaseQueryRepository query(ScoreUser requester) {
        return repositoryFactory.releaseQueryRepository(requester);
    }

    private LibraryQueryRepository libraryQuery(ScoreUser requester) {
        return repositoryFactory.libraryQueryRepository(requester);
    }

    @Autowired
    private DSLContext dslContext;

    @Autowired
    private ResourceLoader resourceLoader;

    public List<ReleaseSummaryRecord> getReleaseSummaryList(
            ScoreUser requester, LibraryId libraryId, Collection<ReleaseState> releaseStateSet) {
        boolean isReadOnly = libraryQuery(requester).isReadOnly(libraryId);
        List<ReleaseSummaryRecord> releases = query(requester).getReleaseSummaryList(libraryId, releaseStateSet);

        ReleaseSummaryRecord workingRelease = releases.stream()
                .filter(ReleaseSummaryRecord::isWorkingRelease)
                .findAny()
                .orElse(null);
        if (workingRelease != null) {
            releases.remove(workingRelease);

            if (!isReadOnly) {
                if (requester.hasRole(DEVELOPER)) {
                    releases.add(0, workingRelease);
                } else {
                    releases.add(workingRelease);
                }
            }
        }

        return releases;
    }

    public ReleaseSummaryRecord getWorkingReleaseSummary(ScoreUser requester, LibraryId libraryId) {
        return query(requester).getReleaseSummary(libraryId, "Working");
    }

    /**
     * Retrieves a paginated list of releases based on filter criteria.
     *
     * @param requester      The user making the request.
     * @param filterCriteria The criteria to filter the releases.
     * @param pageRequest    The pagination information.
     * @return A {@link ResultAndCount} object containing the list of releases and the total count.
     */
    public ResultAndCount<ReleaseListEntryRecord> getReleaseList(ScoreUser requester,
                                                                 ReleaseListFilterCriteria filterCriteria,
                                                                 PageRequest pageRequest) {
        return query(requester).getReleaseList(filterCriteria, pageRequest);
    }

    /**
     * Like {@link #getReleaseList}, but when the release number search finds nothing, the list is searched again with its
     * spelling corrected, see {@link SpellingCorrectingSearch}.
     */
    public SpellingCorrectedResult<ReleaseListEntryRecord> getReleaseListCorrectingSpelling(
            ScoreUser requester, ReleaseListFilterCriteria filterCriteria, PageRequest pageRequest) {

        return spellingCorrectingSearch.search(
                getReleaseList(requester, filterCriteria, pageRequest), filterCriteria.releaseNum(),
                term -> getReleaseList(requester, filterCriteria.withReleaseNum(term), pageRequest),
                () -> query(requester).getDistinctReleaseNumList(),
                () -> componentWordDictionary.get(requester));
    }

    /**
     * Retrieves the details of a specific release by its ID.
     *
     * @param requester The user making the request.
     * @param releaseId The ID of the release to fetch details for.
     * @return The {@link ReleaseDetailsRecord} containing the release details.
     */
    public ReleaseDetailsRecord getReleaseDetails(ScoreUser requester, ReleaseId releaseId) {
        ReleaseDetailsRecord details = query(requester).getReleaseDetails(releaseId);
        if (details != null && details.state() != null && details.state().inProgress()) {
            // whether the work for it is going on, or it was left so: only a release in the middle of its work is asked
            details = details.withBusy(repositoryFactory.releaseProgressRepository().isBusy(releaseId));
        }
        return details;
    }

    /**
     * Checks whether {@code targetReleaseId} occurs after {@code sourceReleaseId}
     * in the release chain. Release IDs are database identifiers and do not define
     * release ordering, so this follows each release's {@code next} link instead.
     */
    public boolean isLaterRelease(ScoreUser requester,
                                  ReleaseId sourceReleaseId,
                                  ReleaseId targetReleaseId) {
        if (sourceReleaseId == null || targetReleaseId == null) {
            throw new IllegalArgumentException("Source and target releases are required.");
        }
        if (sourceReleaseId.equals(targetReleaseId)) {
            return false;
        }

        Set<ReleaseId> visited = new HashSet<>();
        ReleaseId currentReleaseId = sourceReleaseId;
        while (visited.add(currentReleaseId)) {
            ReleaseDetailsRecord currentRelease = getReleaseDetails(requester, currentReleaseId);
            if (currentRelease == null || currentRelease.next() == null) {
                return false;
            }

            ReleaseId nextReleaseId = currentRelease.next().releaseId();
            if (nextReleaseId == null) {
                return false;
            }
            if (targetReleaseId.equals(nextReleaseId)) {
                return true;
            }
            currentReleaseId = nextReleaseId;
        }
        return false;
    }

    private ReleaseSummaryRecord requireReleaseSummary(ScoreUser requester, ReleaseId releaseId) {
        ReleaseSummaryRecord release = query(requester).getReleaseSummary(releaseId);
        if (release == null) {
            throw new NotFoundException("The release '" + releaseId + "' does not exist.");
        }
        return release;
    }

    public AssignComponents getAssignComponents(ScoreUser requester, ReleaseId releaseId) {
        requireReleaseSummary(requester, releaseId);
        return query(requester).getAssignComponents(releaseId);
    }

    /**
     * The script has the accounts of the developers in it, so only a developer may ask for it, and only for the release that the page
     * offers it for: the latest release that is published, whether or not a newer one that is not published yet exists.
     */
    @AccessControl(requiredAnyRole = {DEVELOPER})
    public GenerateMigrationScriptResponse generateMigrationScript(ScoreUser requester, ReleaseId releaseId,
                                                                   boolean includeBieViewOrder) throws IOException {
        ReleaseSummaryRecord release = requireReleaseSummary(requester, releaseId);
        boolean latest = latestPublishedRelease(query(requester), release.libraryId())
                .filter(e -> e.releaseId().equals(releaseId)).isPresent();
        if (!latest) {
            throw new IllegalArgumentException("A migration script can only be generated for the latest release that is published.");
        }

        MigrationScriptGenerator generator = new MigrationScriptGenerator(dslContext, resourceLoader,
                BigInteger.valueOf(100000000L), includeBieViewOrder);
        File file = generator.generate(requester, release);

        String fileName = release.releaseNum().replace(".", "_") + ".zip";
        return new GenerateMigrationScriptResponse(fileName, file);
    }

    /**
     * The latest release of a library that is published: the one before the working release, or the first one before it that is
     * published, found by going back through the {@code prev} of each release. A release that is not published yet is not in the way.
     */
    private static Optional<ReleaseSummaryRecord> latestPublishedRelease(ReleaseQueryRepository query, LibraryId libraryId) {
        ReleaseDetailsRecord working = query.getReleaseDetails(libraryId, "Working");
        ReleaseSummaryRecord release = (working != null) ? working.prev() : null;
        Set<ReleaseId> seen = new HashSet<>();
        while (release != null && release.state() != ReleaseState.Published && seen.add(release.releaseId())) {
            ReleaseDetailsRecord details = query.getReleaseDetails(release.releaseId());
            release = (details != null) ? details.prev() : null;
        }
        return (release != null && release.state() == ReleaseState.Published) ? Optional.of(release) : Optional.empty();
    }

    public ExportStandaloneSchemaResponse exportStandaloneSchema(
            ScoreUser requester, Collection<AsccpManifestId> asccpManifestIdList) throws Exception {
        return exportStandaloneSchema(requester, asccpManifestIdList, "XML", null);
    }

    public ExportStandaloneSchemaResponse exportStandaloneSchema(
            ScoreUser requester, Collection<AsccpManifestId> asccpManifestIdList,
            String expressionOption, String expressionVersion) throws Exception {
        if (asccpManifestIdList == null || asccpManifestIdList.isEmpty()) {
            throw new IllegalArgumentException();
        }

        String normalizedExpressionOption = normalizeExpressionOption(expressionOption);
        validateExpressionVersion(normalizedExpressionOption, expressionVersion);

        File baseDir = TempFiles.newDirectory();

        try {
            List<File> files = Collections.synchronizedList(new ArrayList<>());

            Map<AsccpManifestId, ReleaseId> releaseIdMap = getReleaseIdMapByAsccpManifestIdList(requester, asccpManifestIdList);
            CcDocument ccDocument = repositoryFactory.ccDocumentFactory().create(requester, releaseIdMap.values());
            Map<String, Integer> pathCounter = new ConcurrentHashMap<>();
            List<Exception> exceptions = Collections.synchronizedList(new ArrayList<>());
            asccpManifestIdList.parallelStream().forEach(asccpManifestId -> {
                try {
                    SchemaNamingStrategy namingStrategy = newSchemaNamingStrategy(normalizedExpressionOption);
                    ExportSchemaModuleVisitor visitor = newSchemaModuleVisitor(ccDocument, normalizedExpressionOption);
                    visitor.setBaseDirectory(baseDir);

                    StandaloneExportContextBuilder builder =
                            new StandaloneExportContextBuilder(ccDocument, pathCounter, namingStrategy);
                    ExportContext exportContext = builder.build(asccpManifestId);

                    for (SchemaModule schemaModule : exportContext.getSchemaModules()) {
                        schemaModule.visit(visitor);
                        File file = schemaModule.getModuleFile();
                        if (file != null) {
                            files.add(file);
                        }
                    }
                } catch (Exception e) {
                    logger.warn("Unexpected error occurs while it generates a stand-alone schema for 'asccp_manifest_id' [" + asccpManifestId + "]", e);
                    exceptions.add(e);
                }
            });

            if (!exceptions.isEmpty()) {
                throw new IllegalStateException(exceptions.stream().map(e -> e.getMessage()).collect(Collectors.joining("\n")));
            }

            if (files.size() == 1) {
                File srcFile = files.get(0);
                File destFile = TempFiles.newFile(srcFile.getName());
                if (!srcFile.renameTo(destFile)) {
                    FileUtils.copyFile(srcFile, destFile);
                }
                String filename = srcFile.getName();
                return new ExportStandaloneSchemaResponse(filename, destFile);
            } else {
                return new ExportStandaloneSchemaResponse(UUID.randomUUID() + ".zip",
                        Zip.compressionHierarchy(baseDir, files));
            }
        } finally {
            FileUtils.deleteDirectory(baseDir);
        }
    }

    public Map<AsccpManifestId, ReleaseId> getReleaseIdMapByAsccpManifestIdList(
            ScoreUser requester, Collection<AsccpManifestId> asccpManifestIdList) {
        return query(requester).getReleaseIdMapByAsccpManifestIdList(asccpManifestIdList);
    }

    private String normalizeExpressionOption(String expressionOption) {
        if (!org.springframework.util.StringUtils.hasLength(expressionOption)) {
            return "XML";
        }
        String normalized = expressionOption.trim().toUpperCase();
        if ("XML".equals(normalized) || "JSON".equals(normalized)) {
            return normalized;
        }
        throw new IllegalArgumentException("Unsupported expression option: " + expressionOption);
    }

    private ExportSchemaModuleVisitor newSchemaModuleVisitor(CcDocument ccDocument, String expressionOption) {
        if ("JSON".equals(expressionOption)) {
            return new JSONExportSchemaModuleVisitor(ccDocument, new JsonSchemaNamingStrategy());
        }
        return new XMLExportSchemaModuleVisitor(ccDocument, new XmlSchemaNamingStrategy());
    }

    private SchemaNamingStrategy newSchemaNamingStrategy(String expressionOption) {
        if ("JSON".equals(expressionOption)) {
            return new JsonSchemaNamingStrategy();
        }
        return new XmlSchemaNamingStrategy();
    }

    private void validateExpressionVersion(String expressionOption, String expressionVersion) {
        if (!"JSON".equals(expressionOption)) {
            return;
        }
        if (!org.springframework.util.StringUtils.hasLength(expressionVersion)) {
            return;
        }
        String normalizedVersion = expressionVersion.trim().toUpperCase();
        if (!"2020-12".equals(normalizedVersion) && !"202012".equals(normalizedVersion)) {
            throw new IllegalArgumentException("Unsupported JSON expression version: " + expressionVersion);
        }
    }

    private String standaloneSchemaFilenameBase(
            CcDocument ccDocument, Map<String, Integer> pathCounter, AsccpManifestId asccpManifestId) {
        var asccp = ccDocument.getAsccp(asccpManifestId);
        AccSummaryRecord roleOfAcc = ccDocument.getAcc(asccp.roleOfAccManifestId());

        String term;
        if (asccp.propertyTerm().equals(roleOfAcc.objectClassTerm())) {
            term = asccp.propertyTerm();
        } else {
            term = asccp.propertyTerm() + roleOfAcc.objectClassTerm();
        }
        String path = term.replaceAll(" ", "").replace("Identifier", "ID");
        synchronized (pathCounter) {
            int count = pathCounter.getOrDefault(path, 0);
            if (count > 0) {
                path = path + "_" + count;
            }
            pathCounter.put(path, count + 1);
        }
        return path;
    }

    public String generatePlantUmlText(
            ScoreUser requester, ReleaseId releaseId, String releaseLinkTemplate, String libraryLinkTemplate) {

        StringBuilder sb = new StringBuilder();
        sb.append("@startuml\n");
        sb.append("!pragma layout smetana\n");
        sb.append("skinparam svgLinkTarget _blank\n");
        sb.append("set namespaceSeparator none\n");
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

        var query = query(requester);
        ReleaseSummaryRecord release = query.getReleaseSummary(releaseId);
        List<ReleaseSummaryRecord> dependentList = query.getDependentReleaseSummaryList(releaseId);

        sb.append(
                toClassDiagram(requester, release, styleName, releaseLinkTemplate, libraryLinkTemplate)
        ).append("\n");

        for (ReleaseSummaryRecord dependent : dependentList) {
            sb.append(
                    toClassDiagram(requester, dependent, styleName, releaseLinkTemplate, libraryLinkTemplate)
            ).append("\n");

            sb.append("\"Release " + release.releaseNum() + "\" o-- \"Release " + dependent.releaseNum() + "\"\n");
        }

        sb.append("\n");
        sb.append("hide circle\n");
        sb.append("hide empty members\n");
        sb.append("hide <<").append(styleName).append(">> stereotype\n");
        sb.append("@enduml");

        return sb.toString();
    }

    private String toClassDiagram(ScoreUser requester,
                                  ReleaseSummaryRecord release,
                                  String styleName,
                                  String releaseLinkTemplate,
                                  String libraryLinkTemplate) {

        var libraryQuery = repositoryFactory.libraryQueryRepository(requester);
        LibraryDetailsRecord library = libraryQuery.getLibraryDetails(release.libraryId());

        StringBuilder sb = new StringBuilder();

        sb.append("class \"Release " + release.releaseNum() + "\" ")
                .append("<<").append(styleName).append(">> [[")
                .append(releaseLinkTemplate.replaceAll("\\{releaseId\\}", release.releaseId().toString()))
                .append("]] {\n");

        sb.append("\t +library: \"" + library.name() + "\" [[[")
                .append(libraryLinkTemplate.replaceAll("\\{libraryId\\}", library.libraryId().toString()))
                .append("]]]\n");

        sb.append("}").append("\n");

        return sb.toString();
    }
}
