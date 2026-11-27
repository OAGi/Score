package org.oagi.score.gateway.http.api.cc_management.repository.jooq;

import jakarta.annotation.Nullable;
import org.jooq.*;
import org.jooq.impl.DSL;
import org.jooq.types.ULong;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.agency_id_management.model.AgencyIdListManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.*;
import org.oagi.score.gateway.http.api.cc_management.model.bcc.BccManifestId;
import org.oagi.score.gateway.http.api.cc_management.model.dt.*;
import org.oagi.score.gateway.http.api.cc_management.model.dt_sc.*;
import org.oagi.score.gateway.http.api.cc_management.repository.DtCommandRepository;
import org.oagi.score.gateway.http.api.code_list_management.model.CodeListManifestId;
import org.oagi.score.gateway.http.api.log_management.model.LogAction;
import org.oagi.score.gateway.http.api.log_management.model.LogId;
import org.oagi.score.gateway.http.api.namespace_management.model.NamespaceId;
import org.oagi.score.gateway.http.api.release_management.model.ReleaseId;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtManifestId;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.JooqBaseRepository;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.common.repository.jooq.entity.tables.records.*;
import org.oagi.score.gateway.http.common.util.DenUtils;
import org.oagi.score.gateway.http.common.util.ScoreGuidUtils;
import org.oagi.score.gateway.http.common.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.compare;
import static org.jooq.impl.DSL.and;
import static org.jooq.impl.DSL.coalesce;
import static org.jooq.impl.DSL.inline;
import static org.jooq.impl.DSL.max;
import static org.jooq.impl.DSL.notExists;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.selectOne;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.Tables.*;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.tables.Acc.ACC;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.tables.Bccp.BCCP;
import static org.oagi.score.gateway.http.common.repository.jooq.entity.tables.BccpManifest.BCCP_MANIFEST;
import static org.springframework.util.StringUtils.hasLength;

public class JooqDtCommandRepository extends JooqBaseRepository implements DtCommandRepository {

    public JooqDtCommandRepository(DSLContext dslContext, ScoreUser requester,
                                   RepositoryFactory repositoryFactory) {
        super(dslContext, requester, repositoryFactory);
    }

    @Override
    public DtManifestId create(
            ReleaseId releaseId,
            DtManifestId basedDtManifestId) {

        if (releaseId == null) {
            throw new IllegalArgumentException("`releaseId` must not be null");
        }

        if (basedDtManifestId == null) {
            throw new IllegalArgumentException("`basedDtManifestId` must not be null");
        }

        var query = repositoryFactory().dtQueryRepository(requester());

        DtDetailsRecord basedDt = query.getDtDetails(basedDtManifestId);
        List<DtScDetailsRecord> basedDtScList = query.getDtScDetailsList(basedDt.dtManifestId());

        assertAllowedPrimitivesOfDtAvailableInRelease(releaseId, basedDt.dtManifestId());

        DtRecord dt = new DtRecord();
        dt.setGuid(ScoreGuidUtils.randomGuid());
        dt.setDataTypeTerm(basedDt.dataTypeTerm());
        if (StringUtils.hasLength(basedDt.qualifier())) {
            dt.setQualifier_(basedDt.qualifier());
        }

        dt.setRepresentationTerm(basedDt.representationTerm());
        dt.setBasedDtId(valueOf(basedDt.dtId()));
        dt.setContentComponentDefinition(basedDt.contentComponentDefinition());
        if (basedDt.definition() != null) {
            dt.setDefinition(basedDt.definition().content());
            dt.setDefinitionSource(basedDt.definition().source());
        }
        dt.setState(CcState.WIP.name());
        dt.setIsDeprecated((byte) 0);
        dt.setCommonlyUsed((byte) 0);

        if (basedDt.namespace() != null) {
            if (requester().isDeveloper() && basedDt.namespace().standard()) {
                dt.setNamespaceId(valueOf(basedDt.namespace().namespaceId()));
            } else if (!requester().isDeveloper() && !basedDt.namespace().standard()) {
                dt.setNamespaceId(valueOf(basedDt.namespace().namespaceId()));
            }
        }

        UserId requesterId = requester().userId();
        dt.setCreatedBy(valueOf(requesterId));
        dt.setLastUpdatedBy(valueOf(requesterId));
        dt.setOwnerUserId(valueOf(requesterId));
        LocalDateTime timestamp = LocalDateTime.now();
        dt.setCreationTimestamp(timestamp);
        dt.setLastUpdateTimestamp(timestamp);
        DtId dtId = new DtId(dslContext().insertInto(DT)
                .set(dt)
                .returning(DT.DT_ID).fetchOne().getDtId().toBigInteger());

        DtManifestRecord dtManifest = new DtManifestRecord();
        dtManifest.setDtId(valueOf(dtId));
        dtManifest.setBasedDtManifestId(valueOf(basedDt.dtManifestId()));
        dtManifest.setReleaseId(valueOf(releaseId));
        dtManifest.setDen(DenUtils.dtDen(dt.getQualifier_(), dt.getDataTypeTerm()));
        DtManifestId dtManifestId = new DtManifestId(
                dslContext().insertInto(DT_MANIFEST)
                        .set(dtManifest)
                        .returning(DT_MANIFEST.DT_MANIFEST_ID)
                        .fetchOne().getDtManifestId().toBigInteger());

        copyDtAwdPriFromBase(releaseId, dtId, basedDt.dtManifestId());

        for (DtScDetailsRecord basedDtSc : query.getDtScDetailsList(basedDtManifestId)) {

            DtScRecord dtScRecord = new DtScRecord();
            DtScManifestRecord dtScManifestRecord = new DtScManifestRecord();

            dtScRecord.setGuid(ScoreGuidUtils.randomGuid());
            dtScRecord.setObjectClassTerm(basedDtSc.objectClassTerm());
            dtScRecord.setPropertyTerm(basedDtSc.propertyTerm());
            dtScRecord.setRepresentationTerm(basedDtSc.representationTerm());
            if (basedDtSc.definition() != null) {
                dtScRecord.setDefinition(basedDtSc.definition().content());
                dtScRecord.setDefinitionSource(basedDtSc.definition().source());
            }
            dtScRecord.setOwnerDtId(dt.getDtId());
            dtScRecord.setCardinalityMin(basedDtSc.cardinality().min());
            dtScRecord.setCardinalityMax(basedDtSc.cardinality().max());
            dtScRecord.setBasedDtScId(valueOf(basedDtSc.dtScId()));
            if (basedDtSc.valueConstraint() != null) {
                dtScRecord.setDefaultValue(basedDtSc.valueConstraint().defaultValue());
                dtScRecord.setFixedValue(basedDtSc.valueConstraint().fixedValue());
            }
            dtScRecord.setCreatedBy(valueOf(requesterId));
            dtScRecord.setLastUpdatedBy(valueOf(requesterId));
            dtScRecord.setOwnerUserId(valueOf(requesterId));
            dtScRecord.setCreationTimestamp(timestamp);
            dtScRecord.setLastUpdateTimestamp(timestamp);
            DtScId dtScId = new DtScId(
                    dslContext().insertInto(DT_SC)
                            .set(dtScRecord)
                            .returning(DT_SC.DT_SC_ID)
                            .fetchOne().getDtScId().toBigInteger()
            );

            dtScManifestRecord.setReleaseId(valueOf(releaseId));
            dtScManifestRecord.setDtScId(valueOf(dtScId));
            dtScManifestRecord.setBasedDtScManifestId(valueOf(basedDtSc.dtScManifestId()));
            dtScManifestRecord.setOwnerDtManifestId(valueOf(dtManifestId));

            DtScManifestId dtScManifestId = new DtScManifestId(
                    dslContext().insertInto(DT_SC_MANIFEST)
                            .set(dtScManifestRecord)
                            .returning(DT_SC_MANIFEST.DT_SC_MANIFEST_ID)
                            .fetchOne().getDtScManifestId().toBigInteger());

            copyDtScAwdPriFromBase(releaseId, dtScId, basedDtSc.dtScManifestId());
        }

        return dtManifestId;
    }

