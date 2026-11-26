import {HttpClient, HttpContext, HttpParams} from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import {MatDialog} from '@angular/material/dialog';
import {Observable} from 'rxjs';
import {askToWriteNewLog, logOptions} from '../../common/log-not-found/log-not-found';
import {CodeListCreateResponse, CodeListDetails, CodeListListEntry, CodeListListEntryRequest, CodeListSummary} from './code-list';
import {CorrectedPageResponse, PageResponse} from '../../basis/basis';
import {Comment} from '../../cc-management/domain/core-component-node';
import {map} from 'rxjs/operators';
import {AgencyIdListValueSummary} from '../../agency-id-list-management/domain/agency-id-list';
import {NamespaceSummary} from '../../namespace-management/domain/namespace';
import {SUPPRESS_ERROR_ALERT} from '../../authentication/auth.service';

@Injectable({providedIn: 'root'})
export class CodeListService {
  private http = inject(HttpClient);
  private dialog = inject(MatDialog);


  getCodeListSummaries(releaseId: number): Observable<CodeListSummary[]> {
    const params = new HttpParams()
        .set('releaseId', releaseId.toString());

    return this.http.get<CodeListSummary[]>('/api/code-lists/summaries', {params});
  }

  getCodeListList(request: CodeListListEntryRequest): Observable<PageResponse<CodeListListEntry>> {
    let params = new HttpParams()
        .set('libraryId', '' + request.library.libraryId)
        .set('releaseId', '' + (request.release?.releaseId || 0))
        .set('pageIndex', '' + request.page.pageIndex)
        .set('pageSize', '' + request.page.pageSize);

    if (!!request.page.sortActive && !!request.page.sortDirection) {
      params = params.set('orderBy', ((request.page.sortDirection === 'desc') ? '-' : '+') + request.page.sortActive);
    }
    if (request.ownerLoginIdList.length > 0) {
      params = params.set('ownerLoginIdList', request.ownerLoginIdList.join(','));
    }
    if (request.updaterLoginIdList.length > 0) {
      params = params.set('updaterLoginIdList', request.updaterLoginIdList.join(','));
    }
    if (!!request.updatedDate.start || !!request.updatedDate.end) {
      params = params.set('lastUpdatedOn',
          '[' + (!!request.updatedDate.start ? request.updatedDate.start.getTime() : '') + '~' +
          (!!request.updatedDate.end ? request.updatedDate.end.getTime() : '') + ']');
    }
    if (request.filters.name) {
      params = params.set('name', request.filters.name);
    }
    if (request.filters.definition) {
      params = params.set('definition', request.filters.definition);
    }
    if (request.filters.module) {
      params = params.set('module', request.filters.module);
    }
    if (request.access) {
      params = params.set('access', request.access);
    }
    if (request.states.length > 0) {
      params = params.set('states', request.states.join(','));
    }
    if (request.deprecated && request.deprecated.length === 1) {
      params = params.set('deprecated', '' + request.deprecated[0]);
    }
    if (request.extensible && request.extensible.length === 1) {
      params = params.set('extensible', (request.extensible) ? 'true' : 'false');
    }
    if (request.newComponent && request.newComponent.length === 1) {
      params = params.set('newComponent', '' + request.newComponent[0]);
    }
    if (request.ownedByDeveloper !== undefined) {
      params = params.set('ownedByDeveloper', (request.ownedByDeveloper) ? 'true' : 'false');
    }
    if (request.namespaces && request.namespaces.length > 0) {
      params = params.set('namespaces', request.namespaces.map(e => '' + e).join(','));
    }

    return this.getCodeListListPage(params);
  }

  /** A page of the list, for the parameters that the endpoint takes (`score-table-view` builds them). */
  getCodeListListPage(params: HttpParams): Observable<CorrectedPageResponse<CodeListListEntry>> {
    return this.http.get<CorrectedPageResponse<CodeListListEntry>>('/api/code-lists', {params}).pipe(
        map((res: CorrectedPageResponse<CodeListListEntry>) => ({
          ...res,
          list: res.list.map(elm => ({
            ...elm,
            created: {
              ...elm.created,
              when: new Date(elm.created.when),
            },
            lastUpdated: {
              ...elm.lastUpdated,
              when: new Date(elm.lastUpdated.when),
            }
          }))
        }))
    );
  }

