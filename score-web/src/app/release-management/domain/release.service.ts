import {HttpClient, HttpParams, HttpResponse} from '@angular/common/http';
import {forkJoin, Observable} from 'rxjs';
import { Injectable, inject } from '@angular/core';
import {
  AssignableMap,
  ReleaseCount,
  ReleaseDetails,
  ReleaseListEntry,
  ReleaseResponse,
  ReleaseSummary,
  ReleaseValidationRequest,
  ReleaseValidationResponse
} from './release';
import {PageResponse} from '../../basis/basis';
import {map} from 'rxjs/operators';

/** The lists that count their entries per branch, by their path under `/api`. */
export type CountedList = 'bies' | 'business-terms' | 'code-lists';

/** The branches, each with its number among the counts (0 where the counts leave it out). */
function withReleaseCounts(releases: ReleaseSummary[], counts: ReleaseCount[]): ReleaseSummary[] {
  const countOf = new Map(counts.map(c => [c.releaseNum, c.count]));
  return releases.map(r => ({...r, count: countOf.get(r.releaseNum) ?? 0}));
}

@Injectable({providedIn: 'root'})
export class ReleaseService {
  private http = inject(HttpClient);

  getReleaseSummaryList(libraryId: number, states?: string[]): Observable<ReleaseSummary[]> {
    let params = new HttpParams().set('libraryId', libraryId);
    if (!!states && states.length > 0) {
      params = params.set('releaseStates', states.join(','));
    }
    return this.http.get<ReleaseSummary[]>('/api/releases/summaries', {params});
  }

  /**
   * How many entries of the list each branch of the library has before the user searches; a branch with none is left out.
   * `filter` is what the screen's list always applies (the same parameters as the list takes, such as `access`), so that the
   * numbers are those of the list; what the user searches by does not belong in it. For `business-terms` (Assign Business Term)
   * the numbers are of the BIEs that have a business term assigned.
   */
  getReleaseCountList(list: CountedList, libraryId: number, filter: Record<string, string> = {}): Observable<ReleaseCount[]> {
    let params = new HttpParams();
    Object.entries(filter).forEach(([key, value]) => params = params.set(key, value));
    params = params.set('libraryId', libraryId);
    return this.http.get<ReleaseCount[]>('/api/' + list + '/counts', {params});
  }

  /**
   * The branches, each with the number of entries that it has in the list (`count`, 0 for none). `dropEmpty` leaves out the
   * branches that have none: for the screens that choose among existing entries, where such a branch is no choice.
   */
  getReleaseSummaryListWithCount(list: CountedList, libraryId: number, states?: string[],
                                 options: { filter?: Record<string, string>, dropEmpty?: boolean } = {}): Observable<ReleaseSummary[]> {
    return forkJoin([this.getReleaseSummaryList(libraryId, states), this.getReleaseCountList(list, libraryId, options.filter)]).pipe(
      map(([releases, counts]) => withReleaseCounts(releases, counts)
        .filter(r => !options.dropEmpty || r.count > 0)));
  }

  getWorkingRelease(libraryId: number): Observable<ReleaseSummary> {
    const params = new HttpParams().set('libraryId', libraryId);
    return this.http.get<ReleaseSummary>('/api/releases/working', {params});
  }

  getReleaseListPage(params: HttpParams): Observable<PageResponse<ReleaseListEntry>> {
    return this.http.get<PageResponse<ReleaseListEntry>>('/api/releases', {params}).pipe(
        map((res: PageResponse<ReleaseListEntry>) => ({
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

  getReleaseDetail(releaseId: string): Observable<ReleaseDetails> {
    return this.http.get<ReleaseDetails>('/api/releases/' + releaseId);
  }

  createRelease(releaseDetail: ReleaseDetails): Observable<any> {
    return this.http.post<ReleaseResponse>('/api/releases', {
      libraryId: releaseDetail.libraryId,
      releaseNum: releaseDetail.releaseNum,
      namespaceId: releaseDetail.namespaceId,
      releaseNote: releaseDetail.releaseNote,
      releaseLicense: releaseDetail.releaseLicense
    });
  }

  updateRelease(releaseDetail: ReleaseDetails): Observable<any> {
    return this.http.put('/api/releases/' + releaseDetail.releaseId, {
      releaseNum: releaseDetail.releaseNum,
      namespaceId: releaseDetail.namespaceId,
      releaseNote: releaseDetail.releaseNote,
      releaseLicense: releaseDetail.releaseLicense
    });
  }

  discard(releaseIds: number[]): Observable<any> {
    if (releaseIds.length === 0) {
      return;
    }

    if (releaseIds.length === 1) {
      return this.http.delete('/api/releases/' + releaseIds[0]);
    } else {
      const params = new HttpParams()
        .set('releaseIds', releaseIds.join(','));
      return this.http.delete('/api/releases', {params});
    }
  }

  getReleaseAssignable(releaseId: string): Observable<AssignableMap> {
    return this.http.get<AssignableMap>('/api/releases/' + releaseId + '/assignable');
  }

  validate(releaseId: number, request: ReleaseValidationRequest): Observable<ReleaseValidationResponse> {
    return this.http.post<ReleaseValidationResponse>('/api/releases/' + releaseId + '/validate', request);
  }

  makeDraft(releaseId: number, request: ReleaseValidationRequest): Observable<ReleaseValidationResponse> {
    return this.http.post<ReleaseValidationResponse>('/api/releases/' + releaseId + '/draft', request);
  }

  updateState(releaseId: number, state: string): Observable<any> {
    return this.http.post<ReleaseValidationResponse>('/api/releases/' + releaseId + '/state', {state});
  }

  /** Gives back a release that was left being drafted or published to the state it was in before. */
  recover(releaseId: number): Observable<any> {
    return this.http.post('/api/releases/' + releaseId + '/recover', {});
  }

  generateMigrationScript(releaseId: number, includeViewOrder = false): Observable<HttpResponse<Blob>> {
    let params = new HttpParams();
    if (includeViewOrder) {
      params = params.set('includeViewOrder', 'true');
    }
    return this.http.get('/api/releases/' + releaseId + '/generate_migration_script', {
      params,
      observe: 'response',
      responseType: 'blob'
    });
  }

  getPlantUml(releaseId: number, options: {}): Observable<any> {
    let params = new HttpParams();
    if (!!options) {
      for (const key in options) {
        params = params.append(key, options[key]);
      }
    }
    return this.http.get('/api/releases/' + releaseId + '/plantuml', {
      params
    });
  }
}
