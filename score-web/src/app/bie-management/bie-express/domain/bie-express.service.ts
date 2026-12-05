import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { BieExpressOption } from './generate-expression';
import { Observable } from 'rxjs';
import { base64Encode } from '../../../common/utility';

@Injectable({ providedIn: 'root' })
export class BieExpressService {
  private http = inject(HttpClient);


  generate(topLevelAsbiepIds: number[], option: BieExpressOption): Observable<HttpResponse<Blob>> {
    let params: HttpParams = new HttpParams()
      .set('topLevelAsbiepIds', topLevelAsbiepIds.join(','));
    Object.getOwnPropertyNames(option).forEach(key => {
      const value = option[key];
      if (value !== undefined && value !== null && value !== '') {
        if (key === 'filenames') {
          for (const topLevelAsbiepId of Object.keys(value)) {
            params = params.set('filenames[' + topLevelAsbiepId + ']', value[topLevelAsbiepId]);
          }
        } else if (key === 'bizCtxIds') {
          for (const topLevelAsbiepId of Object.keys(value)) {
            params = params.set('bizCtxIds[' + topLevelAsbiepId + ']', Number(value[topLevelAsbiepId]));
          }
        } else {
          params = params.set(key, option[key]);
        }
      }
    });

    return this.http.get('/api/profile_bie/generate', {
      params: new HttpParams().set('data', base64Encode(params.toString())),
      observe: 'response',
      responseType: 'blob'
    });
  }
}
