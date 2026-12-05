import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import {
  AddOperationForOasDoc,
  AssignBieForOasDoc,
  BieForOasDoc,
  BieForOasDocDeleteRequest,
  BieForOasDocListRequest,
  BieForOasDocUpdateRequest,
  OasDoc,
  OasDocListRequest,
  ReusedBIEViolationCheck
} from './openapi-doc';
import { Observable } from 'rxjs';
import { OasDocChangeResult, OasDocChangeSet, OasOperationCandidate, OasOperationProposal } from './oas-doc-change';
import { PageRequest, PageResponse } from '../../../basis/basis';
import { ReleaseSummary } from '../../../release-management/domain/release';

@Injectable({ providedIn: 'root' })
export class OpenAPIService {
  private http = inject(HttpClient);


  getOasDocList(request: OasDocListRequest): Observable<PageResponse<OasDoc>> {
    let params = new HttpParams()
      .set('sortActives', request.page.sortActives.join(','))
      .set('sortDirections', request.page.sortDirections.join(','))
      .set('pageIndex', '' + request.page.pageIndex)
      .set('pageSize', '' + request.page.pageSize);
    if (request.filters.title) {
      params = params.set('title', request.filters.title);
    }
    if (request.filters.description) {
      params = params.set('description', request.filters.description);
    }
    if (request.updaterUsernameList.length > 0) {
      params = params.set('updaterUsernameList', request.updaterUsernameList.join(','));
    }
    if (request.updatedDate.start) {
      params = params.set('updateStart', '' + request.updatedDate.start.getTime());
    }
    if (request.updatedDate.end) {
      params = params.set('updateEnd', '' + request.updatedDate.end.getTime());
    }
    return this.getOasDocListPage(params);
  }

  /** A page of the list, for the parameters that the endpoint takes (`score-table-view` builds them). */
  getOasDocListPage(params: HttpParams): Observable<PageResponse<OasDoc>> {
    return this.http.get<PageResponse<OasDoc>>('/api/oas_docs', { params });
  }

  getOasDoc(id): Observable<OasDoc> {
    return this.http.get<OasDoc>('/api/oas_doc/' + id);
  }

  getBieListForOasDoc(request: BieForOasDocListRequest, id): Observable<BieForOasDoc> {
    const params = new HttpParams()
      .set('sortActives', request.page.sortActives.join(','))
      .set('sortDirections', request.page.sortDirections.join(','))
      .set('pageIndex', '' + request.page.pageIndex)
      .set('pageSize', '' + request.page.pageSize);
    return this.http.get<BieForOasDoc>('/api/oas_doc/' + id + '/bie_list', { params });
  }

  getBieForOasDoc(oasDocId: number, topLevelAsbiepId: number): Observable<BieForOasDoc> {
    return this.http.get<BieForOasDoc>('/api/oas_doc/' + oasDocId + '/bie_list/' + topLevelAsbiepId);
  }

  updateBieForOasDoc(oasDocId: number, topLevelAsbiepId: number, request: BieForOasDocUpdateRequest): Observable<BieForOasDoc> {
    return this.http.put<BieForOasDoc>('/api/oas_doc/' + oasDocId + '/bie_list/' + topLevelAsbiepId, request);
  }

  updateDetails(request: BieForOasDocUpdateRequest): Observable<any> {
    return this.http.put('/api/oas_doc/' + request.oasDocId + '/bie_list/detail', request.json);
  }

  // Issue #1347: document-level "apply Error Response Body Type to all operations". The backend applies
  // across every operation of the document (the grid is server-paginated). For CONFIRM_MESSAGE the
  // payload carries the chosen releaseId + confirmMessageTopLevelAsbiepId.
  applyErrorResponseBodyTypeToAll(oasDocId: number, request: {
    errorResponseBodyType: string;
    confirmMessageTopLevelAsbiepId?: number;
    releaseId?: number;
  }): Observable<any> {
    return this.http.post('/api/oas_doc/' + oasDocId + '/bie_list/error_response', request);
  }

  delete(...oasDocIds): Observable<any> {
    if (oasDocIds.length === 1) {
      return this.http.delete('/api/oas_doc/' + oasDocIds[0]);
    } else {
      return this.http.post<any>('/api/oas_doc/delete', {
        oasDocIdList: oasDocIds
      });
    }
  }

