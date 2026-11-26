import {HttpClient, HttpParams} from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import {MatDialog} from '@angular/material/dialog';
import {Observable} from 'rxjs';
import {askToWriteNewLog, logOptions} from '../../common/log-not-found/log-not-found';
import {
  AgencyIdListCreateResponse,
  AgencyIdListDetails,
  AgencyIdListListEntry,
  AgencyIdListSummary,
  AgencyIdListValueSummary,
  withDefaultFlags
} from './agency-id-list';
import {CorrectedPageResponse} from '../../basis/basis';
import {Comment} from '../../cc-management/domain/core-component-node';
import {map} from 'rxjs/operators';
import {NamespaceSummary} from '../../namespace-management/domain/namespace';

@Injectable({providedIn: 'root'})
export class AgencyIdListService {
  private http = inject(HttpClient);
  private dialog = inject(MatDialog);

  getAgencyIdListListPage(params: HttpParams): Observable<CorrectedPageResponse<AgencyIdListListEntry>> {
    return this.http.get<CorrectedPageResponse<AgencyIdListListEntry>>('/api/agency-id-lists', {params}).pipe(
        map((res: CorrectedPageResponse<AgencyIdListListEntry>) => ({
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

  getAgencyIdListDetails(manifestId): Observable<AgencyIdListDetails> {
    return this.http.get<AgencyIdListDetails>('/api/agency-id-lists/' + manifestId).pipe(
        map((elm: AgencyIdListDetails) => ({
          ...elm,
          valueList: (elm.valueList || []).map(withDefaultFlags),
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

  getPrevAgencyIdListDetails(manifestId): Observable<AgencyIdListDetails> {
    return this.http.get<AgencyIdListDetails>('/api/agency-id-lists/' + manifestId + '/prev').pipe(
        map((elm: AgencyIdListDetails) => ({
          ...elm,
          valueList: (elm.valueList || []).map(withDefaultFlags),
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

  getAgencyIdListSummaries(releaseId: number): Observable<AgencyIdListSummary[]> {
    const params = new HttpParams()
        .set('releaseId', releaseId.toString());

    return this.http.get<AgencyIdListSummary[]>('/api/agency-id-lists/summaries', {params});
  }

  create(releaseId: number, basedAgencyIdListManifestId?: number): Observable<AgencyIdListCreateResponse> {
    return this.http.post<AgencyIdListCreateResponse>('/api/agency-id-lists', {
      releaseId,
      basedAgencyIdListManifestId: basedAgencyIdListManifestId ? basedAgencyIdListManifestId : null
    });
  }

  update(agencyIdList: AgencyIdListDetails, state?: string, comment?: string,
         projectFieldOptionOverride?: string): Observable<any> {
    let body;
    if (state) {
      body = {
        releaseId: agencyIdList.release.releaseId,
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
      return this.http.patch('/api/agency-id-lists/' + agencyIdList.agencyIdListManifestId + '/state', body);
    } else {
      body = {
        agencyIdListManifestId: agencyIdList.agencyIdListManifestId,
        releaseId: agencyIdList.release.releaseId,
        basedAgencyIdListManifestId: (!!agencyIdList.based) ? agencyIdList.based.agencyIdListManifestId : undefined,
        agencyIdListValueManifestId: (!!agencyIdList.agencyIdListValue) ? agencyIdList.agencyIdListValue.agencyIdListValueManifestId : undefined,
        name: agencyIdList.name,
        listId: agencyIdList.listId,
        versionId: agencyIdList.versionId,
        namespaceId: (!!agencyIdList.namespace) ? agencyIdList.namespace.namespaceId : undefined,
        definition: agencyIdList.definition,
        remark: agencyIdList.remark,
        deprecated: agencyIdList.deprecated,
        valueList: agencyIdList.valueList
      };
      return this.http.put('/api/agency-id-lists/' + agencyIdList.agencyIdListManifestId, body);
    }
  }

  updateState(agencyIdList: AgencyIdListDetails, state: string, comment?: string,
              projectFieldOptionOverride?: string): Observable<any> {
    return this.update(agencyIdList, state, comment, projectFieldOptionOverride);
  }

  delete(...agencyIdListManifestIds): Observable<any> {
    return this.http.patch<any>('/api/agency-id-lists/mark-as-deleted', {
      agencyIdListManifestIds
    });
  }

  restore(...agencyIdListManifestIds): Observable<any> {
    return this.http.patch<any>('/api/agency-id-lists/restore', {
      agencyIdListManifestIds
    });
  }

  purge(...agencyIdListManifestIds): Observable<any> {
    return this.http.delete<any>('/api/agency-id-lists', {
      body: {
        agencyIdListManifestIds
      }
    });
  }

  /** Whether the branch has an Agency ID List that is not deleted, whatever the list page is filtered by. */
  hasActiveAgencyIdList(releaseId: number): Observable<boolean> {
    return this.http.get<boolean>('/api/agency-id-lists/has-active', {params: new HttpParams().set('releaseId', '' + releaseId)});
  }

  checkUniqueness(agencyIdList: AgencyIdListDetails): Observable<boolean> {
    let params = new HttpParams()
        .set('releaseId', '' + agencyIdList.release.releaseId)
        .set('listId', agencyIdList.listId)
        .set('versionId', agencyIdList.versionId);
    if (!!agencyIdList.agencyIdListValue && !!agencyIdList.agencyIdListValue.agencyIdListValueManifestId) {
      params = params.set('agencyIdListValueManifestId', '' + agencyIdList.agencyIdListValue.agencyIdListValueManifestId);
    }
    if (agencyIdList.agencyIdListManifestId) {
      params = params.set('agencyIdListManifestId', '' + agencyIdList.agencyIdListManifestId);
    }

    return this.http.get<boolean>('/api/agency-id-lists/check-uniqueness', {params});
  }

  checkNameUniqueness(agencyIdList: AgencyIdListDetails): Observable<boolean> {
    let params = new HttpParams()
        .set('releaseId', '' + agencyIdList.release.releaseId)
        .set('agencyIdListName', agencyIdList.name);
    if (agencyIdList.agencyIdListManifestId) {
      params = params.set('agencyIdListManifestId', '' + agencyIdList.agencyIdListManifestId);
    }

    return this.http.get<boolean>('/api/agency-id-lists/check-name-uniqueness', {params});
  }

  makeNewRevision(agencyIdList: AgencyIdListDetails, recreateLog = false): Observable<any> {
    return this.http.patch('/api/agency-id-lists/' + agencyIdList.agencyIdListManifestId + '/revise', {}, logOptions(recreateLog)).pipe(
      askToWriteNewLog(this.dialog, () => this.makeNewRevision(agencyIdList, true)));
  }

  cancelRevision(manifestId: number, comment?: string, projectFieldOptionOverride?: string,
                 recreateLog = false): Observable<any> {
    const url = '/api/agency-id-lists/' + manifestId + '/cancel';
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

  transferOwnership(manifestId: number, targetLoginId: string): Observable<any> {
    return this.http.patch<any>('/api/agency-id-lists/' + manifestId + '/transfer', {
      targetLoginId
    });
  }

  uplift(agencyIdList: AgencyIdListDetails, targetReleaseId: number): Observable<any> {
    return this.http.post<any>('/api/agency-id-lists/' + agencyIdList.agencyIdListManifestId + '/uplift', {
      targetReleaseId
    });
  }
}