  getCodeListDetails(manifestId): Observable<CodeListDetails> {
    return this.http.get<CodeListDetails>('/api/code-lists/' + manifestId).pipe(
        map((elm: CodeListDetails) => ({
          ...elm,
          agencyIdListValue: elm.agencyIdListValue || new AgencyIdListValueSummary(),
          namespace: elm.namespace || new NamespaceSummary(),
          created: {
            ...elm.created,
            when: new Date(elm.created.when),
          },
          lastUpdated: {
            ...elm.lastUpdated,
            when: new Date(elm.lastUpdated.when),
          }
        }))
    );
  }

  getPrevCodeListDetails(manifestId): Observable<CodeListDetails> {
    return this.http.get<CodeListDetails>('/api/code-lists/' + manifestId + '/prev');
  }

  create(releaseId: number, basedCodeListManifestId?: number): Observable<CodeListCreateResponse> {
    return this.http.post<CodeListCreateResponse>('/api/code-lists', {
      releaseId,
      basedCodeListManifestId: basedCodeListManifestId ? basedCodeListManifestId : null
    });
  }

  update(codeList: CodeListDetails, state?: string, comment?: string,
         projectFieldOptionOverride?: string): Observable<any> {
    let body;
    if (state) {
      body = {
        releaseId: codeList.release.releaseId,
        toState: state
      };
      // An optional comment + project board fieldOption override travel with the state change (issue #1533).
      // Blank values are not sent (post nothing / use the configured fieldOption).
      if (comment && comment.trim().length > 0) {
        body.comment = comment;
      }
      if (projectFieldOptionOverride) {
        body.projectFieldOptionOverride = projectFieldOptionOverride;
      }
      return this.http.patch('/api/code-lists/' + codeList.codeListManifestId + '/state', body, {
        context: this.suppressErrorAlert()
      });
    } else {
      body = {
        releaseId: codeList.release.releaseId,
        basedCodeListManifestId: (!!codeList.based) ? codeList.based.codeListManifestId : undefined,
        name: codeList.name,
        listId: codeList.listId,
        agencyIdListValueManifestId: (!!codeList.agencyIdListValue) ? codeList.agencyIdListValue.agencyIdListValueManifestId : undefined,
        versionId: codeList.versionId,
        namespaceId: (!!codeList.namespace) ? codeList.namespace.namespaceId : undefined,
        definition: codeList.definition,
        remark: codeList.remark,
        deprecated: codeList.deprecated,
        valueList: codeList.valueList,
      };
    }

    return this.http.put('/api/code-lists/' + codeList.codeListManifestId, body);
  }

  updateState(codeList: CodeListDetails, state: string, comment?: string,
              projectFieldOptionOverride?: string): Observable<any> {
    return this.update(codeList, state, comment, projectFieldOptionOverride);
  }

  /** Moves several code lists to a state; the comments and the overrides are keyed 'code_list:<manifestId>'. */
  updateStateOnList(codeLists: CodeListListEntry[], toState: string,
                    comments?: { [key: string]: string },
                    projectFieldOptionOverrides?: { [key: string]: string }): Observable<any> {
    const body: any = {
      toState,
      codeListManifestIds: codeLists.map(e => e.codeListManifestId)
    };
    if (comments && Object.keys(comments).length > 0) {
      body.comments = comments;
    }
    if (projectFieldOptionOverrides && Object.keys(projectFieldOptionOverrides).length > 0) {
      body.projectFieldOptionOverrides = projectFieldOptionOverrides;
    }
    return this.http.patch<any>('/api/code-lists/state', body);
  }

  transferOwnershipOnList(codeLists: CodeListListEntry[], targetLoginId: string): Observable<any> {
    return this.http.patch<any>('/api/code-lists/transfer', {
      targetLoginId,
      codeListManifestIds: codeLists.map(e => e.codeListManifestId)
    });
  }