  createOasDoc(oasDoc: OasDoc): Observable<any> {
    if ('' + oasDoc.oasDocId === 'undefined' || !oasDoc.oasDocId) {
      oasDoc.oasDocId = null;
    }
    return this.http.post('/api/oas_doc', {
      oasDocId: oasDoc.oasDocId,
      title: oasDoc.title,
      openAPIVersion: oasDoc.openAPIVersion,
      version: oasDoc.version,
      licenseName: oasDoc.licenseName,
      description: oasDoc.description,
      termsOfService: oasDoc.termsOfService,
      contactName: oasDoc.contactName,
      contactUrl: oasDoc.contactUrl,
      contactEmail: oasDoc.contactEmail,
      licenseUrl: oasDoc.licenseUrl,
      securitySchemes: oasDoc.securitySchemes,
      securityRequirements: oasDoc.securityRequirements,
      // Issue #1791: undefined (not sent) keeps the HTTP headers of the document as they are; [] removes them.
      httpHeaders: oasDoc.httpHeaders
    });
  }

  updateOasDoc(oasDoc: OasDoc): Observable<any> {
    return this.http.post('/api/oas_doc/' + oasDoc.oasDocId, {
      oasDocId: oasDoc.oasDocId,
      title: oasDoc.title,
      openAPIVersion: oasDoc.openAPIVersion,
      version: oasDoc.version,
      licenseName: oasDoc.licenseName,
      description: oasDoc.description,
      termsOfService: oasDoc.termsOfService,
      contactName: oasDoc.contactName,
      contactUrl: oasDoc.contactUrl,
      contactEmail: oasDoc.contactEmail,
      licenseUrl: oasDoc.licenseUrl,
      securitySchemes: oasDoc.securitySchemes,
      securityRequirements: oasDoc.securityRequirements,
      // Issue #1791: undefined (not sent) keeps the HTTP headers of the document as they are; [] removes them.
      httpHeaders: oasDoc.httpHeaders
    });
  }

  // What the user has changed of the document, as a whole: the server checks whether it can be saved, and saves it. The check
  // keeps nothing; a save is all of it or nothing, and a refusal (400) has the same answer as a check, with what is wrong.
  checkChanges(oasDocId: number, changeSet: OasDocChangeSet): Observable<OasDocChangeResult> {
    return this.http.post<OasDocChangeResult>('/api/oas_doc/' + oasDocId + '/changes/check', this.changeSetJson(changeSet));
  }

  saveChanges(oasDocId: number, changeSet: OasDocChangeSet): Observable<OasDocChangeResult> {
    return this.http.put<OasDocChangeResult>('/api/oas_doc/' + oasDocId + '/changes', this.changeSetJson(changeSet));
  }

  // What the server makes of an operation that is about to be added (its Resource Name and Operation ID), and whether it
  // can be added. Nothing is saved.
  proposeOperation(oasDocId: number, candidate: OasOperationCandidate): Observable<OasOperationProposal> {
    return this.http.post<OasOperationProposal>('/api/oas_doc/' + oasDocId + '/operations/propose', candidate);
  }

  // The same for operations that are added together: each is judged against the document and against the ones before it.
  proposeOperations(oasDocId: number, candidates: OasOperationCandidate[]): Observable<OasOperationProposal[]> {
    return this.http.post<OasOperationProposal[]>('/api/oas_doc/' + oasDocId + '/operations/propose-all', candidates);
  }

  private changeSetJson(changeSet: OasDocChangeSet): any {
    const oasDoc = changeSet.document;
    return {
      document: oasDoc ? {
        oasDocId: oasDoc.oasDocId,
        title: oasDoc.title,
        openAPIVersion: oasDoc.openAPIVersion,
        version: oasDoc.version,
        licenseName: oasDoc.licenseName,
        description: oasDoc.description,
        termsOfService: oasDoc.termsOfService,
        contactName: oasDoc.contactName,
        contactUrl: oasDoc.contactUrl,
        contactEmail: oasDoc.contactEmail,
        licenseUrl: oasDoc.licenseUrl,
        securitySchemes: oasDoc.securitySchemes,
        securityRequirements: oasDoc.securityRequirements
      } : null,
      operations: changeSet.operations.map(operation => operation.json),
      headers: changeSet.headers,
      added: (changeSet.added || []).map(row => row.additionJson),
      removed: (changeSet.removed || []).map(row => row.json)
    };
  }

  checkUniqueness(oasDoc: OasDoc): Observable<any> {
    return this.http.post('/api/oas_docs/check_uniqueness', {
      oasDocId: oasDoc.oasDocId,
      title: oasDoc.title,
      openAPIVersion: oasDoc.openAPIVersion,
      version: oasDoc.version,
      licenseName: oasDoc.licenseName
    });
  }

