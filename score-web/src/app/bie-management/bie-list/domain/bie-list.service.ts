import {HttpClient, HttpContext, HttpParams} from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import {Observable} from 'rxjs';
import {map} from 'rxjs/operators';
import {
  BieListEntry,
  BieListRequest,
  normalizeBasedTopLevelAsbiepIds,
  SummaryBieInfo
} from './bie-list';
import {CorrectedPageResponse, PageResponse} from '../../../basis/basis';
import {SUPPRESS_ERROR_ALERT} from '../../../authentication/auth.service';
import {StateDependencySelection, StateDependencyTarget} from '../../domain/state-dependency-target';

@Injectable({providedIn: 'root'})
export class BieListService {
  private http = inject(HttpClient);


  getSummaryBieList(libraryId: number, releaseId: number): Observable<SummaryBieInfo> {
    let params = new HttpParams()
        .set('libraryId', libraryId);
    if (!!releaseId && releaseId > 0) {
      params = params.set('releaseId', releaseId);
    }
    return this.http.get<SummaryBieInfo>('/api/info/bie-summaries', {
      params
    }).pipe(map(
      e => {
        if (e.myRecentBIEs) {
          e.myRecentBIEs = e.myRecentBIEs.map(elm => ({
            ...elm,
            source: (!!elm.source) ? {
              ...elm.source,
              when: new Date(elm.source.when),
            } : undefined,
            based: (!!elm.based) ? {
              ...elm.based,
              when: new Date(elm.based.when),
            } : undefined,
            created: {
              ...elm.created,
              when: new Date(elm.created.when),
            },
            lastUpdated: {
              ...elm.lastUpdated,
              when: new Date(elm.lastUpdated.when),
            }
          }));
        }
        return e;
      }));
  }

