package org.oagi.score.gateway.http.api.bie_management.service;

import org.oagi.score.gateway.http.api.bie_management.model.BieListEntryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.*;
import org.oagi.score.gateway.http.api.bie_management.model.expression.BieGenerateExpressionResult;
import org.oagi.score.gateway.http.api.bie_management.model.expression.GenerateExpressionOption;
import org.oagi.score.gateway.http.api.bie_management.repository.BiePackageQueryRepository;
import org.oagi.score.gateway.http.api.bie_management.repository.criteria.BieListInBiePackageFilterCriteria;
import org.oagi.score.gateway.http.api.bie_management.repository.criteria.BiePackageListFilterCriteria;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentWordDictionary;
import org.oagi.score.gateway.http.common.filter.SpellingCorrectingSearch;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.model.SpellingCorrectedResult;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.util.TempFiles;
import org.oagi.score.gateway.http.common.util.Zip;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.oagi.score.gateway.http.common.util.StringUtils.hasLength;

@Service
@Transactional(readOnly = true)
public class BiePackageQueryService {

    private final SpellingCorrectingSearch spellingCorrectingSearch = new SpellingCorrectingSearch();

    @Autowired
    private ComponentWordDictionary componentWordDictionary;

    @Autowired
    private RepositoryFactory repositoryFactory;

    @Autowired
    private BieGenerateService bieGenerateService;
    @Autowired
    private BiePackageManifestService biePackageManifestService;

    private BiePackageQueryRepository query(ScoreUser requester) {
        return repositoryFactory.biePackageQueryRepository(requester);
    }

    public BiePackageSummaryRecord getBiePackageSummary(ScoreUser requester, BiePackageId biePackageId) {

        return query(requester).getBiePackageSummary(biePackageId);
    }

    public List<BiePackageSummaryRecord> getBiePackageSummaryList(
            ScoreUser requester, Collection<BiePackageId> biePackageIdList) {

        return query(requester).getBiePackageSummaryList(biePackageIdList);
    }

    public ResultAndCount<BiePackageListEntryRecord> getBiePackageList(
            ScoreUser requester, BiePackageListFilterCriteria filterCriteria, PageRequest pageRequest) {

        return query(requester).getBiePackageList(filterCriteria, pageRequest);
    }

    /**
     * Like {@link #getBiePackageList}, but when the name search finds nothing, the list is searched again with its
     * spelling corrected, see {@link SpellingCorrectingSearch}.
     */
    public SpellingCorrectedResult<BiePackageListEntryRecord> getBiePackageListCorrectingSpelling(
            ScoreUser requester, BiePackageListFilterCriteria filterCriteria, PageRequest pageRequest) {

        return spellingCorrectingSearch.search(
                getBiePackageList(requester, filterCriteria, pageRequest), filterCriteria.name(),
                term -> getBiePackageList(requester, filterCriteria.withName(term), pageRequest),
                () -> query(requester).getDistinctBiePackageNameList(),
                () -> componentWordDictionary.get(requester));
    }

    public BiePackageDetailsRecord getBiePackageDetails(ScoreUser requester, BiePackageId biePackageId) {

        return query(requester).getBiePackageDetails(biePackageId);
    }

