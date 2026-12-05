import { Injectable, OnInit, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { BieUpliftMap, BieValidationResponse, FindTargetAsccpManifestResponse, MatchInfo, UpliftNode } from './bie-uplift';

@Injectable({ providedIn: 'root' })
export class BieUpliftService implements OnInit {
  private http = inject(HttpClient);


  ngOnInit() {
  }

  findTargetAsccpManifest(topLevelAsbiepId: number, releaseId: number): Observable<FindTargetAsccpManifestResponse> {
    const params = new HttpParams()
      .set('targetReleaseId', '' + releaseId);
    return this.http.get<FindTargetAsccpManifestResponse>('/api/profile_bie/' + topLevelAsbiepId + '/uplifting/target', { params });
  }

  getUpliftBieMap(topLevelAsbiepId: number, targetReleaseId: number): Observable<BieUpliftMap> {
    return this.http.get<any>('/api/profile_bie/' + topLevelAsbiepId + '/uplifting?targetReleaseId=' + targetReleaseId)
      .pipe(map(response => new BieUpliftMap(response)));
  }

  createUpliftBie(topLevelAsbiepId: number, targetAsccpManifestId: number, matched: UpliftNode[]): Observable<any> {
    return this.http.post<any>('/api/profile_bie/' + topLevelAsbiepId + '/uplifting', {
      topLevelAsbiepId,
      targetAsccpManifestId,
      customMappingTable: matched
    });
  }

  checkValidationMatches(topLevelAsbiepId: number, targetReleaseId: number, targetAsccpManifestId: number, matches: MatchInfo[]): Observable<BieValidationResponse> {
    return this.http.post<BieValidationResponse>('/api/profile_bie/' + topLevelAsbiepId + '/uplifting/' + targetReleaseId + '/valid',
      { mappingList: matches, targetAsccpManifestId });
  }
}
