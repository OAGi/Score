package org.oagi.score.gateway.http.api.integration_management.github.repository.jooq;

import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSON;
import org.jooq.Record;
import org.jooq.Record2;
import org.jooq.Record3;
import org.jooq.Select;
import org.jooq.SortField;
import org.jooq.Table;
import org.jooq.types.ULong;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.CcType;
import org.oagi.score.gateway.http.api.cc_management.model.ManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.acc.AccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.asccp.AsccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.bccp.BccpManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.DtManifestId;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.model.ComponentOwnerState;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueComponentRecord;
import org.oagi.score.gateway.http.api.library_management.model.LibraryId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueAccManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueAgencyIdListManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueAsccpManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueBccpManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueCodeListManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueDtManifestId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueId;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueLinkRecord;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubIssueMilestoneRecord;
import org.oagi.score.gateway.http.api.integration_management.github.model.GitHubLibraryIssueCriteria;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.Sort;
import org.oagi.score.gateway.http.common.model.SortDirection;
import org.oagi.score.gateway.http.api.integration_management.github.repository.GitHubIssueLinkQueryRepository;
import org.oagi.score.gateway.http.common.model.Id;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.JooqBaseRepository;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.jooq.impl.DSL.*;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.*;
import static org.springframework.util.StringUtils.hasText;

/**
 * jOOQ-based implementation of {@link GitHubIssueLinkQueryRepository} (issue #1533).
 * <p>
 * The per-type public methods each name their own {@code github_issue_<type>_manifest} table and fields
 * and delegate to a small set of private helpers parameterized by those jOOQ fields, so the shared SQL
 * shape stays DRY without any {@code CcType} discriminator or runtime table lookup.
 */