  checkTitleUniqueness(oasDoc: OasDoc): Observable<any> {
    return this.http.post('/api/oas_docs/check_title_uniqueness', {
      oasDocId: oasDoc.oasDocId,
      title: oasDoc.title
    });
  }

  checkBIEReusedAcrossMultipleOperations(bieForOasDoc: BieForOasDoc, oasDoc: OasDoc): Observable<ReusedBIEViolationCheck> {
    return this.http.post<ReusedBIEViolationCheck>('/api/oas_doc/' + oasDoc.oasDocId + '/check_bie_reused_across_operations', bieForOasDoc.json);
  }

  checkBIEReusedAcrossOperationsAfterUpdate(oasDoc: OasDoc): Observable<ReusedBIEViolationCheck> {
    return this.http.post<ReusedBIEViolationCheck>('/api/oas_doc/' + oasDoc.oasDocId + '/check_bie_reused_across_operations_after_update', {});
  }

  getBieForOasDocListWithRequest(request: BieForOasDocListRequest, oasDoc: OasDoc): Observable<PageResponse<BieForOasDoc>> {
    let params = new HttpParams()
      .set('sortActives', request.page.sortActives.join(','))
      .set('sortDirections', request.page.sortDirections.join(','))
      .set('pageIndex', '' + request.page.pageIndex)
      .set('pageSize', '' + request.page.pageSize);
    if (request.ownerLoginIdList.length > 0) {
      params = params.set('ownerLoginIdList', request.ownerLoginIdList.join(','));
    }
    if (request.updaterLoginIdList.length > 0) {
      params = params.set('updaterLoginIdList', request.updaterLoginIdList.join(','));
    }
    if (request.updatedDate.start) {
      params = params.set('updateStart', '' + request.updatedDate.start.getTime());
    }
    if (request.updatedDate.end) {
      params = params.set('updateEnd', '' + request.updatedDate.end.getTime());
    }
    if (request.filters.den) {
      params = params.set('den', request.filters.den);
    }
    if (request.filters.propertyTerm) {
      params = params.set('propertyTerm', request.filters.propertyTerm);
    }
    if (request.filters.businessContext) {
      params = params.set('businessContext', request.filters.businessContext);
    }
    if (request.filters.asccpManifestId) {
      params = params.set('asccpManifestId', '' + request.filters.asccpManifestId);
    }
    if (request.states.length > 0) {
      params = params.set('states', request.states.join(','));
    }
    if (request.access) {
      params = params.set('access', request.access);
    }
    if (request.excludePropertyTerms.length > 0) {
      params = params.set('excludePropertyTerms', request.excludePropertyTerms.join(','));
    }
    if (request.excludeTopLevelAsbiepIds.length > 0) {
      params = params.set('excludeTopLevelAsbiepIds', request.excludeTopLevelAsbiepIds.join(','));
    }
    if (request.release) {
      params = params.set('releaseId', request.release.releaseId.toString());
    }
    if (request.ownedByDeveloper !== undefined) {
      params = params.set('ownedByDeveloper', request.ownedByDeveloper.toString());
    }
    return this.http.get<PageResponse<BieForOasDoc>>('/api/oas_doc/' + oasDoc.oasDocId + '/bie_list', { params });
  }

  /** A page of the operations of a document, for the parameters that the endpoint takes (`score-table-view` builds them). */
  getBieForOasDocPage(oasDocId: number, params: HttpParams): Observable<PageResponse<BieForOasDoc>> {
    return this.http.get<PageResponse<BieForOasDoc>>('/api/oas_doc/' + oasDocId + '/bie_list', { params });
  }

  // Issue #1347: the document's distinct BIE releases, computed by the backend in a single SELECT DISTINCT
  // query. The Error Response "apply to all" ConfirmMessage Branch selector uses this instead of fetching
  // the whole paginated BIE list only to derive its releases client-side.
  getReleasesForOasDoc(oasDoc: OasDoc): Observable<ReleaseSummary[]> {
    return this.http.get<ReleaseSummary[]>('/api/oas_doc/' + oasDoc.oasDocId + '/bie_list/releases');
  }