    public BieGenerateExpressionResult generate(
            ScoreUser requester, BiePackageId biePackageId,
            Collection<TopLevelAsbiepId> topLevelAsbiepIdList, GenerateExpressionOption option,
            String pathDelimiter, String manifestVersion) throws IOException {

        var query = query(requester);
        BiePackageSummaryRecord biePackage = query.getBiePackageSummary(biePackageId);
        List<TopLevelAsbiepId> topLevelAsbiepIdListInBiePackage = query.getTopLevelAsbiepIdListInBiePackage(biePackageId);

        if (topLevelAsbiepIdList.isEmpty()) {
            topLevelAsbiepIdList = topLevelAsbiepIdListInBiePackage;
        } else {
            for (TopLevelAsbiepId topLevelAsbiepId : topLevelAsbiepIdList) {
                if (!topLevelAsbiepIdListInBiePackage.contains(topLevelAsbiepId)) {
                    throw new IllegalArgumentException("Invalid request for generating a BIE that is not included in the BIE Package.");
                }
            }
        }

        var topLevelAsbiepQuery = repositoryFactory.topLevelAsbiepQueryRepository(requester);
        List<TopLevelAsbiepSummaryRecord> topLevelAsbiepList =
                topLevelAsbiepIdList.stream().map(e -> topLevelAsbiepQuery.getTopLevelAsbiepSummary(e))
                        .collect(Collectors.toList());

        if (option == null) {
            option = new GenerateExpressionOption();
        }
        if (!hasLength(option.getExpressionOption())) {
            option.setExpressionOption("XML");
        }
        // BIE package export always generates each schema file with split reused-schema references.
        option.setPackageOption("EACH");
        option.setSeparateFileReferencesForReusedSchemas(true);
        // #1711: Package export filenames always use package pattern metadata.
        option.setIncludeBusinessContextInFilename(true);
        option.setIncludeVersionInFilename(true);
        // Filenames come only from the configured BIE Package Schema filename expression:
        // a requested filename or Business Context selection must not override it.
        option.setFilenames(Collections.emptyMap());
        option.setBizCtxIds(Collections.emptyMap());
        option.setBiePackage(biePackage);

        BieGenerateService.EachSchemaResult generated =
                bieGenerateService.generateSchemaForEach(requester, topLevelAsbiepList, option);
        Map<TopLevelAsbiepId, File> result = generated.files();
        Map<TopLevelAsbiepId, String> generatedFilesByTopLevelAsbiepId = result.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().getName()));
        BiePackageManifestResponse biePackageManifestResponse =
                biePackageManifestService.getBiePackageManifest(
                        requester, biePackageId, pathDelimiter, generatedFilesByTopLevelAsbiepId, manifestVersion);

        return makeGenerateBiePackageResponse(biePackage, generated, biePackageManifestResponse);
    }

    public File writeBiePackageManifestResponseToTempFile(BiePackageManifestResponse response) throws IOException {
        ObjectMapper objectMapper = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

        // Create temp file
        File tempFile = TempFiles.newFile("manifest.json");

        // Write JSON to file using BufferedOutputStream for efficiency
        try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(tempFile))) {
            objectMapper.writeValue(bos, response);
            bos.flush(); // ensure all data is written
        }

        return tempFile;
    }

    private BieGenerateExpressionResult makeGenerateBiePackageResponse(
            BiePackageSummaryRecord biePackage, BieGenerateService.EachSchemaResult generated, BiePackageManifestResponse biePackageManifestResponse) throws IOException {

        File manifestFile = writeBiePackageManifestResponseToTempFile(biePackageManifestResponse);
        List<File> files = generated.allFiles();
        files.add(manifestFile);

        String filename = zipBaseName(System.currentTimeMillis(),
                biePackage.name(), biePackage.versionName(), biePackage.versionId());

        File file = Zip.compression(files, filename);
        files.forEach(TempFiles::deleteQuietly);

        String contentType = "application/zip";
        return new BieGenerateExpressionResult(file.getName(), contentType, file);
    }

    /** The longest file name that file systems allow, in bytes. */
    private static final int MAX_FILE_NAME_BYTES = 255;

    private static final String ZIP_EXTENSION = ".zip";

    /**
     * Joins the parts of the package and the timestamp. The parts share what is left of the 255 bytes of a file name
     * after the timestamp, the separators and the extension: a part shorter than its share keeps its whole text, and
     * the bytes it leaves go to the longer ones, which are cut between two characters.
     */
    static String zipBaseName(long timestamp, String... parts) {
        String time = Long.toString(timestamp);
        int budget = MAX_FILE_NAME_BYTES - ZIP_EXTENSION.length() - time.length() - parts.length;

        String[] names = Arrays.stream(parts)
                .map(e -> e.replaceAll("\\s+", ""))                      // remove whitespace
                .map(e -> e.replaceAll("[\\\\/:*?\"<>|]", ""))           // remove invalid filename char
                .toArray(String[]::new);

        Integer[] shortestFirst = new Integer[names.length];
        Arrays.setAll(shortestFirst, i -> i);
        Arrays.sort(shortestFirst, Comparator.comparingInt(i -> utf8Length(names[i])));

        String[] cut = new String[names.length];
        for (int rank = 0; rank < shortestFirst.length; rank++) {
            int i = shortestFirst[rank];
            cut[i] = truncate(names[i], budget / (shortestFirst.length - rank));
            budget -= utf8Length(cut[i]);
        }
        return Stream.concat(Arrays.stream(cut), Stream.of(time)).collect(Collectors.joining("-"));
    }

    private static int utf8Length(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    /** Cuts a text at a number of UTF-8 bytes, between two characters. */
    private static String truncate(String text, int maxBytes) {
        int bytes = 0;
        for (int index = 0; index < text.length(); ) {
            int codePoint = text.codePointAt(index);
            bytes += Character.toString(codePoint).getBytes(StandardCharsets.UTF_8).length;
            if (bytes > maxBytes) {
                return text.substring(0, index);
            }
            index += Character.charCount(codePoint);
        }
        return text;
    }

    public ResultAndCount<BieListEntryRecord> getBieListInBiePackage(
            ScoreUser requester, BieListInBiePackageFilterCriteria filterCriteria, PageRequest pageRequest) {

        var biePackageQuery = repositoryFactory.biePackageQueryRepository(requester);
        return biePackageQuery.getBieListInBiePackage(filterCriteria, pageRequest);
    }

    public boolean exists(ScoreUser requester, BiePackageId biePackageId, TopLevelAsbiepId topLevelAsbiepId) {
        var biePackageQuery = repositoryFactory.biePackageQueryRepository(requester);
        return biePackageQuery.exists(biePackageId, topLevelAsbiepId);
    }
}
