package org.oagi.score.gateway.http.api.business_term_management.repository.jooq;

import org.jooq.*;
import org.jooq.Record;
import org.jooq.types.ULong;
import org.oagi.score.gateway.http.api.account_management.model.UserSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.BieState;
import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieId;
import org.oagi.score.gateway.http.api.business_term_management.model.*;
import org.oagi.score.gateway.http.api.business_term_management.repository.BusinessTermQueryRepository;
import org.oagi.score.gateway.http.api.business_term_management.repository.criteria.AsbieBbieListFilterCriteria;
import org.oagi.score.gateway.http.api.business_term_management.repository.criteria.AssignedBusinessTermListFilterCriteria;
import org.oagi.score.gateway.http.api.business_term_management.repository.criteria.BusinessTermListFilterCriteria;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextId;
import org.oagi.score.gateway.http.api.context_management.business_context.model.BusinessContextSummaryRecord;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.common.filter.ContainsFilterBuilder;
import org.oagi.score.gateway.http.common.filter.NameMatchScore;
import org.oagi.score.gateway.http.common.model.*;
import org.oagi.score.gateway.http.common.repository.jooq.JooqBaseRepository;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.util.StringUtils;

import java.math.BigInteger;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.jooq.impl.DSL.*;
import static org.oagi.score.gateway.http.api.bie_management.model.BieState.*;
import static org.oagi.score.gateway.http.common.model.SortDirection.DESC;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.*;
import static org.oagi.score.gateway.http.common.util.ControllerUtils.pageRequest;
import static org.oagi.score.gateway.http.common.util.DSLUtils.contains;
import static org.springframework.util.StringUtils.hasLength;