  selectBieForOasDocListWithRequest(request: BieForOasDocListRequest, oasDoc: OasDoc): Observable<PageResponse<BieForOasDoc>> {
    let params = new HttpParams()
      .set('sortActive', request.page.sortActive)
      .set('sortDirection', request.page.sortDirection)
      .set('pageIndex', '' + request.page.pageIndex)
      .set('pageSize', '' + request.page.pageSize);
    if (request.library) {
      params = params.set('libraryId', request.library.libraryId.toString());
    }
    if (request.release) {
      params = params.set('releaseId', request.release.releaseId.toString());
    }
    if (request.ownerLoginIdList.length > 0) {
      params = params.set('ownerLoginIdList', request.ownerLoginIdList.join(','));
    }
    if (request.updaterLoginIdList.length > 0) {
      params = params.set('updaterLoginIdList', request.updaterLoginIdList.join(','));
    }
    if (request.updatedDate.start) {
      params = params.set('updateStart', '' + request.updatedDate.start.getTime());
    }
    if (request.updatedDate.end) {
      params = params.set('updateEnd', '' + request.updatedDate.end.getTime());
    }
    if (request.filters.den) {
      params = params.set('den', request.filters.den);
    }
    if (request.filters.propertyTerm) {
      params = params.set('propertyTerm', request.filters.propertyTerm);
    }
    if (request.filters.businessContext) {
      params = params.set('businessContext', request.filters.businessContext);
    }
    if (request.filters.version) {
      params = params.set('version', request.filters.version);
    }
    if (request.filters.remark) {
      params = params.set('remark', request.filters.remark);
    }
    if (request.filters.asccpManifestId) {
      params = params.set('asccpManifestId', '' + request.filters.asccpManifestId);
    }
    if (request.states.length > 0) {
      params = params.set('states', request.states.join(','));
    }
    if (request.access) {
      params = params.set('access', request.access);
    }
    if (request.excludePropertyTerms.length > 0) {
      params = params.set('excludePropertyTerms', request.excludePropertyTerms.join(','));
    }
    if (request.excludeTopLevelAsbiepIds.length > 0) {
      params = params.set('excludeTopLevelAsbiepIds', request.excludeTopLevelAsbiepIds.join(','));
    }
    if (request.ownedByDeveloper !== undefined) {
      params = params.set('ownedByDeveloper', request.ownedByDeveloper.toString());
    }
    return this.selectBieForOasDocListPage(params, oasDoc);
  }

  /** A page of the list, for the parameters that the endpoint takes (`score-table-view` builds them). */
  selectBieForOasDocListPage(params: HttpParams, oasDoc: OasDoc): Observable<PageResponse<BieForOasDoc>> {
    return this.http.get<PageResponse<BieForOasDoc>>('/api/oas_doc/' + oasDoc.oasDocId + '/select_bie', { params });
  }

  assignBieForOasDoc(assignBieForOasDoc: AssignBieForOasDoc): Observable<any> {
    return this.http.post<any>('/api/oas_doc/' + assignBieForOasDoc.oasDocId + '/bie_list',
      {
        oasDocId: assignBieForOasDoc.oasDocId,
        oasRequest: assignBieForOasDoc.oasRequest,
        topLevelAsbiepId: assignBieForOasDoc.topLevelAsbiepId,
        propertyTerm: assignBieForOasDoc.propertyTerm,
        verb: assignBieForOasDoc.verb,
        required: assignBieForOasDoc.required,
        arrayIndicator: assignBieForOasDoc.arrayIndicator,
        suppressRootIndicator: assignBieForOasDoc.suppressRootIndicator,
        messageBody: assignBieForOasDoc.messageBody,
        operationId: assignBieForOasDoc.operationId,
        tagName: assignBieForOasDoc.tagName
      });
  }

  removeBieForOasDoc(request: BieForOasDocDeleteRequest): Observable<any> {
    return this.http.post<any>('/api/oas_doc/' + request.oasDocId + '/bie_list/delete', request.json);
  }

  // Issue #1730: add an API operation (endpoint) that does NOT reference a BIE.
  addOperationForOasDoc(addOperation: AddOperationForOasDoc): Observable<any> {
    return this.http.post<any>('/api/oas_doc/' + addOperation.oasDocId + '/operation',
      {
        oasDocId: addOperation.oasDocId,
        verb: addOperation.verb,
        resourceName: addOperation.resourceName,
        operationId: addOperation.operationId,
        tagName: addOperation.tagName,
        messageBody: addOperation.messageBody,
        httpStatusCode: addOperation.httpStatusCode,
        summary: addOperation.summary,
        description: addOperation.description
      });
  }

  generateOpenAPI(oasDocId: number, page: PageRequest): Observable<HttpResponse<Blob>> {
    let params: HttpParams = new HttpParams()
      .set('sortActives', page.sortActives.join(','))
      .set('sortDirections', page.sortDirections.join(','));

    return this.http.get('api/oas_doc/' + oasDocId + '/generate', {
      params,
      observe: 'response',
      responseType: 'blob'
    });
  }
}