    private void copyDtAwdPriFromBase(ReleaseId releaseId, DtId dtId, DtManifestId basedDtManifestId) {
        dslContext().insertInto(DT_AWD_PRI,
                        DT_AWD_PRI.RELEASE_ID,
                        DT_AWD_PRI.DT_ID,
                        DT_AWD_PRI.CDT_PRI_ID,
                        DT_AWD_PRI.XBT_MANIFEST_ID,
                        DT_AWD_PRI.CODE_LIST_MANIFEST_ID,
                        DT_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID,
                        DT_AWD_PRI.IS_DEFAULT)
                .select(dslContext().select(
                                inline(valueOf(releaseId)),
                                inline(valueOf(dtId)),
                                DT_AWD_PRI.CDT_PRI_ID,
                                xbtManifestIdInRelease(releaseId, DT_AWD_PRI.XBT_MANIFEST_ID),
                                codeListManifestIdInRelease(releaseId, DT_AWD_PRI.CODE_LIST_MANIFEST_ID),
                                agencyIdListManifestIdInRelease(releaseId, DT_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID),
                                DT_AWD_PRI.IS_DEFAULT)
                        .from(DT_AWD_PRI)
                        .join(DT_MANIFEST).on(and(
                                DT_AWD_PRI.RELEASE_ID.eq(DT_MANIFEST.RELEASE_ID),
                                DT_AWD_PRI.DT_ID.eq(DT_MANIFEST.DT_ID)
                        ))
                        .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(basedDtManifestId))))
                .execute();
    }

    private void copyDtScAwdPriFromBase(ReleaseId releaseId, DtScId dtScId,
                                        DtScManifestId basedDtScManifestId) {
        dslContext().insertInto(DT_SC_AWD_PRI,
                        DT_SC_AWD_PRI.RELEASE_ID,
                        DT_SC_AWD_PRI.DT_SC_ID,
                        DT_SC_AWD_PRI.CDT_PRI_ID,
                        DT_SC_AWD_PRI.XBT_MANIFEST_ID,
                        DT_SC_AWD_PRI.CODE_LIST_MANIFEST_ID,
                        DT_SC_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID,
                        DT_SC_AWD_PRI.IS_DEFAULT)
                .select(dslContext().select(
                                inline(valueOf(releaseId)),
                                inline(valueOf(dtScId)),
                                DT_SC_AWD_PRI.CDT_PRI_ID,
                                xbtManifestIdInRelease(releaseId, DT_SC_AWD_PRI.XBT_MANIFEST_ID),
                                codeListManifestIdInRelease(releaseId, DT_SC_AWD_PRI.CODE_LIST_MANIFEST_ID),
                                agencyIdListManifestIdInRelease(releaseId, DT_SC_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID),
                                DT_SC_AWD_PRI.IS_DEFAULT)
                        .from(DT_SC_AWD_PRI)
                        .join(DT_SC_MANIFEST).on(and(
                                DT_SC_AWD_PRI.RELEASE_ID.eq(DT_SC_MANIFEST.RELEASE_ID),
                                DT_SC_AWD_PRI.DT_SC_ID.eq(DT_SC_MANIFEST.DT_SC_ID)
                        ))
                        .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(valueOf(basedDtScManifestId))))
                .execute();
    }

    /**
     * The XBT, Code List and Agency ID List manifests that an allowed primitive (DT_AWD_PRI, DT_SC_AWD_PRI) points to
     * are the ones of {@code releaseId}, or of a release it depends on (release_dep, transitively), which are referenced
     * as they are. A Data Type created from a base (or revised) in {@code releaseId} therefore points to the manifest of
     * the same record in {@code releaseId}; a manifest of a release it depends on is kept. A record the base uses whose
     * manifest is neither of these cannot be pointed to, so the operation fails with the reason, instead of leaving the
     * allowed primitive pointing to a manifest of an unrelated release or dropping it.
     * <p>
     * Checks the allowed primitives of the Data Type and of its supplementary components.
     */
    private void assertAllowedPrimitivesOfDtAvailableInRelease(ReleaseId releaseId, DtManifestId baseDtManifestId) {
        List<String> missing = new ArrayList<>();
        collectMissing(missing, releaseId, "the Data Type",
                DT_AWD_PRI.join(DT_MANIFEST).on(and(
                        DT_AWD_PRI.RELEASE_ID.eq(DT_MANIFEST.RELEASE_ID),
                        DT_AWD_PRI.DT_ID.eq(DT_MANIFEST.DT_ID))),
                DT_AWD_PRI.XBT_MANIFEST_ID, DT_AWD_PRI.CODE_LIST_MANIFEST_ID, DT_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID,
                DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(baseDtManifestId)));
        collectMissing(missing, releaseId, "a supplementary component",
                DT_SC_AWD_PRI.join(DT_SC_MANIFEST).on(and(
                        DT_SC_AWD_PRI.RELEASE_ID.eq(DT_SC_MANIFEST.RELEASE_ID),
                        DT_SC_AWD_PRI.DT_SC_ID.eq(DT_SC_MANIFEST.DT_SC_ID))),
                DT_SC_AWD_PRI.XBT_MANIFEST_ID, DT_SC_AWD_PRI.CODE_LIST_MANIFEST_ID, DT_SC_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID,
                DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(valueOf(baseDtManifestId)));
        failIfAnyMissing(releaseId, "Data Type", missing);
    }

    /** Checks the allowed primitives of the supplementary component, as {@link #assertAllowedPrimitivesOfDtAvailableInRelease}. */
    private void assertAllowedPrimitivesOfDtScAvailableInRelease(ReleaseId releaseId, DtScManifestId baseDtScManifestId) {
        List<String> missing = new ArrayList<>();
        collectMissing(missing, releaseId, "the supplementary component",
                DT_SC_AWD_PRI.join(DT_SC_MANIFEST).on(and(
                        DT_SC_AWD_PRI.RELEASE_ID.eq(DT_SC_MANIFEST.RELEASE_ID),
                        DT_SC_AWD_PRI.DT_SC_ID.eq(DT_SC_MANIFEST.DT_SC_ID))),
                DT_SC_AWD_PRI.XBT_MANIFEST_ID, DT_SC_AWD_PRI.CODE_LIST_MANIFEST_ID, DT_SC_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID,
                DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(valueOf(baseDtScManifestId)));
        failIfAnyMissing(releaseId, "supplementary component", missing);
    }

    private void failIfAnyMissing(ReleaseId releaseId, String base, List<String> missing) {
        if (missing.isEmpty()) {
            return;
        }

        String releaseNum = dslContext().select(RELEASE.RELEASE_NUM).from(RELEASE)
                .where(RELEASE.RELEASE_ID.eq(valueOf(releaseId))).fetchOptional()
                .map(r -> r.get(RELEASE.RELEASE_NUM)).orElse(String.valueOf(releaseId));
        throw new IllegalArgumentException("The allowed primitives of the base " + base
                + " use records that neither release '" + releaseNum + "' nor the releases it depends on have a manifest of: " + String.join(", ", missing)
                + ". The allowed primitives of a Data Type or of a supplementary component have to point to manifests of"
                + " the release they belong to or to a release it depends on, so make these records available in release '" + releaseNum + "' first.");
    }

    private void collectMissing(List<String> missing, ReleaseId releaseId, String owner, Table<?> allowedPrimitives,
                                Field<ULong> xbtManifestId, Field<ULong> codeListManifestId,
                                Field<ULong> agencyIdListManifestId, Condition ofBase) {
        List<ULong> dependencies = releasesAvailableTo(releaseId);
        dependencies.remove(valueOf(releaseId));
        if (dependencies.isEmpty()) {
            dependencies.add(ULong.valueOf(0));
        }
        var baseXbt = XBT_MANIFEST.as("base_xbt");
        var targetXbt = XBT_MANIFEST.as("target_xbt");
        dslContext().selectDistinct(XBT.NAME, XBT.BUILTIN_TYPE)
                .from(allowedPrimitives)
                .join(baseXbt).on(baseXbt.XBT_MANIFEST_ID.eq(xbtManifestId))
                .join(XBT).on(XBT.XBT_ID.eq(baseXbt.XBT_ID))
                .where(and(ofBase, baseXbt.RELEASE_ID.notIn(dependencies), notExists(selectOne().from(targetXbt).where(and(
                        targetXbt.RELEASE_ID.eq(valueOf(releaseId)),
                        targetXbt.XBT_ID.eq(baseXbt.XBT_ID))))))
                .forEach(r -> missing.add("XBT '" + r.get(XBT.NAME) + "' (" + r.get(XBT.BUILTIN_TYPE)
                        + ") allowed for " + owner));

        var baseCodeList = CODE_LIST_MANIFEST.as("base_code_list");
        var targetCodeList = CODE_LIST_MANIFEST.as("target_code_list");
        dslContext().selectDistinct(CODE_LIST.NAME)
                .from(allowedPrimitives)
                .join(baseCodeList).on(baseCodeList.CODE_LIST_MANIFEST_ID.eq(codeListManifestId))
                .join(CODE_LIST).on(CODE_LIST.CODE_LIST_ID.eq(baseCodeList.CODE_LIST_ID))
                .where(and(ofBase, baseCodeList.RELEASE_ID.notIn(dependencies), notExists(selectOne().from(targetCodeList).where(and(
                        targetCodeList.RELEASE_ID.eq(valueOf(releaseId)),
                        targetCodeList.CODE_LIST_ID.eq(baseCodeList.CODE_LIST_ID))))))
                .forEach(r -> missing.add("Code List '" + r.get(CODE_LIST.NAME) + "' allowed for " + owner));

        var baseAgencyIdList = AGENCY_ID_LIST_MANIFEST.as("base_agency_id_list");
        var targetAgencyIdList = AGENCY_ID_LIST_MANIFEST.as("target_agency_id_list");
        dslContext().selectDistinct(AGENCY_ID_LIST.NAME)
                .from(allowedPrimitives)
                .join(baseAgencyIdList).on(baseAgencyIdList.AGENCY_ID_LIST_MANIFEST_ID.eq(agencyIdListManifestId))
                .join(AGENCY_ID_LIST).on(AGENCY_ID_LIST.AGENCY_ID_LIST_ID.eq(baseAgencyIdList.AGENCY_ID_LIST_ID))
                .where(and(ofBase, baseAgencyIdList.RELEASE_ID.notIn(dependencies), notExists(selectOne().from(targetAgencyIdList).where(and(
                        targetAgencyIdList.RELEASE_ID.eq(valueOf(releaseId)),
                        targetAgencyIdList.AGENCY_ID_LIST_ID.eq(baseAgencyIdList.AGENCY_ID_LIST_ID))))))
                .forEach(r -> missing.add("Agency ID List '" + r.get(AGENCY_ID_LIST.NAME) + "' allowed for " + owner));
    }

    /**
     * The release itself and the releases it depends on (release_dep, transitively): records of these releases can be
     * referenced as they are.
     */
    private List<ULong> releasesAvailableTo(ReleaseId releaseId) {
        List<ULong> releases = new ArrayList<>();
        releases.add(valueOf(releaseId));
        for (int i = 0; i < releases.size(); i++) {
            dslContext().select(RELEASE_DEP.DEPEND_ON_RELEASE_ID).from(RELEASE_DEP)
                    .where(RELEASE_DEP.RELEASE_ID.eq(releases.get(i)))
                    .fetch(RELEASE_DEP.DEPEND_ON_RELEASE_ID).forEach(id -> {
                        if (!releases.contains(id)) {
                            releases.add(id);
                        }
                    });
        }
        return releases;
    }

    /**
     * The manifest of the same record in {@code releaseId}, for the manifest an allowed primitive of a base points to
     * (see {@link #assertAllowedPrimitivesOfDtAvailableInRelease}, which fails when there is none).
     */
    private Field<ULong> xbtManifestIdInRelease(ReleaseId releaseId, Field<ULong> baseXbtManifestId) {
        var inRelease = XBT_MANIFEST.as("in_release");
        var base = XBT_MANIFEST.as("base");
        var baseInDependency = XBT_MANIFEST.as("base_in_dependency");
        List<ULong> dependencies = releasesAvailableTo(releaseId);
        dependencies.remove(valueOf(releaseId));
        Field<ULong> ofRelease = select(max(inRelease.XBT_MANIFEST_ID))
                .from(inRelease)
                .join(base).on(base.XBT_ID.eq(inRelease.XBT_ID))
                .where(and(
                        base.XBT_MANIFEST_ID.eq(baseXbtManifestId),
                        inRelease.RELEASE_ID.eq(valueOf(releaseId)))).asField();
        if (dependencies.isEmpty()) {
            return ofRelease;
        }
        // the manifest of the base itself when it belongs to a release this release depends on
        Field<ULong> asIs = select(baseInDependency.XBT_MANIFEST_ID)
                .from(baseInDependency)
                .where(and(
                        baseInDependency.XBT_MANIFEST_ID.eq(baseXbtManifestId),
                        baseInDependency.RELEASE_ID.in(dependencies))).asField();
        return coalesce(ofRelease, asIs);
    }

    private Field<ULong> codeListManifestIdInRelease(ReleaseId releaseId, Field<ULong> baseCodeListManifestId) {
        var inRelease = CODE_LIST_MANIFEST.as("in_release");
        var base = CODE_LIST_MANIFEST.as("base");
        var baseInDependency = CODE_LIST_MANIFEST.as("base_in_dependency");
        List<ULong> dependencies = releasesAvailableTo(releaseId);
        dependencies.remove(valueOf(releaseId));
        Field<ULong> ofRelease = select(max(inRelease.CODE_LIST_MANIFEST_ID))
                .from(inRelease)
                .join(base).on(base.CODE_LIST_ID.eq(inRelease.CODE_LIST_ID))
                .where(and(
                        base.CODE_LIST_MANIFEST_ID.eq(baseCodeListManifestId),
                        inRelease.RELEASE_ID.eq(valueOf(releaseId)))).asField();
        if (dependencies.isEmpty()) {
            return ofRelease;
        }
        // the manifest of the base itself when it belongs to a release this release depends on
        Field<ULong> asIs = select(baseInDependency.CODE_LIST_MANIFEST_ID)
                .from(baseInDependency)
                .where(and(
                        baseInDependency.CODE_LIST_MANIFEST_ID.eq(baseCodeListManifestId),
                        baseInDependency.RELEASE_ID.in(dependencies))).asField();
        return coalesce(ofRelease, asIs);
    }

    private Field<ULong> agencyIdListManifestIdInRelease(ReleaseId releaseId, Field<ULong> baseAgencyIdListManifestId) {
        var inRelease = AGENCY_ID_LIST_MANIFEST.as("in_release");
        var base = AGENCY_ID_LIST_MANIFEST.as("base");
        var baseInDependency = AGENCY_ID_LIST_MANIFEST.as("base_in_dependency");
        List<ULong> dependencies = releasesAvailableTo(releaseId);
        dependencies.remove(valueOf(releaseId));
        Field<ULong> ofRelease = select(max(inRelease.AGENCY_ID_LIST_MANIFEST_ID))
                .from(inRelease)
                .join(base).on(base.AGENCY_ID_LIST_ID.eq(inRelease.AGENCY_ID_LIST_ID))
                .where(and(
                        base.AGENCY_ID_LIST_MANIFEST_ID.eq(baseAgencyIdListManifestId),
                        inRelease.RELEASE_ID.eq(valueOf(releaseId)))).asField();
        if (dependencies.isEmpty()) {
            return ofRelease;
        }
        // the manifest of the base itself when it belongs to a release this release depends on
        Field<ULong> asIs = select(baseInDependency.AGENCY_ID_LIST_MANIFEST_ID)
                .from(baseInDependency)
                .where(and(
                        baseInDependency.AGENCY_ID_LIST_MANIFEST_ID.eq(baseAgencyIdListManifestId),
                        baseInDependency.RELEASE_ID.in(dependencies))).asField();
        return coalesce(ofRelease, asIs);
    }

    @Override
    public DtScManifestId appendDtSc(DtManifestId ownerDtManifestId) {

        if (ownerDtManifestId == null) {
            throw new IllegalArgumentException("`ownerDtManifestId` must not be null.");
        }

        var query = repositoryFactory().dtQueryRepository(requester());
        DtSummaryRecord dt = query.getDtSummary(ownerDtManifestId);
        if (dt == null) {
            throw new IllegalArgumentException("DT record not found.");
        }

        DtScRecord dtScRecord = new DtScRecord();
        dtScRecord.setGuid(ScoreGuidUtils.randomGuid());
        dtScRecord.setObjectClassTerm(dt.dataTypeTerm());
        dtScRecord.setPropertyTerm(getUniquePropertyTerm(dt.release().releaseId()));

        String defaultRepresentationTerm = "Text";
        dtScRecord.setRepresentationTerm(defaultRepresentationTerm);
        dtScRecord.setOwnerDtId(valueOf(dt.dtId()));
        dtScRecord.setCardinalityMin(0);
        dtScRecord.setCardinalityMax(1);
        dtScRecord.setCreatedBy(valueOf(requester().userId()));
        dtScRecord.setLastUpdatedBy(valueOf(requester().userId()));
        dtScRecord.setOwnerUserId(valueOf(requester().userId()));
        LocalDateTime timestamp = LocalDateTime.now();
        dtScRecord.setCreationTimestamp(timestamp);
        dtScRecord.setLastUpdateTimestamp(timestamp);

        DtScId dtScId = new DtScId(
                dslContext().insertInto(DT_SC)
                        .set(dtScRecord)
                        .returning(DT_SC.DT_SC_ID)
                        .fetchOne().getDtScId().toBigInteger());

        DtScManifestRecord dtScManifestRecord = new DtScManifestRecord();
        dtScManifestRecord.setDtScId(valueOf(dtScId));
        dtScManifestRecord.setReleaseId(valueOf(dt.release().releaseId()));
        dtScManifestRecord.setOwnerDtManifestId(valueOf(dt.dtManifestId()));

        DtScManifestId dtScManifestId = new DtScManifestId(
                dslContext().insertInto(DT_SC_MANIFEST)
                        .set(dtScManifestRecord)
                        .returning(DT_SC_MANIFEST.DT_SC_MANIFEST_ID)
                        .fetchOne().getDtScManifestId().toBigInteger());

        insertDtScAwdPriByRepresentationTerm(dtScManifestId, defaultRepresentationTerm);

        return dtScManifestId;
    }

    private String getUniquePropertyTerm(ReleaseId releaseId) {
        List<String> propertyTerms = dslContext().selectDistinct(DT_SC.PROPERTY_TERM)
                .from(DT_SC)
                .join(DT_SC_MANIFEST).on(DT_SC.DT_SC_ID.eq(DT_SC_MANIFEST.DT_SC_ID))
                .join(RELEASE).on(DT_SC_MANIFEST.RELEASE_ID.eq(RELEASE.RELEASE_ID))
                .where(and(
                        RELEASE.RELEASE_ID.eq(valueOf(releaseId)),
                        DT_SC.PROPERTY_TERM.like("Property Term%")
                ))
                .fetchInto(String.class);

        List<Integer> existingNumbers = propertyTerms.stream().filter(e -> e.startsWith("Property Term "))
                .map(e -> e.substring("Property Term ".length()))
                .map(e -> {
                    try {
                        return Integer.parseInt(e.trim());
                    } catch (NumberFormatException ex) {
                        return 0;
                    }
                }).collect(Collectors.toList());

        int propertyTermNum = 1;
        while (true) {
            if (!existingNumbers.contains(propertyTermNum)) {
                break;
            }
            propertyTermNum++;
        }

        return "Property Term " + propertyTermNum;
    }

    private void insertDtScAwdPriByRepresentationTerm(DtScManifestId dtScManifestId, String representationTerm) {

        if (dtScManifestId == null) {
            throw new IllegalArgumentException("`dtScManifestId` must not be null.");
        }

        var query = repositoryFactory().dtQueryRepository(requester());
        List<DtAwdPriDetailsRecord> dtAwdPriList = query.getDefaultPrimitiveValues(representationTerm);

        DtScSummaryRecord dtSc = query.getDtScSummary(dtScManifestId);
        if (dtSc == null) {
            throw new IllegalArgumentException("DT_SC record not found.");
        }

        dslContext().batch(
                dtAwdPriList.stream()
                        .filter(e -> e.xbt() != null)
                        .map(dtAwdPri -> {
                            String cdtPriName = dtAwdPri.cdtPriName();

                            DtScAwdPriRecord dtScAwdPriRecord = new DtScAwdPriRecord();
                            dtScAwdPriRecord.setReleaseId(valueOf(dtSc.release().releaseId()));
                            dtScAwdPriRecord.setDtScId(valueOf(dtSc.dtScId()));
                            dtScAwdPriRecord.setCdtPriId(dslContext().select(CDT_PRI.CDT_PRI_ID)
                                    .from(CDT_PRI)
                                    .where(CDT_PRI.NAME.eq(cdtPriName))
                                    .fetchOneInto(ULong.class));
                            dtScAwdPriRecord.setXbtManifestId(valueOf(dtAwdPri.xbt().xbtManifestId()));
                            dtScAwdPriRecord.setIsDefault((byte) (dtAwdPri.isDefault() ? 1 : 0));

                            return dslContext().insertInto(DT_SC_AWD_PRI).set(dtScAwdPriRecord);
                        }).collect(Collectors.toList())
        ).execute();
    }

    @Override
    public DtScManifestId createDtScFromBase(DtManifestId ownerDtManifestId, DtScManifestId basedDtScManifestId) {

        if (ownerDtManifestId == null) {
            throw new IllegalArgumentException("`ownerDtManifestId` must not be null.");
        }

        if (basedDtScManifestId == null) {
            throw new IllegalArgumentException("`basedDtScManifestId` must not be null.");
        }

        var query = repositoryFactory().dtQueryRepository(requester());
        DtSummaryRecord dt = query.getDtSummary(ownerDtManifestId);
        if (dt == null) {
            throw new IllegalArgumentException("DT record not found.");
        }

        DtScSummaryRecord basedDtSc = query.getDtScSummary(basedDtScManifestId);
        if (basedDtSc == null) {
            throw new IllegalArgumentException("DT_SC record not found.");
        }

        assertAllowedPrimitivesOfDtScAvailableInRelease(dt.release().releaseId(), basedDtSc.dtScManifestId());

        DtScRecord dtScRecord = new DtScRecord();
        dtScRecord.setGuid(basedDtSc.guid().value());
        dtScRecord.setObjectClassTerm(basedDtSc.objectClassTerm());
        dtScRecord.setPropertyTerm(basedDtSc.propertyTerm());
        dtScRecord.setRepresentationTerm(basedDtSc.representationTerm());
        dtScRecord.setOwnerDtId(valueOf(dt.dtId()));
        dtScRecord.setCardinalityMin(basedDtSc.cardinality().min());
        dtScRecord.setCardinalityMax(basedDtSc.cardinality().max());
        dtScRecord.setCreatedBy(valueOf(requester().userId()));
        dtScRecord.setLastUpdatedBy(valueOf(requester().userId()));
        dtScRecord.setOwnerUserId(valueOf(requester().userId()));
        LocalDateTime timestamp = LocalDateTime.now();
        dtScRecord.setCreationTimestamp(timestamp);
        dtScRecord.setLastUpdateTimestamp(timestamp);

        DtScId dtScId = new DtScId(
                dslContext().insertInto(DT_SC)
                        .set(dtScRecord)
                        .returning(DT_SC.DT_SC_ID)
                        .fetchOne().getDtScId().toBigInteger());

        DtScManifestRecord dtScManifestRecord = new DtScManifestRecord();
        dtScManifestRecord.setDtScId(valueOf(dtScId));
        dtScManifestRecord.setReleaseId(valueOf(dt.release().releaseId()));
        dtScManifestRecord.setOwnerDtManifestId(valueOf(dt.dtManifestId()));
        dtScManifestRecord.setBasedDtScManifestId(valueOf(basedDtSc.dtScManifestId()));

        DtScManifestId dtScManifestId = new DtScManifestId(
                dslContext().insertInto(DT_SC_MANIFEST)
                        .set(dtScManifestRecord)
                        .returning(DT_SC_MANIFEST.DT_SC_MANIFEST_ID)
                        .fetchOne().getDtScManifestId().toBigInteger());

        copyDtScAwdPriFromBase(dt.release().releaseId(), dtScId, basedDtSc.dtScManifestId());

        return dtScManifestId;
    }

    @Override
    public boolean updateLogId(DtManifestId dtManifestId, LogId logId) {
        int numOfUpdatedRecords = dslContext().update(DT_MANIFEST)
                .set(DT_MANIFEST.LOG_ID, valueOf(logId))
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                .execute();
        return numOfUpdatedRecords == 1;
    }

    @Override
    public boolean update(DtManifestId dtManifestId,
                          @Nullable String qualifier,
                          @Nullable String sixDigitId,
                          @Nullable Boolean deprecated,
                          @Nullable NamespaceId namespaceId,
                          @Nullable String contentComponentDefinition,
                          @Nullable Definition definition) {

        var query = repositoryFactory().dtQueryRepository(requester());
        DtSummaryRecord dt = query.getDtSummary(dtManifestId);

        // update bdt record.
        UpdateSetFirstStep<DtRecord> firstStep = dslContext().update(DT);
        UpdateSetMoreStep<DtRecord> moreStep = null;
        boolean denChanged = false;
        String newDen = null;
        if (qualifier != null && compare(dt.qualifier(), qualifier) != 0) {
            denChanged = true;
            newDen = DenUtils.dtDen(qualifier, dt.dataTypeTerm());
            if (StringUtils.hasLength(qualifier)) {
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .set(DT.QUALIFIER, qualifier);
            } else {
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .setNull(DT.QUALIFIER);
            }
        }
        if (sixDigitId != null && compare(dt.sixDigitId(), sixDigitId) != 0) {
            if (hasLength(sixDigitId)) {
                if (query.hasDuplicateSixDigitId(dtManifestId, sixDigitId)) {
                    throw new IllegalArgumentException("Six Digit Id '" + sixDigitId + "' already exist.");
                }
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .set(DT.SIX_DIGIT_ID, sixDigitId);
            } else {
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .setNull(DT.SIX_DIGIT_ID);
            }
        }
        if (contentComponentDefinition != null && compare(dt.contentComponentDefinition(), contentComponentDefinition) != 0) {
            if (hasLength(contentComponentDefinition)) {
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .set(DT.CONTENT_COMPONENT_DEFINITION, contentComponentDefinition);
            } else {
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .setNull(DT.CONTENT_COMPONENT_DEFINITION);
            }
        }
        if (definition != null) {
            if (dt.definition() == null ? StringUtils.hasLength(definition.content()) : compare(dt.definition().content(), definition.content()) != 0) {
                if (StringUtils.hasLength(definition.content())) {
                    moreStep = ((moreStep != null) ? moreStep : firstStep)
                            .set(DT.DEFINITION, definition.content());
                } else {
                    moreStep = ((moreStep != null) ? moreStep : firstStep)
                            .setNull(DT.DEFINITION);
                }
            }
            if (dt.definition() == null ? StringUtils.hasLength(definition.source()) : compare(dt.definition().source(), definition.source()) != 0) {
                if (StringUtils.hasLength(definition.source())) {
                    moreStep = ((moreStep != null) ? moreStep : firstStep)
                            .set(DT.DEFINITION_SOURCE, definition.source());
                } else {
                    moreStep = ((moreStep != null) ? moreStep : firstStep)
                            .setNull(DT.DEFINITION_SOURCE);
                }
            }
        }
        if (deprecated != null && dt.deprecated() != deprecated) {
            moreStep = ((moreStep != null) ? moreStep : firstStep)
                    .set(DT.IS_DEPRECATED, (byte) (deprecated ? 1 : 0));
        }
        if (namespaceId != null) {
            if (!namespaceId.equals(dt.namespaceId())) {
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .set(DT.NAMESPACE_ID, valueOf(namespaceId));
            }
        } else {
            moreStep = ((moreStep != null) ? moreStep : firstStep)
                    .setNull(DT.NAMESPACE_ID);
        }

        int numOfUpdatedRecords = 0;
        if (moreStep != null) {
            numOfUpdatedRecords = moreStep.set(DT.LAST_UPDATED_BY, valueOf(requester().userId()))
                    .set(DT.LAST_UPDATE_TIMESTAMP, LocalDateTime.now())
                    .where(DT.DT_ID.eq(valueOf(dt.dtId())))
                    .execute();
        }

        if (denChanged) {
            syncDensAfterTheDen(dtManifestId, newDen);
        }

        return numOfUpdatedRecords == 1;
    }

    /**
     * The names that are made of the name of the Data Type, written again for it: the DEN of the Data Type, the DENs of the
     * BCCPs that use it, and the DENs of the BCCs that point to those (by {@code syncDen} of the ACC repository). A rename
     * of the qualifier does it, and so does the cancel of a revision that renamed, which is back to the name of the
     * previous revision.
     */
    private void syncDensAfterTheDen(DtManifestId dtManifestId, String newDen) {
        dslContext().update(DT_MANIFEST)
                .set(DT_MANIFEST.DEN, newDen)
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                .execute();

        var accCommand = repositoryFactory().accCommandRepository(requester());
        for (Record2<ULong, String> bccp : dslContext().select(BCCP_MANIFEST.BCCP_MANIFEST_ID, BCCP.PROPERTY_TERM)
                .from(BCCP_MANIFEST)
                .join(BCCP).on(BCCP_MANIFEST.BCCP_ID.eq(BCCP.BCCP_ID))
                .where(BCCP_MANIFEST.BDT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                .fetch()) {
            dslContext().update(BCCP_MANIFEST)
                    .set(BCCP_MANIFEST.DEN, DenUtils.bccpDen(bccp.get(BCCP.PROPERTY_TERM), newDen))
                    .where(BCCP_MANIFEST.BCCP_MANIFEST_ID.eq(bccp.get(BCCP_MANIFEST.BCCP_MANIFEST_ID)))
                    .execute();
            dslContext().select(BCC_MANIFEST.BCC_MANIFEST_ID).from(BCC_MANIFEST)
                    .where(BCC_MANIFEST.TO_BCCP_MANIFEST_ID.eq(bccp.get(BCCP_MANIFEST.BCCP_MANIFEST_ID)))
                    .fetch(BCC_MANIFEST.BCC_MANIFEST_ID)
                    .forEach(id -> accCommand.syncDen(new BccManifestId(id.toBigInteger())));
        }
    }

    @Override
    public boolean updateState(DtManifestId dtManifestId, CcState nextState) {

        var query = repositoryFactory().dtQueryRepository(requester());
        DtSummaryRecord dt = query.getDtSummary(dtManifestId);

        CcState prevState = dt.state();

        UpdateSetMoreStep moreStep = dslContext().update(DT)
                .set(DT.STATE, nextState.name());

        // Change owner of CC when it restored.
        if (prevState == CcState.Deleted && nextState == CcState.WIP) {
            moreStep = moreStep.set(DT.OWNER_USER_ID, valueOf(requester().userId()));
        }

        if (!prevState.isImplicitMove(nextState)) {
            moreStep = moreStep.set(DT.LAST_UPDATED_BY, valueOf(requester().userId()))
                    .set(DT.LAST_UPDATE_TIMESTAMP, LocalDateTime.now());
        }

        int numOfUpdatedRecords = moreStep.where(DT.DT_ID.eq(valueOf(dt.dtId())))
                .execute();
        boolean updated = numOfUpdatedRecords == 1;

        if (updated) {
            // update associations' state.
            updateDtScState(dt, nextState);

            // Post-processing
            if (nextState == CcState.Published || nextState == CcState.Production) {
                // Issue #1298
                // Update 'deprecated' properties in associated BIEs
                if (dt.deprecated()) {
                    dslContext().update(BBIE_SC.join(BBIE).on(BBIE_SC.BBIE_ID.eq(BBIE.BBIE_ID))
                                    .join(BBIEP).on(BBIE.TO_BBIEP_ID.eq(BBIEP.BBIEP_ID))
                                    .join(BCCP_MANIFEST).on(BBIEP.BASED_BCCP_MANIFEST_ID.eq(BCCP_MANIFEST.BCCP_MANIFEST_ID)))
                            .set(BBIE.IS_DEPRECATED, (byte) 1)
                            .set(BBIE_SC.IS_DEPRECATED, (byte) 1)
                            .where(BCCP_MANIFEST.BDT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                            .execute();
                }
            }
        }

        return updated;
    }

    private void updateDtScState(DtSummaryRecord dt, CcState nextState) {
        CcState prevState = dt.state();

        UpdateSetFirstStep firstStep = dslContext().update(DT_SC);
        UpdateSetMoreStep moreStep = null;

        // Change owner of CC when it restored.
        if (prevState == CcState.Deleted && nextState == CcState.WIP) {
            moreStep = ((moreStep != null) ? moreStep : firstStep)
                    .set(DT_SC.OWNER_USER_ID, valueOf(requester().userId()));
        }

        if (!prevState.isImplicitMove(nextState)) {
            moreStep = ((moreStep != null) ? moreStep : firstStep)
                    .set(DT_SC.LAST_UPDATED_BY, valueOf(requester().userId()))
                    .set(DT_SC.LAST_UPDATE_TIMESTAMP, LocalDateTime.now());
        }

        var query = repositoryFactory().dtQueryRepository(requester());
        var dtScList = query.getDtScSummaryList(dt.dtManifestId());
        if (moreStep != null) {
            moreStep.where(DT_SC.DT_SC_ID.in(valueOf(
                            dtScList.stream()
                                    .map(e -> e.dtScId()).collect(Collectors.toSet())
                    )))
                    .execute();
        }

        // Post-processing
        if (nextState == CcState.Published || nextState == CcState.Production) {
            // Issue #1298
            // Update 'deprecated' properties in associated BIEs
            Collection<DtScManifestId> deprecatedDtScManifestIdList =
                    dtScList.stream().filter(e -> e.deprecated())
                            .map(e -> e.dtScManifestId()).collect(Collectors.toSet());
            if (!deprecatedDtScManifestIdList.isEmpty()) {
                dslContext().update(BBIE_SC)
                        .set(BBIE_SC.IS_DEPRECATED, (byte) 1)
                        .where(BBIE_SC.BASED_DT_SC_MANIFEST_ID.in(valueOf(deprecatedDtScManifestIdList)))
                        .execute();
            }
        }
    }

    @Override
    public boolean updateDtSc(DtScManifestId dtScManifestId,
                              @Nullable String propertyTerm,
                              @Nullable String representationTerm,
                              @Nullable Cardinality cardinality,
                              @Nullable Boolean deprecated,
                              @Nullable ValueConstraint valueConstraint,
                              @Nullable Definition definition) {

        var query = repositoryFactory().dtQueryRepository(requester());
        DtScSummaryRecord dtSc = query.getDtScSummary(dtScManifestId);

        // update bdtSc record.
        UpdateSetFirstStep<DtScRecord> firstStep = dslContext().update(DT_SC);
        UpdateSetMoreStep<DtScRecord> moreStep = null;
        if (propertyTerm != null && compare(dtSc.propertyTerm(), propertyTerm) != 0) {
            if (!hasLength(propertyTerm)) {
                throw new IllegalArgumentException("'propertyTerm' must not be null.");
            }
            moreStep = ((moreStep != null) ? moreStep : firstStep)
                    .set(DT_SC.PROPERTY_TERM, propertyTerm);
        }
        if (representationTerm != null && compare(dtSc.representationTerm(), representationTerm) != 0) {
            if (!hasLength(representationTerm)) {
                throw new IllegalArgumentException("'representationTerm' must not be null.");
            }
            moreStep = ((moreStep != null) ? moreStep : firstStep)
                    .set(DT_SC.REPRESENTATION_TERM, representationTerm);
        }
        if (cardinality != null) {
            if (dtSc.cardinality().min() != cardinality.min()) {
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .set(DT_SC.CARDINALITY_MIN, cardinality.min());
            }
            if (dtSc.cardinality().max() != cardinality.max()) {
                moreStep = ((moreStep != null) ? moreStep : firstStep)
                        .set(DT_SC.CARDINALITY_MAX, cardinality.max());
            }
        }
        if (definition != null) {
            if (dtSc.definition() == null ? StringUtils.hasLength(definition.content()) : compare(dtSc.definition().content(), definition.content()) != 0) {
                if (hasLength(definition.content())) {
                    moreStep = ((moreStep != null) ? moreStep : firstStep)
                            .set(DT_SC.DEFINITION, definition.content());
                } else {
                    moreStep = ((moreStep != null) ? moreStep : firstStep)
                            .setNull(DT_SC.DEFINITION);
                }
            }
            if (dtSc.definition() == null ? StringUtils.hasLength(definition.source()) : compare(dtSc.definition().source(), definition.source()) != 0) {
                if (hasLength(definition.source())) {
                    moreStep = ((moreStep != null) ? moreStep : firstStep)
                            .set(DT_SC.DEFINITION_SOURCE, definition.source());
                } else {
                    moreStep = ((moreStep != null) ? moreStep : firstStep)
                            .setNull(DT_SC.DEFINITION_SOURCE);
                }
            }
        } else {
            moreStep = ((moreStep != null) ? moreStep : firstStep)
                    .setNull(DT_SC.DEFINITION)
                    .setNull(DT_SC.DEFINITION_SOURCE);
        }
        if (valueConstraint != null) {
            moreStep = ValueConstraintUpdates.apply(firstStep, moreStep, dtSc.valueConstraint(), valueConstraint,
                    DT_SC.FIXED_VALUE, DT_SC.DEFAULT_VALUE);
        } else {
            moreStep = ((moreStep != null) ? moreStep : firstStep)
                    .setNull(DT_SC.DEFAULT_VALUE)
                    .setNull(DT_SC.FIXED_VALUE);
        }

        int numOfUpdatedRecords = 0;
        if (moreStep != null) {
            numOfUpdatedRecords = moreStep.set(DT_SC.LAST_UPDATED_BY, valueOf(requester().userId()))
                    .set(DT_SC.LAST_UPDATE_TIMESTAMP, LocalDateTime.now())
                    .where(DT_SC.DT_SC_ID.eq(valueOf(dtSc.dtScId())))
                    .execute();
        }

        return numOfUpdatedRecords == 1;
    }

    @Override
    public boolean delete(DtManifestId dtManifestId) {

        var query = repositoryFactory().dtQueryRepository(requester());

        DtDetailsRecord dt = query.getDtDetails(dtManifestId);

        dslContext().update(DT_MANIFEST)
                .setNull(DT_MANIFEST.LOG_ID)
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                .execute();

        dslContext().update(LOG)
                .setNull(LOG.PREV_LOG_ID)
                .setNull(LOG.NEXT_LOG_ID)
                .where(LOG.REFERENCE.eq(dt.guid().value()))
                .execute();

        dslContext().deleteFrom(LOG)
                .where(LOG.REFERENCE.eq(dt.guid().value()))
                .execute();

        // discard DT_SCs
        List<DtScDetailsRecord> dtScList = query.getDtScDetailsList(dtManifestId);
        if (!dtScList.isEmpty()) {
            // discard DT_SC_AWD_PRIs
            Collection<DtScAwdPriId> dtScAwdPriIds =
                    dtScList.stream().map(e -> e.dtScAwdPriList()).flatMap(Collection::stream)
                            .map(e -> e.dtScAwdPriId()).collect(Collectors.toSet());
            dslContext().deleteFrom(DT_SC_AWD_PRI)
                    .where(DT_SC_AWD_PRI.DT_SC_AWD_PRI_ID.in(valueOf(dtScAwdPriIds)))
                    .execute();

            dslContext().deleteFrom(DT_SC_MANIFEST)
                    .where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                    .execute();

            dslContext().deleteFrom(DT_SC)
                    .where(DT_SC.DT_SC_ID.in(valueOf(
                            dtScList.stream().map(e -> e.dtScId()).collect(Collectors.toSet())
                    )))
                    .execute();
        }

        // discard assigned DT in modules
        dslContext().deleteFrom(MODULE_DT_MANIFEST)
                .where(MODULE_DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                .execute();

        if (!dt.dtAwdPriList().isEmpty()) {
            dslContext().deleteFrom(DT_AWD_PRI)
                    .where(DT_AWD_PRI.DT_AWD_PRI_ID.in(valueOf(
                            dt.dtAwdPriList().stream().map(e -> e.dtAwdPriId()).collect(Collectors.toSet())
                    )))
                    .execute();
        }

        // discard corresponding GitHub issue links (issue #1533)
        dslContext().deleteFrom(GITHUB_ISSUE_DT_MANIFEST)
                .where(GITHUB_ISSUE_DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                .execute();

        // discard corresponding tags
        dslContext().deleteFrom(DT_MANIFEST_TAG)
                .where(DT_MANIFEST_TAG.DT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                .execute();

        // discard DT
        dslContext().deleteFrom(DT_MANIFEST)
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dtManifestId)))
                .execute();

        int numOfDeletedRecords = dslContext().deleteFrom(DT)
                .where(DT.DT_ID.eq(valueOf(dt.dtId())))
                .execute();
        return numOfDeletedRecords == 1;
    }

    @Override
    public boolean delete(DtScManifestId dtScManifestId) {

        if (dtScManifestId == null) {
            throw new IllegalArgumentException("`dtScManifestId` must not be null.");
        }

        var query = repositoryFactory().dtQueryRepository(requester());
        DtScDetailsRecord dtSc = query.getDtScDetails(dtScManifestId);
        if (dtSc == null) {
            throw new IllegalArgumentException("DT_SC record not found.");
        }

        DtScDetailsRecord prev = null;
        DtScDetailsRecord next = null;
        if (dtSc.prevDtScManifestId() != null) {
            prev = query.getDtScDetails(dtSc.prevDtScManifestId());
        }
        if (dtSc.nextDtScManifestId() != null) {
            next = query.getDtScDetails(dtSc.nextDtScManifestId());
        }
        if (prev != null) {
            if (next != null) {
                dslContext().update(DT_SC_MANIFEST)
                        .set(DT_SC_MANIFEST.NEXT_DT_SC_MANIFEST_ID, valueOf(next.dtScManifestId()))
                        .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(valueOf(prev.dtScManifestId())))
                        .execute();
            } else {
                dslContext().update(DT_SC_MANIFEST)
                        .setNull(DT_SC_MANIFEST.NEXT_DT_SC_MANIFEST_ID)
                        .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(valueOf(prev.dtScManifestId())))
                        .execute();
            }
        }
        if (next != null) {
            if (prev != null) {
                dslContext().update(DT_SC_MANIFEST)
                        .set(DT_SC_MANIFEST.PREV_DT_SC_MANIFEST_ID, valueOf(prev.dtScManifestId()))
                        .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(valueOf(next.dtScManifestId())))
                        .execute();
            } else {
                dslContext().update(DT_SC_MANIFEST)
                        .setNull(DT_SC_MANIFEST.PREV_DT_SC_MANIFEST_ID)
                        .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(valueOf(next.dtScManifestId())))
                        .execute();
            }
        }

        // discard DT_SC_AWD_PRIs
        dslContext().deleteFrom(DT_SC_AWD_PRI)
                .where(DT_SC_AWD_PRI.DT_SC_AWD_PRI_ID.in(valueOf(
                        dtSc.dtScAwdPriList().stream().map(e -> e.dtScAwdPriId()).collect(Collectors.toSet()))
                ))
                .execute();

        int numOfDeletedRecords = dslContext().delete(DT_SC_MANIFEST)
                .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(valueOf(dtScManifestId)))
                .execute();

        // the revisions around the record that is deleted are not linked to it any more
        dslContext().update(DT_SC)
                .setNull(DT_SC.NEXT_DT_SC_ID)
                .where(DT_SC.NEXT_DT_SC_ID.eq(valueOf(dtSc.dtScId())))
                .execute();
        dslContext().update(DT_SC)
                .setNull(DT_SC.PREV_DT_SC_ID)
                .where(DT_SC.PREV_DT_SC_ID.eq(valueOf(dtSc.dtScId())))
                .execute();

        dslContext().deleteFrom(DT_SC)
                .where(DT_SC.DT_SC_ID.eq(valueOf(dtSc.dtScId())))
                .execute();

        return numOfDeletedRecords == 1;
    }

    @Override
    public void revise(DtManifestId dtManifestId) {

        var query = repositoryFactory().dtQueryRepository(requester());
        DtDetailsRecord prevDt = query.getDtDetails(dtManifestId);

        assertAllowedPrimitivesOfDtAvailableInRelease(prevDt.release().releaseId(), prevDt.dtManifestId());

        // creates new bdt for revised record.
        DtRecord nextDtRecord = dslContext().selectFrom(DT)
                .where(DT.DT_ID.eq(valueOf(prevDt.dtId())))
                .fetchOne().copy();
        nextDtRecord.setState(CcState.WIP.name());
        nextDtRecord.setCreatedBy(valueOf(requester().userId()));
        nextDtRecord.setLastUpdatedBy(valueOf(requester().userId()));
        nextDtRecord.setOwnerUserId(valueOf(requester().userId()));
        LocalDateTime timestamp = LocalDateTime.now();
        nextDtRecord.setCreationTimestamp(timestamp);
        nextDtRecord.setLastUpdateTimestamp(timestamp);
        nextDtRecord.setPrevDtId(valueOf(prevDt.dtId()));
        // the base is the latest record of the base, which is what the manifest has
        nextDtRecord.setBasedDtId(dslContext().select(DT_MANIFEST.as("based").DT_ID)
                .from(DT_MANIFEST)
                .join(DT_MANIFEST.as("based")).on(DT_MANIFEST.BASED_DT_MANIFEST_ID.eq(DT_MANIFEST.as("based").DT_MANIFEST_ID))
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(prevDt.dtManifestId())))
                .fetchOptionalInto(ULong.class).orElse(null));
        DtId nextDtId = new DtId(dslContext().insertInto(DT)
                .set(nextDtRecord)
                .returning(DT.DT_ID)
                .fetchOne().getDtId().toBigInteger());

        dslContext().update(DT)
                .set(DT.NEXT_DT_ID, valueOf(nextDtId))
                .where(DT.DT_ID.eq(valueOf(prevDt.dtId())))
                .execute();

        copyDtAwdPriFromBase(prevDt.release().releaseId(), nextDtId, prevDt.dtManifestId());

        dslContext().update(DT_MANIFEST)
                .set(DT_MANIFEST.DT_ID, valueOf(nextDtId))
                .set(DT_MANIFEST.CONFLICT, (byte) 0)
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(prevDt.dtManifestId())))
                .execute();

        // revise DT_SCs: the records they are made from, and the latest record of what each is based on (which is what
        // the manifest has), are read at once
        Map<ULong, DtScRecord> dtScRecords = dslContext().selectFrom(DT_SC)
                .where(DT_SC.DT_SC_ID.in(dslContext().select(DT_SC_MANIFEST.DT_SC_ID).from(DT_SC_MANIFEST)
                        .where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(valueOf(prevDt.dtManifestId())))))
                .fetchMap(DT_SC.DT_SC_ID);
        Map<ULong, ULong> basedDtScIds = new HashMap<>();
        dslContext().select(DT_SC_MANIFEST.DT_SC_MANIFEST_ID, DT_SC_MANIFEST.as("based").DT_SC_ID)
                .from(DT_SC_MANIFEST)
                .join(DT_SC_MANIFEST.as("based")).on(DT_SC_MANIFEST.BASED_DT_SC_MANIFEST_ID.eq(DT_SC_MANIFEST.as("based").DT_SC_MANIFEST_ID))
                .where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(valueOf(prevDt.dtManifestId())))
                .fetch()
                .forEach(e -> basedDtScIds.put(e.value1(), e.value2()));
        for (DtScSummaryRecord dtSc : query.getDtScSummaryList(prevDt.dtManifestId())) {

            DtScRecord prevDtSc = dtScRecords.get(valueOf(dtSc.dtScId()));

            DtScRecord nextDtSc = prevDtSc.copy();
            nextDtSc.setOwnerDtId(valueOf(nextDtId));
            nextDtSc.setPrevDtScId(prevDtSc.getDtScId());
            nextDtSc.setBasedDtScId(basedDtScIds.get(valueOf(dtSc.dtScManifestId())));
            DtScId nextDtScId = new DtScId(
                    dslContext().insertInto(DT_SC)
                            .set(nextDtSc)
                            .returning(DT_SC.DT_SC_ID)
                            .fetchOne().getDtScId().toBigInteger());

            dslContext().update(DT_SC)
                    .set(DT_SC.NEXT_DT_SC_ID, valueOf(nextDtScId))
                    .where(DT_SC.DT_SC_ID.eq(prevDtSc.getDtScId()))
                    .execute();

            copyDtScAwdPriFromBase(prevDt.release().releaseId(), nextDtScId, dtSc.dtScManifestId());

            dslContext().update(DT_SC_MANIFEST)
                    .set(DT_SC_MANIFEST.DT_SC_ID, valueOf(nextDtScId))
                    .set(DT_SC_MANIFEST.CONFLICT, (byte) 0)
                    .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(valueOf(dtSc.dtScManifestId())))
                    .execute();

            // what is based on the supplementary component still refers to the previous record
            dslContext().update(DT_SC_MANIFEST)
                    .set(DT_SC_MANIFEST.CONFLICT, (byte) 1)
                    .where(and(
                            DT_SC_MANIFEST.RELEASE_ID.eq(valueOf(prevDt.release().releaseId())),
                            DT_SC_MANIFEST.BASED_DT_SC_MANIFEST_ID.eq(valueOf(dtSc.dtScManifestId()))))
                    .execute();
        }

        // what refers to the Data Type still refers to the previous record
        dslContext().update(BCCP_MANIFEST)
                .set(BCCP_MANIFEST.CONFLICT, (byte) 1)
                .where(and(
                        BCCP_MANIFEST.RELEASE_ID.eq(valueOf(prevDt.release().releaseId())),
                        BCCP_MANIFEST.BDT_MANIFEST_ID.eq(valueOf(prevDt.dtManifestId()))))
                .execute();
        dslContext().update(DT_MANIFEST)
                .set(DT_MANIFEST.CONFLICT, (byte) 1)
                .where(and(
                        DT_MANIFEST.RELEASE_ID.eq(valueOf(prevDt.release().releaseId())),
                        DT_MANIFEST.BASED_DT_MANIFEST_ID.eq(valueOf(prevDt.dtManifestId()))))
                .execute();
    }

    @Override
    public void cancel(DtManifestId dtManifestId) {
        cancel(dtManifestId, false);
    }

    @Override
    public void cancel(DtManifestId dtManifestId, boolean recreateLog) {

        var query = repositoryFactory().dtQueryRepository(requester());
        DtDetailsRecord dt = query.getDtDetails(dtManifestId);

        if (dt == null) {
            throw new IllegalArgumentException("Not found a target DT");
        }

        DtRecord prevDtRecord = dslContext().selectFrom(DT)
                .where(DT.DT_ID.eq(valueOf(dt.prevDtId())))
                .fetchOptional().orElse(null);

        if (prevDtRecord == null) {
            throw new IllegalArgumentException("Not found previous revision");
        }

        List<DtScManifestRecord> dtScManifestRecords = dslContext().selectFrom(DT_SC_MANIFEST)
                .where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(valueOf(dtManifestId))).fetch();

        assertNothingIsBasedOnSupplementaryComponentsAddedInRevision(dt, dtScManifestRecords);

        UpdateSetMoreStep moreStep = dslContext().update(DT_MANIFEST)
                .set(DT_MANIFEST.DT_ID, prevDtRecord.getDtId());

        moreStep.where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dt.dtManifestId())))
                .execute();

        // unlink prev DT
        dslContext().update(DT)
                .setNull(DT.NEXT_DT_ID)
                .where(DT.DT_ID.eq(prevDtRecord.getDtId()))
                .execute();

        // what refers to the record that is discarded goes back to the previous one
        dslContext().update(BCCP)
                .set(BCCP.BDT_ID, prevDtRecord.getDtId())
                .where(BCCP.BDT_ID.eq(valueOf(dt.dtId())))
                .execute();

        // the names that are made of the name of the Data Type go back to the name of the previous revision
        syncDensAfterTheDen(dt.dtManifestId(), DenUtils.dtDen(prevDtRecord.getQualifier_(), prevDtRecord.getDataTypeTerm()));
        dslContext().update(DT)
                .set(DT.BASED_DT_ID, prevDtRecord.getDtId())
                .where(DT.BASED_DT_ID.eq(valueOf(dt.dtId())))
                .execute();

        // remove revised DT_SCs and any supplementary components added only in this revision; the current and the
        // previous records are read at once
        Map<ULong, DtScRecord> currentDtScs = dslContext().selectFrom(DT_SC)
                .where(DT_SC.DT_SC_ID.in(dslContext().select(DT_SC_MANIFEST.DT_SC_ID).from(DT_SC_MANIFEST)
                        .where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(valueOf(dtManifestId)))))
                .fetchMap(DT_SC.DT_SC_ID);
        Map<ULong, DtScRecord> prevDtScs = dslContext().selectFrom(DT_SC)
                .where(DT_SC.DT_SC_ID.in(dslContext().select(DT_SC.as("current").PREV_DT_SC_ID).from(DT_SC.as("current"))
                        .join(DT_SC_MANIFEST).on(DT_SC_MANIFEST.DT_SC_ID.eq(DT_SC.as("current").DT_SC_ID))
                        .where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(valueOf(dtManifestId)))))
                .fetchMap(DT_SC.DT_SC_ID);
        for (DtScManifestRecord dtScManifestRecord : dtScManifestRecords) {
            DtScRecord currentDtSc = currentDtScs.get(dtScManifestRecord.getDtScId());

            if (currentDtSc == null) {
                throw new IllegalStateException("DT_SC record not found for manifest ID " + dtScManifestRecord.getDtScManifestId());
            }

            if (currentDtSc.getPrevDtScId() == null) {
                // This DT_SC was added only in the current revision, so cancel removes its manifest and row outright.
                dtScManifestRecord.delete();
            } else {
                DtScRecord prevDtSc = prevDtScs.get(currentDtSc.getPrevDtScId());

                if (prevDtSc == null) {
                    throw new IllegalStateException("Previous DT_SC record not found for DT_SC manifest ID "
                            + dtScManifestRecord.getDtScManifestId());
                }

                // This DT_SC came from a previous revision, so cancel rebinds the manifest back to the previous row.
                prevDtSc.setNextDtScId(null);
                prevDtSc.update(DT_SC.NEXT_DT_SC_ID);

                // what is based on the record that is discarded goes back to the previous one
                dslContext().update(DT_SC)
                        .set(DT_SC.BASED_DT_SC_ID, prevDtSc.getDtScId())
                        .where(DT_SC.BASED_DT_SC_ID.eq(currentDtSc.getDtScId()))
                        .execute();

                dtScManifestRecord.setDtScId(prevDtSc.getDtScId());
                dtScManifestRecord.update(DT_SC_MANIFEST.DT_SC_ID);
            }

            // delete DT_SC_AWD_PRI
            dslContext().deleteFrom(DT_SC_AWD_PRI)
                    .where(and(
                            DT_SC_AWD_PRI.RELEASE_ID.eq(valueOf(dt.release().releaseId())),
                            DT_SC_AWD_PRI.DT_SC_ID.eq(currentDtSc.getDtScId())
                    ))
                    .execute();

            currentDtSc.delete();
        }

        restoreDeletedSupplementaryComponents(dt, prevDtRecord);

        markWhatRefersToAnOlderRecordInConflict(dt, prevDtRecord);

        // clean logs up
        dslContext().update(DT_MANIFEST)
                .setNull(DT_MANIFEST.LOG_ID)
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dt.dtManifestId())))
                .execute();

        LogId logId = repositoryFactory().logCommandRepository(requester())
                .revertToStableStateByReference(dt.guid(), CcType.DT, recreateLog, () -> {
                    // the history is gone: the component as it is now is revision 1
                    var details = repositoryFactory().dtQueryRepository(requester()).getDtDetails(dtManifestId);
                    return repositoryFactory().logCommandRepository(requester()).create(details, LogAction.Added);
                });

        dslContext().update(DT_MANIFEST)
                .set(DT_MANIFEST.LOG_ID, valueOf(logId))
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(valueOf(dt.dtManifestId())))
                .execute();

        // delete DT_AWD_PRI
        dslContext().deleteFrom(DT_AWD_PRI)
                .where(and(
                        DT_AWD_PRI.RELEASE_ID.eq(valueOf(dt.release().releaseId())),
                        DT_AWD_PRI.DT_ID.eq(valueOf(dt.dtId()))
                ))
                .execute();

        // delete current DT
        dslContext().deleteFrom(DT)
                .where(DT.DT_ID.eq(valueOf(dt.dtId())))
                .execute();
    }

    /**
     * The records that the Data Type and its supplementary components went back to may refer to an older record of
     * what their manifests refer to, which is what the marker says; the revision had cleared it. What refers to the
     * Data Type goes back to the record it referred to, so it is not in conflict any more.
     */
    private void markWhatRefersToAnOlderRecordInConflict(DtDetailsRecord dt, DtRecord prevDtRecord) {
        ULong manifestId = valueOf(dt.dtManifestId());

        Record2<ULong, ULong> base = dslContext().select(DT.BASED_DT_ID, DT_MANIFEST.as("based").DT_ID)
                .from(DT_MANIFEST)
                .join(DT).on(DT_MANIFEST.DT_ID.eq(DT.DT_ID))
                .leftJoin(DT_MANIFEST.as("based")).on(DT_MANIFEST.BASED_DT_MANIFEST_ID.eq(DT_MANIFEST.as("based").DT_MANIFEST_ID))
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(manifestId))
                .fetchOne();
        dslContext().update(DT_MANIFEST)
                .set(DT_MANIFEST.CONFLICT, referencesAnOlderRecord(base.value1(), base.value2()))
                .where(DT_MANIFEST.DT_MANIFEST_ID.eq(manifestId))
                .execute();

        dslContext().select(DT_SC_MANIFEST.DT_SC_MANIFEST_ID, DT_SC.BASED_DT_SC_ID, DT_SC_MANIFEST.as("based").DT_SC_ID)
                .from(DT_SC_MANIFEST)
                .join(DT_SC).on(DT_SC_MANIFEST.DT_SC_ID.eq(DT_SC.DT_SC_ID))
                .join(DT_SC_MANIFEST.as("based")).on(DT_SC_MANIFEST.BASED_DT_SC_MANIFEST_ID.eq(DT_SC_MANIFEST.as("based").DT_SC_MANIFEST_ID))
                .where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(manifestId))
                .fetch()
                .forEach(e -> dslContext().update(DT_SC_MANIFEST)
                        .set(DT_SC_MANIFEST.CONFLICT, referencesAnOlderRecord(e.value2(), e.value3()))
                        .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(e.value1()))
                        .execute());

        // what refers to the Data Type refers to the record it went back to
        dslContext().update(BCCP_MANIFEST)
                .set(BCCP_MANIFEST.CONFLICT, (byte) 0)
                .where(and(
                        BCCP_MANIFEST.BDT_MANIFEST_ID.eq(manifestId),
                        BCCP_MANIFEST.BCCP_ID.in(dslContext().select(BCCP.BCCP_ID).from(BCCP)
                                .where(BCCP.BDT_ID.eq(prevDtRecord.getDtId())))))
                .execute();
        dslContext().update(DT_MANIFEST)
                .set(DT_MANIFEST.CONFLICT, (byte) 0)
                .where(and(
                        DT_MANIFEST.BASED_DT_MANIFEST_ID.eq(manifestId),
                        DT_MANIFEST.DT_ID.in(dslContext().select(DT.DT_ID).from(DT)
                                .where(DT.BASED_DT_ID.eq(prevDtRecord.getDtId())))))
                .execute();
        dslContext().update(DT_SC_MANIFEST)
                .set(DT_SC_MANIFEST.CONFLICT, (byte) 0)
                .where(and(
                        DT_SC_MANIFEST.BASED_DT_SC_MANIFEST_ID.in(dslContext().select(DT_SC_MANIFEST.DT_SC_MANIFEST_ID)
                                .from(DT_SC_MANIFEST).where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(manifestId))),
                        DT_SC_MANIFEST.DT_SC_ID.in(dslContext().select(DT_SC.DT_SC_ID).from(DT_SC)
                                .where(DT_SC.BASED_DT_SC_ID.in(dslContext().select(DT_SC.DT_SC_ID).from(DT_SC)
                                        .where(DT_SC.OWNER_DT_ID.eq(prevDtRecord.getDtId())))))))
                .execute();
    }

    private static byte referencesAnOlderRecord(ULong recordReference, ULong manifestReference) {
        return (byte) ((recordReference != null && manifestReference != null && !recordReference.equals(manifestReference)) ? 1 : 0);
    }

    /**
     * A supplementary component of the previous revision that was deleted in this revision has no manifest to go back
     * to, so it gets one again: of the same Data Type and release, based on the same supplementary component, linked
     * with the same supplementary component of the previous and the next release.
     */
    private void restoreDeletedSupplementaryComponents(DtDetailsRecord dt, DtRecord prevDtRecord) {
        ULong dtManifestId = valueOf(dt.dtManifestId());

        // the supplementary components, with the GUID of the one each is based on
        List<DtScRecord> deleted = new ArrayList<>();
        Map<ULong, String> basedGuids = new HashMap<>();
        for (org.jooq.Record r : dslContext().select(DT_SC.fields()).select(DT_SC.as("based").GUID.as("based_guid"))
                .from(DT_SC)
                .leftJoin(DT_SC.as("based")).on(DT_SC.as("based").DT_SC_ID.eq(DT_SC.BASED_DT_SC_ID))
                .where(and(
                        DT_SC.OWNER_DT_ID.eq(prevDtRecord.getDtId()),
                        DT_SC.DT_SC_ID.notIn(dslContext().select(DT_SC_MANIFEST.DT_SC_ID).from(DT_SC_MANIFEST)
                                .where(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(dtManifestId)))))
                .fetch()) {
            DtScRecord dtSc = r.into(DT_SC);
            deleted.add(dtSc);
            basedGuids.put(dtSc.getDtScId(), r.get("based_guid", String.class));
        }
        if (deleted.isEmpty()) {
            return;
        }

        // a supplementary component shares its GUID with the one of the base it is based on, so the base is looked
        // for in the Data Type that is the base, not in the release
        Map<String, ULong> basedManifests = dt.based() == null
                ? Collections.emptyMap()
                : dtScManifestsByGuid(dt.based().dtManifestId(), basedGuids.values());
        List<String> guids = deleted.stream().map(DtScRecord::getGuid).toList();
        Map<String, ULong> prevManifests = dtScManifestsByGuid(dt.prevDtManifestId(), guids);
        Map<String, ULong> nextManifests = dtScManifestsByGuid(dt.nextDtManifestId(), guids);

        for (DtScRecord dtSc : deleted) {
            ULong basedDtScManifestId = null;
            if (dtSc.getBasedDtScId() != null) {
                basedDtScManifestId = basedManifests.get(basedGuids.get(dtSc.getDtScId()));
                if (basedDtScManifestId == null) {
                    throw new IllegalArgumentException("Not found the base of the supplementary component deleted in this "
                            + "revision, so it cannot be restored");
                }
            }

            ULong prevManifestId = prevManifests.get(dtSc.getGuid());
            ULong nextManifestId = nextManifests.get(dtSc.getGuid());

            DtScManifestRecord restored = new DtScManifestRecord();
            restored.setDtScId(dtSc.getDtScId());
            restored.setReleaseId(valueOf(dt.release().releaseId()));
            restored.setOwnerDtManifestId(dtManifestId);
            restored.setBasedDtScManifestId(basedDtScManifestId);
            restored.setPrevDtScManifestId(prevManifestId);
            restored.setNextDtScManifestId(nextManifestId);
            ULong restoredId = dslContext().insertInto(DT_SC_MANIFEST).set(restored)
                    .returning(DT_SC_MANIFEST.DT_SC_MANIFEST_ID).fetchOne().getDtScManifestId();
            if (prevManifestId != null) {
                dslContext().update(DT_SC_MANIFEST).set(DT_SC_MANIFEST.NEXT_DT_SC_MANIFEST_ID, restoredId)
                        .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(prevManifestId)).execute();
            }
            if (nextManifestId != null) {
                dslContext().update(DT_SC_MANIFEST).set(DT_SC_MANIFEST.PREV_DT_SC_MANIFEST_ID, restoredId)
                        .where(DT_SC_MANIFEST.DT_SC_MANIFEST_ID.eq(nextManifestId)).execute();
            }
        }
    }

    /** The manifest of each supplementary component (by GUID) in the Data Type of the previous or the next release, or in a base. */
    private Map<String, ULong> dtScManifestsByGuid(DtManifestId ownerDtManifestId, Collection<String> guids) {
        Map<String, ULong> manifests = new HashMap<>();
        List<String> distinctGuids = guids.stream().filter(Objects::nonNull).distinct().toList();
        if (ownerDtManifestId == null || distinctGuids.isEmpty()) {
            return manifests;
        }
        dslContext().select(DT_SC.GUID, DT_SC_MANIFEST.DT_SC_MANIFEST_ID)
                .from(DT_SC_MANIFEST)
                .join(DT_SC).on(DT_SC_MANIFEST.DT_SC_ID.eq(DT_SC.DT_SC_ID))
                .where(and(
                        DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(valueOf(ownerDtManifestId)),
                        DT_SC.GUID.in(distinctGuids)))
                .fetch()
                .forEach(e -> manifests.put(e.value1(), e.value2()));
        return manifests;
    }

    /**
     * A supplementary component that was added in the revision has no previous record to go back to, so a
     * Data Type (or a BIE) that is based on it has to be deleted, or cancelled, first.
     */
    private void assertNothingIsBasedOnSupplementaryComponentsAddedInRevision(
            DtDetailsRecord dt, List<DtScManifestRecord> dtScManifestRecords) {

        List<String> dependents = new ArrayList<>();

        // the supplementary components added in this revision, which have no previous record
        Map<ULong, DtScRecord> addedDtScs = dslContext().selectFrom(DT_SC)
                .where(and(
                        DT_SC.DT_SC_ID.in(dtScManifestRecords.stream().map(DtScManifestRecord::getDtScId).toList()),
                        DT_SC.PREV_DT_SC_ID.isNull()))
                .fetchMap(DT_SC.DT_SC_ID);
        List<ULong> addedManifestIds = dtScManifestRecords.stream()
                .filter(e -> addedDtScs.containsKey(e.getDtScId()))
                .map(DtScManifestRecord::getDtScManifestId)
                .toList();
        if (!addedManifestIds.isEmpty()) {
            // what is based on them, and the BIEs that use them, read at once
            Map<ULong, List<String>> derivedDens = new HashMap<>();
            dslContext().select(DT_SC_MANIFEST.BASED_DT_SC_MANIFEST_ID, DT_MANIFEST.DEN)
                    .from(DT_SC_MANIFEST)
                    .join(DT_MANIFEST).on(DT_SC_MANIFEST.OWNER_DT_MANIFEST_ID.eq(DT_MANIFEST.DT_MANIFEST_ID))
                    .where(DT_SC_MANIFEST.BASED_DT_SC_MANIFEST_ID.in(addedManifestIds))
                    .fetch()
                    .forEach(e -> derivedDens.computeIfAbsent(e.value1(), k -> new ArrayList<>()).add(e.value2()));
            Map<ULong, Integer> bbieScCounts = dslContext().select(BBIE_SC.BASED_DT_SC_MANIFEST_ID, DSL.count())
                    .from(BBIE_SC)
                    .where(BBIE_SC.BASED_DT_SC_MANIFEST_ID.in(addedManifestIds))
                    .groupBy(BBIE_SC.BASED_DT_SC_MANIFEST_ID)
                    .fetchMap(r -> r.value1(), r -> r.value2());
            for (DtScManifestRecord dtScManifestRecord : dtScManifestRecords) {
                DtScRecord dtSc = addedDtScs.get(dtScManifestRecord.getDtScId());
                if (dtSc == null) {
                    continue;
                }
                derivedDens.getOrDefault(dtScManifestRecord.getDtScManifestId(), List.of())
                        .forEach(den -> dependents.add("the Data Type '" + den + "'"));
                int bbieScs = bbieScCounts.getOrDefault(dtScManifestRecord.getDtScManifestId(), 0);
                if (bbieScs > 0) {
                    dependents.add(bbieScs + " BIE(s) using the supplementary component '"
                            + dtSc.getPropertyTerm() + "'");
                }
            }
        }
        if (!dependents.isEmpty()) {
            throw new IllegalArgumentException("The DT '" + dt.den() + "' cannot be cancelled because "
                    + "a supplementary component added in this revision is used by "
                    + String.join(", ", dependents) + ". Delete or cancel them first.");
        }
    }

    @Override
    public DtAwdPriId createDtAwdPri(ReleaseId releaseId, DtId dtId,
                                     String cdtPriName,
                                     XbtManifestId xbtManifestId,
                                     CodeListManifestId codeListManifestId,
                                     AgencyIdListManifestId agencyIdListManifestId,
                                     boolean isDefault) {

        DtAwdPriRecord dtAwdPriRecord = new DtAwdPriRecord();
        dtAwdPriRecord.setReleaseId(valueOf(releaseId));
        dtAwdPriRecord.setDtId(valueOf(dtId));
        dtAwdPriRecord.setCdtPriId(dslContext().select(CDT_PRI.CDT_PRI_ID)
                .from(CDT_PRI)
                .where(CDT_PRI.NAME.eq(cdtPriName))
                .fetchOneInto(ULong.class));
        if (codeListManifestId != null) {
            dtAwdPriRecord.setCodeListManifestId(valueOf(codeListManifestId));
        } else if (agencyIdListManifestId != null) {
            dtAwdPriRecord.setAgencyIdListManifestId(valueOf(agencyIdListManifestId));
        } else if (xbtManifestId != null) {
            dtAwdPriRecord.setXbtManifestId(valueOf(xbtManifestId));
        } else {
            throw new IllegalArgumentException("One of `xbtManifestId`, `codeListManifestId`, or `agencyIdListManifestId` must be provided.");
        }
        dtAwdPriRecord.setIsDefault((byte) (isDefault ? 1 : 0));

        return new DtAwdPriId(
                dslContext().insertInto(DT_AWD_PRI)
                        .set(dtAwdPriRecord)
                        .returning(DT_AWD_PRI.DT_AWD_PRI_ID)
                        .fetchOne().getDtAwdPriId().toBigInteger());
    }

    @Override
    public boolean updateDtAwdPri(DtAwdPriId dtAwdPriId,
                                  String cdtPriName,
                                  XbtManifestId xbtManifestId,
                                  CodeListManifestId codeListManifestId,
                                  AgencyIdListManifestId agencyIdListManifestId,
                                  boolean isDefault) {

        UpdateSetMoreStep moreStep = dslContext().update(DT_AWD_PRI)
                .set(DT_AWD_PRI.IS_DEFAULT, (byte) (isDefault ? 1 : 0));
        if (hasLength(cdtPriName)) {
            moreStep = moreStep
                    .set(DT_AWD_PRI.CDT_PRI_ID, dslContext().select(CDT_PRI.CDT_PRI_ID)
                            .from(CDT_PRI)
                            .where(CDT_PRI.NAME.eq(cdtPriName))
                            .fetchOneInto(ULong.class));
        }
        if (codeListManifestId != null) {
            moreStep = moreStep
                    .setNull(DT_AWD_PRI.XBT_MANIFEST_ID)
                    .set(DT_AWD_PRI.CODE_LIST_MANIFEST_ID, valueOf(codeListManifestId))
                    .setNull(DT_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID);
        } else if (agencyIdListManifestId != null) {
            moreStep = moreStep
                    .setNull(DT_AWD_PRI.XBT_MANIFEST_ID)
                    .setNull(DT_AWD_PRI.CODE_LIST_MANIFEST_ID)
                    .set(DT_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID, valueOf(agencyIdListManifestId));
        } else if (xbtManifestId != null) {
            moreStep = moreStep.set(DT_AWD_PRI.XBT_MANIFEST_ID, valueOf(xbtManifestId))
                    .setNull(DT_AWD_PRI.CODE_LIST_MANIFEST_ID)
                    .setNull(DT_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID);
        } else {
            throw new IllegalArgumentException();
        }

        int numOfUpdatedRecords = moreStep.where(DT_AWD_PRI.DT_AWD_PRI_ID.eq(valueOf(dtAwdPriId)))
                .execute();
        return numOfUpdatedRecords == 1;
    }

    @Override
    public boolean deleteDtAwdPri(DtAwdPriId dtAwdPriId) {

        if (dtAwdPriId == null) {
            throw new IllegalArgumentException("'dtAwdPriId' must not be null.");
        }

        int numOfDeletedRecords = dslContext().deleteFrom(DT_AWD_PRI)
                .where(DT_AWD_PRI.DT_AWD_PRI_ID.eq(valueOf(dtAwdPriId)))
                .execute();
        return numOfDeletedRecords == 1;
    }

    @Override
    public DtScAwdPriId createDtScAwdPri(ReleaseId releaseId, DtScId dtScId,
                                         String cdtPriName,
                                         XbtManifestId xbtManifestId,
                                         CodeListManifestId codeListManifestId,
                                         AgencyIdListManifestId agencyIdListManifestId,
                                         boolean isDefault) {

        DtScAwdPriRecord dtScAwdPriRecord = new DtScAwdPriRecord();
        dtScAwdPriRecord.setReleaseId(valueOf(releaseId));
        dtScAwdPriRecord.setDtScId(valueOf(dtScId));
        dtScAwdPriRecord.setCdtPriId(dslContext().select(CDT_PRI.CDT_PRI_ID)
                .from(CDT_PRI)
                .where(CDT_PRI.NAME.eq(cdtPriName))
                .fetchOneInto(ULong.class));
        if (codeListManifestId != null) {
            dtScAwdPriRecord.setCodeListManifestId(valueOf(codeListManifestId));
        } else if (agencyIdListManifestId != null) {
            dtScAwdPriRecord.setAgencyIdListManifestId(valueOf(agencyIdListManifestId));
        } else if (xbtManifestId != null) {
            dtScAwdPriRecord.setXbtManifestId(valueOf(xbtManifestId));
        } else {
            throw new IllegalArgumentException("One of `xbtManifestId`, `codeListManifestId`, or `agencyIdListManifestId` must be provided.");
        }
        dtScAwdPriRecord.setIsDefault((byte) (isDefault ? 1 : 0));

        return new DtScAwdPriId(
                dslContext().insertInto(DT_SC_AWD_PRI)
                        .set(dtScAwdPriRecord)
                        .returning(DT_SC_AWD_PRI.DT_SC_AWD_PRI_ID)
                        .fetchOne().getDtScAwdPriId().toBigInteger());
    }

    @Override
    public boolean updateDtScAwdPri(DtScAwdPriId dtScAwdPriId,
                                    String cdtPriName,
                                    XbtManifestId xbtManifestId,
                                    CodeListManifestId codeListManifestId,
                                    AgencyIdListManifestId agencyIdListManifestId,
                                    boolean isDefault) {

        UpdateSetMoreStep moreStep = dslContext().update(DT_SC_AWD_PRI)
                .set(DT_SC_AWD_PRI.IS_DEFAULT, (byte) (isDefault ? 1 : 0));
        if (hasLength(cdtPriName)) {
            moreStep = moreStep
                    .set(DT_SC_AWD_PRI.CDT_PRI_ID, dslContext().select(CDT_PRI.CDT_PRI_ID)
                            .from(CDT_PRI)
                            .where(CDT_PRI.NAME.eq(cdtPriName))
                            .fetchOneInto(ULong.class));
        }
        if (codeListManifestId != null) {
            moreStep = moreStep
                    .setNull(DT_SC_AWD_PRI.XBT_MANIFEST_ID)
                    .set(DT_SC_AWD_PRI.CODE_LIST_MANIFEST_ID, valueOf(codeListManifestId))
                    .setNull(DT_SC_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID);
        } else if (agencyIdListManifestId != null) {
            moreStep = moreStep
                    .setNull(DT_SC_AWD_PRI.XBT_MANIFEST_ID)
                    .setNull(DT_SC_AWD_PRI.CODE_LIST_MANIFEST_ID)
                    .set(DT_SC_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID, valueOf(agencyIdListManifestId));
        } else if (xbtManifestId != null) {
            moreStep = moreStep.set(DT_SC_AWD_PRI.XBT_MANIFEST_ID, valueOf(xbtManifestId))
                    .setNull(DT_SC_AWD_PRI.CODE_LIST_MANIFEST_ID)
                    .setNull(DT_SC_AWD_PRI.AGENCY_ID_LIST_MANIFEST_ID);
        } else {
            throw new IllegalArgumentException();
        }

        int numOfUpdatedRecords = moreStep.where(DT_SC_AWD_PRI.DT_SC_AWD_PRI_ID.eq(valueOf(dtScAwdPriId)))
                .execute();
        return numOfUpdatedRecords == 1;
    }

    @Override
    public boolean deleteDtScAwdPri(DtScAwdPriId dtScAwdPriId) {

        if (dtScAwdPriId == null) {
            throw new IllegalArgumentException("'dtScAwdPriId' must not be null.");
        }

        int numOfDeletedRecords = dslContext().deleteFrom(DT_SC_AWD_PRI)
                .where(DT_SC_AWD_PRI.DT_SC_AWD_PRI_ID.eq(valueOf(dtScAwdPriId)))
                .execute();
        return numOfDeletedRecords == 1;
    }

    @Override
    public boolean updateOwnership(ScoreUser targetUser, DtManifestId dtManifestId) {

        if (targetUser == null) {
            throw new IllegalArgumentException("`targetUser` must not be null.");
        }

        if (dtManifestId == null) {
            throw new IllegalArgumentException("`dtManifestId` must not be null.");
        }

        var query = repositoryFactory().dtQueryRepository(requester());

        DtSummaryRecord dt = query.getDtSummary(dtManifestId);
        if (dt == null) {
            throw new IllegalArgumentException("DT not found.");
        }

        int numOfUpdatedRecords = dslContext().update(DT)
                .set(DT.OWNER_USER_ID, valueOf(targetUser.userId()))
                .set(DT.LAST_UPDATED_BY, valueOf(requester().userId()))
                .set(DT.LAST_UPDATE_TIMESTAMP, LocalDateTime.now())
                .where(DT.DT_ID.eq(valueOf(dt.dtId())))
                .execute();
        if (numOfUpdatedRecords < 1) {
            return false;
        }

        for (DtScSummaryRecord dtSc : query.getDtScSummaryList(dtManifestId)) {
            dslContext().update(DT_SC)
                    .set(DT_SC.OWNER_USER_ID, valueOf(targetUser.userId()))
                    .set(DT_SC.LAST_UPDATED_BY, valueOf(requester().userId()))
                    .set(DT_SC.LAST_UPDATE_TIMESTAMP, LocalDateTime.now())
                    .where(DT_SC.DT_SC_ID.eq(valueOf(dtSc.dtScId())))
                    .execute();
        }

        return numOfUpdatedRecords == 1;
    }

}