  getBieListWithRequest(request: BieListRequest): Observable<PageResponse<BieListEntry>> {
    let params = new HttpParams();
    if (!!request.library) {
      params = params.set('libraryId', '' + request.library.libraryId);
    }

    if (!!request.page.sortActive && !!request.page.sortDirection) {
      params = params.set('orderBy', ((request.page.sortDirection === 'desc') ? '-' : '+') + request.page.sortActive);
    }
    if (request.page.pageIndex >= 0) {
      params = params.set('pageIndex', request.page.pageIndex);
    }
    if (request.page.pageSize > 0) {
      params = params.set('pageSize', request.page.pageSize);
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
    if (request.deprecated && request.deprecated.length === 1) {
      params = params.set('deprecated', '' + request.deprecated[0]);
    }
    if (request.access) {
      params = params.set('access', request.access);
    }
    if (request.excludePropertyTerms.length > 0) {
      params = params.set('excludePropertyTerms', request.excludePropertyTerms.join(','));
    }
    if (request.topLevelAsbiepIds.length > 0) {
      params = params.set('topLevelAsbiepIds', request.topLevelAsbiepIds.join(','));
    }
    const basedTopLevelAsbiepIds = normalizeBasedTopLevelAsbiepIds(request.basedTopLevelAsbiepIds);
    if (basedTopLevelAsbiepIds.length > 0) {
      params = params.set('basedTopLevelAsbiepIds', basedTopLevelAsbiepIds.join(','));
    }
    if (request.excludeTopLevelAsbiepIds.length > 0) {
      params = params.set('excludeTopLevelAsbiepIds', request.excludeTopLevelAsbiepIds.join(','));
    }
    if (request.releases && request.releases.length > 0) {
      params = params.set('releaseIds', request.releases.map(e => e.releaseId.toString()).join(','));
    }
    if (request.ownedByDeveloper !== undefined) {
      params = params.set('ownedByDeveloper', request.ownedByDeveloper.toString());
    }
    return this.getBieListPage(params);
  }

  /** A page of the list, for the parameters that the endpoint takes (`score-table-view` builds them). */
  getBieListPage(params: HttpParams): Observable<CorrectedPageResponse<BieListEntry>> {
    return this.http.get<CorrectedPageResponse<BieListEntry>>('/api/bies', {params}).pipe(
        map((res: CorrectedPageResponse<BieListEntry>) => ({
          ...res,
          list: res.list.map(elm => ({
            ...elm,
            source: (!!elm.source) ? {
              ...elm.source,
              when: new Date(elm.source.when),
            } : undefined,
            based: (!!elm.based) ? {
              ...elm.based,
              when: new Date(elm.based.when),
            } : undefined,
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

  getBieListByTopLevelAsbiepId(topLevelAsbiepId: number): Observable<BieListEntry> {
    const request = new BieListRequest();
    request.page.pageSize = 1;
    request.topLevelAsbiepIds = [topLevelAsbiepId,];
    // The BIE is looked up by its ID alone, whichever library it is in and whether or not it is deprecated.
    request.library = undefined;
    request.deprecated = [];
    return this.getBieListWithRequest(request)
      .pipe(map(resp => (resp.length !== 0) ? resp.list[0] : undefined));
  }

  delete(topLevelAsbiepIdList: number[], dependencyTopLevelAsbiepIds?: number[]): Observable<any> {
    return this.http.delete<any>('/api/bies', {
      body: {
        topLevelAsbiepIdList,
        dependencyTopLevelAsbiepIds
      }
    });
  }

  transferOwnership(topLevelAsbiepIds: number, targetLoginId: string,
                    sendNotification?: boolean, mailParameters?: any): Observable<any> {
    let url = '/api/profile_bie/' + topLevelAsbiepIds + '/transfer_ownership';
    if (sendNotification !== undefined) {
      url += '?sendNotification=' + ((sendNotification) ? 'true' : 'false');
    }
    return this.http.post<any>(url, {
      topLevelAsbiepIds,
      targetLoginId,
      parameters: mailParameters
    });
  }

  /**
   * Submits the final bulk state transition together with any approved dependency rows.
   */
  updateStateOnList(actionType: string, toState: string, bieLists: BieListEntry[],
                    dependencyTopLevelAsbiepIds?: number[],
                    dependencyCodeListManifestIds?: number[]): Observable<any> {
    return this.http.post<any>('/api/bie_list/state/multiple', {
      action: actionType,
      toState,
      topLevelAsbiepIds: bieLists.map(e => e.topLevelAsbiepId),
      dependencyTopLevelAsbiepIds,
      dependencyCodeListManifestIds
    }, {
      context: this.suppressErrorAlert()
    });
  }

  /**
   * Revalidates the current bulk dependency selection on the server.
   */
  validateStateDependencies(topLevelAsbiepIds: number[], state: string,
                            selection: StateDependencySelection): Observable<StateDependencyTarget[]> {
    return this.http.post<StateDependencyTarget[]>('/api/bie_list/state/dependencies/validate', {
      topLevelAsbiepIds,
      state,
      selectedTopLevelAsbiepIds: selection.topLevelAsbiepIds,
      selectedCodeListManifestIds: selection.codeListManifestIds
    }, {
      context: this.suppressErrorAlert()
    });
  }

  transferOwnershipOnList(bieLists: BieListEntry[], targetLoginId: string): Observable<any> {
    return this.http.post<any>('/api/bie_list/transfer_ownership/multiple', {
      targetLoginId,
      topLevelAsbiepIds: bieLists.map(e => e.topLevelAsbiepId)
    });
  }

  getPlantUml(topLevelAsbiepId: number, options: {}): Observable<any> {
    let params = new HttpParams();
    if (!!options) {
      for (const key in options) {
        params = params.append(key, options[key]);
      }
    }
    return this.http.get('/api/bies/' + topLevelAsbiepId + '/plantuml', {
      params
    });
  }

  private suppressErrorAlert(): HttpContext {
    return new HttpContext().set(SUPPRESS_ERROR_ALERT, true);
  }

}
