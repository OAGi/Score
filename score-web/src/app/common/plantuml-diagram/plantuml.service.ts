import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpResponse } from '@angular/common/http';
import { Observable } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class PlantUmlService {
  private http = inject(HttpClient);


  getDiagram(encodedText: string, format?: string): Observable<HttpResponse<Blob>> {
    format = format || 'svg';
    return this.http.get('/api/plantuml/' + format + '/' + encodedText, {
      observe: 'response',
      responseType: 'blob'
    });
  }
}