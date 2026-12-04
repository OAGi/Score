import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpContext } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { MailTemplateInfo } from './mail-template';
import { SUPPRESS_ERROR_ALERT } from '../../../authentication/auth.service';

@Injectable({ providedIn: 'root' })
export class SettingsMailTemplatesService {
  private http = inject(HttpClient);

  load(): Observable<MailTemplateInfo[]> {
    return this.http.get<MailTemplateInfo[]>('/api/mail/templates');
  }

  update(name: string, subject: string, contentType: string, template: string): Observable<any> {
    return this.http.put('/api/mail/templates/' + encodeURIComponent(name), { subject, contentType, template });
  }

  /** The body with sample values in the placeholders. A failure is not an alert, as it happens while typing. */
  preview(name: string, contentType: string, template: string): Observable<string> {
    return this.http.post<{ content: string }>('/api/mail/templates/' + encodeURIComponent(name) + '/preview',
      { contentType, template },
      { context: new HttpContext().set(SUPPRESS_ERROR_ALERT, true) }).pipe(map(r => r.content));
  }
}