  delete(...codeListManifestIds): Observable<any> {
    return this.http.patch<any>('/api/code-lists/mark-as-deleted', {
      codeListManifestIds
    });
  }

  restore(...codeListManifestIds): Observable<any> {
    return this.http.patch<any>('/api/code-lists/restore', {
      codeListManifestIds
    });
  }

  purge(...codeListManifestIds): Observable<any> {
    return this.http.delete<any>('/api/code-lists', {
      body: {
        codeListManifestIds
      }
    });
  }

  checkUniqueness(codeList: CodeListDetails): Observable<boolean> {
    let params = new HttpParams()
      .set('releaseId', '' + codeList.release.releaseId)
      .set('listId', codeList.listId)
      .set('versionId', codeList.versionId);
    if (codeList.agencyIdListValue?.agencyIdListValueManifestId) {
      params = params.set('agencyIdListValueManifestId', '' + codeList.agencyIdListValue.agencyIdListValueManifestId);
    }
    if (codeList.codeListManifestId) {
      params = params.set('codeListManifestId', '' + codeList.codeListManifestId);
    }

    return this.http.get<boolean>('/api/code-lists/check-uniqueness', {params});
  }

  checkNameUniqueness(codeList: CodeListDetails): Observable<boolean> {
    let params = new HttpParams()
      .set('releaseId', '' + codeList.release.releaseId)
      .set('codeListName', codeList.name);
    if (codeList.codeListManifestId) {
      params = params.set('codeListManifestId', '' + codeList.codeListManifestId);
    }

    return this.http.get<boolean>('/api/code-lists/check-name-uniqueness', {params});
  }

  makeNewRevision(codeList: CodeListDetails, recreateLog = false): Observable<any> {
    return this.http.patch('/api/code-lists/' + codeList.codeListManifestId + '/revise', {}, logOptions(recreateLog)).pipe(
      askToWriteNewLog(this.dialog, () => this.makeNewRevision(codeList, true)));
  }

  cancelRevision(manifestId: number, comment?: string, projectFieldOptionOverride?: string,
                 recreateLog = false): Observable<any> {
    const url = '/api/code-lists/' + manifestId + '/cancel';
    // An optional comment + project board fieldOption override travel with the request (issue #1533). Blank
    // values are not sent (post nothing / use the configured fieldOption).
    const body: any = {};
    if (comment && comment.trim().length > 0) {
      body.comment = comment;
    }
    if (projectFieldOptionOverride) {
      body.projectFieldOptionOverride = projectFieldOptionOverride;
    }
    return this.http.patch<any>(url, body, logOptions(recreateLog)).pipe(
      askToWriteNewLog(this.dialog, () => this.cancelRevision(manifestId, comment, projectFieldOptionOverride, true)));
  }

  transferOwnership(manifestId: number, targetLoginId: string): Observable<any> {
    return this.http.patch<any>('/api/code-lists/' + manifestId + '/transfer', {
      targetLoginId
    });
  }

  uplift(codeList: CodeListListEntry, targetReleaseId: number): Observable<any> {
    const params = new HttpParams()
        .set('targetReleaseId', targetReleaseId.toString());

    return this.http.post<any>('/api/code-lists/' + codeList.codeListManifestId + '/uplift', {}, {params});
  }

  postComment(reference: string, text: string, prevCommentId?: number): Observable<any> {
    return this.http.post('/api/comments/' + reference, {
      reference,
      text,
      prevCommentId: prevCommentId ? prevCommentId : null
    });
  }

  editComment(commentId: number, text: string): Observable<any> {
    return this.http.put('/api/comments/' + commentId, {
      commentId,
      text,
    });
  }

  deleteComment(comment: Comment): Observable<any> {
    return this.http.delete('/api/comments/' + comment.commentId);
  }

  getComments(reference): Observable<Comment[]> {
    return this.http.get<Comment[]>('/api/comments/' + reference);
  }

  private suppressErrorAlert(): HttpContext {
    return new HttpContext().set(SUPPRESS_ERROR_ALERT, true);
  }
}
