import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpContext } from '@angular/common/http';
import { Observable } from 'rxjs';
import { ApplicationSettingsInfo } from './application-settings';
import { SUPPRESS_ERROR_ALERT } from '../../../authentication/auth.service';

/** Replace `[from, to)` of the text with `insert`; the caret then goes `caretBack` characters before the end of it. */
export interface FilenameExpressionSuggestions {
  from: number;
  to: number;
  items: { label: string, insert: string, detail: string, caretBack: number }[];
}

@Injectable({ providedIn: 'root' })
export class SettingsApplicationSettingsService {
  private http = inject(HttpClient);


  load(): Observable<ApplicationSettingsInfo> {
    return this.http.get<ApplicationSettingsInfo>('/api/application/settings');
  }

  update(applicationSettingsInfo: ApplicationSettingsInfo): Observable<any> {
    return this.http.post('/api/application/settings', {
      smtpSettingsInfo: applicationSettingsInfo.smtpSettingsInfo,
      bieSchemaFilenameExpression: applicationSettingsInfo.bieSchemaFilenameExpression,
      biePackageSchemaFilenameExpression: applicationSettingsInfo.biePackageSchemaFilenameExpression,
      bieSchemaFilenameDuplicateHandlerExpression: applicationSettingsInfo.bieSchemaFilenameDuplicateHandlerExpression,
      biePackageSchemaFilenameDuplicateHandlerExpression: applicationSettingsInfo.biePackageSchemaFilenameDuplicateHandlerExpression
    });
  }

  /** Starts the sign-in at the mail provider, with the saved SMTP settings; the answer is the page to go to. */
  authorizeSmtpOAuth2(redirectUri: string): Observable<{ authorizationUrl: string }> {
    return this.http.post<{ authorizationUrl: string }>('/api/application/settings/smtp/oauth2/authorize', { redirectUri });
  }

  /** What the provider sent back to the page; the server trades the code for the refresh token and stores it. */
  completeSmtpOAuth2(code: string, state: string): Observable<any> {
    return this.http.post('/api/application/settings/smtp/oauth2/callback', { code, state });
  }

  validateEmail(q: string): Observable<any> {
    return this.http.put('/api/accounts/email-validation', {
      q
    });
  }

  updateTenantConfiguration(value: boolean): Observable<any> {
    return this.updateBooleanConfiguration('tenant', value);
  }

  updateBusinessTermConfiguration(value: boolean): Observable<any> {
    return this.updateBooleanConfiguration('business-term', value);
  }

  updateBIEInverseModeConfiguration(value: boolean): Observable<any> {
    return this.updateBooleanConfiguration('bie-inverse-mode', value);
  }

  updateFunctionsRequiringEmailTransmissionConfiguration(value: boolean): Observable<any> {
    return this.updateBooleanConfiguration('functions-requiring-email-transmission', value);
  }

  updateBrowseStandardModeConfiguration(value: boolean): Observable<any> {
    return this.updateBooleanConfiguration('browse-standard-mode', value);
  }

  updateBooleanConfiguration(type: string, value: boolean): Observable<any> {
    return this.http.post('/api/application/' + type + '/' + (value ? 'enable' : 'disable'), {});
  }

  updateBieFilenameExpressions(bieSchemaFilenameExpression: string,
                               biePackageSchemaFilenameExpression: string,
                               bieSchemaFilenameDuplicateHandlerExpression: string,
                               biePackageSchemaFilenameDuplicateHandlerExpression: string): Observable<any> {
    return this.http.post('/api/application/settings', {
      bieSchemaFilenameExpression,
      biePackageSchemaFilenameExpression,
      bieSchemaFilenameDuplicateHandlerExpression,
      biePackageSchemaFilenameDuplicateHandlerExpression
    });
  }

  validateFilenameExpression(type: 'bie-schema' | 'bie-package-schema',
                             expression: string,
                             duplicateHandlerExpression: string): Observable<any> {
    return this.http.post('/api/application/filename-expression/' + type + '/validate', {
      expression,
      duplicateHandlerExpression
    }, {
      context: this.suppressErrorAlert()
    });
  }

  previewFilenameExpression(type: 'bie-schema' | 'bie-package-schema',
                            expression: string,
                            duplicateHandlerExpression: string,
                            sampleValues?: Record<string, string>,
                            sampleBusinessContextNames?: string[]): Observable<any> {
    return this.http.post('/api/application/filename-expression/' + type + '/preview', {
      expression,
      duplicateHandlerExpression,
      sampleValues,
      sampleBusinessContextNames
    }, {
      context: this.suppressErrorAlert()
    });
  }

  /** Completions at the caret of a filename expression; the backend owns the grammar, so it answers. */
  suggestFilenameExpression(type: 'bie-schema' | 'bie-package-schema',
                            text: string,
                            caret: number,
                            duplicateHandler: boolean): Observable<FilenameExpressionSuggestions> {
    return this.http.post<FilenameExpressionSuggestions>('/api/application/filename-expression/' + type + '/suggest', {
      text,
      caret,
      duplicateHandler
    }, {
      context: this.suppressErrorAlert()
    });
  }

  getConfiguration(key: string): Observable<any> {
    return this.http.get<any>('/api/application/' + key);
  }

  private suppressErrorAlert(): HttpContext {
    return new HttpContext().set(SUPPRESS_ERROR_ALERT, true);
  }

}
