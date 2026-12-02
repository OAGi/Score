package org.oagi.score.gateway.http.api.business_term_management.repository;

import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepId;
import org.oagi.score.gateway.http.api.bie_management.model.asbie.AsbieId;
import org.oagi.score.gateway.http.api.bie_management.model.bbie.BbieId;
import org.oagi.score.gateway.http.api.business_term_management.model.*;
import org.oagi.score.gateway.http.api.business_term_management.repository.criteria.AsbieBbieListFilterCriteria;
import org.oagi.score.gateway.http.api.business_term_management.repository.criteria.AssignedBusinessTermListFilterCriteria;
import org.oagi.score.gateway.http.api.business_term_management.repository.criteria.BusinessTermListFilterCriteria;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;

import java.util.Collection;
import java.util.List;

public interface BusinessTermQueryRepository {

    ResultAndCount<BusinessTermListEntryRecord> getBusinessTermList(
            BusinessTermListFilterCriteria filterCriteria, PageRequest pageRequest);

    ResultAndCount<BusinessTermListEntryRecord> getBusinessTermListByAssignedBieList(
            BusinessTermListFilterCriteria filterCriteria, PageRequest pageRequest);

    /**
     * Returns {@code true} when no business term has this (name + external reference URI) pair.
     * Use on CREATE, where there is no record to exclude.
     */
    boolean checkUniqueness(String businessTerm, String externalReferenceUri);

    /**
     * Returns {@code true} when no OTHER business term (excluding {@code businessTermId}) has this
     * (name + external reference URI) pair. Use on UPDATE.
     */
    boolean checkUniqueness(BusinessTermId businessTermId, String businessTerm, String externalReferenceUri);

    /**
     * #1752 - H2: returns {@code true} when the business term is referenced by any CC-level link
     * ({@code ascc_bizterm}/{@code bcc_bizterm}), i.e. it is assigned and cannot be discarded.
     */
    boolean isBusinessTermUsed(BusinessTermId businessTermId);

    BusinessTermDetailsRecord getBusinessTermDetails(BusinessTermId businessTermId);

    ResultAndCount<AssignedBusinessTermListEntryRecord> getAssignedBusinessTermList(
            AssignedBusinessTermListFilterCriteria filterCriteria, PageRequest pageRequest);

    List<AssignedBusinessTermSummaryRecord> getAssignedBusinessTermSummaryList(
            Collection<AsbieId> asbieIdList, Collection<BbieId> bbieIdList);

    boolean checkAssignmentUniqueness(
            AsbieId asbieId, BusinessTermId businessTermId, String typeCode,
            AsbieBusinessTermId exceptAsbieBusinessTermId);

    boolean checkAssignmentUniqueness(
            BbieId bbieId, BusinessTermId businessTermId, String typeCode,
            BbieBusinessTermId exceptBbieBusinessTermId);

    AssignedBusinessTermDetailsRecord getAssignedBusinessTermDetails(AsbieBusinessTermId asbieBusinessTermId);

    AssignedBusinessTermDetailsRecord getAssignedBusinessTermDetails(BbieBusinessTermId bbieBusinessTermId);

    List<BusinessTermUsageRecord> getBusinessTermUsageList(BusinessTermId businessTermId);

    ResultAndCount<AsbieBbieListEntryRecord> getAsbieBbieList(
            AsbieBbieListFilterCriteria filterCriteria, PageRequest pageRequest);

    List<AsbieBbieListEntryRecord> getAsbieBbieList(
            Collection<AsbieId> asbieIdList, Collection<BbieId> bbieIdList);

    /**
     * Issue #1312: resolves the owning top-level ASBIEP of an ASBIE node, so the service can
     * enforce that only the BIE owner may change business-term assignments on a WIP BIE.
     * Returns {@code null} when the ASBIE does not exist.
     */
    TopLevelAsbiepId getOwnerTopLevelAsbiepId(AsbieId asbieId);

    /** Issue #1312: resolves the owning top-level ASBIEP of a BBIE node. */
    TopLevelAsbiepId getOwnerTopLevelAsbiepId(BbieId bbieId);

    /** Issue #1312: resolves the owning top-level ASBIEP of an ASBIE business-term assignment. */
    TopLevelAsbiepId getOwnerTopLevelAsbiepId(AsbieBusinessTermId asbieBusinessTermId);

    /** Issue #1312: resolves the owning top-level ASBIEP of a BBIE business-term assignment. */
    TopLevelAsbiepId getOwnerTopLevelAsbiepId(BbieBusinessTermId bbieBusinessTermId);

    /** The business terms of the list, for correcting the spelling of a search. */
    List<String> getDistinctBusinessTermNameList();

}