public class JooqGitHubIssueLinkQueryRepository extends JooqBaseRepository
        implements GitHubIssueLinkQueryRepository {

    public JooqGitHubIssueLinkQueryRepository(DSLContext dslContext, ScoreUser requester,
                                              RepositoryFactory repositoryFactory) {
        super(dslContext, requester, repositoryFactory);
    }

    // ----- Linked issues of a library -----

    /** The title under which the issues without a milestone are read. */
    private static final String NO_MILESTONE = "No milestone";

    /** The link table of one component type, with what joins a link to its component. */
    private record LinkSource(
            CcType ccType, Function<BigInteger, ? extends ManifestId> manifestIdFactory,
            Table<?> linkTable, Field<ULong> issueIdField, Field<ULong> linkManifestIdField,
            Field<LocalDateTime> linkedAtField,
            Table<?> manifestTable, Field<ULong> manifestIdField, Field<ULong> releaseIdField, Field<String> nameField,
            Table<?> componentTable, Condition componentOfManifest, Field<String> stateField, Field<ULong> ownerField) {
    }

    private static final List<LinkSource> LINK_SOURCES = List.of(
            new LinkSource(CcType.ACC, AccManifestId::new,
                    GITHUB_ISSUE_ACC_MANIFEST, GITHUB_ISSUE_ACC_MANIFEST.GITHUB_ISSUE_ID, GITHUB_ISSUE_ACC_MANIFEST.ACC_MANIFEST_ID, GITHUB_ISSUE_ACC_MANIFEST.CREATION_TIMESTAMP,
                    ACC_MANIFEST, ACC_MANIFEST.ACC_MANIFEST_ID, ACC_MANIFEST.RELEASE_ID, ACC_MANIFEST.DEN,
                    ACC, ACC_MANIFEST.ACC_ID.eq(ACC.ACC_ID), ACC.STATE, ACC.OWNER_USER_ID),
            new LinkSource(CcType.ASCCP, AsccpManifestId::new,
                    GITHUB_ISSUE_ASCCP_MANIFEST, GITHUB_ISSUE_ASCCP_MANIFEST.GITHUB_ISSUE_ID, GITHUB_ISSUE_ASCCP_MANIFEST.ASCCP_MANIFEST_ID, GITHUB_ISSUE_ASCCP_MANIFEST.CREATION_TIMESTAMP,
                    ASCCP_MANIFEST, ASCCP_MANIFEST.ASCCP_MANIFEST_ID, ASCCP_MANIFEST.RELEASE_ID, ASCCP_MANIFEST.DEN,
                    ASCCP, ASCCP_MANIFEST.ASCCP_ID.eq(ASCCP.ASCCP_ID), ASCCP.STATE, ASCCP.OWNER_USER_ID),
            new LinkSource(CcType.BCCP, BccpManifestId::new,
                    GITHUB_ISSUE_BCCP_MANIFEST, GITHUB_ISSUE_BCCP_MANIFEST.GITHUB_ISSUE_ID, GITHUB_ISSUE_BCCP_MANIFEST.BCCP_MANIFEST_ID, GITHUB_ISSUE_BCCP_MANIFEST.CREATION_TIMESTAMP,
                    BCCP_MANIFEST, BCCP_MANIFEST.BCCP_MANIFEST_ID, BCCP_MANIFEST.RELEASE_ID, BCCP_MANIFEST.DEN,
                    BCCP, BCCP_MANIFEST.BCCP_ID.eq(BCCP.BCCP_ID), BCCP.STATE, BCCP.OWNER_USER_ID),
            new LinkSource(CcType.DT, DtManifestId::new,
                    GITHUB_ISSUE_DT_MANIFEST, GITHUB_ISSUE_DT_MANIFEST.GITHUB_ISSUE_ID, GITHUB_ISSUE_DT_MANIFEST.DT_MANIFEST_ID, GITHUB_ISSUE_DT_MANIFEST.CREATION_TIMESTAMP,
                    DT_MANIFEST, DT_MANIFEST.DT_MANIFEST_ID, DT_MANIFEST.RELEASE_ID, DT_MANIFEST.DEN,
                    DT, DT_MANIFEST.DT_ID.eq(DT.DT_ID), DT.STATE, DT.OWNER_USER_ID),
            new LinkSource(CcType.CODE_LIST, CodeListManifestId::new,
                    GITHUB_ISSUE_CODE_LIST_MANIFEST, GITHUB_ISSUE_CODE_LIST_MANIFEST.GITHUB_ISSUE_ID, GITHUB_ISSUE_CODE_LIST_MANIFEST.CODE_LIST_MANIFEST_ID, GITHUB_ISSUE_CODE_LIST_MANIFEST.CREATION_TIMESTAMP,
                    CODE_LIST_MANIFEST, CODE_LIST_MANIFEST.CODE_LIST_MANIFEST_ID, CODE_LIST_MANIFEST.RELEASE_ID, CODE_LIST.NAME,
                    CODE_LIST, CODE_LIST_MANIFEST.CODE_LIST_ID.eq(CODE_LIST.CODE_LIST_ID), CODE_LIST.STATE, CODE_LIST.OWNER_USER_ID),
            new LinkSource(CcType.AGENCY_ID_LIST, AgencyIdListManifestId::new,
                    GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST, GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.GITHUB_ISSUE_ID, GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.AGENCY_ID_LIST_MANIFEST_ID, GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.CREATION_TIMESTAMP,
                    AGENCY_ID_LIST_MANIFEST, AGENCY_ID_LIST_MANIFEST.AGENCY_ID_LIST_MANIFEST_ID, AGENCY_ID_LIST_MANIFEST.RELEASE_ID, AGENCY_ID_LIST.NAME,
                    AGENCY_ID_LIST, AGENCY_ID_LIST_MANIFEST.AGENCY_ID_LIST_ID.eq(AGENCY_ID_LIST.AGENCY_ID_LIST_ID), AGENCY_ID_LIST.STATE, AGENCY_ID_LIST.OWNER_USER_ID));

    /** The linked issues of a library, one row for each, with what they are filtered and sorted by. */
    private record LinkedIssueTable(Table<?> table, Field<ULong> issueId, Field<LocalDateTime> linkedAt,
                                    Field<Integer> issueNumber, Field<String> repoOwner, Field<String> repoName,
                                    Field<String> assignees, Field<String> milestone,
                                    Field<Integer> closed, Field<Integer> mine) {
    }

    private LinkedIssueTable linkedIssueTable(LibraryId libraryId, String githubLogin) {
        Field<ULong> linkIssueId = field(name("link", "issue_id"), GITHUB_ISSUE.GITHUB_ISSUE_ID.getDataType());
        Field<LocalDateTime> linkLinkedAt = field(name("link", "linked_at"), LocalDateTime.class);
        Field<Integer> linkOwned = field(name("link", "owned"), Integer.class);

        Select<Record3<ULong, LocalDateTime, Integer>> links = LINK_SOURCES.stream()
                .map(source -> links(source, libraryId))
                .reduce(Select::unionAll)
                .orElseThrow();
        Table<?> perIssue = dslContext().select(linkIssueId.as("issue_id"),
                        max(linkLinkedAt).as("linked_at"), max(linkOwned).as("owned"))
                .from(links.asTable("link"))
                .groupBy(linkIssueId)
                .asTable("per_issue");

        // The state, milestone and assignees are only in the cached metadata JSON.
        Field<String> metadata = field("{0}", String.class, GITHUB_ISSUE.CACHED_METADATA);
        Field<String> milestone = coalesce(nullif(
                field("json_value({0}, '$.milestone.title')", String.class, metadata), inline("")),
                inline(NO_MILESTONE));
        // An issue whose state was never read from GitHub counts as open.
        Field<Integer> closed = when(field("json_value({0}, '$.state')", String.class, metadata).eq("closed"), inline(1))
                .otherwise(inline(0));
        Field<String> assignees = field("lower(json_extract({0}, '$.assignees[*].login'))", String.class, metadata);
        Condition mine = field(name("per_issue", "owned"), Integer.class).eq(1);
        if (hasText(githubLogin)) {
            mine = mine.or(field("json_search({0}, 'one', {1})", String.class,
                    assignees, val(githubLogin.toLowerCase(Locale.ROOT))).isNotNull());
        }

        Table<?> table = dslContext().select(GITHUB_ISSUE.GITHUB_ISSUE_ID.as("issue_id"),
                        field(name("per_issue", "linked_at"), LocalDateTime.class).as("linked_at"),
                        GITHUB_ISSUE.ISSUE_NUMBER.as("issue_number"),
                        GITHUB_ISSUE.REPO_OWNER.as("repo_owner"),
                        GITHUB_ISSUE.REPO_NAME.as("repo_name"),
                        assignees.as("assignees"),
                        milestone.as("milestone"),
                        closed.as("closed"),
                        when(mine, inline(1)).otherwise(inline(0)).as("mine"))
                .from(perIssue)
                .join(GITHUB_ISSUE)
                .on(GITHUB_ISSUE.GITHUB_ISSUE_ID.eq(field(name("per_issue", "issue_id"),
                        GITHUB_ISSUE.GITHUB_ISSUE_ID.getDataType())))
                .asTable("linked_issue");
        return new LinkedIssueTable(table,
                field(name("linked_issue", "issue_id"), GITHUB_ISSUE.GITHUB_ISSUE_ID.getDataType()),
                field(name("linked_issue", "linked_at"), LocalDateTime.class),
                field(name("linked_issue", "issue_number"), Integer.class),
                field(name("linked_issue", "repo_owner"), String.class),
                field(name("linked_issue", "repo_name"), String.class),
                field(name("linked_issue", "assignees"), String.class),
                field(name("linked_issue", "milestone"), String.class),
                field(name("linked_issue", "closed"), Integer.class),
                field(name("linked_issue", "mine"), Integer.class));
    }

    private Select<Record3<ULong, LocalDateTime, Integer>> links(LinkSource source, LibraryId libraryId) {
        return dslContext().select(source.issueIdField().as("issue_id"),
                        source.linkedAtField().as("linked_at"),
                        when(APP_USER.LOGIN_ID.eq(requester().username()), inline(1)).otherwise(inline(0)).as("owned"))
                .from(source.linkTable())
                .join(source.manifestTable()).on(source.manifestIdField().eq(source.linkManifestIdField()))
                .join(source.componentTable()).on(source.componentOfManifest())
                .join(RELEASE).on(RELEASE.RELEASE_ID.eq(source.releaseIdField()))
                .join(APP_USER).on(APP_USER.APP_USER_ID.eq(source.ownerField()))
                .where(RELEASE.LIBRARY_ID.eq(valueOf(libraryId)));
    }

    @Override
    public List<GitHubIssueMilestoneRecord> getLinkedMilestones(LibraryId libraryId, String githubLogin) {
        LinkedIssueTable issues = linkedIssueTable(libraryId, githubLogin);
        Field<Integer> total = count();
        Field<BigDecimal> closed = sum(issues.closed());
        Field<BigDecimal> mine = sum(issues.mine());
        Field<BigDecimal> myClosed = sum(issues.closed().mul(issues.mine()));
        return dslContext().select(issues.milestone(), total, closed, mine, myClosed)
                .from(issues.table())
                .groupBy(issues.milestone())
                .fetch(record -> new GitHubIssueMilestoneRecord(
                        record.get(issues.milestone()),
                        record.get(total) - record.get(closed).intValue(),
                        record.get(closed).intValue(),
                        record.get(mine).intValue() - record.get(myClosed).intValue(),
                        record.get(myClosed).intValue()));
    }

    @Override
    public ResultAndCount<GitHubIssueId> getLinkedIssueIds(GitHubLibraryIssueCriteria criteria,
                                                           PageRequest pageRequest) {
        LinkedIssueTable issues = linkedIssueTable(criteria.libraryId(), criteria.githubLogin());
        Condition condition = issues.milestone().eq(criteria.milestone())
                .and(issues.closed().eq(criteria.closed() ? 1 : 0));
        if (criteria.mine()) {
            condition = condition.and(issues.mine().eq(1));
        }
        int count = dslContext().fetchCount(dslContext().selectOne().from(issues.table()).where(condition));
        List<GitHubIssueId> result = dslContext().select(issues.issueId())
                .from(issues.table())
                .where(condition)
                .orderBy(sortFields(issues, pageRequest))
                .limit(pageRequest.pageOffset(), pageRequest.pageSize())
                .fetch(record -> new GitHubIssueId(record.get(issues.issueId()).toBigInteger()));
        return new ResultAndCount<>(result, count);
    }

    private List<SortField<?>> sortFields(LinkedIssueTable issues, PageRequest pageRequest) {
        Sort sort = pageRequest.sorts().isEmpty() ?
                new Sort("linkedAt", SortDirection.DESC) : pageRequest.sorts().get(0);
        List<Field<?>> fields = switch (sort.field()) {
            case "issue" -> List.of(issues.issueNumber());
            case "assignees" -> List.of(coalesce(issues.assignees(), inline("")), issues.issueNumber());
            case "linkedAt" -> List.of(issues.linkedAt(), issues.issueNumber());
            default -> throw new IllegalArgumentException("Unsupported sort of linked issues: " + sort.field());
        };
        // Issues of different repositories can share a number, so the id makes the order of the pages total.
        return Stream.concat(fields.stream(), Stream.of(issues.repoOwner(), issues.repoName(), issues.issueId()))
                .<SortField<?>>map(field -> sort.direction() == SortDirection.DESC ? field.desc() : field.asc())
                .toList();
    }

    @Override
    public List<GitHubIssueComponentRecord> getLinkedComponents(LibraryId libraryId,
                                                                Collection<GitHubIssueId> issueIds) {
        if (issueIds.isEmpty()) {
            return List.of();
        }
        List<ULong> ids = issueIds.stream().map(this::valueOf).toList();
        return LINK_SOURCES.stream()
                .flatMap(source -> linkedComponents(source,
                        RELEASE.LIBRARY_ID.eq(valueOf(libraryId)).and(source.issueIdField().in(ids))).stream())
                .toList();
    }

    private List<GitHubIssueComponentRecord> linkedComponents(LinkSource source, Condition condition) {
        Field<ULong> manifestIdField = source.manifestIdField();
        Field<String> nameField = source.nameField();
        Field<String> stateField = source.stateField();
        Field<LocalDateTime> linkedAtField = source.linkedAtField();
        return dslContext().select(GITHUB_ISSUE.GITHUB_ISSUE_ID, GITHUB_ISSUE.REPO_OWNER, GITHUB_ISSUE.REPO_NAME,
                        GITHUB_ISSUE.ISSUE_NUMBER, GITHUB_ISSUE.CACHED_METADATA,
                        manifestIdField, nameField, stateField, APP_USER.LOGIN_ID, RELEASE.RELEASE_NUM,
                        linkedAtField)
                .from(source.linkTable())
                .join(GITHUB_ISSUE).on(GITHUB_ISSUE.GITHUB_ISSUE_ID.eq(source.issueIdField()))
                .join(source.manifestTable()).on(manifestIdField.eq(source.linkManifestIdField()))
                .join(source.componentTable()).on(source.componentOfManifest())
                .join(RELEASE).on(RELEASE.RELEASE_ID.eq(source.releaseIdField()))
                .join(APP_USER).on(APP_USER.APP_USER_ID.eq(source.ownerField()))
                .where(condition)
                .orderBy(nameField.asc(), RELEASE.RELEASE_ID.asc(), manifestIdField.asc())
                .fetch(record -> new GitHubIssueComponentRecord(
                        new GitHubIssueId(record.get(GITHUB_ISSUE.GITHUB_ISSUE_ID).toBigInteger()),
                        record.get(GITHUB_ISSUE.REPO_OWNER),
                        record.get(GITHUB_ISSUE.REPO_NAME),
                        record.get(GITHUB_ISSUE.ISSUE_NUMBER),
                        (record.get(GITHUB_ISSUE.CACHED_METADATA) != null)
                                ? record.get(GITHUB_ISSUE.CACHED_METADATA).data() : null,
                        source.ccType(),
                        source.manifestIdFactory().apply(record.get(manifestIdField).toBigInteger()),
                        record.get(nameField),
                        record.get(stateField),
                        record.get(APP_USER.LOGIN_ID),
                        record.get(RELEASE.RELEASE_NUM),
                        toDate(record.get(linkedAtField))));
    }

    // ----- Linked issues for a component (by manifest id) -----

    @Override
    public List<GitHubIssueLinkRecord> getLinkedIssues(AccManifestId manifestId) {
        return getLinkedIssues(GITHUB_ISSUE_ACC_MANIFEST,
                GITHUB_ISSUE_ACC_MANIFEST.GITHUB_ISSUE_ACC_MANIFEST_ID,
                GITHUB_ISSUE_ACC_MANIFEST.ACC_MANIFEST_ID,
                GITHUB_ISSUE_ACC_MANIFEST.GITHUB_ISSUE_ID,
                valueOf(manifestId), GitHubIssueAccManifestId::from);
    }

    @Override
    public List<GitHubIssueLinkRecord> getLinkedIssues(AsccpManifestId manifestId) {
        return getLinkedIssues(GITHUB_ISSUE_ASCCP_MANIFEST,
                GITHUB_ISSUE_ASCCP_MANIFEST.GITHUB_ISSUE_ASCCP_MANIFEST_ID,
                GITHUB_ISSUE_ASCCP_MANIFEST.ASCCP_MANIFEST_ID,
                GITHUB_ISSUE_ASCCP_MANIFEST.GITHUB_ISSUE_ID,
                valueOf(manifestId), GitHubIssueAsccpManifestId::from);
    }

    @Override
    public List<GitHubIssueLinkRecord> getLinkedIssues(BccpManifestId manifestId) {
        return getLinkedIssues(GITHUB_ISSUE_BCCP_MANIFEST,
                GITHUB_ISSUE_BCCP_MANIFEST.GITHUB_ISSUE_BCCP_MANIFEST_ID,
                GITHUB_ISSUE_BCCP_MANIFEST.BCCP_MANIFEST_ID,
                GITHUB_ISSUE_BCCP_MANIFEST.GITHUB_ISSUE_ID,
                valueOf(manifestId), GitHubIssueBccpManifestId::from);
    }

    @Override
    public List<GitHubIssueLinkRecord> getLinkedIssues(DtManifestId manifestId) {
        return getLinkedIssues(GITHUB_ISSUE_DT_MANIFEST,
                GITHUB_ISSUE_DT_MANIFEST.GITHUB_ISSUE_DT_MANIFEST_ID,
                GITHUB_ISSUE_DT_MANIFEST.DT_MANIFEST_ID,
                GITHUB_ISSUE_DT_MANIFEST.GITHUB_ISSUE_ID,
                valueOf(manifestId), GitHubIssueDtManifestId::from);
    }

    @Override
    public List<GitHubIssueLinkRecord> getLinkedIssues(CodeListManifestId manifestId) {
        return getLinkedIssues(GITHUB_ISSUE_CODE_LIST_MANIFEST,
                GITHUB_ISSUE_CODE_LIST_MANIFEST.GITHUB_ISSUE_CODE_LIST_MANIFEST_ID,
                GITHUB_ISSUE_CODE_LIST_MANIFEST.CODE_LIST_MANIFEST_ID,
                GITHUB_ISSUE_CODE_LIST_MANIFEST.GITHUB_ISSUE_ID,
                valueOf(manifestId), GitHubIssueCodeListManifestId::from);
    }

    @Override
    public List<GitHubIssueLinkRecord> getLinkedIssues(AgencyIdListManifestId manifestId) {
        return getLinkedIssues(GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST,
                GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST_ID,
                GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.AGENCY_ID_LIST_MANIFEST_ID,
                GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.GITHUB_ISSUE_ID,
                valueOf(manifestId), GitHubIssueAgencyIdListManifestId::from);
    }

    @Override
    public GitHubIssueId findIssueId(String repoOwner, String repoName, int issueNumber) {
        ULong issueId = dslContext().select(GITHUB_ISSUE.GITHUB_ISSUE_ID)
                .from(GITHUB_ISSUE)
                .where(GITHUB_ISSUE.REPO_OWNER.eq(repoOwner))
                .and(GITHUB_ISSUE.REPO_NAME.eq(repoName))
                .and(GITHUB_ISSUE.ISSUE_NUMBER.eq(issueNumber))
                .fetchOne(GITHUB_ISSUE.GITHUB_ISSUE_ID);
        return (issueId == null) ? null : new GitHubIssueId(issueId.toBigInteger());
    }

    // ----- Existing-link check (by manifest id + issue id) -----

    @Override
    public boolean isLinked(AccManifestId manifestId, GitHubIssueId issueId) {
        return isLinked(GITHUB_ISSUE_ACC_MANIFEST, GITHUB_ISSUE_ACC_MANIFEST.ACC_MANIFEST_ID,
                GITHUB_ISSUE_ACC_MANIFEST.GITHUB_ISSUE_ID, valueOf(manifestId), valueOf(issueId));
    }

    @Override
    public boolean isLinked(AsccpManifestId manifestId, GitHubIssueId issueId) {
        return isLinked(GITHUB_ISSUE_ASCCP_MANIFEST, GITHUB_ISSUE_ASCCP_MANIFEST.ASCCP_MANIFEST_ID,
                GITHUB_ISSUE_ASCCP_MANIFEST.GITHUB_ISSUE_ID, valueOf(manifestId), valueOf(issueId));
    }

    @Override
    public boolean isLinked(BccpManifestId manifestId, GitHubIssueId issueId) {
        return isLinked(GITHUB_ISSUE_BCCP_MANIFEST, GITHUB_ISSUE_BCCP_MANIFEST.BCCP_MANIFEST_ID,
                GITHUB_ISSUE_BCCP_MANIFEST.GITHUB_ISSUE_ID, valueOf(manifestId), valueOf(issueId));
    }

    @Override
    public boolean isLinked(DtManifestId manifestId, GitHubIssueId issueId) {
        return isLinked(GITHUB_ISSUE_DT_MANIFEST, GITHUB_ISSUE_DT_MANIFEST.DT_MANIFEST_ID,
                GITHUB_ISSUE_DT_MANIFEST.GITHUB_ISSUE_ID, valueOf(manifestId), valueOf(issueId));
    }

    @Override
    public boolean isLinked(CodeListManifestId manifestId, GitHubIssueId issueId) {
        return isLinked(GITHUB_ISSUE_CODE_LIST_MANIFEST, GITHUB_ISSUE_CODE_LIST_MANIFEST.CODE_LIST_MANIFEST_ID,
                GITHUB_ISSUE_CODE_LIST_MANIFEST.GITHUB_ISSUE_ID, valueOf(manifestId), valueOf(issueId));
    }

    @Override
    public boolean isLinked(AgencyIdListManifestId manifestId, GitHubIssueId issueId) {
        return isLinked(GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST, GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.AGENCY_ID_LIST_MANIFEST_ID,
                GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.GITHUB_ISSUE_ID, valueOf(manifestId), valueOf(issueId));
    }

    // ----- Owner/state of a component (by manifest id) -----

    @Override
    public ComponentOwnerState getComponentOwnerState(AccManifestId manifestId) {
        return accOwnerState(valueOf(manifestId));
    }

    @Override
    public ComponentOwnerState getComponentOwnerState(AsccpManifestId manifestId) {
        return asccpOwnerState(valueOf(manifestId));
    }

    @Override
    public ComponentOwnerState getComponentOwnerState(BccpManifestId manifestId) {
        return bccpOwnerState(valueOf(manifestId));
    }

    @Override
    public ComponentOwnerState getComponentOwnerState(DtManifestId manifestId) {
        return dtOwnerState(valueOf(manifestId));
    }

    @Override
    public ComponentOwnerState getComponentOwnerState(CodeListManifestId manifestId) {
        return codeListOwnerState(valueOf(manifestId));
    }

    @Override
    public ComponentOwnerState getComponentOwnerState(AgencyIdListManifestId manifestId) {
        return agencyIdListOwnerState(valueOf(manifestId));
    }

    // ----- Owner/state of the component a link points to (by link id) -----

    @Override
    public ComponentOwnerState getComponentOwnerStateByLink(GitHubIssueAccManifestId linkId) {
        return ownerStateByLink(GITHUB_ISSUE_ACC_MANIFEST, GITHUB_ISSUE_ACC_MANIFEST.GITHUB_ISSUE_ACC_MANIFEST_ID,
                GITHUB_ISSUE_ACC_MANIFEST.ACC_MANIFEST_ID, valueOf(linkId), this::accOwnerState);
    }

    @Override
    public ComponentOwnerState getComponentOwnerStateByLink(GitHubIssueAsccpManifestId linkId) {
        return ownerStateByLink(GITHUB_ISSUE_ASCCP_MANIFEST, GITHUB_ISSUE_ASCCP_MANIFEST.GITHUB_ISSUE_ASCCP_MANIFEST_ID,
                GITHUB_ISSUE_ASCCP_MANIFEST.ASCCP_MANIFEST_ID, valueOf(linkId), this::asccpOwnerState);
    }

    @Override
    public ComponentOwnerState getComponentOwnerStateByLink(GitHubIssueBccpManifestId linkId) {
        return ownerStateByLink(GITHUB_ISSUE_BCCP_MANIFEST, GITHUB_ISSUE_BCCP_MANIFEST.GITHUB_ISSUE_BCCP_MANIFEST_ID,
                GITHUB_ISSUE_BCCP_MANIFEST.BCCP_MANIFEST_ID, valueOf(linkId), this::bccpOwnerState);
    }

    @Override
    public ComponentOwnerState getComponentOwnerStateByLink(GitHubIssueDtManifestId linkId) {
        return ownerStateByLink(GITHUB_ISSUE_DT_MANIFEST, GITHUB_ISSUE_DT_MANIFEST.GITHUB_ISSUE_DT_MANIFEST_ID,
                GITHUB_ISSUE_DT_MANIFEST.DT_MANIFEST_ID, valueOf(linkId), this::dtOwnerState);
    }

    @Override
    public ComponentOwnerState getComponentOwnerStateByLink(GitHubIssueCodeListManifestId linkId) {
        return ownerStateByLink(GITHUB_ISSUE_CODE_LIST_MANIFEST, GITHUB_ISSUE_CODE_LIST_MANIFEST.GITHUB_ISSUE_CODE_LIST_MANIFEST_ID,
                GITHUB_ISSUE_CODE_LIST_MANIFEST.CODE_LIST_MANIFEST_ID, valueOf(linkId), this::codeListOwnerState);
    }

    @Override
    public ComponentOwnerState getComponentOwnerStateByLink(GitHubIssueAgencyIdListManifestId linkId) {
        return ownerStateByLink(GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST, GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST_ID,
                GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.AGENCY_ID_LIST_MANIFEST_ID, valueOf(linkId), this::agencyIdListOwnerState);
    }

    // ----- Link row joined with its registry entry (by link id) -----

    @Override
    public GitHubIssueLinkRecord getLinkedIssue(GitHubIssueAccManifestId linkId) {
        return getLinkedIssue(GITHUB_ISSUE_ACC_MANIFEST, GITHUB_ISSUE_ACC_MANIFEST.GITHUB_ISSUE_ACC_MANIFEST_ID,
                GITHUB_ISSUE_ACC_MANIFEST.GITHUB_ISSUE_ID, valueOf(linkId), GitHubIssueAccManifestId::from);
    }

    @Override
    public GitHubIssueLinkRecord getLinkedIssue(GitHubIssueAsccpManifestId linkId) {
        return getLinkedIssue(GITHUB_ISSUE_ASCCP_MANIFEST, GITHUB_ISSUE_ASCCP_MANIFEST.GITHUB_ISSUE_ASCCP_MANIFEST_ID,
                GITHUB_ISSUE_ASCCP_MANIFEST.GITHUB_ISSUE_ID, valueOf(linkId), GitHubIssueAsccpManifestId::from);
    }

    @Override
    public GitHubIssueLinkRecord getLinkedIssue(GitHubIssueBccpManifestId linkId) {
        return getLinkedIssue(GITHUB_ISSUE_BCCP_MANIFEST, GITHUB_ISSUE_BCCP_MANIFEST.GITHUB_ISSUE_BCCP_MANIFEST_ID,
                GITHUB_ISSUE_BCCP_MANIFEST.GITHUB_ISSUE_ID, valueOf(linkId), GitHubIssueBccpManifestId::from);
    }

    @Override
    public GitHubIssueLinkRecord getLinkedIssue(GitHubIssueDtManifestId linkId) {
        return getLinkedIssue(GITHUB_ISSUE_DT_MANIFEST, GITHUB_ISSUE_DT_MANIFEST.GITHUB_ISSUE_DT_MANIFEST_ID,
                GITHUB_ISSUE_DT_MANIFEST.GITHUB_ISSUE_ID, valueOf(linkId), GitHubIssueDtManifestId::from);
    }

    @Override
    public GitHubIssueLinkRecord getLinkedIssue(GitHubIssueCodeListManifestId linkId) {
        return getLinkedIssue(GITHUB_ISSUE_CODE_LIST_MANIFEST, GITHUB_ISSUE_CODE_LIST_MANIFEST.GITHUB_ISSUE_CODE_LIST_MANIFEST_ID,
                GITHUB_ISSUE_CODE_LIST_MANIFEST.GITHUB_ISSUE_ID, valueOf(linkId), GitHubIssueCodeListManifestId::from);
    }

    @Override
    public GitHubIssueLinkRecord getLinkedIssue(GitHubIssueAgencyIdListManifestId linkId) {
        return getLinkedIssue(GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST, GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST_ID,
                GITHUB_ISSUE_AGENCY_ID_LIST_MANIFEST.GITHUB_ISSUE_ID, valueOf(linkId), GitHubIssueAgencyIdListManifestId::from);
    }

    // ----- Shared, jOOQ-field-parameterized helpers (no CcType) -----

    private List<GitHubIssueLinkRecord> getLinkedIssues(Table<?> linkTable, Field<ULong> linkPk,
                                                        Field<ULong> manifestIdField, Field<ULong> issueIdField,
                                                        ULong manifestId, Function<BigInteger, ? extends Id> linkIdFactory) {
        return dslContext().select(linkPk, issueIdField,
                        GITHUB_ISSUE.REPO_OWNER, GITHUB_ISSUE.REPO_NAME, GITHUB_ISSUE.ISSUE_NUMBER,
                        GITHUB_ISSUE.CACHED_METADATA)
                .from(linkTable)
                .join(GITHUB_ISSUE).on(GITHUB_ISSUE.GITHUB_ISSUE_ID.eq(issueIdField))
                .where(manifestIdField.eq(manifestId))
                .orderBy(GITHUB_ISSUE.REPO_OWNER.asc(), GITHUB_ISSUE.REPO_NAME.asc(), GITHUB_ISSUE.ISSUE_NUMBER.asc())
                .fetch(record -> toLinkRecord(record, linkPk, issueIdField, linkIdFactory));
    }

    private GitHubIssueLinkRecord getLinkedIssue(Table<?> linkTable, Field<ULong> linkPk, Field<ULong> issueIdField,
                                                 ULong linkId, Function<BigInteger, ? extends Id> linkIdFactory) {
        return dslContext().select(linkPk, issueIdField,
                        GITHUB_ISSUE.REPO_OWNER, GITHUB_ISSUE.REPO_NAME, GITHUB_ISSUE.ISSUE_NUMBER,
                        GITHUB_ISSUE.CACHED_METADATA)
                .from(linkTable)
                .join(GITHUB_ISSUE).on(GITHUB_ISSUE.GITHUB_ISSUE_ID.eq(issueIdField))
                .where(linkPk.eq(linkId))
                .fetchOne(record -> toLinkRecord(record, linkPk, issueIdField, linkIdFactory));
    }

    private GitHubIssueLinkRecord toLinkRecord(Record record, Field<ULong> linkPk, Field<ULong> issueIdField,
                                               Function<BigInteger, ? extends Id> linkIdFactory) {
        return new GitHubIssueLinkRecord(
                linkIdFactory.apply(record.get(linkPk).toBigInteger()),
                new GitHubIssueId(record.get(issueIdField).toBigInteger()),
                record.get(GITHUB_ISSUE.REPO_OWNER),
                record.get(GITHUB_ISSUE.REPO_NAME),
                record.get(GITHUB_ISSUE.ISSUE_NUMBER),
                (record.get(GITHUB_ISSUE.CACHED_METADATA) != null) ? record.get(GITHUB_ISSUE.CACHED_METADATA).data() : null);
    }

    private boolean isLinked(Table<?> linkTable, Field<ULong> manifestIdField, Field<ULong> issueIdField,
                             ULong manifestId, ULong issueId) {
        return dslContext().fetchExists(dslContext().selectOne().from(linkTable)
                .where(manifestIdField.eq(manifestId))
                .and(issueIdField.eq(issueId)));
    }

    /** Resolves owner/state for the manifest the given link row points to, or {@code null} if the link is absent. */
    private ComponentOwnerState ownerStateByLink(Table<?> linkTable, Field<ULong> linkPk, Field<ULong> manifestIdField,
                                                 ULong linkId, Function<ULong, ComponentOwnerState> resolver) {
        ULong manifestId = dslContext().select(manifestIdField)
                .from(linkTable)
                .where(linkPk.eq(linkId))
                .fetchOne(manifestIdField);
        return (manifestId == null) ? null : resolver.apply(manifestId);
    }

    // ----- Per-entity owner/state resolution (distinct join per component table) -----

    private ComponentOwnerState accOwnerState(ULong manifestId) {
        return toOwnerState(dslContext().select(ACC.OWNER_USER_ID, ACC.STATE)
                .from(ACC_MANIFEST)
                .join(ACC).on(ACC.ACC_ID.eq(ACC_MANIFEST.ACC_ID))
                .where(ACC_MANIFEST.ACC_MANIFEST_ID.eq(manifestId))
                .fetchOne());
    }

    private ComponentOwnerState asccpOwnerState(ULong manifestId) {
        return toOwnerState(dslContext().select(ASCCP.OWNER_USER_ID, ASCCP.STATE)
                .from(ASCCP_MANIFEST)
                .join(ASCCP).on(ASCCP.ASCCP_ID.eq(ASCCP_MANIFEST.ASCCP_ID))
                .where(ASCCP_MANIFEST.ASCCP_MANIFEST_ID.eq(manifestId))
                .fetchOne());
    }

    private ComponentOwnerState bccpOwnerState(ULong manifestId) {
        return toOwnerState(dslContext().select(BCCP.OWNER_USER_ID, BCCP.STATE)
                .from(BCCP_MANIFEST)
                .join(BCCP).on(BCCP.BCCP_ID.eq(BCCP_MANIFEST.BCCP_ID))
                .where(BCCP_MANIFEST.BCCP_MANIFEST_ID.eq(manifestId))
                .fetchOne());
    }

    private ComponentOwnerState dtOwnerState(ULong manifestId) {
        return toOwnerState(dslContext().select(DT.OWNER_USER_ID, DT.STATE)
                .from(DT_MANIFEST)
                .join(DT).on(DT.DT_ID.eq(DT_MANIFEST.DT_ID))
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(manifestId))
                .fetchOne());
    }

    private ComponentOwnerState codeListOwnerState(ULong manifestId) {
        return toOwnerState(dslContext().select(CODE_LIST.OWNER_USER_ID, CODE_LIST.STATE)
                .from(CODE_LIST_MANIFEST)
                .join(CODE_LIST).on(CODE_LIST.CODE_LIST_ID.eq(CODE_LIST_MANIFEST.CODE_LIST_ID))
                .where(CODE_LIST_MANIFEST.CODE_LIST_MANIFEST_ID.eq(manifestId))
                .fetchOne());
    }

    private ComponentOwnerState agencyIdListOwnerState(ULong manifestId) {
        return toOwnerState(dslContext().select(AGENCY_ID_LIST.OWNER_USER_ID, AGENCY_ID_LIST.STATE)
                .from(AGENCY_ID_LIST_MANIFEST)
                .join(AGENCY_ID_LIST).on(AGENCY_ID_LIST.AGENCY_ID_LIST_ID.eq(AGENCY_ID_LIST_MANIFEST.AGENCY_ID_LIST_ID))
                .where(AGENCY_ID_LIST_MANIFEST.AGENCY_ID_LIST_MANIFEST_ID.eq(manifestId))
                .fetchOne());
    }

    private ComponentOwnerState toOwnerState(Record2<ULong, String> record) {
        if (record == null) {
            return null;
        }
        UserId ownerUserId = (record.value1() == null) ? null : new UserId(record.value1().toBigInteger());
        return new ComponentOwnerState(ownerUserId, record.value2());
    }
}