public class JooqBusinessTermQueryRepository
        extends JooqBaseRepository
        implements BusinessTermQueryRepository {

    public JooqBusinessTermQueryRepository(DSLContext dslContext,
                                           ScoreUser requester,
                                           RepositoryFactory repositoryFactory) {
        super(dslContext, requester, repositoryFactory);
    }

    /**
     * #1752 - H2: a correlated boolean field that is {@code true} when the BUSINESS_TERM row is
     * referenced by any CC-level link (ascc_bizterm/bcc_bizterm). Selected into list/details
     * so the UI can disable discarding a term that is in use — no per-row extra query.
     */
    private Field<Boolean> usedField() {
        return field(
                exists(selectOne().from(ASCC_BIZTERM)
                        .where(ASCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID)))
                        .or(exists(selectOne().from(BCC_BIZTERM)
                                .where(BCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID))))
        ).as("used");
    }

    private static final String USED_ON_COMPONENT_COUNT = "used_on_component_count";
    private static final String SHARED_CONTEXT_COUNT = "shared_context_count";
    private static final String SAME_CONTEXT_COUNT = "same_context_count";
    private static final String USED_ON_COMPONENT_TABLE = "used_on_component";
    private static final String USED_ON_COMPONENT_TERM = "used_on_term_id";
    private static final String USED_ON_COMPONENT_BIES = "used_on_bies";
    private static final String USED_ON_COMPONENT_SHARED = "used_on_shared";
    private static final String USED_ON_COMPONENT_SAME = "used_on_same";

    /**
     * For each term, on the same component as the given ASBIE or BBIE (found by its ASCC/BCC GUID, the same in every
     * revision and release): how many BIEs have it, that BIE included, as Where Used lists them, how many of those have a
     * business context of the given one, and how many have exactly the business contexts of the given one. Counted once for the component and joined to the terms, so that the cost follows the assignments on
     * the component and not the number of terms. {@code null} when no node is given.
     */
    private Table<?> usedOnComponentTable(BusinessTermListFilterCriteria criteria) {
        Field<ULong> term;
        Field<ULong> topLevel;
        ULong nodeTopLevel;
        Table<?> pairs;
        if (criteria.usedOnAsbieId() != null) {
            nodeTopLevel = dslContext().select(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID).from(ASBIE)
                    .where(ASBIE.ASBIE_ID.eq(valueOf(criteria.usedOnAsbieId()))).fetchOne(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID);
            var guid = select(ASCC.GUID).from(ASBIE)
                    .join(ASCC_MANIFEST).on(ASBIE.BASED_ASCC_MANIFEST_ID.eq(ASCC_MANIFEST.ASCC_MANIFEST_ID))
                    .join(ASCC).on(ASCC_MANIFEST.ASCC_ID.eq(ASCC.ASCC_ID))
                    .where(ASBIE.ASBIE_ID.eq(valueOf(criteria.usedOnAsbieId())));
            term = ASCC_BIZTERM.BUSINESS_TERM_ID.as(USED_ON_COMPONENT_TERM);
            topLevel = ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID.as("used_on_top_level");
            pairs = selectDistinct(term, topLevel)
                    .from(ASCC)
                    .join(ASCC_BIZTERM).on(ASCC_BIZTERM.ASCC_ID.eq(ASCC.ASCC_ID))
                    .join(ASBIE_BIZTERM).on(ASBIE_BIZTERM.ASCC_BIZTERM_ID.eq(ASCC_BIZTERM.ASCC_BIZTERM_ID))
                    .join(ASBIE).on(ASBIE.ASBIE_ID.eq(ASBIE_BIZTERM.ASBIE_ID))
                    .where(ASCC.GUID.in(guid))
                    .asTable("used_on_pairs");
        } else if (criteria.usedOnBbieId() != null) {
            nodeTopLevel = dslContext().select(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID).from(BBIE)
                    .where(BBIE.BBIE_ID.eq(valueOf(criteria.usedOnBbieId()))).fetchOne(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID);
            var guid = select(BCC.GUID).from(BBIE)
                    .join(BCC_MANIFEST).on(BBIE.BASED_BCC_MANIFEST_ID.eq(BCC_MANIFEST.BCC_MANIFEST_ID))
                    .join(BCC).on(BCC_MANIFEST.BCC_ID.eq(BCC.BCC_ID))
                    .where(BBIE.BBIE_ID.eq(valueOf(criteria.usedOnBbieId())));
            term = BCC_BIZTERM.BUSINESS_TERM_ID.as(USED_ON_COMPONENT_TERM);
            topLevel = BBIE.OWNER_TOP_LEVEL_ASBIEP_ID.as("used_on_top_level");
            pairs = selectDistinct(term, topLevel)
                    .from(BCC)
                    .join(BCC_BIZTERM).on(BCC_BIZTERM.BCC_ID.eq(BCC.BCC_ID))
                    .join(BBIE_BIZTERM).on(BBIE_BIZTERM.BCC_BIZTERM_ID.eq(BCC_BIZTERM.BCC_BIZTERM_ID))
                    .join(BBIE).on(BBIE.BBIE_ID.eq(BBIE_BIZTERM.BBIE_ID))
                    .where(BCC.GUID.in(guid))
                    .asTable("used_on_pairs");
        } else {
            return null;
        }

        // The business contexts of the BIE that the terms are assigned to.
        List<ULong> contexts = nodeTopLevel == null ? List.of()
                : dslContext().select(BIZ_CTX_ASSIGNMENT.BIZ_CTX_ID).from(BIZ_CTX_ASSIGNMENT)
                .where(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID.eq(nodeTopLevel)).fetch(BIZ_CTX_ASSIGNMENT.BIZ_CTX_ID);
        Field<ULong> pairTopLevel = pairs.field(topLevel);
        Field<Integer> shared = field(selectCount().from(BIZ_CTX_ASSIGNMENT)
                .where(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID.eq(pairTopLevel))
                .and(BIZ_CTX_ASSIGNMENT.BIZ_CTX_ID.in(contexts)));
        Field<Integer> theirs = field(selectCount().from(BIZ_CTX_ASSIGNMENT)
                .where(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID.eq(pairTopLevel)));
        Condition sharesContext = shared.gt(0);
        Condition sameContexts = shared.eq(theirs).and(shared.eq(inline(contexts.size())));

        return select(pairs.field(term).as(USED_ON_COMPONENT_TERM),
                count().as(USED_ON_COMPONENT_BIES),
                count().filterWhere(sharesContext).as(USED_ON_COMPONENT_SHARED),
                count().filterWhere(sameContexts).as(USED_ON_COMPONENT_SAME))
                .from(pairs)
                .groupBy(pairs.field(term))
                .asTable(USED_ON_COMPONENT_TABLE);
    }

    private Field<Integer> usedOnComponentCountField(Table<?> usedOnComponent) {
        return (usedOnComponent == null
                ? inline(0)
                : coalesce(usedOnComponent.field(USED_ON_COMPONENT_BIES, Integer.class), inline(0)))
                .as(USED_ON_COMPONENT_COUNT);
    }

    private Field<Integer> contextCountField(Table<?> usedOnComponent, String column, String alias) {
        return (usedOnComponent == null
                ? inline(0)
                : coalesce(usedOnComponent.field(column, Integer.class), inline(0)))
                .as(alias);
    }

    @Override
    public boolean isBusinessTermUsed(BusinessTermId businessTermId) {
        if (businessTermId == null) {
            return false;
        }
        return dslContext().fetchExists(
                selectOne().from(ASCC_BIZTERM)
                        .where(ASCC_BIZTERM.BUSINESS_TERM_ID.eq(valueOf(businessTermId))))
                || dslContext().fetchExists(
                selectOne().from(BCC_BIZTERM)
                        .where(BCC_BIZTERM.BUSINESS_TERM_ID.eq(valueOf(businessTermId))));
    }

    @Override
    public ResultAndCount<BusinessTermListEntryRecord> getBusinessTermList(
            BusinessTermListFilterCriteria filterCriteria, PageRequest pageRequest) {

        var queryBuilder = new GetBusinessTermListQueryBuilder(filterCriteria);
        var where = queryBuilder.select().where(
                queryBuilder.conditions(filterCriteria));
        int count = dslContext().fetchCount(where);
        List<BusinessTermListEntryRecord> result = queryBuilder.fetch(where, pageRequest,
                NameMatchScore.relevanceOrder(filterCriteria.businessTerm(), BUSINESS_TERM.BUSINESS_TERM_));
        return new ResultAndCount(result, count);
    }

    private class GetBusinessTermListQueryBuilder {

        private final BusinessTermListFilterCriteria criteria;

        GetBusinessTermListQueryBuilder(BusinessTermListFilterCriteria criteria) {
            this.criteria = criteria;
        }

        SelectOnConditionStep<? extends org.jooq.Record> select() {
            Table<?> usedOnComponent = usedOnComponentTable(criteria);
            var base = dslContext().select(concat(fields(
                            BUSINESS_TERM.BUSINESS_TERM_ID,
                            BUSINESS_TERM.GUID,
                            BUSINESS_TERM.BUSINESS_TERM_,
                            BUSINESS_TERM.DEFINITION,
                            BUSINESS_TERM.COMMENT,
                            BUSINESS_TERM.EXTERNAL_REF_ID,
                            BUSINESS_TERM.EXTERNAL_REF_URI,
                            BUSINESS_TERM.CREATION_TIMESTAMP,
                            BUSINESS_TERM.LAST_UPDATE_TIMESTAMP,
                            usedField(),
                            usedOnComponentCountField(usedOnComponent),
                            contextCountField(usedOnComponent, USED_ON_COMPONENT_SHARED, SHARED_CONTEXT_COUNT),
                            contextCountField(usedOnComponent, USED_ON_COMPONENT_SAME, SAME_CONTEXT_COUNT)
                    ), creatorFields(), updaterFields()))
                    .from(BUSINESS_TERM)
                    .join(creatorTable()).on(BUSINESS_TERM.CREATED_BY.eq(creatorTablePk()))
                    .join(updaterTable()).on(BUSINESS_TERM.LAST_UPDATED_BY.eq(updaterTablePk()));
            return usedOnComponent == null ? base
                    : base.leftJoin(usedOnComponent)
                    .on(usedOnComponent.field(USED_ON_COMPONENT_TERM, ULong.class).eq(BUSINESS_TERM.BUSINESS_TERM_ID));
        }

        /** The top-level BIE is of one of these releases and has one of these business contexts (a choice left out keeps all). */
        private Condition ownedBy(Field<ULong> topLevelAsbiepId, Collection<ULong> contexts, Collection<ULong> releases) {
            Condition condition = trueCondition();
            if (contexts != null) {
                condition = condition.and(exists(selectOne().from(BIZ_CTX_ASSIGNMENT)
                        .where(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID.eq(topLevelAsbiepId))
                        .and(BIZ_CTX_ASSIGNMENT.BIZ_CTX_ID.in(contexts))));
            }
            if (releases != null) {
                condition = condition.and(exists(selectOne().from(TOP_LEVEL_ASBIEP)
                        .where(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID.eq(topLevelAsbiepId))
                        .and(TOP_LEVEL_ASBIEP.RELEASE_ID.in(releases))));
            }
            return condition;
        }

        public List<Condition> conditions(BusinessTermListFilterCriteria filterCriteria) {
            List<Condition> conditions = new ArrayList();

            if (StringUtils.hasLength(filterCriteria.businessTerm())) {
                conditions.addAll(ContainsFilterBuilder.containsName(filterCriteria.businessTerm(), BUSINESS_TERM.BUSINESS_TERM_));
            }
            if (StringUtils.hasLength(filterCriteria.externalReferenceUri())) {
                conditions.addAll(contains(filterCriteria.externalReferenceUri(), BUSINESS_TERM.EXTERNAL_REF_URI));
            }
            if (StringUtils.hasLength(filterCriteria.externalReferenceId())) {
                conditions.addAll(contains(filterCriteria.externalReferenceId(), BUSINESS_TERM.EXTERNAL_REF_ID));
            }
            if (StringUtils.hasLength(filterCriteria.definition())) {
                conditions.addAll(contains(filterCriteria.definition(), BUSINESS_TERM.DEFINITION));
            }
            if (StringUtils.hasLength(filterCriteria.comment())) {
                conditions.addAll(contains(filterCriteria.comment(), BUSINESS_TERM.COMMENT));
            }
            boolean byContext = filterCriteria.businessContextIdList() != null && !filterCriteria.businessContextIdList().isEmpty();
            boolean byRelease = filterCriteria.releaseIdList() != null && !filterCriteria.releaseIdList().isEmpty();
            if (byContext || byRelease) {
                // One BIE has to meet both choices (as in Where Used), not one BIE the branch and another the context.
                var contexts = byContext ? valueOf(filterCriteria.businessContextIdList()) : null;
                var releases = byRelease ? valueOf(filterCriteria.releaseIdList()) : null;
                var bbieOwner = selectOne().from(BCC_BIZTERM)
                        .join(BBIE_BIZTERM).on(BBIE_BIZTERM.BCC_BIZTERM_ID.eq(BCC_BIZTERM.BCC_BIZTERM_ID))
                        .join(BBIE).on(BBIE.BBIE_ID.eq(BBIE_BIZTERM.BBIE_ID))
                        .where(BCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID))
                        .and(ownedBy(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID, contexts, releases));
                var asbieOwner = selectOne().from(ASCC_BIZTERM)
                        .join(ASBIE_BIZTERM).on(ASBIE_BIZTERM.ASCC_BIZTERM_ID.eq(ASCC_BIZTERM.ASCC_BIZTERM_ID))
                        .join(ASBIE).on(ASBIE.ASBIE_ID.eq(ASBIE_BIZTERM.ASBIE_ID))
                        .where(ASCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID))
                        .and(ownedBy(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID, contexts, releases));
                conditions.add(exists(bbieOwner).or(exists(asbieOwner)));
            }
            if (filterCriteria.updaterLoginIdList() != null && !filterCriteria.updaterLoginIdList().isEmpty()) {
                conditions.add(updaterTable().LOGIN_ID.in(filterCriteria.updaterLoginIdList()));
            }
            if (filterCriteria.lastUpdatedTimestampRange() != null) {
                if (filterCriteria.lastUpdatedTimestampRange().after() != null) {
                    conditions.add(BUSINESS_TERM.LAST_UPDATE_TIMESTAMP.greaterOrEqual(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().after().getTime()).toLocalDateTime()));
                }
                if (filterCriteria.lastUpdatedTimestampRange().before() != null) {
                    conditions.add(BUSINESS_TERM.LAST_UPDATE_TIMESTAMP.lessThan(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().before().getTime()).toLocalDateTime()));
                }
            }

            return conditions;
        }

        public List<SortField<?>> sortFields(PageRequest pageRequest) {
            List<SortField<?>> sortFields = new ArrayList<>();

            for (Sort sort : pageRequest.sorts()) {
                Field field;
                if ("relevance".equals(sort.field())) {
                    // The most BIEs with exactly the business contexts of this one, then the most that share one, then the most BIEs.
                    for (Field<?> part : List.of(field(name(SAME_CONTEXT_COUNT)), field(name(SHARED_CONTEXT_COUNT)),
                            field(name(USED_ON_COMPONENT_COUNT)))) {
                        sortFields.add(sort.direction() == DESC ? part.desc() : part.asc());
                    }
                    continue;
                }
                switch (sort.field()) {
                    case "businessTerm":
                        field = BUSINESS_TERM.BUSINESS_TERM_;
                        break;

                    case "externalReferenceUri":
                        field = BUSINESS_TERM.EXTERNAL_REF_URI;
                        break;

                    case "externalReferenceId":
                        field = BUSINESS_TERM.EXTERNAL_REF_ID;
                        break;

                    case "definition":
                        field = BUSINESS_TERM.DEFINITION;
                        break;

                    case "comment":
                        field = BUSINESS_TERM.COMMENT;
                        break;

                    case "lastUpdateTimestamp":
                        field = BUSINESS_TERM.LAST_UPDATE_TIMESTAMP;
                        break;

                    case "usedOnComponentCount":
                        field = field(name(USED_ON_COMPONENT_COUNT));
                        break;

                    default:
                        continue;
                }

                if (sort.direction() == DESC) {
                    sortFields.add(field.desc());
                } else {
                    sortFields.add(field.asc());
                }
            }

            return sortFields;
        }

        public List<BusinessTermListEntryRecord> fetch(
                SelectOrderByStep<?> conditionStep, PageRequest pageRequest, List<SortField<?>> searchOrder) {
            var sortFields = sortFields(pageRequest);
            if (sortFields.isEmpty()) {
                sortFields = searchOrder;
            }
            SelectFinalStep<? extends Record> finalStep;
            if (sortFields == null || sortFields.isEmpty()) {
                if (pageRequest.isPagination()) {
                    finalStep = conditionStep.limit(pageRequest.pageOffset(), pageRequest.pageSize());
                } else {
                    finalStep = conditionStep;
                }
            } else {
                if (pageRequest.isPagination()) {
                    finalStep = conditionStep.orderBy(sortFields)
                            .limit(pageRequest.pageOffset(), pageRequest.pageSize());
                } else {
                    finalStep = conditionStep.orderBy(sortFields);
                }
            }
            return finalStep.fetch(mapper());
        }

        private RecordMapper<org.jooq.Record, BusinessTermListEntryRecord> mapper() {
            return record -> new BusinessTermListEntryRecord(
                    new BusinessTermId(record.get(BUSINESS_TERM.BUSINESS_TERM_ID).toBigInteger()),
                    new Guid(record.get(BUSINESS_TERM.GUID)),
                    record.get(BUSINESS_TERM.BUSINESS_TERM_),
                    record.get(BUSINESS_TERM.DEFINITION),
                    record.get(BUSINESS_TERM.COMMENT),
                    record.get(BUSINESS_TERM.EXTERNAL_REF_ID),
                    record.get(BUSINESS_TERM.EXTERNAL_REF_URI),
                    new WhoAndWhen(
                            fetchCreatorSummary(record),
                            toDate(record.get(BUSINESS_TERM.CREATION_TIMESTAMP))
                    ),
                    new WhoAndWhen(
                            fetchUpdaterSummary(record),
                            toDate(record.get(BUSINESS_TERM.LAST_UPDATE_TIMESTAMP))
                    ),
                    Boolean.TRUE.equals(record.get("used", Boolean.class)),
                    record.get(USED_ON_COMPONENT_COUNT, Integer.class) != null
                            ? record.get(USED_ON_COMPONENT_COUNT, Integer.class) : 0,
                    record.get(SHARED_CONTEXT_COUNT, Integer.class) != null ? record.get(SHARED_CONTEXT_COUNT, Integer.class) : 0,
                    record.get(SAME_CONTEXT_COUNT, Integer.class) != null ? record.get(SAME_CONTEXT_COUNT, Integer.class) : 0
            );
        }
    }

    @Override
    public ResultAndCount<BusinessTermListEntryRecord> getBusinessTermListByAssignedBieList(
            BusinessTermListFilterCriteria filterCriteria, PageRequest pageRequest) {

        var queryBuilder = new GetBusinessTermListQueryBuilder(filterCriteria);
        SelectOrderByStep where = null;
        if (!filterCriteria.byAssignedAsbieIdList().isEmpty()) {
            List<Condition> conditions = queryBuilder.conditions(filterCriteria);
            conditions.add(ASBIE_BIZTERM.ASBIE_ID.in(valueOf(filterCriteria.byAssignedAsbieIdList())));
            SelectOrderByStep asbieSelect = queryBuilder.select()
                    .join(ASCC_BIZTERM).on(ASCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID))
                    .join(ASBIE_BIZTERM).on(ASBIE_BIZTERM.ASCC_BIZTERM_ID.eq(ASCC_BIZTERM.ASCC_BIZTERM_ID))
                    .where(conditions);
            where = (where != null) ? where.union(asbieSelect) : asbieSelect;
        }
        if (!filterCriteria.byAssignedBbieIdList().isEmpty()) {
            List<Condition> conditions = queryBuilder.conditions(filterCriteria);
            conditions.add(BBIE_BIZTERM.BBIE_ID.in(valueOf(filterCriteria.byAssignedBbieIdList())));
            SelectOrderByStep bbieSelect = queryBuilder.select()
                    .join(BCC_BIZTERM).on(BCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID))
                    .join(BBIE_BIZTERM).on(BBIE_BIZTERM.BCC_BIZTERM_ID.eq(BCC_BIZTERM.BCC_BIZTERM_ID))
                    .where(conditions);
            where = (where != null) ? where.union(bbieSelect) : bbieSelect;
        }
        int count = dslContext().fetchCount(where);
        List<BusinessTermListEntryRecord> result = queryBuilder.fetch(where, pageRequest, List.of());
        return new ResultAndCount(result, count);
    }

    @Override
    public boolean checkUniqueness(String businessTerm, String externalReferenceUri) {
        return checkUniqueness(null, businessTerm, externalReferenceUri);
    }

    @Override
    public boolean checkUniqueness(BusinessTermId businessTermId, String businessTerm, String externalReferenceUri) {

        if (!hasLength(businessTerm)) {
            throw new IllegalArgumentException("`businessTerm` parameter must not be empty.");
        }

        if (!hasLength(externalReferenceUri)) {
            throw new IllegalArgumentException("`externalReferenceUri` parameter must not be empty.");
        }

        List<Condition> conditions = new ArrayList<>();
        conditions.add(BUSINESS_TERM.BUSINESS_TERM_.eq(businessTerm));
        conditions.add(BUSINESS_TERM.EXTERNAL_REF_URI.eq(externalReferenceUri));
        if (businessTermId != null) {
            conditions.add(BUSINESS_TERM.BUSINESS_TERM_ID.ne(valueOf(businessTermId)));
        }

        return dslContext().selectCount()
                .from(BUSINESS_TERM)
                .where(conditions)
                .fetchOneInto(Integer.class) == 0;
    }

    @Override
    public BusinessTermDetailsRecord getBusinessTermDetails(BusinessTermId businessTermId) {

        if (businessTermId == null) {
            return null;
        }

        var queryBuilder = new GetBusinessTermDetailsQueryBuilder();
        return queryBuilder.select()
                .where(BUSINESS_TERM.BUSINESS_TERM_ID.eq(valueOf(businessTermId)))
                .fetchOne(queryBuilder.mapper());
    }

    private class GetBusinessTermDetailsQueryBuilder {

        SelectOnConditionStep<? extends org.jooq.Record> select() {
            return dslContext().select(concat(fields(
                            BUSINESS_TERM.BUSINESS_TERM_ID,
                            BUSINESS_TERM.GUID,
                            BUSINESS_TERM.BUSINESS_TERM_,
                            BUSINESS_TERM.DEFINITION,
                            BUSINESS_TERM.COMMENT,
                            BUSINESS_TERM.EXTERNAL_REF_ID,
                            BUSINESS_TERM.EXTERNAL_REF_URI,
                            BUSINESS_TERM.CREATION_TIMESTAMP,
                            BUSINESS_TERM.LAST_UPDATE_TIMESTAMP,
                            usedField()
                    ), creatorFields(), updaterFields()))
                    .from(BUSINESS_TERM)
                    .join(creatorTable()).on(BUSINESS_TERM.CREATED_BY.eq(creatorTablePk()))
                    .join(updaterTable()).on(BUSINESS_TERM.LAST_UPDATED_BY.eq(updaterTablePk()));
        }

        private RecordMapper<org.jooq.Record, BusinessTermDetailsRecord> mapper() {
            return record -> new BusinessTermDetailsRecord(
                    new BusinessTermId(record.get(BUSINESS_TERM.BUSINESS_TERM_ID).toBigInteger()),
                    new Guid(record.get(BUSINESS_TERM.GUID)),
                    record.get(BUSINESS_TERM.BUSINESS_TERM_),
                    record.get(BUSINESS_TERM.DEFINITION),
                    record.get(BUSINESS_TERM.COMMENT),
                    record.get(BUSINESS_TERM.EXTERNAL_REF_ID),
                    record.get(BUSINESS_TERM.EXTERNAL_REF_URI),
                    new WhoAndWhen(
                            fetchCreatorSummary(record),
                            toDate(record.get(BUSINESS_TERM.CREATION_TIMESTAMP))
                    ),
                    new WhoAndWhen(
                            fetchUpdaterSummary(record),
                            toDate(record.get(BUSINESS_TERM.LAST_UPDATE_TIMESTAMP))
                    ),
                    Boolean.TRUE.equals(record.get("used", Boolean.class))
            );
        }
    }

    @Override
    public List<BusinessTermUsageRecord> getBusinessTermUsageList(BusinessTermId businessTermId) {
        return fetchUsages(
                ASCC_BIZTERM.BUSINESS_TERM_ID.eq(valueOf(businessTermId)),
                BCC_BIZTERM.BUSINESS_TERM_ID.eq(valueOf(businessTermId)));
    }

    /**
     * The top-level BIEs with the nodes that the assignments of the conditions are on, the most recently updated first.
     * The conditions may use the ASCC_BIZTERM and ASCC tables (asbieCondition) and the BCC_BIZTERM and BCC tables (bbieCondition).
     */
    private List<BusinessTermUsageRecord> fetchUsages(Condition asbieCondition, Condition bbieCondition) {
        var topAsbiep = ASBIEP.as("top_asbiep");
        var topAsccpManifest = ASCCP_MANIFEST.as("top_asccp_manifest");
        var topAsccp = ASCCP.as("top_asccp");

        var nodeAsbiep = ASBIEP.as("node_asbiep");
        var nodeAsccManifest = ASCC_MANIFEST.as("node_ascc_manifest");
        var nodeAsccpManifest = ASCCP_MANIFEST.as("node_asccp_manifest");
        var nodeAsccp = ASCCP.as("node_asccp");

        var nodeBbiep = BBIEP.as("node_bbiep");
        var nodeBccManifest = BCC_MANIFEST.as("node_bcc_manifest");
        var nodeBccpManifest = BCCP_MANIFEST.as("node_bccp_manifest");
        var nodeBccp = BCCP.as("node_bccp");

        List<Field<?>> topLevelFields = Arrays.asList(
                TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID,
                TOP_LEVEL_ASBIEP.VERSION,
                TOP_LEVEL_ASBIEP.STATE,
                TOP_LEVEL_ASBIEP.RELEASE_ID,
                RELEASE.RELEASE_NUM,
                TOP_LEVEL_ASBIEP.LAST_UPDATE_TIMESTAMP.as("top_level_last_update_timestamp"),
                topAsccp.PROPERTY_TERM.as("top_level_property_term"),
                topAsbiep.DISPLAY_NAME.as("top_level_display_name"));

        var asbieSelect = dslContext().select(concat(fields(
                        inline("ASBIE").as("bie_type"),
                        ASBIE_BIZTERM.ASBIE_BIZTERM_ID.as("assigned_business_term_id"),
                        ASBIE_BIZTERM.TYPE_CODE.as("type_code"),
                        ASBIE_BIZTERM.PRIMARY_INDICATOR.as("primary_indicator"),
                        ASBIE.ASBIE_ID.as("bie_id"),
                        ASBIE.PATH.as("bie_path"),
                        ASBIE.HASH_PATH.as("bie_hash_path"),
                        nodeAsccp.PROPERTY_TERM.as("node_name"),
                        nodeAsbiep.DISPLAY_NAME.as("node_display_name")
                ), topLevelFields.stream(), ownerFields(), updaterFields()))
                .from(ASBIE_BIZTERM)
                .join(ASCC_BIZTERM).on(ASBIE_BIZTERM.ASCC_BIZTERM_ID.eq(ASCC_BIZTERM.ASCC_BIZTERM_ID))
                .join(ASCC).on(ASCC_BIZTERM.ASCC_ID.eq(ASCC.ASCC_ID))
                .join(ASBIE).on(ASBIE_BIZTERM.ASBIE_ID.eq(ASBIE.ASBIE_ID))
                .leftJoin(nodeAsbiep).on(ASBIE.TO_ASBIEP_ID.eq(nodeAsbiep.ASBIEP_ID))
                .leftJoin(nodeAsccManifest).on(ASBIE.BASED_ASCC_MANIFEST_ID.eq(nodeAsccManifest.ASCC_MANIFEST_ID))
                .leftJoin(nodeAsccpManifest).on(nodeAsccManifest.TO_ASCCP_MANIFEST_ID.eq(nodeAsccpManifest.ASCCP_MANIFEST_ID))
                .leftJoin(nodeAsccp).on(nodeAsccpManifest.ASCCP_ID.eq(nodeAsccp.ASCCP_ID))
                .join(TOP_LEVEL_ASBIEP).on(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID.eq(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID))
                .join(RELEASE).on(TOP_LEVEL_ASBIEP.RELEASE_ID.eq(RELEASE.RELEASE_ID))
                .join(ownerTable()).on(TOP_LEVEL_ASBIEP.OWNER_USER_ID.eq(ownerTablePk()))
                .join(updaterTable()).on(TOP_LEVEL_ASBIEP.LAST_UPDATED_BY.eq(updaterTablePk()))
                .join(topAsbiep).on(TOP_LEVEL_ASBIEP.ASBIEP_ID.eq(topAsbiep.ASBIEP_ID))
                .join(topAsccpManifest).on(topAsbiep.BASED_ASCCP_MANIFEST_ID.eq(topAsccpManifest.ASCCP_MANIFEST_ID))
                .join(topAsccp).on(topAsccpManifest.ASCCP_ID.eq(topAsccp.ASCCP_ID))
                .where(asbieCondition);

        var bbieSelect = dslContext().select(concat(fields(
                        inline("BBIE").as("bie_type"),
                        BBIE_BIZTERM.BBIE_BIZTERM_ID.as("assigned_business_term_id"),
                        BBIE_BIZTERM.TYPE_CODE.as("type_code"),
                        BBIE_BIZTERM.PRIMARY_INDICATOR.as("primary_indicator"),
                        BBIE.BBIE_ID.as("bie_id"),
                        BBIE.PATH.as("bie_path"),
                        BBIE.HASH_PATH.as("bie_hash_path"),
                        nodeBccp.PROPERTY_TERM.as("node_name"),
                        nodeBbiep.DISPLAY_NAME.as("node_display_name")
                ), topLevelFields.stream(), ownerFields(), updaterFields()))
                .from(BBIE_BIZTERM)
                .join(BCC_BIZTERM).on(BBIE_BIZTERM.BCC_BIZTERM_ID.eq(BCC_BIZTERM.BCC_BIZTERM_ID))
                .join(BCC).on(BCC_BIZTERM.BCC_ID.eq(BCC.BCC_ID))
                .join(BBIE).on(BBIE_BIZTERM.BBIE_ID.eq(BBIE.BBIE_ID))
                .leftJoin(nodeBbiep).on(BBIE.TO_BBIEP_ID.eq(nodeBbiep.BBIEP_ID))
                .leftJoin(nodeBccManifest).on(BBIE.BASED_BCC_MANIFEST_ID.eq(nodeBccManifest.BCC_MANIFEST_ID))
                .leftJoin(nodeBccpManifest).on(nodeBccManifest.TO_BCCP_MANIFEST_ID.eq(nodeBccpManifest.BCCP_MANIFEST_ID))
                .leftJoin(nodeBccp).on(nodeBccpManifest.BCCP_ID.eq(nodeBccp.BCCP_ID))
                .join(TOP_LEVEL_ASBIEP).on(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID.eq(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID))
                .join(RELEASE).on(TOP_LEVEL_ASBIEP.RELEASE_ID.eq(RELEASE.RELEASE_ID))
                .join(ownerTable()).on(TOP_LEVEL_ASBIEP.OWNER_USER_ID.eq(ownerTablePk()))
                .join(updaterTable()).on(TOP_LEVEL_ASBIEP.LAST_UPDATED_BY.eq(updaterTablePk()))
                .join(topAsbiep).on(TOP_LEVEL_ASBIEP.ASBIEP_ID.eq(topAsbiep.ASBIEP_ID))
                .join(topAsccpManifest).on(topAsbiep.BASED_ASCCP_MANIFEST_ID.eq(topAsccpManifest.ASCCP_MANIFEST_ID))
                .join(topAsccp).on(topAsccpManifest.ASCCP_ID.eq(topAsccp.ASCCP_ID))
                .where(bbieCondition);

        // The assigned nodes, grouped by the top-level BIE they belong to .
        Map<BigInteger, List<Record>> rowsByTopLevel = new LinkedHashMap<>();
        for (Record row : asbieSelect.unionAll(bbieSelect).fetch()) {
            rowsByTopLevel.computeIfAbsent(
                    row.get(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID).toBigInteger(), k -> new ArrayList<>()).add(row);
        }

        // The business contexts of those BIEs, in the order that they were assigned, as the BIE editor shows them.
        Map<BigInteger, List<BusinessContextSummaryRecord>> businessContexts = new HashMap<>();
        if (!rowsByTopLevel.isEmpty()) {
            dslContext().select(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID, BIZ_CTX.BIZ_CTX_ID, BIZ_CTX.GUID, BIZ_CTX.NAME)
                    .from(BIZ_CTX_ASSIGNMENT)
                    .join(BIZ_CTX).on(BIZ_CTX_ASSIGNMENT.BIZ_CTX_ID.eq(BIZ_CTX.BIZ_CTX_ID))
                    .where(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID.in(
                            rowsByTopLevel.keySet().stream().map(ULong::valueOf).toList()))
                    .orderBy(BIZ_CTX_ASSIGNMENT.BIZ_CTX_ASSIGNMENT_ID)
                    .forEach(row -> businessContexts
                            .computeIfAbsent(row.get(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID).toBigInteger(), k -> new ArrayList<>())
                            .add(new BusinessContextSummaryRecord(
                                    new BusinessContextId(row.get(BIZ_CTX.BIZ_CTX_ID).toBigInteger()),
                                    new Guid(row.get(BIZ_CTX.GUID)), row.get(BIZ_CTX.NAME))));
        }

        List<BusinessTermUsageRecord> result = new ArrayList<>();
        for (var entry : rowsByTopLevel.entrySet()) {
            Record first = entry.getValue().get(0);

            Map<String, BusinessTermUsageNodeRecord> nodes = new LinkedHashMap<>();
            for (Record row : entry.getValue()) {
                String bieType = row.get("bie_type", String.class);
                BigInteger bieId = row.get("bie_id", BigInteger.class);
                nodes.computeIfAbsent(bieType + "-" + bieId, k -> new BusinessTermUsageNodeRecord(
                        bieType, bieId, row.get("bie_path", String.class), row.get("bie_hash_path", String.class),
                        row.get("node_name", String.class), row.get("node_display_name", String.class),
                        new ArrayList<>()))
                        .assignments().add(new BusinessTermUsageNodeRecord.Assignment(
                                new BusinessTermId(row.get("assigned_business_term_id", BigInteger.class)),
                                row.get("type_code", String.class),
                                (byte) 1 == row.get("primary_indicator", Byte.class)));
            }

            result.add(new BusinessTermUsageRecord(
                    new TopLevelAsbiepId(entry.getKey()),
                    first.get("top_level_property_term", String.class),
                    first.get("top_level_display_name", String.class),
                    first.get(TOP_LEVEL_ASBIEP.VERSION),
                    BieState.valueOf(first.get(TOP_LEVEL_ASBIEP.STATE)),
                    new ReleaseId(first.get(TOP_LEVEL_ASBIEP.RELEASE_ID).toBigInteger()),
                    first.get(RELEASE.RELEASE_NUM),
                    fetchOwnerSummary(first),
                    new WhoAndWhen(
                            fetchUpdaterSummary(first),
                            toDate(first.get("top_level_last_update_timestamp", LocalDateTime.class))),
                    businessContexts.getOrDefault(entry.getKey(), List.of()),
                    new ArrayList<>(nodes.values())));
        }
        // The most recently updated top-level BIE first.
        result.sort(java.util.Comparator.comparing(
                (BusinessTermUsageRecord usage) -> usage.lastUpdated().when(),
                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        return result;
    }

    @Override
    public ResultAndCount<AssignedBusinessTermListEntryRecord> getAssignedBusinessTermList(
            AssignedBusinessTermListFilterCriteria filterCriteria, PageRequest pageRequest) {

        var queryBuilder = new GetAssignedBusinessTermListQueryBuilder(filterCriteria);
        var where = queryBuilder.select();
        int count = dslContext().fetchCount(where);
        List<AssignedBusinessTermListEntryRecord> result = queryBuilder.fetch(where, pageRequest);
        return new ResultAndCount(result, count);
    }

    private class GetAssignedBusinessTermListQueryBuilder {

        private AssignedBusinessTermListFilterCriteria filterCriteria;

        public GetAssignedBusinessTermListQueryBuilder(AssignedBusinessTermListFilterCriteria filterCriteria) {
            this.filterCriteria = filterCriteria;
        }

        SelectOrderByStep<? extends org.jooq.Record> select() {

            SelectOrderByStep select = null;

            if (filterCriteria.bieTypeList() == null || filterCriteria.bieTypeList().isEmpty() ||
                    filterCriteria.bieTypeList().contains("ASBIE")) {
                var queryBuilder = new AsbieAssignedBusinessTermListQueryBuilder(filterCriteria);
                var where = queryBuilder.select().where(queryBuilder.conditions());
                select = (select != null) ? select.union(where) : where;
            }
            if (filterCriteria.bieTypeList() == null || filterCriteria.bieTypeList().isEmpty() ||
                    filterCriteria.bieTypeList().contains("BBIE")) {
                var queryBuilder = new BbieAssignedBusinessTermListQueryBuilder(filterCriteria);
                var where = queryBuilder.select().where(queryBuilder.conditions());
                select = (select != null) ? select.union(where) : where;
            }

            return select;
        }

        public List<SortField<?>> sortFields(PageRequest pageRequest) {
            List<SortField<?>> sortFields = new ArrayList<>();

            for (Sort sort : pageRequest.sorts()) {
                Field field;
                switch (sort.field()) {
                    case "bieType":
                        field = field("bie_type");
                        break;

                    case "bieDen":
                        field = field("den");
                        break;

                    case "businessTerm":
                        field = BUSINESS_TERM.BUSINESS_TERM_;
                        break;

                    case "primaryIndicator":
                        field = field("primary_indicator");
                        break;

                    case "externalReferenceUri":
                        field = field("external_reference_uri");
                        break;

                    case "externalReferenceId":
                        field = field("external_reference_id");
                        break;

                    case "typeCode":
                        field = field("type_code");
                        break;

                    case "creationTimestamp":
                        field = field("creation_timestamp");
                        break;

                    case "assignedBizTermId":
                        field = field("assigned_business_term_id");
                        break;

                    case "lastUpdateTimestamp":
                        field = field("last_update_timestamp");
                        break;

                    default:
                        continue;
                }

                if (sort.direction() == DESC) {
                    sortFields.add(field.desc());
                } else {
                    sortFields.add(field.asc());
                }
            }

            return sortFields;
        }

        public List<AssignedBusinessTermListEntryRecord> fetch(
                SelectOrderByStep<?> conditionStep, PageRequest pageRequest) {
            var sortFields = sortFields(pageRequest);
            if (sortFields.isEmpty() && isRanked(filterCriteria.bieDen())) {
                // The closest DENs first when a search is not sorted by the user.
                sortFields = List.of(field("score").desc(), field("den").asc());
            }
            SelectFinalStep<? extends Record> finalStep;
            if (sortFields == null || sortFields.isEmpty()) {
                if (pageRequest.isPagination()) {
                    finalStep = conditionStep.limit(pageRequest.pageOffset(), pageRequest.pageSize());
                } else {
                    finalStep = conditionStep;
                }
            } else {
                if (pageRequest.isPagination()) {
                    finalStep = conditionStep.orderBy(sortFields)
                            .limit(pageRequest.pageOffset(), pageRequest.pageSize());
                } else {
                    finalStep = conditionStep.orderBy(sortFields);
                }
            }
            return finalStep.fetch(mapper());
        }

        private RecordMapper<org.jooq.Record, AssignedBusinessTermListEntryRecord> mapper() {
            return record -> {
                return new AssignedBusinessTermListEntryRecord(
                        new BusinessTermId(record.get("assigned_business_term_id", BigInteger.class)),
                        record.getValue("bie_id", BigInteger.class),
                        record.getValue("bie_type", String.class),
                        record.getValue("den", String.class),
                        (byte) 1 == record.getValue("primary_indicator", Byte.class),
                        record.getValue("type_code", String.class),
                        record.getValue("business_term_id", BigInteger.class),
                        record.getValue("business_term", String.class),
                        record.getValue("definition", String.class),
                        record.getValue("comment", String.class),
                        record.getValue("external_reference_id", String.class),
                        record.getValue("external_reference_uri", String.class),
                        Collections.emptyList(),
                        new WhoAndWhen(
                                fetchCreatorSummary(record),
                                toDate(record.getValue("creation_timestamp", LocalDateTime.class))
                        ),
                        new WhoAndWhen(
                                fetchUpdaterSummary(record),
                                toDate(record.getValue("last_update_timestamp", LocalDateTime.class))
                        )
                );
            };
        }
    }

    /** The score of a search of the assigned terms by DEN; no field when the matches have no score. */
    private Stream<Field<?>> searchScoreFields(String query, Field<String> den, Field<String> propertyTerm) {
        return isRanked(query)
                ? Stream.of(NameMatchScore.of(query.trim(), den, propertyTerm).toField().as("score"))
                : Stream.empty();
    }

    private class AsbieAssignedBusinessTermListQueryBuilder {

        private AssignedBusinessTermListFilterCriteria filterCriteria;

        public AsbieAssignedBusinessTermListQueryBuilder(AssignedBusinessTermListFilterCriteria filterCriteria) {
            this.filterCriteria = filterCriteria;
        }

        SelectOnConditionStep<? extends org.jooq.Record> select() {
            return dslContext().select(concat(fields(
                            inline("ASBIE").as("bie_type"),
                            ASBIE_BIZTERM.ASBIE_BIZTERM_ID.as("assigned_business_term_id"),
                            ASBIE_BIZTERM.ASBIE_ID.as("bie_id"),
                            ASBIE_BIZTERM.PRIMARY_INDICATOR.as("primary_indicator"),
                            ASBIE_BIZTERM.TYPE_CODE.as("type_code"),
                            ASCC_MANIFEST.DEN.as("den"),
                            BUSINESS_TERM.BUSINESS_TERM_ID,
                            BUSINESS_TERM.BUSINESS_TERM_,
                            BUSINESS_TERM.DEFINITION,
                            BUSINESS_TERM.COMMENT,
                            BUSINESS_TERM.EXTERNAL_REF_ID.as("external_reference_id"),
                            BUSINESS_TERM.EXTERNAL_REF_URI.as("external_reference_uri"),
                            RELEASE.RELEASE_ID,
                            RELEASE.RELEASE_NUM,
                            ASBIE_BIZTERM.CREATION_TIMESTAMP.as("creation_timestamp"),
                            ASBIE_BIZTERM.LAST_UPDATE_TIMESTAMP.as("last_update_timestamp")
                    ), creatorFields(), updaterFields(),
                            searchScoreFields(filterCriteria.bieDen(), ASCC_MANIFEST.DEN, ASCCP.PROPERTY_TERM)))
                    .from(ASBIE_BIZTERM)
                    .join(ASCC_BIZTERM).on(ASBIE_BIZTERM.ASCC_BIZTERM_ID.eq(ASCC_BIZTERM.ASCC_BIZTERM_ID))
                    .join(ASCC).on(ASCC_BIZTERM.ASCC_ID.eq(ASCC.ASCC_ID))
                    .join(BUSINESS_TERM).on(and(
                            ASCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID)
                    ))
//               next 3 joins to get release information
                    .join(ASBIE).on(ASBIE_BIZTERM.ASBIE_ID.eq(ASBIE.ASBIE_ID))
                    .join(ASCC_MANIFEST).on(ASBIE.BASED_ASCC_MANIFEST_ID.eq(ASCC_MANIFEST.ASCC_MANIFEST_ID))
                    .join(RELEASE).on(ASCC_MANIFEST.RELEASE_ID.eq(RELEASE.RELEASE_ID))
                    .join(ASCCP_MANIFEST).on(ASCC_MANIFEST.TO_ASCCP_MANIFEST_ID.eq(ASCCP_MANIFEST.ASCCP_MANIFEST_ID))
                    .join(ASCCP).on(ASCCP_MANIFEST.ASCCP_ID.eq(ASCCP.ASCCP_ID))
//              next joins to get user information
                    .join(creatorTable()).on(ASBIE_BIZTERM.CREATED_BY.eq(creatorTablePk()))
                    .join(updaterTable()).on(ASBIE_BIZTERM.LAST_UPDATED_BY.eq(updaterTablePk()));
        }

        public List<Condition> conditions() {
            List<Condition> conditions = new ArrayList<>();

            if (filterCriteria.assignedBusinessTermId() != null) {
                conditions.add(ASBIE_BIZTERM.ASBIE_BIZTERM_ID.eq(ULong.valueOf(filterCriteria.assignedBusinessTermId())));
            }
            if (hasLength(filterCriteria.businessTerm())) {
                conditions.addAll(contains(filterCriteria.businessTerm(), BUSINESS_TERM.BUSINESS_TERM_));
            }
            if (hasLength(filterCriteria.externalReferenceUri())) {
                conditions.addAll(contains(filterCriteria.externalReferenceUri(), BUSINESS_TERM.EXTERNAL_REF_URI));
            }
            if (filterCriteria.bieId() != null) {
                conditions.add(ASBIE.ASBIE_ID.eq(ULong.valueOf(filterCriteria.bieId())));
            }
            if (hasLength(filterCriteria.bieDen())) {
                conditions.addAll(ContainsFilterBuilder.containsName(filterCriteria.bieDen(), ASCC_MANIFEST.DEN));
            }
            if (filterCriteria.primaryIndicator() != null) {
                conditions.add(ASBIE_BIZTERM.PRIMARY_INDICATOR.eq((byte) (filterCriteria.primaryIndicator() ? 1 : 0)));
            }
            if (hasLength(filterCriteria.typeCode())) {
                conditions.add(ASBIE_BIZTERM.TYPE_CODE.contains(filterCriteria.typeCode()));
            }
            if (filterCriteria.updaterLoginIdList() != null && !filterCriteria.updaterLoginIdList().isEmpty()) {
                conditions.add(updaterTable().LOGIN_ID.in(filterCriteria.updaterLoginIdList()));
            }
            if (filterCriteria.lastUpdatedTimestampRange() != null) {
                if (filterCriteria.lastUpdatedTimestampRange().after() != null) {
                    conditions.add(ASBIE_BIZTERM.LAST_UPDATE_TIMESTAMP.greaterOrEqual(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().after().getTime()).toLocalDateTime()));
                }
                if (filterCriteria.lastUpdatedTimestampRange().before() != null) {
                    conditions.add(ASBIE_BIZTERM.LAST_UPDATE_TIMESTAMP.lessThan(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().before().getTime()).toLocalDateTime()));
                }
            }
            return conditions;
        }

    }

    private class BbieAssignedBusinessTermListQueryBuilder {

        private AssignedBusinessTermListFilterCriteria filterCriteria;

        public BbieAssignedBusinessTermListQueryBuilder(AssignedBusinessTermListFilterCriteria filterCriteria) {
            this.filterCriteria = filterCriteria;
        }

        SelectOnConditionStep<? extends org.jooq.Record> select() {
            return dslContext().select(concat(fields(
                            inline("BBIE").as("bie_type"),
                            BBIE_BIZTERM.BBIE_BIZTERM_ID.as("assigned_business_term_id"),
                            BBIE_BIZTERM.BBIE_ID.as("bie_id"),
                            BBIE_BIZTERM.PRIMARY_INDICATOR.as("primary_indicator"),
                            BBIE_BIZTERM.TYPE_CODE.as("type_code"),
                            BCC_MANIFEST.DEN.as("den"),
                            BUSINESS_TERM.BUSINESS_TERM_ID,
                            BUSINESS_TERM.BUSINESS_TERM_,
                            BUSINESS_TERM.DEFINITION,
                            BUSINESS_TERM.COMMENT,
                            BUSINESS_TERM.EXTERNAL_REF_ID.as("external_reference_id"),
                            BUSINESS_TERM.EXTERNAL_REF_URI.as("external_reference_uri"),
                            RELEASE.RELEASE_ID,
                            RELEASE.RELEASE_NUM,
                            BBIE_BIZTERM.CREATION_TIMESTAMP.as("creation_timestamp"),
                            BBIE_BIZTERM.LAST_UPDATE_TIMESTAMP.as("last_update_timestamp")
                    ), creatorFields(), updaterFields(),
                            searchScoreFields(filterCriteria.bieDen(), BCC_MANIFEST.DEN, BCCP.PROPERTY_TERM)))
                    .from(BBIE_BIZTERM)
                    .join(BCC_BIZTERM).on(BBIE_BIZTERM.BCC_BIZTERM_ID.eq(BCC_BIZTERM.BCC_BIZTERM_ID))
                    .join(BCC).on(BCC_BIZTERM.BCC_ID.eq(BCC.BCC_ID))
                    .join(BUSINESS_TERM).on(and(
                            BCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID)
                    ))
//               next 3 joins to get release information
                    .join(BBIE).on(BBIE_BIZTERM.BBIE_ID.eq(BBIE.BBIE_ID))
                    .join(BCC_MANIFEST).on(BBIE.BASED_BCC_MANIFEST_ID.eq(BCC_MANIFEST.BCC_MANIFEST_ID))
                    .join(RELEASE).on(BCC_MANIFEST.RELEASE_ID.eq(RELEASE.RELEASE_ID))
                    .join(BCCP_MANIFEST).on(BCC_MANIFEST.TO_BCCP_MANIFEST_ID.eq(BCCP_MANIFEST.BCCP_MANIFEST_ID))
                    .join(BCCP).on(BCCP_MANIFEST.BCCP_ID.eq(BCCP.BCCP_ID))
//              next joins to get user information
                    .join(creatorTable()).on(BBIE_BIZTERM.CREATED_BY.eq(creatorTablePk()))
                    .join(updaterTable()).on(BBIE_BIZTERM.LAST_UPDATED_BY.eq(updaterTablePk()));
        }

        public List<Condition> conditions() {
            List<Condition> conditions = new ArrayList<>();

            if (filterCriteria.assignedBusinessTermId() != null) {
                conditions.add(BBIE_BIZTERM.BBIE_BIZTERM_ID.eq(ULong.valueOf(filterCriteria.assignedBusinessTermId())));
            }
            if (hasLength(filterCriteria.businessTerm())) {
                conditions.addAll(contains(filterCriteria.businessTerm(), BUSINESS_TERM.BUSINESS_TERM_));
            }
            if (hasLength(filterCriteria.externalReferenceUri())) {
                conditions.addAll(contains(filterCriteria.externalReferenceUri(), BUSINESS_TERM.EXTERNAL_REF_URI));
            }
            if (filterCriteria.bieId() != null) {
                conditions.add(BBIE.BBIE_ID.eq(ULong.valueOf(filterCriteria.bieId())));
            }
            if (hasLength(filterCriteria.bieDen())) {
                conditions.addAll(ContainsFilterBuilder.containsName(filterCriteria.bieDen(), BCC_MANIFEST.DEN));
            }
            if (filterCriteria.primaryIndicator() != null) {
                conditions.add(BBIE_BIZTERM.PRIMARY_INDICATOR.eq((byte) (filterCriteria.primaryIndicator() ? 1 : 0)));
            }
            if (hasLength(filterCriteria.typeCode())) {
                conditions.add(BBIE_BIZTERM.TYPE_CODE.contains(filterCriteria.typeCode()));
            }
            if (filterCriteria.updaterLoginIdList() != null && !filterCriteria.updaterLoginIdList().isEmpty()) {
                conditions.add(updaterTable().LOGIN_ID.in(filterCriteria.updaterLoginIdList()));
            }
            if (filterCriteria.lastUpdatedTimestampRange() != null) {
                if (filterCriteria.lastUpdatedTimestampRange().after() != null) {
                    conditions.add(BBIE_BIZTERM.LAST_UPDATE_TIMESTAMP.greaterOrEqual(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().after().getTime()).toLocalDateTime()));
                }
                if (filterCriteria.lastUpdatedTimestampRange().before() != null) {
                    conditions.add(BBIE_BIZTERM.LAST_UPDATE_TIMESTAMP.lessThan(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().before().getTime()).toLocalDateTime()));
                }
            }
            return conditions;
        }

    }

    @Override
    public boolean checkAssignmentUniqueness(
            AsbieId asbieId, BusinessTermId businessTermId, String typeCode,
            AsbieBusinessTermId exceptAsbieBusinessTermId) {

        List<Condition> conditions = new ArrayList<>();
        conditions.add(ASBIE_BIZTERM.ASBIE_ID.eq(valueOf(asbieId)));
        conditions.add(ASCC_BIZTERM.BUSINESS_TERM_ID.eq(valueOf(businessTermId)));
        conditions.add((hasLength(typeCode)) ?
                ASBIE_BIZTERM.TYPE_CODE.eq(typeCode) :
                or(ASBIE_BIZTERM.TYPE_CODE.isNull(), ASBIE_BIZTERM.TYPE_CODE.eq("")));
        if (exceptAsbieBusinessTermId != null) {
            conditions.add(ASBIE_BIZTERM.ASBIE_BIZTERM_ID.ne(valueOf(exceptAsbieBusinessTermId)));
        }

        return dslContext().selectCount()
                .from(ASBIE_BIZTERM)
                .join(ASCC_BIZTERM).on(ASBIE_BIZTERM.ASCC_BIZTERM_ID.eq(ASCC_BIZTERM.ASCC_BIZTERM_ID))
                .where(conditions)
                .fetchOneInto(Integer.class) == 0;
    }

    @Override
    public boolean checkAssignmentUniqueness(
            BbieId bbieId, BusinessTermId businessTermId, String typeCode,
            BbieBusinessTermId exceptBbieBusinessTermId) {

        List<Condition> conditions = new ArrayList<>();
        conditions.add(BBIE_BIZTERM.BBIE_ID.eq(valueOf(bbieId)));
        conditions.add(BCC_BIZTERM.BUSINESS_TERM_ID.eq(valueOf(businessTermId)));
        conditions.add((hasLength(typeCode)) ?
                BBIE_BIZTERM.TYPE_CODE.eq(typeCode) :
                or(BBIE_BIZTERM.TYPE_CODE.isNull(), BBIE_BIZTERM.TYPE_CODE.eq("")));
        if (exceptBbieBusinessTermId != null) {
            conditions.add(BBIE_BIZTERM.BBIE_BIZTERM_ID.ne(valueOf(exceptBbieBusinessTermId)));
        }

        return dslContext().selectCount()
                .from(BBIE_BIZTERM)
                .join(BCC_BIZTERM).on(BBIE_BIZTERM.BCC_BIZTERM_ID.eq(BCC_BIZTERM.BCC_BIZTERM_ID))
                .where(conditions)
                .fetchOneInto(Integer.class) == 0;
    }

    @Override
    public AssignedBusinessTermDetailsRecord getAssignedBusinessTermDetails(AsbieBusinessTermId asbieBusinessTermId) {

        var queryBuilder = new GetAssignedAsbieBusinessTermDetailsQueryBuilder();
        return queryBuilder.select()
                .where(ASBIE_BIZTERM.ASBIE_BIZTERM_ID.eq(valueOf(asbieBusinessTermId)))
                .fetchOne(queryBuilder.mapper());
    }

    private class GetAssignedAsbieBusinessTermDetailsQueryBuilder {

        SelectOnConditionStep<? extends org.jooq.Record> select() {
            return dslContext().select(concat(fields(
                            inline("ASBIE").as("bie_type"),
                            ASBIE_BIZTERM.ASBIE_BIZTERM_ID.as("assigned_business_term_id"),
                            ASBIE_BIZTERM.ASBIE_ID.as("bie_id"),
                            ASBIE_BIZTERM.PRIMARY_INDICATOR.as("primary_indicator"),
                            ASBIE_BIZTERM.TYPE_CODE.as("type_code"),
                            ASCC_MANIFEST.DEN.as("den"),
                            BUSINESS_TERM.BUSINESS_TERM_ID,
                            BUSINESS_TERM.BUSINESS_TERM_,
                            BUSINESS_TERM.DEFINITION,
                            BUSINESS_TERM.COMMENT,
                            BUSINESS_TERM.EXTERNAL_REF_ID.as("external_reference_id"),
                            BUSINESS_TERM.EXTERNAL_REF_URI.as("external_reference_uri"),
                            RELEASE.RELEASE_ID,
                            RELEASE.RELEASE_NUM,
                            ASBIE_BIZTERM.CREATION_TIMESTAMP.as("creation_timestamp"),
                            ASBIE_BIZTERM.LAST_UPDATE_TIMESTAMP.as("last_update_timestamp")
                    ), creatorFields(), updaterFields()))
                    .from(ASBIE_BIZTERM)
                    .join(ASCC_BIZTERM).on(ASBIE_BIZTERM.ASCC_BIZTERM_ID.eq(ASCC_BIZTERM.ASCC_BIZTERM_ID))
                    .join(ASCC).on(ASCC_BIZTERM.ASCC_ID.eq(ASCC.ASCC_ID))
                    .join(BUSINESS_TERM).on(and(
                            ASCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID)
                    ))
//               next 3 joins to get release information
                    .join(ASBIE).on(ASBIE_BIZTERM.ASBIE_ID.eq(ASBIE.ASBIE_ID))
                    .join(ASCC_MANIFEST).on(ASBIE.BASED_ASCC_MANIFEST_ID.eq(ASCC_MANIFEST.ASCC_MANIFEST_ID))
                    .join(RELEASE).on(ASCC_MANIFEST.RELEASE_ID.eq(RELEASE.RELEASE_ID))
//              next joins to get user information
                    .join(creatorTable()).on(ASBIE_BIZTERM.CREATED_BY.eq(creatorTablePk()))
                    .join(updaterTable()).on(ASBIE_BIZTERM.LAST_UPDATED_BY.eq(updaterTablePk()));
        }

        RecordMapper<org.jooq.Record, AssignedBusinessTermDetailsRecord> mapper() {
            return record -> new AssignedBusinessTermDetailsRecord(
                    new BusinessTermId(record.get("assigned_business_term_id", BigInteger.class)),
                    record.getValue("bie_id", BigInteger.class),
                    record.getValue("bie_type", String.class),
                    record.getValue("den", String.class),
                    (byte) 1 == record.getValue("primary_indicator", Byte.class),
                    record.getValue("type_code", String.class),
                    record.getValue("business_term_id", BigInteger.class),
                    record.getValue("business_term", String.class),
                    record.getValue("definition", String.class),
                    record.getValue("comment", String.class),
                    record.getValue("external_reference_id", String.class),
                    record.getValue("external_reference_uri", String.class),
                    Collections.emptyList(),
                    new WhoAndWhen(
                            fetchCreatorSummary(record),
                            toDate(record.getValue("creation_timestamp", LocalDateTime.class))
                    ),
                    new WhoAndWhen(
                            fetchUpdaterSummary(record),
                            toDate(record.getValue("last_update_timestamp", LocalDateTime.class))
                    ));
        }

    }

    @Override
    public AssignedBusinessTermDetailsRecord getAssignedBusinessTermDetails(BbieBusinessTermId bbieBusinessTermId) {

        var queryBuilder = new GetAssignedBbieBusinessTermDetailsQueryBuilder();
        return queryBuilder.select()
                .where(BBIE_BIZTERM.BBIE_BIZTERM_ID.eq(valueOf(bbieBusinessTermId)))
                .fetchOne(queryBuilder.mapper());
    }

    private class GetAssignedBbieBusinessTermDetailsQueryBuilder {

        SelectOnConditionStep<? extends org.jooq.Record> select() {
            return dslContext().select(concat(fields(
                            inline("BBIE").as("bie_type"),
                            BBIE_BIZTERM.BBIE_BIZTERM_ID.as("assigned_business_term_id"),
                            BBIE_BIZTERM.BBIE_ID.as("bie_id"),
                            BBIE_BIZTERM.PRIMARY_INDICATOR.as("primary_indicator"),
                            BBIE_BIZTERM.TYPE_CODE.as("type_code"),
                            BCC_MANIFEST.DEN.as("den"),
                            BUSINESS_TERM.BUSINESS_TERM_ID,
                            BUSINESS_TERM.BUSINESS_TERM_,
                            BUSINESS_TERM.DEFINITION,
                            BUSINESS_TERM.COMMENT,
                            BUSINESS_TERM.EXTERNAL_REF_ID.as("external_reference_id"),
                            BUSINESS_TERM.EXTERNAL_REF_URI.as("external_reference_uri"),
                            RELEASE.RELEASE_ID,
                            RELEASE.RELEASE_NUM,
                            BBIE_BIZTERM.CREATION_TIMESTAMP.as("creation_timestamp"),
                            BBIE_BIZTERM.LAST_UPDATE_TIMESTAMP.as("last_update_timestamp")
                    ), creatorFields(), updaterFields()))
                    .from(BBIE_BIZTERM)
                    .join(BCC_BIZTERM).on(BBIE_BIZTERM.BCC_BIZTERM_ID.eq(BCC_BIZTERM.BCC_BIZTERM_ID))
                    .join(BCC).on(BCC_BIZTERM.BCC_ID.eq(BCC.BCC_ID))
                    .join(BUSINESS_TERM).on(and(
                            BCC_BIZTERM.BUSINESS_TERM_ID.eq(BUSINESS_TERM.BUSINESS_TERM_ID)
                    ))
//               next 3 joins to get release information
                    .join(BBIE).on(BBIE_BIZTERM.BBIE_ID.eq(BBIE.BBIE_ID))
                    .join(BCC_MANIFEST).on(BBIE.BASED_BCC_MANIFEST_ID.eq(BCC_MANIFEST.BCC_MANIFEST_ID))
                    .join(RELEASE).on(BCC_MANIFEST.RELEASE_ID.eq(RELEASE.RELEASE_ID))
//              next joins to get user information
                    .join(creatorTable()).on(BBIE_BIZTERM.CREATED_BY.eq(creatorTablePk()))
                    .join(updaterTable()).on(BBIE_BIZTERM.LAST_UPDATED_BY.eq(updaterTablePk()));
        }

        RecordMapper<org.jooq.Record, AssignedBusinessTermDetailsRecord> mapper() {
            return record -> new AssignedBusinessTermDetailsRecord(
                    new BusinessTermId(record.get("assigned_business_term_id", BigInteger.class)),
                    record.getValue("bie_id", BigInteger.class),
                    record.getValue("bie_type", String.class),
                    record.getValue("den", String.class),
                    (byte) 1 == record.getValue("primary_indicator", Byte.class),
                    record.getValue("type_code", String.class),
                    record.getValue("business_term_id", BigInteger.class),
                    record.getValue("business_term", String.class),
                    record.getValue("definition", String.class),
                    record.getValue("comment", String.class),
                    record.getValue("external_reference_id", String.class),
                    record.getValue("external_reference_uri", String.class),
                    Collections.emptyList(),
                    new WhoAndWhen(
                            fetchCreatorSummary(record),
                            toDate(record.getValue("creation_timestamp", LocalDateTime.class))
                    ),
                    new WhoAndWhen(
                            fetchUpdaterSummary(record),
                            toDate(record.getValue("last_update_timestamp", LocalDateTime.class))
                    ));
        }

    }

    @Override
    public ResultAndCount<AsbieBbieListEntryRecord> getAsbieBbieList(
            AsbieBbieListFilterCriteria filterCriteria, PageRequest pageRequest) {

        var queryBuilder = new AsbieBbieListQueryBuilder(filterCriteria);
        var where = queryBuilder.select();
        int count = dslContext().fetchCount(where);
        List<AsbieBbieListEntryRecord> result = queryBuilder.fetch(where, pageRequest);
        return new ResultAndCount(result, count);
    }

    @Override
    public List<AsbieBbieListEntryRecord> getAsbieBbieList(
            Collection<AsbieId> asbieIdList, Collection<BbieId> bbieIdList) {

        var queryBuilder = new AsbieBbieListQueryBuilder(asbieIdList, bbieIdList);
        var where = queryBuilder.select();
        List<AsbieBbieListEntryRecord> result = queryBuilder.fetch(where,
                pageRequest(0, asbieIdList.size() + bbieIdList.size(),
                        null, null));
        return result;
    }

    /** Whether the matches of a search have a score. A quoted query is matched as it is written and has none. */
    private static boolean isRanked(String query) {
        return hasLength(query) && !ContainsFilterBuilder.isQuoted(query.trim());
    }

    private class AsbieListQueryBuilder {

        private AsbieBbieListFilterCriteria filterCriteria;
        private final boolean usedOnly;

        public AsbieListQueryBuilder(AsbieBbieListFilterCriteria filterCriteria, boolean usedOnly) {
            this.filterCriteria = filterCriteria;
            this.usedOnly = usedOnly;
        }

        SelectOnConditionStep<? extends org.jooq.Record> select() {
            List<Field<?>> fields = new ArrayList<>();
            fields.addAll(Arrays.asList(
                    inline("ASBIE").as("type"),
                    ASBIE.ASBIE_ID.as("bie_id"),
                    ASBIE.GUID.as("guid"),
                    TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID,

                    ASCC_MANIFEST.DEN.as("den"),
                    ASCCP.PROPERTY_TERM.as("property_term"),
                    TOP_LEVEL_ASBIEP.VERSION,
                    TOP_LEVEL_ASBIEP.STATUS,
                    ASBIEP.BIZ_TERM.as("biz_term"),
                    ASBIE.REMARK.as("remark"),
                    TOP_LEVEL_ASBIEP.STATE,

                    ASBIE.CREATION_TIMESTAMP.as("creation_timestamp"),
                    ASBIE.LAST_UPDATE_TIMESTAMP.as("last_update_timestamp")));
            if (isRanked(filterCriteria.den())) {
                fields.add(NameMatchScore.of(filterCriteria.den().trim(), ASCC_MANIFEST.DEN, ASCCP.PROPERTY_TERM)
                        .toField().as("score"));
            }

            return dslContext().selectDistinct(concat(fields.stream(), libraryFields(), releaseFields(), ownerFields(), creatorFields(), updaterFields()))
                    .from(ASBIE)
                    .join(ASBIEP).on(ASBIE.TO_ASBIEP_ID.eq(ASBIEP.ASBIEP_ID))
                    .join(ASCC_MANIFEST).on(ASBIE.BASED_ASCC_MANIFEST_ID.eq(ASCC_MANIFEST.ASCC_MANIFEST_ID))
                    .join(ASCC).on(ASCC_MANIFEST.ASCC_ID.eq(ASCC.ASCC_ID))
                    .join(ASCCP_MANIFEST).on(ASCC_MANIFEST.TO_ASCCP_MANIFEST_ID.eq(ASCCP_MANIFEST.ASCCP_MANIFEST_ID))
                    .join(ASCCP).on(ASCCP_MANIFEST.ASCCP_ID.eq(ASCCP.ASCCP_ID))
                    .join(TOP_LEVEL_ASBIEP).on(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID.eq(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID))
                    .join(releaseTable()).on(releaseTablePk().eq(TOP_LEVEL_ASBIEP.RELEASE_ID))
                    .join(libraryTable()).on(libraryTablePk().eq(releaseTable().LIBRARY_ID))
                    .join(ownerTable()).on(TOP_LEVEL_ASBIEP.OWNER_USER_ID.eq(ownerTablePk()))
                    .join(creatorTable()).on(ASBIE.CREATED_BY.eq(creatorTablePk()))
                    .join(updaterTable()).on(ASBIE.LAST_UPDATED_BY.eq(updaterTablePk()))
                    .join(BIZ_CTX_ASSIGNMENT).on(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID.eq(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID))
                    .join(BIZ_CTX).on(BIZ_CTX_ASSIGNMENT.BIZ_CTX_ID.eq(BIZ_CTX.BIZ_CTX_ID))
                    .leftJoin(TENANT_BUSINESS_CTX).on(BIZ_CTX.BIZ_CTX_ID.eq(TENANT_BUSINESS_CTX.BIZ_CTX_ID));
        }

        List<Condition> conditions() {
            List<Condition> conditions = new ArrayList();

            if (usedOnly) {
                // An association that is not used is not part of the BIE, so no business term is offered for it.
                conditions.add(ASBIE.IS_USED.eq((byte) 1));
            }

            if (filterCriteria.libraryId() != null) {
                conditions.add(LIBRARY.LIBRARY_ID.eq(valueOf(filterCriteria.libraryId())));
            }

            if (filterCriteria.releaseIdList() != null && !filterCriteria.releaseIdList().isEmpty()) {
                if (filterCriteria.releaseIdList().size() == 1) {
                    conditions.add(TOP_LEVEL_ASBIEP.RELEASE_ID.eq(valueOf(filterCriteria.releaseIdList().iterator().next())));
                } else {
                    conditions.add(TOP_LEVEL_ASBIEP.RELEASE_ID.in(valueOf(filterCriteria.releaseIdList())));
                }
            }

            if (filterCriteria.asbieIdList() != null && !filterCriteria.asbieIdList().isEmpty()) {
                if (filterCriteria.asbieIdList().size() == 1) {
                    conditions.add(ASBIE.ASBIE_ID.eq(valueOf(filterCriteria.asbieIdList().iterator().next())));
                } else {
                    conditions.add(ASBIE.ASBIE_ID.in(valueOf(filterCriteria.asbieIdList())));
                }
            }

            String den = filterCriteria.den();
            if (hasLength(den)) {
                conditions.addAll(ContainsFilterBuilder.containsName(den, ASCC_MANIFEST.DEN, ASCCP_MANIFEST.DEN));
            }

            if (hasLength(filterCriteria.propertyTerm())) {
                conditions.addAll(ContainsFilterBuilder.contains(filterCriteria.propertyTerm(), ASCCP.PROPERTY_TERM));
            }

            if (hasLength(filterCriteria.version())) {
                conditions.addAll(ContainsFilterBuilder.contains(filterCriteria.version(), TOP_LEVEL_ASBIEP.VERSION));
            }

            if (hasLength(filterCriteria.remark())) {
                conditions.addAll(ContainsFilterBuilder.contains(filterCriteria.remark(), ASBIE.REMARK));
            }

            if (filterCriteria.businessContextNameList() != null && !filterCriteria.businessContextNameList().isEmpty()) {
                conditions.add(or(filterCriteria.businessContextNameList().stream()
                        .map(e -> and(ContainsFilterBuilder.contains(e, BIZ_CTX.NAME)))
                        .collect(Collectors.toList())));
            }

            if (filterCriteria.states() != null && !filterCriteria.states().isEmpty()) {
                conditions.add(TOP_LEVEL_ASBIEP.STATE.in(
                        filterCriteria.states().stream().map(e -> e.name()).collect(Collectors.toList())));
            }

            if (filterCriteria.deprecated() != null) {
                conditions.add(TOP_LEVEL_ASBIEP.IS_DEPRECATED.eq((byte) (filterCriteria.deprecated() ? 1 : 0)));
            }

            if (filterCriteria.access() != null) {
                switch (filterCriteria.access()) {
                    case CanEdit:
                        conditions.add(
                                and(
                                        TOP_LEVEL_ASBIEP.STATE.notEqual(Initiating.name()),
                                        TOP_LEVEL_ASBIEP.OWNER_USER_ID.eq(valueOf(requester().userId()))
                                )
                        );
                        break;

                    case CanView:
                        conditions.add(
                                or(
                                        TOP_LEVEL_ASBIEP.STATE.in(QA.name(), Production.name()),
                                        and(
                                                TOP_LEVEL_ASBIEP.STATE.notEqual(Initiating.name()),
                                                TOP_LEVEL_ASBIEP.OWNER_USER_ID.eq(valueOf(requester().userId()))
                                        )
                                )
                        );
                        break;
                }
            }

            if (filterCriteria.ownerLoginIdList() != null && !filterCriteria.ownerLoginIdList().isEmpty()) {
                conditions.add(ownerTable().LOGIN_ID.in(filterCriteria.ownerLoginIdList()));
            }
            if (filterCriteria.updaterLoginIdList() != null && !filterCriteria.updaterLoginIdList().isEmpty()) {
                conditions.add(updaterTable().LOGIN_ID.in(filterCriteria.updaterLoginIdList()));
            }
            if (filterCriteria.lastUpdatedTimestampRange() != null) {
                if (filterCriteria.lastUpdatedTimestampRange().after() != null) {
                    conditions.add(ASBIE.LAST_UPDATE_TIMESTAMP.greaterOrEqual(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().after().getTime()).toLocalDateTime()));
                }
                if (filterCriteria.lastUpdatedTimestampRange().before() != null) {
                    conditions.add(ASBIE.LAST_UPDATE_TIMESTAMP.lessThan(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().before().getTime()).toLocalDateTime()));
                }
            }

            return conditions;
        }

    }

    private class BbieListQueryBuilder {

        private AsbieBbieListFilterCriteria filterCriteria;
        private final boolean usedOnly;

        public BbieListQueryBuilder(AsbieBbieListFilterCriteria filterCriteria, boolean usedOnly) {
            this.filterCriteria = filterCriteria;
            this.usedOnly = usedOnly;
        }

        SelectOnConditionStep<? extends org.jooq.Record> select() {
            List<Field<?>> fields = new ArrayList<>();
            fields.addAll(Arrays.asList(
                    inline("BBIE").as("type"),
                    BBIE.BBIE_ID.as("bie_id"),
                    BBIE.GUID.as("guid"),
                    TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID,

                    BCC_MANIFEST.DEN.as("den"),
                    BCCP.PROPERTY_TERM.as("property_term"),
                    TOP_LEVEL_ASBIEP.VERSION,
                    TOP_LEVEL_ASBIEP.STATUS,
                    BBIEP.BIZ_TERM.as("biz_term"),
                    BBIE.REMARK.as("remark"),
                    TOP_LEVEL_ASBIEP.STATE,

                    BBIE.CREATION_TIMESTAMP.as("creation_timestamp"),
                    BBIE.LAST_UPDATE_TIMESTAMP.as("last_update_timestamp")));
            if (isRanked(filterCriteria.den())) {
                fields.add(NameMatchScore.of(filterCriteria.den().trim(), BCC_MANIFEST.DEN, BCCP.PROPERTY_TERM)
                        .toField().as("score"));
            }

            return dslContext().selectDistinct(concat(fields.stream(), libraryFields(), releaseFields(), ownerFields(), creatorFields(), updaterFields()))
                    .from(BBIE)
                    .join(BBIEP).on(BBIE.TO_BBIEP_ID.eq(BBIEP.BBIEP_ID))
                    .join(BCC_MANIFEST).on(BBIE.BASED_BCC_MANIFEST_ID.eq(BCC_MANIFEST.BCC_MANIFEST_ID))
                    .join(BCC).on(BCC_MANIFEST.BCC_ID.eq(BCC.BCC_ID))
                    .join(BCCP_MANIFEST).on(BCC_MANIFEST.TO_BCCP_MANIFEST_ID.eq(BCCP_MANIFEST.BCCP_MANIFEST_ID))
                    .join(BCCP).on(BCCP_MANIFEST.BCCP_ID.eq(BCCP.BCCP_ID))
                    .join(TOP_LEVEL_ASBIEP).on(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID.eq(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID))
                    .join(ASBIEP).on(TOP_LEVEL_ASBIEP.ASBIEP_ID.eq(ASBIEP.ASBIEP_ID))
                    .join(ASCCP_MANIFEST).on(ASBIEP.BASED_ASCCP_MANIFEST_ID.eq(ASCCP_MANIFEST.ASCCP_MANIFEST_ID))
                    .join(releaseTable()).on(releaseTablePk().eq(TOP_LEVEL_ASBIEP.RELEASE_ID))
                    .join(libraryTable()).on(libraryTablePk().eq(releaseTable().LIBRARY_ID))
                    .join(ownerTable()).on(TOP_LEVEL_ASBIEP.OWNER_USER_ID.eq(ownerTablePk()))
                    .join(creatorTable()).on(BBIE.CREATED_BY.eq(creatorTablePk()))
                    .join(updaterTable()).on(BBIE.LAST_UPDATED_BY.eq(updaterTablePk()))
                    .join(BIZ_CTX_ASSIGNMENT).on(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID.eq(BIZ_CTX_ASSIGNMENT.TOP_LEVEL_ASBIEP_ID))
                    .join(BIZ_CTX).on(BIZ_CTX_ASSIGNMENT.BIZ_CTX_ID.eq(BIZ_CTX.BIZ_CTX_ID))
                    .leftJoin(TENANT_BUSINESS_CTX).on(BIZ_CTX.BIZ_CTX_ID.eq(TENANT_BUSINESS_CTX.BIZ_CTX_ID));
        }

        List<Condition> conditions() {
            List<Condition> conditions = new ArrayList();

            if (usedOnly) {
                // An association that is not used is not part of the BIE, so no business term is offered for it.
                conditions.add(BBIE.IS_USED.eq((byte) 1));
            }

            if (filterCriteria.libraryId() != null) {
                conditions.add(LIBRARY.LIBRARY_ID.eq(valueOf(filterCriteria.libraryId())));
            }

            if (filterCriteria.releaseIdList() != null && !filterCriteria.releaseIdList().isEmpty()) {
                if (filterCriteria.releaseIdList().size() == 1) {
                    conditions.add(TOP_LEVEL_ASBIEP.RELEASE_ID.eq(valueOf(filterCriteria.releaseIdList().iterator().next())));
                } else {
                    conditions.add(TOP_LEVEL_ASBIEP.RELEASE_ID.in(valueOf(filterCriteria.releaseIdList())));
                }
            }

            if (filterCriteria.bbieIdList() != null && !filterCriteria.bbieIdList().isEmpty()) {
                if (filterCriteria.bbieIdList().size() == 1) {
                    conditions.add(BBIE.BBIE_ID.eq(valueOf(filterCriteria.bbieIdList().iterator().next())));
                } else {
                    conditions.add(BBIE.BBIE_ID.in(valueOf(filterCriteria.bbieIdList())));
                }
            }

            String den = filterCriteria.den();
            if (hasLength(den)) {
                conditions.addAll(ContainsFilterBuilder.containsName(den, BCC_MANIFEST.DEN, ASCCP_MANIFEST.DEN));
            }

            if (hasLength(filterCriteria.propertyTerm())) {
                conditions.addAll(ContainsFilterBuilder.contains(filterCriteria.propertyTerm(), BCCP.PROPERTY_TERM));
            }

            if (hasLength(filterCriteria.version())) {
                conditions.addAll(ContainsFilterBuilder.contains(filterCriteria.version(), TOP_LEVEL_ASBIEP.VERSION));
            }

            if (hasLength(filterCriteria.remark())) {
                conditions.addAll(ContainsFilterBuilder.contains(filterCriteria.remark(), BBIE.REMARK));
            }

            if (filterCriteria.businessContextNameList() != null && !filterCriteria.businessContextNameList().isEmpty()) {
                conditions.add(or(filterCriteria.businessContextNameList().stream()
                        .map(e -> and(ContainsFilterBuilder.contains(e, BIZ_CTX.NAME)))
                        .collect(Collectors.toList())));
            }

            if (filterCriteria.states() != null && !filterCriteria.states().isEmpty()) {
                conditions.add(TOP_LEVEL_ASBIEP.STATE.in(
                        filterCriteria.states().stream().map(e -> e.name()).collect(Collectors.toList())));
            }

            if (filterCriteria.deprecated() != null) {
                conditions.add(TOP_LEVEL_ASBIEP.IS_DEPRECATED.eq((byte) (filterCriteria.deprecated() ? 1 : 0)));
            }

            if (filterCriteria.access() != null) {
                switch (filterCriteria.access()) {
                    case CanEdit:
                        conditions.add(
                                and(
                                        TOP_LEVEL_ASBIEP.STATE.notEqual(Initiating.name()),
                                        TOP_LEVEL_ASBIEP.OWNER_USER_ID.eq(valueOf(requester().userId()))
                                )
                        );
                        break;

                    case CanView:
                        conditions.add(
                                or(
                                        TOP_LEVEL_ASBIEP.STATE.in(QA.name(), Production.name()),
                                        and(
                                                TOP_LEVEL_ASBIEP.STATE.notEqual(Initiating.name()),
                                                TOP_LEVEL_ASBIEP.OWNER_USER_ID.eq(valueOf(requester().userId()))
                                        )
                                )
                        );
                        break;
                }
            }

            if (filterCriteria.ownerLoginIdList() != null && !filterCriteria.ownerLoginIdList().isEmpty()) {
                conditions.add(ownerTable().LOGIN_ID.in(filterCriteria.ownerLoginIdList()));
            }
            if (filterCriteria.updaterLoginIdList() != null && !filterCriteria.updaterLoginIdList().isEmpty()) {
                conditions.add(updaterTable().LOGIN_ID.in(filterCriteria.updaterLoginIdList()));
            }
            if (filterCriteria.lastUpdatedTimestampRange() != null) {
                if (filterCriteria.lastUpdatedTimestampRange().after() != null) {
                    conditions.add(BBIE.LAST_UPDATE_TIMESTAMP.greaterOrEqual(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().after().getTime()).toLocalDateTime()));
                }
                if (filterCriteria.lastUpdatedTimestampRange().before() != null) {
                    conditions.add(BBIE.LAST_UPDATE_TIMESTAMP.lessThan(
                            new Timestamp(filterCriteria.lastUpdatedTimestampRange().before().getTime()).toLocalDateTime()));
                }
            }

            return conditions;
        }
    }

    private class AsbieBbieListQueryBuilder {

        private final AsbieBbieListFilterCriteria filterCriteria;
        private final boolean usedOnly;

        public AsbieBbieListQueryBuilder(AsbieBbieListFilterCriteria filterCriteria) {
            this(filterCriteria, true);
        }

        private AsbieBbieListQueryBuilder(AsbieBbieListFilterCriteria filterCriteria, boolean usedOnly) {
            this.filterCriteria = filterCriteria;
            this.usedOnly = usedOnly;
        }

        public AsbieBbieListQueryBuilder(Collection<AsbieId> asbieIdList, Collection<BbieId> bbieIdList) {
            this(AsbieBbieListFilterCriteria.builder()
                    .asbieIdList(asbieIdList)
                    .bbieIdList(bbieIdList)
                    .build(), false);
        }

        SelectOrderByStep<? extends org.jooq.Record> select() {

            SelectOrderByStep select = null;

            if (filterCriteria.typeList() == null || filterCriteria.typeList().isEmpty() ||
                    filterCriteria.typeList().contains("ASBIE")) {
                var queryBuilder = new AsbieListQueryBuilder(filterCriteria, usedOnly);
                var where = queryBuilder.select().where(queryBuilder.conditions());
                select = (select != null) ? select.union(where) : where;
            }
            if (filterCriteria.typeList() == null || filterCriteria.typeList().isEmpty() ||
                    filterCriteria.typeList().contains("BBIE")) {
                var queryBuilder = new BbieListQueryBuilder(filterCriteria, usedOnly);
                var where = queryBuilder.select().where(queryBuilder.conditions());
                select = (select != null) ? select.union(where) : where;
            }

            return select;
        }

        public List<SortField<?>> sortFields(PageRequest pageRequest) {
            List<SortField<?>> sortFields = new ArrayList<>();

            for (Sort sort : pageRequest.sorts()) {
                Field field;
                switch (sort.field()) {
                    case "state":
                        field = TOP_LEVEL_ASBIEP.STATE;
                        break;

                    case "branch":
                        field = RELEASE.RELEASE_NUM;
                        break;

                    case "topLevelAsccpPropertyTerm":
                        field = field("property_term");
                        break;

                    case "den":
                        field = field("den");
                        break;

                    case "releaseNum":
                        field = RELEASE.RELEASE_NUM;
                        break;

                    case "owner":
                        field = field("owner_login_id");
                        break;

                    case "version":
                        field = TOP_LEVEL_ASBIEP.VERSION;
                        break;

                    case "status":
                        field = TOP_LEVEL_ASBIEP.STATUS;
                        break;

                    case "bizTerm":
                        field = field("biz_term");
                        break;

                    case "remark":
                        field = field("remark");
                        break;

                    case "lastUpdateTimestamp":
                        field = field("last_update_timestamp");
                        break;

                    default:
                        continue;
                }

                if (sort.direction() == DESC) {
                    sortFields.add(field.desc());
                } else {
                    sortFields.add(field.asc());
                }
            }

            if (isRanked(filterCriteria.den())) {
                sortFields.add(field("score").desc());
            }

            return sortFields;
        }

        public List<AsbieBbieListEntryRecord> fetch(
                SelectOrderByStep<?> conditionStep, PageRequest pageRequest) {
            var sortFields = sortFields(pageRequest);
            SelectFinalStep<? extends Record> finalStep;
            if (sortFields == null || sortFields.isEmpty()) {
                if (pageRequest.isPagination()) {
                    finalStep = conditionStep.limit(pageRequest.pageOffset(), pageRequest.pageSize());
                } else {
                    finalStep = conditionStep;
                }
            } else {
                if (pageRequest.isPagination()) {
                    finalStep = conditionStep.orderBy(sortFields)
                            .limit(pageRequest.pageOffset(), pageRequest.pageSize());
                } else {
                    finalStep = conditionStep.orderBy(sortFields);
                }
            }
            return finalStep.fetch(mapper());
        }

        private RecordMapper<org.jooq.Record, AsbieBbieListEntryRecord> mapper() {
            // #1752 - M4: memoize the business-context lookup per top-level BIE. A candidate page
            // typically contains many ASBIE/BBIE rows under the same BIE, so this turns N
            // per-row lookups into one lookup per distinct top-level BIE.
            var bizCtxQuery = repositoryFactory().businessContextQueryRepository(requester());
            Map<TopLevelAsbiepId, List<BusinessContextSummaryRecord>> bizCtxCache = new HashMap<>();
            return record -> {
                TopLevelAsbiepId topLevelAsbiepId = new TopLevelAsbiepId(record.get(TOP_LEVEL_ASBIEP.TOP_LEVEL_ASBIEP_ID).toBigInteger());
                BigInteger bieId = record.getValue("bie_id", BigInteger.class);
                BieState state = BieState.valueOf(record.get(TOP_LEVEL_ASBIEP.STATE));
                UserSummaryRecord owner = fetchOwnerSummary(record);

                return new AsbieBbieListEntryRecord(
                        record.getValue("type", String.class),

                        fetchLibrarySummary(record),
                        fetchReleaseSummary(record),

                        bieId,
                        new Guid(record.getValue("guid", String.class)),
                        topLevelAsbiepId,

                        record.getValue("den", String.class),
                        record.getValue("property_term", String.class),
                        record.get(TOP_LEVEL_ASBIEP.VERSION),
                        record.get(TOP_LEVEL_ASBIEP.STATUS),
                        record.getValue("biz_term", String.class),
                        record.getValue("remark", String.class),
                        bizCtxCache.computeIfAbsent(topLevelAsbiepId, bizCtxQuery::getBusinessContextSummaryList),
                        state,
                        AccessPrivilege.toAccessPrivilege(requester(), owner.userId(), state),

                        owner,
                        new WhoAndWhen(
                                fetchCreatorSummary(record),
                                toDate(record.getValue("creation_timestamp", LocalDateTime.class))
                        ),
                        new WhoAndWhen(
                                fetchUpdaterSummary(record),
                                toDate(record.getValue("last_update_timestamp", LocalDateTime.class))
                        )
                );
            };
        }
    }

    @Override
    public TopLevelAsbiepId getOwnerTopLevelAsbiepId(AsbieId asbieId) {
        ULong ownerId = dslContext().select(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID)
                .from(ASBIE)
                .where(ASBIE.ASBIE_ID.eq(valueOf(asbieId)))
                .fetchOne(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID);
        return (ownerId != null) ? new TopLevelAsbiepId(ownerId.toBigInteger()) : null;
    }

    @Override
    public TopLevelAsbiepId getOwnerTopLevelAsbiepId(BbieId bbieId) {
        ULong ownerId = dslContext().select(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID)
                .from(BBIE)
                .where(BBIE.BBIE_ID.eq(valueOf(bbieId)))
                .fetchOne(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID);
        return (ownerId != null) ? new TopLevelAsbiepId(ownerId.toBigInteger()) : null;
    }

    @Override
    public TopLevelAsbiepId getOwnerTopLevelAsbiepId(AsbieBusinessTermId asbieBusinessTermId) {
        ULong ownerId = dslContext().select(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID)
                .from(ASBIE_BIZTERM)
                .join(ASBIE).on(ASBIE_BIZTERM.ASBIE_ID.eq(ASBIE.ASBIE_ID))
                .where(ASBIE_BIZTERM.ASBIE_BIZTERM_ID.eq(valueOf(asbieBusinessTermId)))
                .fetchOne(ASBIE.OWNER_TOP_LEVEL_ASBIEP_ID);
        return (ownerId != null) ? new TopLevelAsbiepId(ownerId.toBigInteger()) : null;
    }

    @Override
    public TopLevelAsbiepId getOwnerTopLevelAsbiepId(BbieBusinessTermId bbieBusinessTermId) {
        ULong ownerId = dslContext().select(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID)
                .from(BBIE_BIZTERM)
                .join(BBIE).on(BBIE_BIZTERM.BBIE_ID.eq(BBIE.BBIE_ID))
                .where(BBIE_BIZTERM.BBIE_BIZTERM_ID.eq(valueOf(bbieBusinessTermId)))
                .fetchOne(BBIE.OWNER_TOP_LEVEL_ASBIEP_ID);
        return (ownerId != null) ? new TopLevelAsbiepId(ownerId.toBigInteger()) : null;
    }

    @Override
    public List<String> getDistinctBusinessTermNameList() {
        return dslContext().selectDistinct(BUSINESS_TERM.BUSINESS_TERM_)
                .from(BUSINESS_TERM)
                .where(BUSINESS_TERM.BUSINESS_TERM_.isNotNull())
                .fetchInto(String.class);
    }

    @Override
    public List<AssignedBusinessTermSummaryRecord> getAssignedBusinessTermSummaryList(
            Collection<AsbieId> asbieIdList, Collection<BbieId> bbieIdList) {
        List<AssignedBusinessTermSummaryRecord> result = new ArrayList<>();
        if (asbieIdList != null && !asbieIdList.isEmpty()) {
            dslContext().select(
                            ASBIE_BIZTERM.ASBIE_ID,
                            ASCC_BIZTERM.BUSINESS_TERM_ID,
                            ASBIE_BIZTERM.PRIMARY_INDICATOR,
                            ASBIE_BIZTERM.TYPE_CODE)
                    .from(ASBIE_BIZTERM)
                    .join(ASCC_BIZTERM).on(ASBIE_BIZTERM.ASCC_BIZTERM_ID.eq(ASCC_BIZTERM.ASCC_BIZTERM_ID))
                    .where(ASBIE_BIZTERM.ASBIE_ID.in(valueOf(asbieIdList)))
                    .fetch()
                    .forEach(record -> result.add(new AssignedBusinessTermSummaryRecord(
                            record.get(ASBIE_BIZTERM.ASBIE_ID).toBigInteger(),
                            "ASBIE",
                            new BusinessTermId(record.get(ASCC_BIZTERM.BUSINESS_TERM_ID).toBigInteger()),
                            Byte.valueOf((byte) 1).equals(record.get(ASBIE_BIZTERM.PRIMARY_INDICATOR)),
                            record.get(ASBIE_BIZTERM.TYPE_CODE))));
        }
        if (bbieIdList != null && !bbieIdList.isEmpty()) {
            dslContext().select(
                            BBIE_BIZTERM.BBIE_ID,
                            BCC_BIZTERM.BUSINESS_TERM_ID,
                            BBIE_BIZTERM.PRIMARY_INDICATOR,
                            BBIE_BIZTERM.TYPE_CODE)
                    .from(BBIE_BIZTERM)
                    .join(BCC_BIZTERM).on(BBIE_BIZTERM.BCC_BIZTERM_ID.eq(BCC_BIZTERM.BCC_BIZTERM_ID))
                    .where(BBIE_BIZTERM.BBIE_ID.in(valueOf(bbieIdList)))
                    .fetch()
                    .forEach(record -> result.add(new AssignedBusinessTermSummaryRecord(
                            record.get(BBIE_BIZTERM.BBIE_ID).toBigInteger(),
                            "BBIE",
                            new BusinessTermId(record.get(BCC_BIZTERM.BUSINESS_TERM_ID).toBigInteger()),
                            Byte.valueOf((byte) 1).equals(record.get(BBIE_BIZTERM.PRIMARY_INDICATOR)),
                            record.get(BBIE_BIZTERM.TYPE_CODE))));
        }
        return result;
    }

}
